package com.example.listening_agent.transcription

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException

/**
 * Manages the GGML Whisper model file: where it lives on disk, whether it's already
 * downloaded, and fetching it on first run.
 *
 * Model choice: ggml-tiny-q5_1.bin -- multilingual (required, since this app auto-detects
 * spoken language rather than assuming English) and quantized to keep the download small;
 * quantization loss matters less at the "tiny" tier for rough transcripts destined for a
 * Discord log than it would for a user-facing captioning UI. If transcript quality turns out
 * to be a problem, swap to ggml-tiny-q8_0.bin (43,537,433 bytes) -- just the constants below.
 *
 * Stored in internal app storage (`context.filesDir`), not external/cache: survives app
 * restarts, isn't visible to other apps, and isn't wiped by "clear cache".
 */
class WhisperModelManager(context: Context) {

    private val modelsDir = File(context.filesDir, "models").apply { mkdirs() }
    val modelFile: File = File(modelsDir, MODEL_FILE_NAME)
    private val partFile: File = File(modelsDir, "$MODEL_FILE_NAME.part")

    /** True if the model is present and passes a basic size sanity check. */
    fun isModelReady(): Boolean =
        modelFile.exists() && modelFile.length() == MODEL_EXPECTED_SIZE_BYTES

    /**
     * Downloads the model to a `.part` temp file, verifies its size, then atomically renames
     * it into place. Safe to call repeatedly (a no-op once the model is ready) and safe to
     * call from a WorkManager CoroutineWorker -- callers should treat a thrown [IOException]
     * as "retry later" via WorkManager's normal retry/backoff, not a permanent failure.
     */
    suspend fun downloadModelIfNeeded(httpClient: OkHttpClient) {
        if (isModelReady()) return

        withContext(Dispatchers.IO) {
            partFile.delete() // clear any stale partial download from a prior failed attempt

            val request = Request.Builder().url(MODEL_DOWNLOAD_URL).build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Model download failed: HTTP ${response.code}")
                }
                val body = response.body ?: throw IOException("Model download response had no body")
                body.byteStream().use { input ->
                    partFile.outputStream().use { output -> input.copyTo(output) }
                }
            }

            val downloadedSize = partFile.length()
            if (downloadedSize != MODEL_EXPECTED_SIZE_BYTES) {
                partFile.delete()
                throw IOException(
                    "Downloaded model size mismatch: expected $MODEL_EXPECTED_SIZE_BYTES, got $downloadedSize"
                )
            }

            if (!partFile.renameTo(modelFile)) {
                throw IOException("Failed to finalize model file after download")
            }
        }
    }

    companion object {
        private const val MODEL_FILE_NAME = "ggml-tiny-q5_1.bin"
        private const val MODEL_DOWNLOAD_URL =
            "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-tiny-q5_1.bin"
        private const val MODEL_EXPECTED_SIZE_BYTES = 32_152_673L
    }
}
