package com.example.listening_agent.processing

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * ACTION_POWER_CONNECTED is one of the implicit broadcasts still exempted from the Android 8+
 * manifest-registered-receiver restrictions (same as BOOT_COMPLETED), so this works without
 * any runtime registration.
 */
class ChargingReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_POWER_CONNECTED) {
            ProcessingScheduler.enqueueProcessing(context)
        }
    }
}
