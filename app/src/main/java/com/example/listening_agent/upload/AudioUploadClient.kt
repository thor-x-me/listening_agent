package com.example.listening_agent.upload

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class AudioUploadClient(
    private val httpClient: OkHttpClient = defaultClient,
) {
    suspend fun uploadFile(
        endpointUrl: String,
        apiKey: String?,
        apiKeyHeader: String,
        audioFile: File,
    ): String = withContext(Dispatchers.IO) {
        if (!audioFile.exists() || audioFile.length() == 0L) {
            throw IOException("Audio file missing or empty: ${audioFile.name}")
        }
        if (audioFile.length() > MAX_FILE_SIZE_BYTES) {
            throw IOException("Audio file exceeds maximum size limit of 100 MB (${audioFile.length()} bytes)")
        }

        val mediaType = "audio/wav".toMediaTypeOrNull()
        val fileBody = audioFile.asRequestBody(mediaType)

        val requestBody = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", audioFile.name, fileBody)
            .build()

        val requestBuilder = Request.Builder()
            .url(endpointUrl)
            .post(requestBody)

        if (!apiKey.isNullOrBlank()) {
            val headerName = apiKeyHeader.ifBlank { "X-API-Key" }
            requestBuilder.header(headerName, apiKey)
        }

        val request = requestBuilder.build()
        val response = httpClient.newCall(request).execute()

        response.use { resp ->
            val bodyText = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IOException("HTTP ${resp.code}: ${resp.message} — $bodyText")
            }
            bodyText
        }
    }

    suspend fun testEndpointConnection(
        endpointUrl: String,
        apiKey: String?,
        apiKeyHeader: String,
    ) = withContext(Dispatchers.IO) {
        val requestBuilder = Request.Builder().url(endpointUrl)
        if (!apiKey.isNullOrBlank()) {
            val headerName = apiKeyHeader.ifBlank { "X-API-Key" }
            requestBuilder.header(headerName, apiKey)
        }
        val response = httpClient.newCall(requestBuilder.build()).execute()
        response.use { resp ->
            if (!resp.isSuccessful && resp.code != 405) { // 405 Method Not Allowed is OK for GET test to POST endpoint
                throw IOException("HTTP ${resp.code}: ${resp.message}")
            }
        }
    }

    companion object {
        private const val MAX_FILE_SIZE_BYTES = 100L * 1024L * 1024L // 100 MB
        private val defaultClient = OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }
}
