package com.example.listening_agent.processing

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager

/**
 * Single entry point for kicking off a processing batch, used by the charging receiver, the
 * nightly alarm receiver, and the manual "Process now" button. Enqueued as unique work so
 * overlapping triggers (e.g. plugging in right at the nightly hour) never run two batches
 * concurrently.
 */
object ProcessingScheduler {
    fun enqueueProcessing(context: Context) {
        val request = OneTimeWorkRequestBuilder<ProcessingWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            ProcessingWorker.UNIQUE_WORK_NAME,
            ExistingWorkPolicy.KEEP,
            request,
        )
    }
}
