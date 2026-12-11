package com.example.listening_agent.transcription

import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors
import kotlin.system.measureTimeMillis

class WhisperEngineImpl(
    private val numThreads: Int = WhisperCpuConfig.preferredThreadCount,
) : WhisperEngine {

    // All native calls funnel through this single dedicated thread: a whisper_context is not
    // safe to use concurrently from multiple threads, and this also keeps CPU-heavy inference
    // off whatever dispatcher the caller (e.g. a WorkManager CoroutineWorker) is running on.
    private val nativeDispatcher = Executors.newSingleThreadExecutor { r ->
        Thread(r, "whisper-native").apply { priority = Thread.NORM_PRIORITY - 1 }
    }.asCoroutineDispatcher()

    @Volatile
    private var contextPtr: Long = 0L

    override val isLoaded: Boolean
        get() = contextPtr != 0L

    override suspend fun load(modelFile: File) = withContext(nativeDispatcher) {
        check(contextPtr == 0L) { "load() called while already loaded; call release() first" }
        if (!modelFile.exists() || modelFile.length() == 0L) {
            throw WhisperEngineException("Model file missing or empty: ${modelFile.absolutePath}")
        }
        val ptr = WhisperNative.initContext(modelFile.absolutePath)
        if (ptr == 0L) {
            throw WhisperEngineException("Failed to initialize whisper context from ${modelFile.name}")
        }
        contextPtr = ptr
    }

    override suspend fun transcribe(wavFile: File): TranscriptionResult = withContext(nativeDispatcher) {
        val ptr = contextPtr
        check(ptr != 0L) { "transcribe() called before load()" }

        val samples = WavPcmReader.readMonoFloat32(wavFile)

        var resultCode = 0
        val elapsedMs = measureTimeMillis {
            resultCode = WhisperNative.fullTranscribe(ptr, numThreads, samples)
        }
        if (resultCode != 0) {
            throw WhisperEngineException("whisper_full failed (code=$resultCode) for ${wavFile.name}")
        }

        val segmentCount = WhisperNative.getTextSegmentCount(ptr)
        val text = buildString {
            for (i in 0 until segmentCount) append(WhisperNative.getTextSegment(ptr, i))
        }.trim()
        val language = WhisperNative.getDetectedLanguage(ptr).ifBlank { null }

        TranscriptionResult(text = text, detectedLanguage = language, inferenceDurationMs = elapsedMs)
    }

    override suspend fun release() = withContext(nativeDispatcher) {
        if (contextPtr != 0L) {
            WhisperNative.freeContext(contextPtr)
            contextPtr = 0L
        }
    }
}
