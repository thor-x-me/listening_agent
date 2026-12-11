package com.example.listening_agent.recording

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.listening_agent.MainActivity
import com.example.listening_agent.R
import com.example.listening_agent.database.AppDatabase
import com.example.listening_agent.database.RecordingEntity
import com.example.listening_agent.database.UploadStatus
import com.example.listening_agent.settings.AppSettings
import com.example.listening_agent.storage.RecordingStorage
import com.example.listening_agent.upload.UploadWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Foreground service that continuously records the microphone into rolling WAV chunks with
 * configurable chunk size (default 5 min) and configurable overlapping window (default 30 sec).
 * Applies hardware noise suppressor and automatic gain control when enabled.
 */
class RecordingService : Service() {

    private var recordThread: Thread? = null
    private val shouldRecord = AtomicBoolean(false)
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopRecordingAndSelf()
            return START_NOT_STICKY
        }
        startRecording()
        return START_STICKY
    }

    override fun onDestroy() {
        stopRecordingInternal()
        super.onDestroy()
    }

    private fun startRecording() {
        if (shouldRecord.get()) return // already recording

        startForeground(NOTIFICATION_ID, buildNotification())
        shouldRecord.set(true)
        RecordingStatus.setRecording(true)

        recordThread = Thread(this::recordLoop, "audio-record").apply { start() }
    }

    private fun stopRecordingAndSelf() {
        stopRecordingInternal()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun stopRecordingInternal() {
        shouldRecord.set(false)
        recordThread?.join(RECORD_THREAD_JOIN_TIMEOUT_MS)
        recordThread = null
        RecordingStatus.setRecording(false)
    }

    @Suppress("MissingPermission") // caller (UI) requests RECORD_AUDIO before starting this service
    private fun recordLoop() {
        val settings = AppSettings(this)
        val sampleRate = settings.sampleRate
        val chunkDurationSec = settings.chunkDurationSeconds.coerceAtLeast(60)
        val overlapSec = settings.overlapWindowSeconds.coerceIn(0, chunkDurationSec - 10)

        val bytesPerSec = sampleRate * CHANNELS * (BITS_PER_SAMPLE / 8)
        val targetChunkBytes = bytesPerSec.toLong() * chunkDurationSec
        val overlapStartBytes = bytesPerSec.toLong() * (chunkDurationSec - overlapSec)

        val channelConfig = AudioFormat.CHANNEL_IN_MONO
        val audioFormat = AudioFormat.ENCODING_PCM_16BIT

        val minBufferSize = AudioRecord.getMinBufferSize(sampleRate, channelConfig, audioFormat)
        if (minBufferSize <= 0) {
            Log.e(TAG, "AudioRecord.getMinBufferSize failed: $minBufferSize")
            RecordingStatus.setRecording(false)
            return
        }
        val bufferSize = minBufferSize.coerceAtLeast(bytesPerSec / 2)

        val audioRecord = AudioRecord(
            MediaRecorder.AudioSource.VOICE_RECOGNITION,
            sampleRate,
            channelConfig,
            audioFormat,
            bufferSize,
        )

        if (audioRecord.state != AudioRecord.STATE_INITIALIZED) {
            Log.e(TAG, "AudioRecord failed to initialize")
            audioRecord.release()
            RecordingStatus.setRecording(false)
            return
        }

        val filterManager = AudioFilterManager(
            audioSessionId = audioRecord.audioSessionId,
            enableNoiseSuppressor = settings.enableNoiseSuppressor,
            enableAutomaticGainControl = settings.enableAutomaticGainControl,
        ).apply { applyFilters() }

        val readBuffer = ByteArray(bufferSize)

        var currentChunk = createChunk(sampleRate)
        var nextChunk: ChunkWriterData? = null

        try {
            audioRecord.startRecording()

            while (shouldRecord.get()) {
                val bytesRead = audioRecord.read(readBuffer, 0, readBuffer.size)
                if (bytesRead > 0) {
                    // Write to active chunk
                    currentChunk.writer.write(readBuffer, 0, bytesRead)
                    currentChunk.bytesWritten += bytesRead
                    RecordingStatus.setChunkElapsedMs(currentChunk.bytesWritten * 1000L / bytesPerSec)

                    // Overlap window handling
                    if (overlapSec > 0 && currentChunk.bytesWritten >= overlapStartBytes && nextChunk == null) {
                        nextChunk = createChunk(sampleRate)
                    }

                    // Write to overlapping next chunk if active
                    nextChunk?.let { next ->
                        next.writer.write(readBuffer, 0, bytesRead)
                        next.bytesWritten += bytesRead
                    }

                    // Chunk completion
                    if (currentChunk.bytesWritten >= targetChunkBytes) {
                        finalizeChunk(currentChunk, sampleRate, bytesPerSec, filterManager.appliedFiltersDescription)

                        currentChunk = nextChunk ?: createChunk(sampleRate)
                        nextChunk = null
                    }
                }
            }
        } finally {
            try {
                audioRecord.stop()
            } catch (_: IllegalStateException) {
                // Ignore teardown errors
            }
            filterManager.release()
            audioRecord.release()

            // Finalize active chunks
            finalizeChunk(currentChunk, sampleRate, bytesPerSec, filterManager.appliedFiltersDescription)
            nextChunk?.let { finalizeChunk(it, sampleRate, bytesPerSec, filterManager.appliedFiltersDescription) }
        }
    }

    private class ChunkWriterData(
        val file: File,
        val writer: WavFileWriter,
        val startTimeMs: Long,
        var bytesWritten: Long = 0L,
    )

    private fun createChunk(sampleRate: Int): ChunkWriterData {
        val file = File(RecordingStorage.pendingDir(this), "${RecordingStorage.newChunkBaseName()}.wav")
        val writer = WavFileWriter(file, sampleRate, CHANNELS, BITS_PER_SAMPLE)
        return ChunkWriterData(file, writer, System.currentTimeMillis())
    }

    private fun finalizeChunk(chunk: ChunkWriterData, sampleRate: Int, bytesPerSec: Int, filtersApplied: String) {
        chunk.writer.close()
        val durationMs = if (bytesPerSec > 0) (chunk.bytesWritten * 1000L / bytesPerSec) else 0L

        if (chunk.file.exists() && chunk.file.length() > 44L) { // standard WAV header is 44 bytes
            val entity = RecordingEntity(
                fileName = chunk.file.name,
                filePath = chunk.file.absolutePath,
                createdAt = chunk.startTimeMs,
                durationMs = durationMs,
                fileSizeBytes = chunk.file.length(),
                status = UploadStatus.PENDING_UPLOAD,
                sampleRate = sampleRate,
                channels = CHANNELS,
                encoding = "WAV_PCM_16BIT",
                filtersApplied = filtersApplied,
            )

            serviceScope.launch {
                val db = AppDatabase.getInstance(applicationContext)
                db.recordingDao().insert(entity)

                // Trigger background uploader
                UploadWorker.enqueueUpload(applicationContext)
            }
        } else {
            chunk.file.delete()
        }
    }

    private fun buildNotification(): Notification {
        createNotificationChannelIfNeeded()

        val stopIntent = Intent(this, RecordingService::class.java).setAction(ACTION_STOP)
        val stopPendingIntent = PendingIntent.getService(
            this, 0, stopIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val openAppPendingIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("Recording audio (Continuous Overlap)")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentIntent(openAppPendingIntent)
            .addAction(0, "Stop", stopPendingIntent)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun createNotificationChannelIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                manager.createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, "Recording", NotificationManager.IMPORTANCE_LOW)
                )
            }
        }
    }

    companion object {
        private const val TAG = "RecordingService"
        private const val ACTION_STOP = "com.example.listening_agent.recording.STOP"

        private const val CHANNEL_ID = "recording"
        private const val NOTIFICATION_ID = 1001

        private const val CHANNELS = 1
        private const val BITS_PER_SAMPLE = 16

        private const val RECORD_THREAD_JOIN_TIMEOUT_MS = 3000L

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, RecordingService::class.java))
        }

        fun stop(context: Context) {
            val intent = Intent(context, RecordingService::class.java).setAction(ACTION_STOP)
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
