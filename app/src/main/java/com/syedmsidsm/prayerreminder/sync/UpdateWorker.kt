package com.syedmsidsm.prayerreminder.sync

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.pm.PackageInfoCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.syedmsidsm.prayerreminder.R
import com.syedmsidsm.prayerreminder.SaffApp
import com.syedmsidsm.prayerreminder.core.OFFICIAL_ID
import com.syedmsidsm.prayerreminder.core.Prayer
import com.syedmsidsm.prayerreminder.ui.MainActivity
import com.syedmsidsm.prayerreminder.ui.home.homeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.Instant
import java.util.concurrent.TimeUnit

fun versionCode(context: Context) =
    PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0))

/**
 * Every three hours: look for new months and app versions, then remind if something waits.
 * A failed look is silent; the next run tries again.
 */
class UpdateWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val store = (applicationContext as SaffApp).store
        val today = LocalDate.now().toString()
        val auto = store.places().any { it.id == OFFICIAL_ID && it.autoUpdate }
        val saved = runCatching { sync(store, today, auto) }.getOrDefault(0)
        if (saved > 0 && usesOfficial(store.state.value)) {
            notify(applicationContext, R.string.update_month_ready, quiet = false, id = READY_ID)
        }

        val stored = store.state.value
        val waiting = prompt(stored, versionCode(applicationContext), today)
        val zone = stored.main?.zone?.let(ZoneId::of) ?: ZoneId.systemDefault()
        val stops = homeState(Instant.now(), stored, ZoneId.systemDefault())?.stops.orEmpty()
        fun at(prayer: Prayer, fallback: Int) = stops.firstOrNull { it.prayer == prayer }?.azan ?: LocalTime.of(fallback, 0)
        val due = nudge(
            waiting, LocalTime.now(zone), at(Prayer.FAJR, 6), at(Prayer.DHUHR, 13), at(Prayer.ISHA, 20),
            stored.settings.updates.lastQuiet == today
        )
        if (waiting != null && due != Nudge.NONE) {
            val text = if (waiting.month) R.string.update_month_waiting else R.string.update_app_waiting
            notify(applicationContext, text, quiet = due == Nudge.QUIET, id = WAITING_ID)
            if (due == Nudge.QUIET) store.saveSettings { it.copy(updates = it.updates.copy(lastQuiet = today)) }
        } else if (waiting == null) {
            NotificationManagerCompat.from(applicationContext).cancel(WAITING_ID)
        }
        Result.success()
    }

    companion object {
        private const val WAITING_ID = 42_000_001
        private const val READY_ID = 42_000_002

        fun enqueue(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "updates", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<UpdateWorker>(3, TimeUnit.HOURS)
                    .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                    .build()
            )
        }

        @SuppressLint("MissingPermission") // Checked by areNotificationsEnabled.
        private fun notify(base: Context, text: Int, quiet: Boolean, id: Int) {
            val manager = NotificationManagerCompat.from(base)
            if (!manager.areNotificationsEnabled()) return
            val context = ContextCompat.getContextForLanguage(base)
            val channel = if (quiet) "updates_quiet" else "updates"
            val importance = if (quiet) NotificationManager.IMPORTANCE_LOW else NotificationManager.IMPORTANCE_DEFAULT
            base.getSystemService(NotificationManager::class.java).createNotificationChannel(
                NotificationChannel(channel, context.getString(R.string.update_channel), importance)
            )
            manager.notify(
                id,
                NotificationCompat.Builder(base, channel)
                    .setSmallIcon(R.drawable.ic_stat_saff)
                    .setContentTitle(context.getString(R.string.app_name))
                    .setContentText(context.getString(text))
                    .setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(text)))
                    .setContentIntent(
                        PendingIntent.getActivity(base, 0, Intent(base, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
                    )
                    .setAutoCancel(true)
                    .build()
            )
        }
    }
}
