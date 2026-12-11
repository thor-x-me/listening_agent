package com.example.listening_agent.recording

import java.io.Closeable
import java.io.File
import java.io.RandomAccessFile
import java.nio.charset.StandardCharsets

/**
 * Streams raw PCM bytes into a file as a standard canonical WAV (44-byte header + data),
 * patching the header's size fields on [close] once the total data length is known. Writes a
 * placeholder header up front so a killed process still leaves a well-formed (if silent) file
 * rather than a truncated header.
 */
class WavFileWriter(
    file: File,
    private val sampleRate: Int,
    private val channels: Int,
    private val bitsPerSample: Int,
) : Closeable {

    private val raf = RandomAccessFile(file, "rw").also {
        it.setLength(0)
        it.write(ByteArray(HEADER_SIZE)) // placeholder, patched in close()
    }

    private var dataBytesWritten = 0L

    fun write(buffer: ByteArray, offset: Int, length: Int) {
        raf.write(buffer, offset, length)
        dataBytesWritten += length
    }

    override fun close() {
        patchHeader()
        raf.close()
    }

    private fun patchHeader() {
        val byteRate = sampleRate * channels * (bitsPerSample / 8)
        val blockAlign = channels * (bitsPerSample / 8)
        val riffChunkSize = 36 + dataBytesWritten

        raf.seek(0)
        raf.writeAscii("RIFF")
        raf.writeIntLE(riffChunkSize.toInt())
        raf.writeAscii("WAVE")
        raf.writeAscii("fmt ")
        raf.writeIntLE(16) // PCM fmt chunk size
        raf.writeShortLE(1) // audio format: PCM
        raf.writeShortLE(channels)
        raf.writeIntLE(sampleRate)
        raf.writeIntLE(byteRate)
        raf.writeShortLE(blockAlign)
        raf.writeShortLE(bitsPerSample)
        raf.writeAscii("data")
        raf.writeIntLE(dataBytesWritten.toInt())
    }

    private fun RandomAccessFile.writeAscii(s: String) {
        write(s.toByteArray(StandardCharsets.US_ASCII))
    }

    private fun RandomAccessFile.writeIntLE(value: Int) {
        write(value and 0xFF)
        write((value shr 8) and 0xFF)
        write((value shr 16) and 0xFF)
        write((value shr 24) and 0xFF)
    }

    private fun RandomAccessFile.writeShortLE(value: Int) {
        write(value and 0xFF)
        write((value shr 8) and 0xFF)
    }

    companion object {
        const val HEADER_SIZE = 44
    }
}
