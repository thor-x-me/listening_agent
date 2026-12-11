package com.example.listening_agent.upload

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.listening_agent.database.AppDatabase
import com.example.listening_agent.settings.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

class RetentionWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val settings = AppSettings(applicationContext)
        val retentionHours = settings.retentionPolicyHours

        if (retentionHours < 0) { // -1 means "Never delete"
            return@withContext Result.success()
        }

        val retentionMs = retentionHours.toLong() * 3600_000L
        val maxUploadedTimestamp = System.currentTimeMillis() - retentionMs

        val db = AppDatabase.getInstance(applicationContext)
        val expiredRecordings = db.recordingDao().getExpiredUploadedRecordings(maxUploadedTimestamp)

        for (recording in expiredRecordings) {
            val path = recording.filePath
            if (!path.isNullOrBlank()) {
                val file = File(path)
                if (file.exists()) {
                    file.delete()
                }
            }
            val updated = recording.copy(
                filePath = null,
                deletedAt = System.currentTimeMillis(),
            )
            db.recordingDao().update(updated)
            Log.i(TAG, "Deleted physical recording file for ID ${recording.id} (${recording.fileName}) per $retentionHours-hour retention policy")
        }

        Result.success()
    }

    companion object {
        private const val TAG = "RetentionWorker"
        private const val UNIQUE_WORK_NAME = "retention_cleanup"

        fun schedule(context: Context) {
            val workRequest = PeriodicWorkRequestBuilder<RetentionWorker>(1, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                workRequest,
            )
        }
    }
}
