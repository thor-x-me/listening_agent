package com.example.listening_agent.processing

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class NightlyAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        ProcessingScheduler.enqueueProcessing(context)
        NightlyScheduler.scheduleNext(context) // one-shot alarm -- reschedule for tomorrow night
    }
}
