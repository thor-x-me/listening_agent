package com.example.listening_agent.processing

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.example.listening_agent.settings.AppSettings
import java.util.Calendar

/**
 * Schedules a single daily inexact alarm (setAndAllowWhileIdle -- no SCHEDULE_EXACT_ALARM
 * permission needed, since a journaling app doesn't need to-the-minute precision) that fires
 * [NightlyAlarmReceiver]. AlarmManager alarms are one-shot, so the receiver re-schedules the
 * next night's alarm itself each time it fires.
 */
object NightlyScheduler {

    fun scheduleNext(context: Context) {
        val hour = AppSettings(context).nightlyHour
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return

        val triggerAtMillis = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (timeInMillis <= System.currentTimeMillis()) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }.timeInMillis

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, NightlyAlarmReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent)
    }
}
