package com.workcheck.app

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager

class AttendanceSyncWorker(
    appContext: Context,
    workerParams: androidx.work.WorkerParameters,
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result {
        val store = SessionStore(applicationContext)
        val token = store.token ?: return Result.success()
        val api = AttendanceApi()
        val errors = store.pendingErrors()
        for (index in 0 until errors.length()) {
            val item = errors.getJSONObject(index)
            try {
                api.reportError(
                    token = token,
                    code = item.getString("error_code"),
                    message = item.optString("error_message").takeIf { it.isNotBlank() },
                    networkAvailable = item.optBoolean("network_available"),
                    locationPermission = item.optBoolean("location_permission"),
                    eventId = item.getString("event_id"),
                    occurredAt = item.getString("occurred_at"),
                )
                store.removeQueuedError(item.getString("event_id"))
            } catch (_: Exception) {
                return Result.retry()
            }
        }
        return Result.success()
    }
}

object AttendanceSyncScheduler {
    private const val UNIQUE_WORK_NAME = "attendance-error-sync"

    fun enqueue(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val work = OneTimeWorkRequestBuilder<AttendanceSyncWorker>()
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
            UNIQUE_WORK_NAME,
            ExistingWorkPolicy.KEEP,
            work,
        )
    }
}
