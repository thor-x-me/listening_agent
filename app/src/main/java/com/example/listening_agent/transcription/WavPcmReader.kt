package com.example.listening_agent.transcription

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Converts a recorded WAV chunk into the float32 PCM array whisper.cpp's `whisper_full()`
 * expects. Recording chunks are always written as 16kHz mono 16-bit PCM with a standard
 * 44-byte canonical header (see recording.WavFileWriter), so no resampling or channel-mixing
 * is needed here -- just a linear int16 -> float32 scan. Done in Kotlin rather than native code
 * to avoid marshalling a raw byte buffer across JNI just to parse a header in C; only the
 * final FloatArray crosses the JNI boundary.
 */
object WavPcmReader {
    private const val HEADER_SIZE = 44

    fun readMonoFloat32(wavFile: File): FloatArray {
        RandomAccessFile(wavFile, "r").use { raf ->
            require(raf.length() > HEADER_SIZE) { "WAV file too small: ${wavFile.name}" }
            raf.seek(HEADER_SIZE.toLong())

            val pcmBytes = ByteArray((raf.length() - HEADER_SIZE).toInt())
            raf.readFully(pcmBytes)

            val buffer = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN)
            val sampleCount = pcmBytes.size / 2
            val samples = FloatArray(sampleCount)
            for (i in 0 until sampleCount) {
                samples[i] = buffer.getShort(i * 2) / 32768.0f
            }
            return samples
        }
    }
}
