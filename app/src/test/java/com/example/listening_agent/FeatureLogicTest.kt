package com.example.listening_agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeatureLogicTest {

    @Test
    fun testOverlapWindowByteCalculations() {
        val sampleRate = 16000
        val channels = 1
        val bitsPerSample = 16
        val bytesPerSec = sampleRate * channels * (bitsPerSample / 8) // 32,000 B/s

        val chunkDurationSec = 300 // 5 minutes
        val overlapSec = 30 // 30 seconds

        val targetChunkBytes = bytesPerSec.toLong() * chunkDurationSec
        val overlapStartBytes = bytesPerSec.toLong() * (chunkDurationSec - overlapSec)

        assertEquals(9_600_000L, targetChunkBytes)
        assertEquals(8_640_000L, overlapStartBytes)
        assertEquals(960_000L, targetChunkBytes - overlapStartBytes) // 30 sec of audio
    }

    @Test
    fun testRetentionWindowTimestampCalculation() {
        val now = 1_700_000_000_000L
        val retentionHours = 24
        val retentionMs = retentionHours.toLong() * 3600_000L

        val thresholdTimestamp = now - retentionMs
        assertEquals(86_400_000L, retentionMs)
        assertEquals(now - 86_400_000L, thresholdTimestamp)

        val fileUploaded25HoursAgo = now - (25 * 3600_000L)
        assertTrue(fileUploaded25HoursAgo <= thresholdTimestamp)
    }
}
