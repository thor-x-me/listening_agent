package com.example.listening_agent.recording

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Published by [RecordingService] so the UI can observe recording state without binding to
 * the service.
 */
object RecordingStatus {
    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _currentChunkElapsedMs = MutableStateFlow(0L)
    val currentChunkElapsedMs: StateFlow<Long> = _currentChunkElapsedMs.asStateFlow()

    internal fun setRecording(recording: Boolean) {
        _isRecording.value = recording
        if (!recording) _currentChunkElapsedMs.value = 0L
    }

    internal fun setChunkElapsedMs(elapsedMs: Long) {
        _currentChunkElapsedMs.value = elapsedMs
    }
}
