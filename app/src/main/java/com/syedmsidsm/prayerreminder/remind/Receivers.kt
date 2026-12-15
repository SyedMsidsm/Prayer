package com.syedmsidsm.prayerreminder.remind

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.syedmsidsm.prayerreminder.SaffApp
import com.syedmsidsm.prayerreminder.core.Kind
import com.syedmsidsm.prayerreminder.core.Role
import com.syedmsidsm.prayerreminder.core.muteKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit

/** Holds the process alive until [work] is done; without it the phone may kill us with no alarms set. */
private fun BroadcastReceiver.keepAwake(work: suspend () -> Unit) {
    val pending = goAsync()
    CoroutineScope(Dispatchers.Default).launch {
        try {
            withTimeoutOrNull(9_000) { work() }
        } finally {
            pending.finish()
        }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = keepAwake {
        val event = intent.event() ?: return@keepAwake
        if (intent.action == ACTION_MUTE) {
            Scheduler.mute(context, event.placeId, event.date, event.prayer!!)
            Notifications.cancel(context, event.code)
            VoiceService.stop(context)
        } else {
            Scheduler.recordFired(context, event.code)
            if (stillWanted(context, event.placeId, event.secondPlace) &&
                (event.prayer == null || muteKey(event.placeId, event.date, event.prayer) !in Scheduler.muted(context))
            ) {
                if (event.kind != Kind.PHASE && event.kind != Kind.MIDNIGHT) Notifications.deliver(context, event)
            }
        }
        Scheduler.refresh(context)
    }

    /** The place may have been removed or demoted since the alarm was set. */
    private fun stillWanted(context: Context, placeId: String, second: Boolean): Boolean {
        if (placeId.isEmpty()) return true
        val stored = (context.applicationContext as SaffApp).store.state.value
        return stored.places.any { it.id == placeId && it.role == if (second) Role.SECOND else Role.MAIN }
    }

    companion object {
        const val ACTION_MUTE = "com.syedmsidsm.prayerreminder.MUTE"
    }
}

/** Boot, app update, clock or zone change, exact-alarm permission change: set everything again. */
class SystemReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = keepAwake { Scheduler.refresh(context) }
}

/** Safety net in case the phone dropped our alarms. */
class DailyWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        Scheduler.refresh(applicationContext)
        return Result.success()
    }

    companion object {
        fun enqueue(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "daily_maintenance", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<DailyWorker>(12, TimeUnit.HOURS).build()
            )
        }
    }
}
