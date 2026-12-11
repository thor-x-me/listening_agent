package com.example.listening_agent.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Persists user-configurable app settings using EncryptedSharedPreferences to protect secrets
 * like API keys and webhook URLs.
 */
class AppSettings(context: Context) {

    private val prefs: SharedPreferences = run {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            PREFS_FILE_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    var webhookUrl: String?
        get() = prefs.getString(KEY_WEBHOOK_URL, null)
        set(value) = prefs.edit().putString(KEY_WEBHOOK_URL, value).apply()

    var endpointUrl: String?
        get() = prefs.getString(KEY_ENDPOINT_URL, null)
        set(value) = prefs.edit().putString(KEY_ENDPOINT_URL, value).apply()

    var apiKey: String?
        get() = prefs.getString(KEY_API_KEY, null)
        set(value) = prefs.edit().putString(KEY_API_KEY, value).apply()

    var apiKeyHeader: String
        get() = prefs.getString(KEY_API_KEY_HEADER, "X-API-Key") ?: "X-API-Key"
        set(value) = prefs.edit().putString(KEY_API_KEY_HEADER, value).apply()

    var chunkDurationSeconds: Int
        get() = prefs.getInt(KEY_CHUNK_DURATION_SECONDS, 300) // Default 5 minutes
        set(value) = prefs.edit().putInt(KEY_CHUNK_DURATION_SECONDS, value).apply()

    var overlapWindowSeconds: Int
        get() = prefs.getInt(KEY_OVERLAP_WINDOW_SECONDS, 30) // Default 30 seconds
        set(value) = prefs.edit().putInt(KEY_OVERLAP_WINDOW_SECONDS, value).apply()

    var sampleRate: Int
        get() = prefs.getInt(KEY_SAMPLE_RATE, 16000) // Default 16 kHz
        set(value) = prefs.edit().putInt(KEY_SAMPLE_RATE, value).apply()

    var enableNoiseSuppressor: Boolean
        get() = prefs.getBoolean(KEY_ENABLE_NOISE_SUPPRESSOR, true)
        set(value) = prefs.edit().putBoolean(KEY_ENABLE_NOISE_SUPPRESSOR, value).apply()

    var enableAutomaticGainControl: Boolean
        get() = prefs.getBoolean(KEY_ENABLE_AGC, true)
        set(value) = prefs.edit().putBoolean(KEY_ENABLE_AGC, value).apply()

    var isUploadPaused: Boolean
        get() = prefs.getBoolean(KEY_IS_UPLOAD_PAUSED, false)
        set(value) = prefs.edit().putBoolean(KEY_IS_UPLOAD_PAUSED, value).apply()

    var retentionPolicyHours: Int
        get() = prefs.getInt(KEY_RETENTION_POLICY_HOURS, 24) // Default 24 hours (-1 for Never)
        set(value) = prefs.edit().putInt(KEY_RETENTION_POLICY_HOURS, value).apply()

    /** Hour of day (0-23) the nightly processing alarm should fire. Defaults to 2 AM. */
    var nightlyHour: Int
        get() = prefs.getInt(KEY_NIGHTLY_HOUR, DEFAULT_NIGHTLY_HOUR)
        set(value) = prefs.edit().putInt(KEY_NIGHTLY_HOUR, value).apply()

    var autoStartRecordingOnBoot: Boolean
        get() = prefs.getBoolean(KEY_AUTO_START_ON_BOOT, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_START_ON_BOOT, value).apply()

    fun hasEndpointConfigured(): Boolean = !endpointUrl.isNullOrBlank()

    companion object {
        private const val PREFS_FILE_NAME = "listening_agent_settings"
        private const val KEY_WEBHOOK_URL = "webhook_url"
        private const val KEY_ENDPOINT_URL = "endpoint_url"
        private const val KEY_API_KEY = "api_key"
        private const val KEY_API_KEY_HEADER = "api_key_header"
        private const val KEY_CHUNK_DURATION_SECONDS = "chunk_duration_seconds"
        private const val KEY_OVERLAP_WINDOW_SECONDS = "overlap_window_seconds"
        private const val KEY_SAMPLE_RATE = "sample_rate"
        private const val KEY_ENABLE_NOISE_SUPPRESSOR = "enable_noise_suppressor"
        private const val KEY_ENABLE_AGC = "enable_agc"
        private const val KEY_IS_UPLOAD_PAUSED = "is_upload_paused"
        private const val KEY_RETENTION_POLICY_HOURS = "retention_policy_hours"
        private const val KEY_NIGHTLY_HOUR = "nightly_hour"
        private const val KEY_AUTO_START_ON_BOOT = "auto_start_on_boot"
        const val DEFAULT_NIGHTLY_HOUR = 2
    }
}
