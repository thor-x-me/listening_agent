package com.example.listening_agent.transcription

/**
 * Raw JNI bridge to whisper.cpp (see app/src/main/cpp/jni_bridge.cpp). Not for direct use
 * outside this package -- [WhisperEngineImpl] owns lifecycle and threading around these calls.
 */
internal object WhisperNative {
    init {
        System.loadLibrary("whisperengine")
    }

    /** Returns a native whisper_context pointer, or 0 on failure. */
    external fun initContext(modelPath: String): Long

    external fun freeContext(contextPtr: Long)

    /** Returns 0 on success, non-zero on a whisper.cpp internal error. */
    external fun fullTranscribe(contextPtr: Long, numThreads: Int, audioData: FloatArray): Int

    external fun getTextSegmentCount(contextPtr: Long): Int

    external fun getTextSegment(contextPtr: Long, index: Int): String

    external fun getDetectedLanguage(contextPtr: Long): String
}
