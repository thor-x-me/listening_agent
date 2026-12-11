package com.example.listening_agent.processing

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.listening_agent.recording.RecordingService
import com.example.listening_agent.settings.AppSettings

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return

        NightlyScheduler.scheduleNext(context)

        if (AppSettings(context).autoStartRecordingOnBoot) {
            // RECORD_AUDIO, once granted, persists across reboots, so this is safe to call
            // without an interactive permission prompt here.
            RecordingService.start(context)
        }
    }
}
