package com.example.listening_agent.recording

import android.media.audiofx.AutomaticGainControl
import android.media.audiofx.NoiseSuppressor
import android.util.Log

class AudioFilterManager(
    private val audioSessionId: Int,
    private val enableNoiseSuppressor: Boolean,
    private val enableAutomaticGainControl: Boolean,
) {
    private var noiseSuppressor: NoiseSuppressor? = null
    private var automaticGainControl: AutomaticGainControl? = null

    val appliedFiltersDescription: String
        get() {
            val list = mutableListOf<String>()
            if (noiseSuppressor?.enabled == true) list += "Noise Suppressor"
            if (automaticGainControl?.enabled == true) list += "AGC"
            return if (list.isEmpty()) "None" else list.joinToString(", ")
        }

    fun applyFilters() {
        if (enableNoiseSuppressor && NoiseSuppressor.isAvailable()) {
            try {
                noiseSuppressor = NoiseSuppressor.create(audioSessionId)?.apply {
                    enabled = true
                }
                Log.i(TAG, "NoiseSuppressor attached successfully to session $audioSessionId")
            } catch (e: Exception) {
                Log.w(TAG, "Failed to enable NoiseSuppressor", e)
            }
        }

        if (enableAutomaticGainControl && AutomaticGainControl.isAvailable()) {
            try {
                automaticGainControl = AutomaticGainControl.create(audioSessionId)?.apply {
                    enabled = true
                }
                Log.i(TAG, "AutomaticGainControl attached successfully to session $audioSessionId")
            } catch (e: Exception) {
                Log.w(TAG, "Failed to enable AutomaticGainControl", e)
            }
        }
    }

    fun release() {
        try {
            noiseSuppressor?.release()
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing NoiseSuppressor", e)
        }
        try {
            automaticGainControl?.release()
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing AutomaticGainControl", e)
        }
        noiseSuppressor = null
        automaticGainControl = null
    }

    companion object {
        private const val TAG = "AudioFilterManager"
    }
}
