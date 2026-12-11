package com.example.listening_agent.upload

import android.content.Context
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.listening_agent.database.AppDatabase
import com.example.listening_agent.database.UploadStatus
import com.example.listening_agent.settings.AppSettings
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

class UploadWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    private val uploaderClient = AudioUploadClient()

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val settings = AppSettings(applicationContext)

        if (settings.isUploadPaused) {
            Log.i(TAG, "Upload processing skipped: Uploads are currently paused by user.")
            return@withContext Result.success()
        }

        val endpointUrl = settings.endpointUrl
        if (endpointUrl.isNullOrBlank()) {
            Log.w(TAG, "Upload processing skipped: No endpoint URL configured in settings.")
            return@withContext Result.success()
        }

        val db = AppDatabase.getInstance(applicationContext)
        val pendingList = db.recordingDao().getPendingUploads()

        if (pendingList.isEmpty()) {
            return@withContext Result.success()
        }

        var anyFailed = false

        for (recording in pendingList) {
            // Check again in loop in case user paused mid-batch
            if (settings.isUploadPaused) break

            val filePath = recording.filePath
            if (filePath.isNullOrBlank()) {
                db.recordingDao().update(recording.copy(status = UploadStatus.FAILED, uploadErrorMessage = "File path is null or file was deleted"))
                continue
            }

            val file = File(filePath)
            if (!file.exists()) {
                db.recordingDao().update(recording.copy(status = UploadStatus.FAILED, uploadErrorMessage = "Physical audio file missing from storage"))
                continue
            }

            // Mark as UPLOADING
            db.recordingDao().update(recording.copy(status = UploadStatus.UPLOADING, uploadErrorMessage = null))

            try {
                uploaderClient.uploadFile(
                    endpointUrl = endpointUrl,
                    apiKey = settings.apiKey,
                    apiKeyHeader = settings.apiKeyHeader,
                    audioFile = file,
                )

                // Success: mark as UPLOADED
                val now = System.currentTimeMillis()
                val updated = recording.copy(
                    status = UploadStatus.UPLOADED,
                    uploadedAt = now,
                    uploadErrorMessage = null,
                )
                db.recordingDao().update(updated)
                Log.i(TAG, "Successfully uploaded ${file.name} to endpoint.")

                // Trigger retention check
                RetentionWorker.schedule(applicationContext)

            } catch (e: CancellationException) {
                db.recordingDao().update(recording.copy(status = UploadStatus.FAILED, uploadErrorMessage = "Upload cancelled"))
                throw e
            } catch (e: Exception) {
                anyFailed = true
                val errorMsg = e.localizedMessage ?: e.message ?: "Unknown upload error"
                Log.e(TAG, "Failed uploading ${file.name}: $errorMsg", e)
                db.recordingDao().update(recording.copy(status = UploadStatus.FAILED, uploadErrorMessage = errorMsg))
            }
        }

        if (anyFailed) {
            // Schedule retry in 2 minutes
            scheduleRetry(applicationContext)
        }

        Result.success()
    }

    companion object {
        private const val TAG = "UploadWorker"
        const val UNIQUE_WORK_NAME = "audio_file_upload"

        fun enqueueUpload(context: Context, immediate: Boolean = false) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val requestBuilder = OneTimeWorkRequestBuilder<UploadWorker>()
                .setConstraints(constraints)

            if (!immediate) {
                requestBuilder.setInitialDelay(2, TimeUnit.SECONDS)
            }

            WorkManager.getInstance(context).enqueueUniqueWork(
                UNIQUE_WORK_NAME,
                if (immediate) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
                requestBuilder.build(),
            )
        }

        fun scheduleRetry(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val retryRequest = OneTimeWorkRequestBuilder<UploadWorker>()
                .setConstraints(constraints)
                .setInitialDelay(2, TimeUnit.MINUTES) // Retry every 2 minutes on failure
                .setBackoffCriteria(BackoffPolicy.LINEAR, 2, TimeUnit.MINUTES)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                "${UNIQUE_WORK_NAME}_retry",
                ExistingWorkPolicy.REPLACE,
                retryRequest,
            )
        }
    }
}
