package com.syedmsidsm.prayerreminder.core

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

private const val HORIZON_HOURS = 36L
private const val MERGE_SECONDS = 120L
private const val SECOND_SLOT = 100_000_000

/** The order matters: a later reminder of the same prayer replaces the earlier ones on screen. */
enum class Kind { BEFORE_AZAN, AT_AZAN, BEFORE_JAMAAT, PHASE, ENDING, MIDNIGHT, TEST }

/** A second-place azan that fell within two minutes of a main reminder. */
@Serializable
data class Also(val placeName: String, val prayer: Prayer, val isJumuah: Boolean, val azan: String)

/** One alarm. Everything the notification needs travels with it. [code] is also the notification id. */
@Serializable
data class Event(
    val code: Int,
    val fireAt: Long,                 // epoch seconds
    val kind: Kind,
    val placeId: String = "",
    val placeName: String = "",
    val date: String = "",
    val prayer: Prayer? = null,
    val isJumuah: Boolean = false,
    val minutes: Int = 0,
    val azan: String? = null,         // "HH:mm" at the place
    val jamaat: String? = null,
    val estimated: Boolean = false,
    val secondPlace: Boolean = false,
    val daysLeft: Int = 0,
    val also: Also? = null
) {
    /** Heard or seen by the user, as opposed to a silent refresh. */
    val isReminder get() = kind == Kind.BEFORE_AZAN || kind == Kind.AT_AZAN || kind == Kind.BEFORE_JAMAAT || kind == Kind.TEST
}

/** Reminder timings, global: they follow whichever place is Main. */
@Serializable
data class ReminderSettings(
    val beforeAzan: Set<Int> = setOf(10),
    val jumuahBeforeAzan: Set<Int> = setOf(30),
    val atAzan: Boolean = true,
    val beforeJamaat: Set<Int> = setOf(5),
    val sunriseAt: Boolean = true,
    /** Switched off as "FAJR|AT_AZAN", with "JUMUAH" standing for Friday's Dhuhr. */
    val off: Set<String> = emptySet()
)

/** A place, its schedules around today, and the last date its timetables cover. */
data class PlacePlan(val place: Place, val days: List<DaySchedule>, val lastDate: LocalDate? = null)

fun muteKey(placeId: String, date: String, prayer: Prayer) = "$placeId|$date|${prayer.name}"

/**
 * Unique for every (place, day, prayer, kind, offset): each field has its own decimal band,
 * so `code / 10_000` is one prayer of one day at one place.
 */
fun eventCode(slot: Int, date: LocalDate, prayer: Prayer, kind: Kind, offset: Int = 0): Int =
    slot * SECOND_SLOT + date.dayOfYear * 100_000 + prayer.ordinal * 10_000 + kind.ordinal * 1_000 + offset.coerceIn(0, 999)

/** Every alarm between now and 36 hours from now. */
fun plan(
    now: Instant,
    main: PlacePlan,
    second: PlacePlan? = null,
    settings: ReminderSettings = ReminderSettings(),
    muted: Set<String> = emptySet()
): List<Event> {
    val from = now.epochSecond + 5
    val until = now.epochSecond + HORIZON_HOURS * 3600

    val mine = placeEvents(0, main, settings, muted).toMutableList()
    val theirs = if (second != null && second.place.secondAzan) {
        // Azan only: no lead-up reminders, no sunrise, no jamaat.
        placeEvents(1, second, ReminderSettings(emptySet(), emptySet(), true, emptySet(), false), muted)
            .filter { it.kind == Kind.AT_AZAN }
    } else emptyList()

    val zone = ZoneId.of(main.place.zone)
    val midnight = now.atZone(zone).toLocalDate().plusDays(1)
    mine += Event(40_000_000 + midnight.dayOfYear, midnight.atTime(0, 0, 30).atZone(zone).toEpochSecond(), Kind.MIDNIGHT)

    val extra = mutableListOf<Event>()
    for (other in theirs.sortedBy { it.fireAt }) {
        val near = mine.withIndex()
            .filter { it.value.isReminder && it.value.also == null && kotlin.math.abs(it.value.fireAt - other.fireAt) <= MERGE_SECONDS }
            .minByOrNull { kotlin.math.abs(it.value.fireAt - other.fireAt) }
        if (near == null) extra += other
        else mine[near.index] = near.value.copy(also = Also(other.placeName, other.prayer!!, other.isJumuah, other.azan!!))
    }

    val ending = endingEvents(0, main) + (second?.let { endingEvents(1, it) } ?: emptyList())
    return (mine + extra + ending).filter { it.fireAt in from..until }.sortedBy { it.fireAt }
}

private fun placeEvents(slot: Int, plan: PlacePlan, settings: ReminderSettings, muted: Set<String>): List<Event> {
    val events = mutableListOf<Event>()
    for (day in plan.days) {
        for (prayer in Prayer.entries) {
            val azan = day.at(prayer) ?: continue
            val jamaat = day.jamaatAt(prayer)
            val jumuah = day.isFriday && prayer == Prayer.DHUHR
            val key = if (jumuah) "JUMUAH" else prayer.name
            val silenced = muteKey(plan.place.id, day.date.toString(), prayer) in muted

            fun add(kind: Kind, fireAt: Long, minutes: Int = 0) {
                if (kind != Kind.PHASE && (silenced || "$key|${kind.name}" in settings.off)) return
                events += Event(
                    code = eventCode(slot, day.date, prayer, kind, minutes), fireAt = fireAt, kind = kind,
                    placeId = plan.place.id, placeName = plan.place.name, date = day.date.toString(),
                    prayer = prayer, isJumuah = jumuah, minutes = minutes,
                    azan = day.azan.getValue(prayer).toString(), jamaat = day.jamaat[prayer]?.toString(),
                    estimated = day.source.isEstimated, secondPlace = slot == 1
                )
            }

            val sunrise = prayer == Prayer.SUNRISE
            val wanted = if (sunrise) settings.sunriseAt else settings.atAzan
            if (wanted) add(Kind.AT_AZAN, azan.toEpochSecond())
            // The sky and "what's next" change here too, so wake silently when no reminder does.
            if (!wanted || silenced || "$key|${Kind.AT_AZAN.name}" in settings.off) add(Kind.PHASE, azan.toEpochSecond(), 1)
            if (sunrise) continue

            (if (jumuah) settings.jumuahBeforeAzan else settings.beforeAzan).filter { it > 0 }
                .forEach { add(Kind.BEFORE_AZAN, azan.toEpochSecond() - it * 60L, it) }
            if (jamaat == null) continue
            settings.beforeJamaat.filter { it > 0 }.forEach {
                val fireAt = jamaat.toEpochSecond() - it * 60L
                // Never "jamaat soon" before the azan has been called.
                if (fireAt > azan.toEpochSecond()) add(Kind.BEFORE_JAMAAT, fireAt, it)
            }
            add(Kind.PHASE, jamaat.toEpochSecond())
        }
    }
    // Two reminders for one prayer under a minute apart: keep only the later.
    return events.filter { it.kind == Kind.PHASE }.distinctBy { it.code } +
        events.filter { it.isReminder }.distinctBy { it.code }
            .groupBy { it.code / 10_000 }
            .flatMap { (_, same) ->
                val sorted = same.sortedBy { it.fireAt }
                sorted.filterIndexed { i, e -> i == sorted.lastIndex || sorted[i + 1].fireAt - e.fireAt >= 60 }
            }
}

/** 9 AM at the place on each of the last three days its timetables cover. */
private fun endingEvents(slot: Int, plan: PlacePlan): List<Event> {
    val last = plan.lastDate ?: return emptyList()
    val zone = ZoneId.of(plan.place.zone)
    return (2 downTo 0).map { left ->
        val date = last.minusDays(left.toLong())
        Event(
            code = slot * SECOND_SLOT + 41_000_000 + date.dayOfYear,
            fireAt = date.atTime(9, 0).atZone(zone).toEpochSecond(), kind = Kind.ENDING,
            placeId = plan.place.id, placeName = plan.place.name, date = date.toString(),
            secondPlace = slot == 1, daysLeft = left
        )
    }
}

/** Reminders that should have fired by now (two minutes' grace) and never did. */
fun missed(scheduled: List<Event>, fired: Set<Int>, now: Instant): List<Event> =
    scheduled.filter { it.isReminder && it.fireAt <= now.epochSecond - 120 && it.code !in fired }
