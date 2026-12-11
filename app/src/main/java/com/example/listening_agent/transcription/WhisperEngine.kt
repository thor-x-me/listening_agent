package com.example.listening_agent.transcription

import java.io.File

/**
 * On-device Whisper transcription engine.
 *
 * Intended usage from a batch job (e.g. the WorkManager processing worker): load the model
 * once, transcribe every pending chunk, then release -- not one load/release cycle per file.
 *
 * ```
 * val engine: WhisperEngine = WhisperEngineImpl()
 * try {
 *     engine.load(modelFile)
 *     for (chunk in pendingChunkFiles) {
 *         val result = engine.transcribe(chunk)
 *         // ... hand result.text to the Discord webhook client
 *     }
 * } finally {
 *     engine.release()
 * }
 * ```
 *
 * Not safe to call from multiple coroutines concurrently -- calls are internally serialized
 * onto a dedicated thread, but callers should still await each [transcribe] before issuing
 * the next for predictable memory/CPU usage.
 */
interface WhisperEngine {
    val isLoaded: Boolean

    /** Loads the GGML model into native memory. Must be called once before any [transcribe]. */
    @Throws(WhisperEngineException::class)
    suspend fun load(modelFile: File)

    /** Transcribes one on-disk 16kHz mono 16-bit PCM WAV chunk. */
    @Throws(WhisperEngineException::class)
    suspend fun transcribe(wavFile: File): TranscriptionResult

    /** Frees the native context. Safe to call even if never loaded; call in a `finally` block. */
    suspend fun release()
}

data class TranscriptionResult(
    val text: String,
    val detectedLanguage: String?,
    val inferenceDurationMs: Long,
)

class WhisperEngineException(message: String, cause: Throwable? = null) : Exception(message, cause)
