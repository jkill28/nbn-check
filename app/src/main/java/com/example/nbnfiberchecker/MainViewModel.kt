package com.example.nbnfiberchecker

import android.app.Application
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.nbnfiberchecker.data.AddressChange
import com.example.nbnfiberchecker.data.AddressDetail
import com.example.nbnfiberchecker.data.AddressSuggestion
import com.example.nbnfiberchecker.data.NbnPreferences
import com.example.nbnfiberchecker.data.NbnRepository
import com.example.nbnfiberchecker.notifications.NbnNotificationHelper
import com.example.nbnfiberchecker.worker.DailyCheckScheduler
import com.example.nbnfiberchecker.worker.NbnCheckRunner
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = NbnRepository()
    private val prefs = NbnPreferences(application)

    var results by mutableStateOf<List<AddressDetail>>(emptyList())
        private set

    var isRefreshing by mutableStateOf(false)
        private set

    private var _locationIds = mutableStateListOf<String>()
    val locationIds: List<String> get() = _locationIds

    var searchResults by mutableStateOf<List<AddressSuggestion>>(emptyList())
        private set

    var isSearching by mutableStateOf(false)
        private set

    var searchError by mutableStateOf<String?>(null)
        private set

    private var searchJob: Job? = null

    var themeMode by mutableStateOf(loadThemeMode())
        private set

    var dailyCheckEnabled by mutableStateOf(prefs.isDailyCheckEnabled())
        private set

    var dailyCheckHour by mutableStateOf(prefs.getDailyCheckHour())
        private set

    var dailyCheckMinute by mutableStateOf(prefs.getDailyCheckMinute())
        private set

    var lastCheckTimestamp by mutableStateOf(prefs.getLastCheckTimestamp())
        private set

    var isRunningManualCheck by mutableStateOf(false)
        private set

    var manualCheckMessage by mutableStateOf<String?>(null)
        private set

    var changeHistory by mutableStateOf<Map<String, List<AddressChange>>>(prefs.getAllChangeHistory())
        private set

    fun getHistoryForLocation(locationId: String?): List<AddressChange> {
        if (locationId.isNullOrBlank()) return emptyList()
        return changeHistory[locationId] ?: emptyList()
    }

    fun clearHistoryForLocation(locationId: String) {
        prefs.removeChangeHistory(locationId)
        changeHistory = prefs.getAllChangeHistory()
    }

    fun reloadChangeHistory() {
        changeHistory = prefs.getAllChangeHistory()
        lastCheckTimestamp = prefs.getLastCheckTimestamp()
    }

    val eligibleCount: Int
        get() = results.count { detail ->
            detail.techChangeStatus?.contains("ELIGIBLE", ignoreCase = true) == true ||
                detail.techFlip?.contains("Eligible", ignoreCase = true) == true ||
                detail.techType?.equals("FTTP", ignoreCase = true) == true
        }

    init {
        val savedIds = prefs.getLocationIds()
        _locationIds.addAll(savedIds)
        if (dailyCheckEnabled) {
            DailyCheckScheduler.scheduleDailyCheck(
                context = getApplication(),
                hour = dailyCheckHour,
                minute = dailyCheckMinute,
                replaceExisting = false
            )
        }
        refresh()
    }

    private fun loadThemeMode(): ThemeMode {
        val modeStr = prefs.getThemeModeName(ThemeMode.SYSTEM.name)
        return try {
            ThemeMode.valueOf(modeStr)
        } catch (e: Exception) {
            ThemeMode.SYSTEM
        }
    }

    fun updateThemeMode(mode: ThemeMode) {
        themeMode = mode
        prefs.saveThemeModeName(mode.name)
    }

    fun updateDailyCheckEnabled(enabled: Boolean) {
        dailyCheckEnabled = enabled
        prefs.setDailyCheckEnabled(enabled)
        if (enabled) {
            if (results.isNotEmpty()) {
                prefs.updateSnapshots(results)
            }
            DailyCheckScheduler.scheduleDailyCheck(
                context = getApplication(),
                hour = dailyCheckHour,
                minute = dailyCheckMinute,
                replaceExisting = true
            )
        } else {
            DailyCheckScheduler.cancelDailyCheck(getApplication())
        }
    }

    fun updateDailyCheckTime(hour: Int, minute: Int) {
        val safeHour = hour.coerceIn(0, 23)
        val safeMinute = minute.coerceIn(0, 59)
        dailyCheckHour = safeHour
        dailyCheckMinute = safeMinute
        prefs.setDailyCheckTime(safeHour, safeMinute)
        if (dailyCheckEnabled) {
            DailyCheckScheduler.scheduleDailyCheck(
                context = getApplication(),
                hour = safeHour,
                minute = safeMinute,
                replaceExisting = true
            )
        }
    }

    fun runCheckNow() {
        if (isRunningManualCheck) return
        if (_locationIds.isEmpty()) {
            manualCheckMessage = "No tracked addresses to check."
            return
        }
        viewModelScope.launch {
            isRunningManualCheck = true
            manualCheckMessage = null
            val outcome = NbnCheckRunner.runCheck(prefs, repository)
            if (outcome.details.isNotEmpty()) {
                results = outcome.details
                lastCheckTimestamp = outcome.timestamp
            }
            changeHistory = prefs.getAllChangeHistory()
            if (outcome.changes.isNotEmpty()) {
                NbnNotificationHelper.showChangeNotifications(getApplication(), outcome.changes)
                val count = outcome.changes.size
                manualCheckMessage = "$count ${if (count == 1) "update" else "updates"} detected — notification sent."
            } else if (outcome.checkedCount == 0 && outcome.failedCount > 0) {
                manualCheckMessage = "Could not reach NBN servers. Please try again later."
            } else {
                val count = outcome.checkedCount
                manualCheckMessage = "Checked $count ${if (count == 1) "address" else "addresses"} — no status or date changes."
            }
            isRunningManualCheck = false
        }
    }

    fun clearManualCheckMessage() {
        manualCheckMessage = null
    }

    private fun saveIds() {
        prefs.saveLocationIds(_locationIds.toSet())
    }

    fun refresh() {
        if (_locationIds.isEmpty()) {
            results = emptyList()
            return
        }
        viewModelScope.launch {
            isRefreshing = true
            val deferred = _locationIds.map { id ->
                async { repository.fetchNbnDetails(id) }
            }
            val fetched = deferred.awaitAll().mapNotNull { it.getOrNull() }
            results = fetched
            if (fetched.isNotEmpty()) {
                prefs.recordChangesAndUpdateSnapshots(fetched)
            }
            changeHistory = prefs.getAllChangeHistory()
            isRefreshing = false
        }
    }

    fun addLocation(id: String) {
        if (!_locationIds.contains(id)) {
            _locationIds.add(id)
            saveIds()
            refresh()
        }
    }

    fun removeLocationById(id: String) {
        if (_locationIds.remove(id)) {
            saveIds()
            prefs.removeSnapshot(id)
            changeHistory = prefs.getAllChangeHistory()
            refresh()
        }
    }

    fun search(query: String) {
        searchJob?.cancel()
        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            searchResults = emptyList()
            isSearching = false
            searchError = null
            return
        }

        searchJob = viewModelScope.launch {
            isSearching = true
            searchError = null
            // Debounce for 350ms for normal text queries so we don't bombard the API per keystroke
            if (!trimmed.matches(Regex("(?i)^LOC\\d+$"))) {
                delay(350)
            }
            repository.searchAddress(trimmed)
                .onSuccess {
                    searchResults = it
                    isSearching = false
                }
                .onFailure {
                    searchError = it.message ?: "Network error searching address"
                    isSearching = false
                }
        }
    }
}
