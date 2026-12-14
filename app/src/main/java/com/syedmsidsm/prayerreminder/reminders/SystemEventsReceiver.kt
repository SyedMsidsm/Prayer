package com.syedmsidsm.prayerreminder.reminders

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class SystemEventsReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        when (action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED -> {
                // Keep the broadcast alive until alarms are rescheduled; otherwise the process
                // may be killed right after onReceive() returns (e.g. at boot) and no alarms get set.
                val pendingResult = goAsync()
                val job = AppRefresher.refreshAll(context, action)
                if (job == null) {
                    pendingResult.finish()
                } else {
                    job.invokeOnCompletion { pendingResult.finish() }
                }
            }
        }
    }
}
