package com.example.nbnfiberchecker.data

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class NbnPreferences(context: Context) {
    private val sharedPrefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    companion object {
        const val PREFS_NAME = "nbn_checker_prefs"
        private const val KEY_LOCATION_IDS = "location_ids"
        private const val KEY_THEME_MODE = "app_theme_mode"
        private const val KEY_DAILY_CHECK_ENABLED = "daily_check_enabled"
        private const val KEY_DAILY_CHECK_HOUR = "daily_check_hour"
        private const val KEY_DAILY_CHECK_MINUTE = "daily_check_minute"
        private const val KEY_LAST_CHECK_TIMESTAMP = "last_check_timestamp"
        private const val KEY_ADDRESS_SNAPSHOTS = "address_snapshots"

        const val DEFAULT_CHECK_HOUR = 9
        const val DEFAULT_CHECK_MINUTE = 0
    }

    fun getLocationIds(): Set<String> {
        return sharedPrefs.getStringSet(KEY_LOCATION_IDS, emptySet())?.toSet() ?: emptySet()
    }

    fun saveLocationIds(ids: Set<String>) {
        sharedPrefs.edit().putStringSet(KEY_LOCATION_IDS, ids.toSet()).apply()
    }

    fun getThemeModeName(defaultName: String): String {
        return sharedPrefs.getString(KEY_THEME_MODE, defaultName) ?: defaultName
    }

    fun saveThemeModeName(name: String) {
        sharedPrefs.edit().putString(KEY_THEME_MODE, name).apply()
    }

    fun isDailyCheckEnabled(): Boolean {
        return sharedPrefs.getBoolean(KEY_DAILY_CHECK_ENABLED, false)
    }

    fun setDailyCheckEnabled(enabled: Boolean) {
        sharedPrefs.edit().putBoolean(KEY_DAILY_CHECK_ENABLED, enabled).apply()
    }

    fun getDailyCheckHour(): Int {
        return sharedPrefs.getInt(KEY_DAILY_CHECK_HOUR, DEFAULT_CHECK_HOUR).coerceIn(0, 23)
    }

    fun getDailyCheckMinute(): Int {
        return sharedPrefs.getInt(KEY_DAILY_CHECK_MINUTE, DEFAULT_CHECK_MINUTE).coerceIn(0, 59)
    }

    fun setDailyCheckTime(hour: Int, minute: Int) {
        sharedPrefs.edit()
            .putInt(KEY_DAILY_CHECK_HOUR, hour.coerceIn(0, 23))
            .putInt(KEY_DAILY_CHECK_MINUTE, minute.coerceIn(0, 59))
            .apply()
    }

    fun getLastCheckTimestamp(): Long {
        return sharedPrefs.getLong(KEY_LAST_CHECK_TIMESTAMP, 0L)
    }

    fun setLastCheckTimestamp(timestamp: Long) {
        sharedPrefs.edit().putLong(KEY_LAST_CHECK_TIMESTAMP, timestamp).apply()
    }

    fun getAddressSnapshots(): Map<String, AddressSnapshot> {
        val raw = sharedPrefs.getString(KEY_ADDRESS_SNAPSHOTS, null) ?: return emptyMap()
        return try {
            json.decodeFromString<Map<String, AddressSnapshot>>(raw)
        } catch (e: Exception) {
            emptyMap()
        }
    }

    fun saveAddressSnapshots(snapshots: Map<String, AddressSnapshot>) {
        val encoded = json.encodeToString(snapshots)
        sharedPrefs.edit().putString(KEY_ADDRESS_SNAPSHOTS, encoded).apply()
    }

    fun updateSnapshots(details: List<AddressDetail>) {
        if (details.isEmpty()) return
        val current = getAddressSnapshots().toMutableMap()
        details.forEach { detail ->
            AddressSnapshot.fromDetail(detail)?.let { snapshot ->
                current[snapshot.id] = snapshot
            }
        }
        saveAddressSnapshots(current)
    }

    fun removeSnapshot(locationId: String) {
        val current = getAddressSnapshots().toMutableMap()
        if (current.remove(locationId) != null) {
            saveAddressSnapshots(current)
        }
    }
}
