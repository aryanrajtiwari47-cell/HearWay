package com.quantamspark.hearway.core.network

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.quantamspark.hearway.core.data.local.HearWayDatabase
import com.quantamspark.hearway.core.security.SecurityAndModeManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class OfflineOutboxSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val database = HearWayDatabase.getInstance(applicationContext)
        val hazardDao = database.hazardDao()
        val securityManager = SecurityAndModeManager(applicationContext)
        val apiService = RetrofitClient.apiService

        val unsyncedList = hazardDao.getUnsyncedHazardsSnapshot()
        if (unsyncedList.isEmpty()) {
            return@withContext Result.success()
        }

        var allSucceeded = true
        for (entity in unsyncedList) {
            try {
                apiService.reportRoadHazard(
                    ReportHazardRequest(
                        latitude = entity.latitude,
                        longitude = entity.longitude,
                        highwayCode = entity.highwayCode,
                        hazardType = entity.hazardType,
                        severity = entity.severity,
                        description = entity.description,
                        voterHash = securityManager.anonymousDeviceHash
                    )
                )
                if (entity.confirmationsCount > 1) {
                    apiService.confirmExistingHazard(
                        payload = ConfirmHazardRequest(
                            hazardId = entity.hazardId,
                            voterHash = securityManager.anonymousDeviceHash
                        ),
                        deviceHash = securityManager.anonymousDeviceHash
                    )
                }
                hazardDao.markHazardSyncedToCloud(entity.hazardId)
            } catch (_: Exception) {
                allSucceeded = false
            }
        }

        return@withContext if (allSucceeded) Result.success() else Result.retry()
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "HearWayOfflineOutboxSyncWork"

        /**
         * Schedules an automatic background flush that triggers the moment cellular/Wi-Fi
         * network connectivity is available.
         */
        fun enqueueWhenNetworkAvailable(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val syncRequest = OneTimeWorkRequestBuilder<OfflineOutboxSyncWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    15L,
                    TimeUnit.SECONDS
                )
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                syncRequest
            )
        }
    }
}
