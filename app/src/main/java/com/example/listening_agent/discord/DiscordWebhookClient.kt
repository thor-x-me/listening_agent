package com.example.listening_agent.discord

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject

/**
 * Minimal Discord webhook client: posts message content as JSON, splitting long transcripts
 * into multiple messages under Discord's 2000-character cap, with basic 429 rate-limit
 * handling (read `retry_after`, wait once, retry).
 *
 * Uses org.json (bundled with the Android platform) rather than pulling in a JSON library
 * dependency just for a one-field request body.
 */
class DiscordWebhookClient(private val httpClient: OkHttpClient) {

    /**
     * Sends [transcript] to [webhookUrl], prefixed with a [header] line (e.g. filename +
     * recorded time) on the first message. Suspends until every message segment has been
     * posted; throws on failure -- callers should treat that as "not delivered" and retry the
     * whole chunk on the next processing run.
     */
    suspend fun sendTranscript(webhookUrl: String, header: String, transcript: String) {
        withContext(Dispatchers.IO) {
            for (message in buildMessages(header, transcript)) {
                postWithRetry(webhookUrl, message)
            }
        }
    }

    /** Posts a one-off confirmation message; used by the Settings screen's "Test Connection". */
    suspend fun testConnection(webhookUrl: String) {
        withContext(Dispatchers.IO) {
            postWithRetry(webhookUrl, "✅ Listening Agent connected successfully.")
        }
    }

    private fun buildMessages(header: String, transcript: String): List<String> {
        if (transcript.isBlank()) {
            return listOf("$header\n(no speech detected)")
        }

        val messages = mutableListOf<String>()
        var remaining = "$header\n$transcript"
        while (remaining.isNotEmpty()) {
            if (remaining.length <= MAX_MESSAGE_LENGTH) {
                messages += remaining
                break
            }
            // Prefer splitting on the last whitespace within the limit so words aren't cut mid-way.
            var splitAt = remaining.lastIndexOf(' ', MAX_MESSAGE_LENGTH)
            if (splitAt <= 0) splitAt = MAX_MESSAGE_LENGTH
            messages += remaining.substring(0, splitAt)
            remaining = remaining.substring(splitAt).trimStart()
        }
        return messages
    }

    private suspend fun postWithRetry(webhookUrl: String, content: String) {
        post(webhookUrl, content).use { response ->
            if (response.code == HTTP_TOO_MANY_REQUESTS) {
                val retryAfterMs = parseRetryAfterMs(response)
                delay(retryAfterMs)
                post(webhookUrl, content).use { retry ->
                    check(retry.isSuccessful) { "Discord webhook post failed after retry: HTTP ${retry.code}" }
                }
                return
            }
            check(response.isSuccessful) { "Discord webhook post failed: HTTP ${response.code}" }
        }
    }

    private fun post(webhookUrl: String, content: String): Response {
        val body = JSONObject().put("content", content).toString().toRequestBody(JSON_MEDIA_TYPE)
        val request = Request.Builder().url(webhookUrl).post(body).build()
        return httpClient.newCall(request).execute()
    }

    private fun parseRetryAfterMs(response: Response): Long {
        return try {
            val retryAfterSeconds = JSONObject(response.body?.string().orEmpty()).optDouble("retry_after", 1.0)
            (retryAfterSeconds * 1000).toLong().coerceAtLeast(MIN_RETRY_DELAY_MS)
        } catch (_: Exception) {
            MIN_RETRY_DELAY_MS
        }
    }

    companion object {
        // Discord's hard cap is 2000 chars; stay under it to leave headroom for the header line.
        private const val MAX_MESSAGE_LENGTH = 1900
        private const val HTTP_TOO_MANY_REQUESTS = 429
        private const val MIN_RETRY_DELAY_MS = 1000L
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
