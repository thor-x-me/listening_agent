package com.example.listening_agent.transcription

import java.io.File

/**
 * Picks a thread count for whisper.cpp's CPU inference based on the number of high-performance
 * cores, rather than a raw `Runtime.availableProcessors()`. On big.LITTLE SoCs, naively using
 * every core over-subscribes little/efficiency cores and adds scheduling overhead without
 * proportional throughput -- this heuristic (ported from whisper.cpp's official Android
 * reference, examples/whisper.android/lib) counts only cores whose max frequency matches the
 * fastest core on the device.
 */
object WhisperCpuConfig {

    val preferredThreadCount: Int by lazy { computePreferredThreadCount() }

    private fun computePreferredThreadCount(): Int {
        val highPerfCores = countHighPerfCores()
        return if (highPerfCores > 0) {
            highPerfCores
        } else {
            (Runtime.getRuntime().availableProcessors() - 4).coerceAtLeast(2)
        }
    }

    private fun countHighPerfCores(): Int {
        return try {
            val cpuInfoLines = File("/proc/cpuinfo").readLines()
            val coreCount = cpuInfoLines.count { it.startsWith("processor") }
            if (coreCount == 0) return 0

            val maxFreqs = (0 until coreCount).map { coreIndex -> readMaxFreqKHz(coreIndex) }
            val highestFreq = maxFreqs.maxOrNull() ?: return 0
            if (highestFreq <= 0) return 0

            maxFreqs.count { it == highestFreq }.coerceAtLeast(2)
        } catch (_: Exception) {
            0
        }
    }

    private fun readMaxFreqKHz(coreIndex: Int): Long {
        return try {
            File("/sys/devices/system/cpu/cpu$coreIndex/cpufreq/cpuinfo_max_freq")
                .readText()
                .trim()
                .toLong()
        } catch (_: Exception) {
            0L
        }
    }
}
