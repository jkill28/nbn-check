package com.example.nbnfiberchecker.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.nbnfiberchecker.data.AddressChange
import com.example.nbnfiberchecker.data.AddressDetail
import com.example.nbnfiberchecker.data.AddressSnapshot
import com.example.nbnfiberchecker.data.NbnChangeDetector
import com.example.nbnfiberchecker.data.NbnPreferences
import com.example.nbnfiberchecker.data.NbnRepository
import com.example.nbnfiberchecker.notifications.NbnNotificationHelper
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

data class NbnCheckOutcome(
    val checkedCount: Int,
    val failedCount: Int,
    val changes: List<AddressChange>,
    val details: List<AddressDetail>,
    val timestamp: Long
)

object NbnCheckRunner {
    suspend fun runCheck(
        prefs: NbnPreferences,
        repository: NbnRepository = NbnRepository(),
        nowMillis: Long = System.currentTimeMillis()
    ): NbnCheckOutcome = coroutineScope {
        val locationIds = prefs.getLocationIds().toList()
        if (locationIds.isEmpty()) {
            prefs.setLastCheckTimestamp(nowMillis)
            return@coroutineScope NbnCheckOutcome(
                checkedCount = 0,
                failedCount = 0,
                changes = emptyList(),
                details = emptyList(),
                timestamp = nowMillis
            )
        }

        val existingSnapshots = prefs.getAddressSnapshots()
        val updatedSnapshots = existingSnapshots.toMutableMap()

        val fetchResults = locationIds.map { id ->
            async { id to repository.fetchNbnDetails(id) }
        }.awaitAll()

        var checkedCount = 0
        var failedCount = 0
        val changes = mutableListOf<AddressChange>()
        val fetchedDetails = mutableListOf<AddressDetail>()

        for ((id, result) in fetchResults) {
            val detail = result.getOrNull()
            if (detail == null) {
                failedCount++
                continue
            }

            checkedCount++
            fetchedDetails.add(detail)

            val previousSnapshot = existingSnapshots[id]
            if (previousSnapshot != null) {
                NbnChangeDetector.detectChange(previousSnapshot, detail, nowMillis)?.let { change ->
                    changes.add(change)
                }
            }

            AddressSnapshot.fromDetail(detail)?.let { newSnapshot ->
                updatedSnapshots[id] = newSnapshot
            }
        }

        if (checkedCount > 0) {
            prefs.saveAddressSnapshots(updatedSnapshots)
            prefs.setLastCheckTimestamp(nowMillis)
        }
        if (changes.isNotEmpty()) {
            prefs.appendChanges(changes)
        }

        NbnCheckOutcome(
            checkedCount = checkedCount,
            failedCount = failedCount,
            changes = changes,
            details = fetchedDetails,
            timestamp = nowMillis
        )
    }
}

class NbnCheckWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val prefs = NbnPreferences(applicationContext)
        val outcome = NbnCheckRunner.runCheck(prefs)

        if (outcome.checkedCount == 0 && outcome.failedCount > 0) {
            return Result.retry()
        }

        if (outcome.changes.isNotEmpty()) {
            NbnNotificationHelper.showChangeNotifications(applicationContext, outcome.changes)
        }

        return Result.success()
    }
}
