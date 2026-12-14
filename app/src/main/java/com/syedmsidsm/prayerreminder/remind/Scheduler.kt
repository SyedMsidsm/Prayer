package com.syedmsidsm.prayerreminder.remind

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.edit
import com.syedmsidsm.prayerreminder.SaffApp
import com.syedmsidsm.prayerreminder.core.Event
import com.syedmsidsm.prayerreminder.core.Kind
import com.syedmsidsm.prayerreminder.core.Place
import com.syedmsidsm.prayerreminder.core.PlacePlan
import com.syedmsidsm.prayerreminder.core.Prayer
import com.syedmsidsm.prayerreminder.core.missed
import com.syedmsidsm.prayerreminder.core.muteKey
import com.syedmsidsm.prayerreminder.core.plan
import com.syedmsidsm.prayerreminder.core.resolve
import com.syedmsidsm.prayerreminder.data.Stored
import com.syedmsidsm.prayerreminder.ui.MainActivity
import com.syedmsidsm.prayerreminder.widget.updateWidgets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private const val EXTRA_EVENT = "event"
private const val WEEK = 7 * 86_400L
private const val TEST_CODE = 43_000_000

private val json = Json { ignoreUnknownKeys = true }
private val events = ListSerializer(Event.serializer())

fun Intent.putEvent(event: Event): Intent = putExtra(EXTRA_EVENT, json.encodeToString(Event.serializer(), event))
fun Intent.event(): Event? =
    getStringExtra(EXTRA_EVENT)?.let { runCatching { json.decodeFromString(Event.serializer(), it) }.getOrNull() }

/** Plans and sets every alarm from what is saved now. The only place alarms are set or cancelled. */
object Scheduler {
    private val lock = Mutex() // two alarms firing together must not interleave

    suspend fun refresh(context: Context) = lock.withLock {
        withContext(Dispatchers.IO) { replan(context.applicationContext) }
    }

    private fun replan(context: Context) {
        val now = Instant.now()
        val stored = (context as SaffApp).store.state.value
        val state = prefs(context)
        val previous = state.getString("scheduled", null)
            ?.let { runCatching { json.decodeFromString(events, it) }.getOrNull() }.orEmpty()
        val fired = log(context, "fired").all.keys.mapNotNull { it.toIntOrNull() }.toSet()
        record(context, "missed", missed(previous, fired, now).associate { it.code to it.fireAt })

        val main = stored.main
        val next = if (main == null) emptyList() else
            plan(
                now, placePlan(main, stored, now), stored.second?.let { placePlan(it, stored, now) },
                stored.settings.reminders, muted(context)
            )

        // Anything due within five seconds is left to ring: cancelling it here would lose it.
        val cutoff = now.epochSecond + 5
        previous.filter { it.fireAt >= cutoff }.forEach { cancel(context, it.code) }
        next.forEach { set(context, it) }
        val waiting = previous.filter { it.fireAt in (now.epochSecond - 119) until cutoff && it.code !in fired }
        state.edit { putString("scheduled", json.encodeToString(events, waiting + next)) }
        updateWidgets(context)
    }

    private fun placePlan(place: Place, stored: Stored, now: Instant): PlacePlan {
        val tables = stored.tables(place.id)
        val today = now.atZone(ZoneId.of(place.zone)).toLocalDate()
        // Yesterday for an Isha after midnight; two days ahead to fill the 36-hour window.
        return PlacePlan(
            place, (-1L..2L).map { resolve(today.plusDays(it), place, tables) },
            tables.flatMap { it.days }.maxOfOrNull { it.date }?.let(LocalDate::parse)
        )
    }

    private fun set(context: Context, event: Event) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val ring = PendingIntent.getBroadcast(
            context, event.code, Intent(context, AlarmReceiver::class.java).putEvent(event),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val at = event.fireAt * 1000
        val exact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms()
        when {
            !exact -> alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, ring)
            event.isReminder -> {
                val show = PendingIntent.getActivity(
                    context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
                )
                alarms.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), ring)
            }
            else -> alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, ring)
        }
    }

    private fun cancel(context: Context, code: Int) {
        val ring = PendingIntent.getBroadcast(
            context, code, Intent(context, AlarmReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        ) ?: return
        context.getSystemService(AlarmManager::class.java).cancel(ring)
        ring.cancel()
    }

    /** A reminder one minute from now, set and delivered exactly as a real one is. */
    fun test(context: Context) {
        val store = (context.applicationContext as SaffApp).store
        log(context, "fired").edit { remove(TEST_CODE.toString()) }
        set(context, Event(
            TEST_CODE, Instant.now().epochSecond + 60, Kind.TEST,
            placeName = store.state.value.main?.name.orEmpty()
        ))
    }

    fun testArrived(context: Context) = log(context, "fired").contains(TEST_CODE.toString())

    /** True when a reminder of the last day never arrived. */
    fun missedRecently(context: Context) =
        log(context, "missed").all.values.any { (it as? Long ?: 0) > Instant.now().epochSecond - 86_400 }

    fun clearMissed(context: Context) = log(context, "missed").edit { clear() }

    fun recordFired(context: Context, code: Int) = record(context, "fired", mapOf(code to Instant.now().epochSecond))

    fun muted(context: Context): Set<String> = prefs(context).getStringSet("muted", null).orEmpty()

    fun mute(context: Context, placeId: String, date: String, prayer: Prayer) {
        val old = LocalDate.now().minusDays(2).toString()
        val kept = muted(context).filter { it.split('|')[1] >= old }
        prefs(context).edit { putStringSet("muted", (kept + muteKey(placeId, date, prayer)).toSet()) }
    }

    private fun prefs(context: Context) = context.getSharedPreferences("reminders", Context.MODE_PRIVATE)
    private fun log(context: Context, name: String) = context.getSharedPreferences("reminders_$name", Context.MODE_PRIVATE)

    /** Keeps a week of "which alarm, when" for the missed-reminder warning. */
    private fun record(context: Context, name: String, entries: Map<Int, Long>) {
        val log = log(context, name)
        val oldest = Instant.now().epochSecond - WEEK
        log.edit {
            log.all.filter { (it.value as? Long ?: 0) < oldest }.keys.forEach(::remove)
            entries.forEach { (code, at) -> putLong(code.toString(), at) }
        }
    }
}
