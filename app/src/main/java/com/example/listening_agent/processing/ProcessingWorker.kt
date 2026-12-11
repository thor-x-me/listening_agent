package com.example.listening_agent.processing

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.example.listening_agent.R
import com.example.listening_agent.discord.DiscordWebhookClient
import com.example.listening_agent.settings.AppSettings
import com.example.listening_agent.storage.RecordingStorage
import com.example.listening_agent.transcription.WhisperEngine
import com.example.listening_agent.transcription.WhisperEngineImpl
import com.example.listening_agent.transcription.WhisperModelManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Batch job triggered by charging, the nightly alarm, or a manual "Process now" tap (see
 * [ProcessingScheduler]). Runs as a foreground worker since transcribing a backlog of
 * multiple 5-minute chunks -- even with the tiny model -- can run well past WorkManager's
 * default non-expedited execution budget.
 *
 * Order of operations per run:
 *  1. Retry anything already transcribed but not yet confirmed sent to Discord (outbox/) --
 *     cheap, no CPU cost, and must happen before new transcription so a backlog of
 *     unsent-but-transcribed files doesn't get stuck behind fresh Whisper work.
 *  2. Transcribe + send whatever's left in pending/, loading the Whisper model once for the
 *     whole batch rather than once per file.
 */
class ProcessingWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    private val settings = AppSettings(applicationContext)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()
    private val discordClient = DiscordWebhookClient(httpClient)
    private val modelManager = WhisperModelManager(applicationContext)

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        setForeground(createForegroundInfo("Checking for recordings…"))

        val webhookUrl = settings.webhookUrl
        if (webhookUrl.isNullOrBlank()) {
            return@withContext Result.failure() // nothing we can do without a destination
        }

        try {
            retryOutbox(webhookUrl)

            val outboxBaseNames = RecordingStorage.outboxDir(applicationContext)
                .listFiles { f -> f.extension == "txt" }
                ?.map { it.nameWithoutExtension }
                ?.toSet() ?: emptySet()

            val pendingWavs = RecordingStorage.pendingDir(applicationContext)
                .listFiles { f -> f.extension == "wav" }
                ?.filter { it.nameWithoutExtension !in outboxBaseNames }
                ?.sortedBy { it.name }
                ?: emptyList()

            if (pendingWavs.isNotEmpty()) {
                setForeground(createForegroundInfo("Downloading transcription model…"))
                modelManager.downloadModelIfNeeded(httpClient)

                val engine: WhisperEngine = WhisperEngineImpl()
                try {
                    engine.load(modelManager.modelFile)
                    pendingWavs.forEachIndexed { index, wavFile ->
                        setForeground(createForegroundInfo("Transcribing ${index + 1}/${pendingWavs.size}…"))
                        transcribeAndSend(engine, wavFile, webhookUrl)
                    }
                } finally {
                    engine.release()
                }
            }

            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.retry()
        }
    }

    private suspend fun retryOutbox(webhookUrl: String) {
        val outboxFiles = RecordingStorage.outboxDir(applicationContext)
            .listFiles { f -> f.extension == "txt" } ?: return

        for (transcriptFile in outboxFiles) {
            val baseName = transcriptFile.nameWithoutExtension
            val wavFile = File(RecordingStorage.pendingDir(applicationContext), "$baseName.wav")
            attemptSend(webhookUrl, baseName, transcriptFile.readText(), transcriptFile, wavFile)
        }
    }

    private suspend fun transcribeAndSend(engine: WhisperEngine, wavFile: File, webhookUrl: String) {
        val baseName = wavFile.nameWithoutExtension
        val transcriptFile = File(RecordingStorage.outboxDir(applicationContext), "$baseName.txt")

        val result = engine.transcribe(wavFile)
        transcriptFile.writeText(result.text)

        attemptSend(webhookUrl, baseName, result.text, transcriptFile, wavFile)
    }

    /**
     * On successful send, moves both the wav and transcript into done/. On failure, leaves
     * them in place (pending/ + outbox/) so the next run retries the send without redoing
     * Whisper inference.
     */
    private suspend fun attemptSend(
        webhookUrl: String,
        baseName: String,
        text: String,
        transcriptFile: File,
        wavFile: File,
    ) {
        val header = "**$baseName** (recorded ${formatRecordedTime(baseName)})"
        try {
            discordClient.sendTranscript(webhookUrl, header, text)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return // leave in outbox/pending for the next run to retry
        }

        val doneDir = RecordingStorage.doneDir(applicationContext)
        if (wavFile.exists()) wavFile.renameTo(File(doneDir, wavFile.name))
        transcriptFile.renameTo(File(doneDir, transcriptFile.name))
    }

    private fun formatRecordedTime(baseName: String): String = try {
        val parsed = SimpleDateFormat("'chunk_'yyyyMMdd_HHmmss", Locale.US).parse(baseName)
        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(parsed!!)
    } catch (_: Exception) {
        baseName
    }

    private fun createForegroundInfo(status: String): ForegroundInfo {
        createNotificationChannelIfNeeded()
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setContentTitle(applicationContext.getString(R.string.app_name))
            .setContentText(status)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannelIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = applicationContext.getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Processing", NotificationManager.IMPORTANCE_LOW)
                )
            }
        }
    }

    companion object {
        private const val CHANNEL_ID = "processing"
        private const val NOTIFICATION_ID = 2001
        const val UNIQUE_WORK_NAME = "audio_processing"
    }
}
