package com.syedmsidsm.prayerreminder.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import java.time.temporal.ChronoUnit
import kotlin.math.abs

private const val CARRY_FORWARD_DAYS = 7L
private const val LAST_YEAR_WINDOW = 3L

/**
 * Times for [date] at [place], only ever from that place's timetables: the table's own day,
 * else the last day carried forward a week, else the same season last year, else nothing.
 */
fun resolve(date: LocalDate, place: Place, tables: List<Timetable>): DaySchedule {
    val own = tables.filter { it.placeId == place.id }.sortedByDescending { it.importedAt }
    val days = own.flatMap { it.days }

    val exact = days.firstOrNull { it.date == date.toString() }
    if (exact != null) return schedule(date, place, exact, ScheduleSource.TABLE)

    val ended = own.mapNotNull { it.days.maxByOrNull(Day::date) }
        .filter { ChronoUnit.DAYS.between(LocalDate.parse(it.date), date) in 1..CARRY_FORWARD_DAYS }
        .maxByOrNull(Day::date)
    if (ended != null) return schedule(date, place, ended, ScheduleSource.ESTIMATED_CARRY_FORWARD)

    // Solar year first, then the Hijri year of 354 days.
    for (target in listOf(date.minusYears(1), date.minusDays(354))) {
        val closest = days
            .map { it to abs(ChronoUnit.DAYS.between(LocalDate.parse(it.date), target)) }
            .filter { it.second <= LAST_YEAR_WINDOW }
            .minByOrNull { it.second }
        if (closest != null) return schedule(date, place, closest.first, ScheduleSource.ESTIMATED_LAST_YEAR)
    }

    return DaySchedule(date, ZoneId.of(place.zone), ScheduleSource.NONE, isFriday = date.dayOfWeek == DayOfWeek.FRIDAY)
}

private fun schedule(date: LocalDate, place: Place, day: Day, source: ScheduleSource): DaySchedule {
    val friday = date.dayOfWeek == DayOfWeek.FRIDAY
    val azan = day.times.mapValues { LocalTime.parse(it.value) }
    val jamaat = mutableMapOf<Prayer, LocalTime>()
    val warnings = mutableSetOf<Prayer>()
    for ((prayer, time) in azan) {
        if (prayer == Prayer.SUNRISE) continue
        val jumuah = friday && prayer == Prayer.DHUHR
        val printed = (if (jumuah) day.extras["jumuah"] else null) ?: day.jamaat[prayer]
        val rule = place.jamaatRules[if (jumuah) "JUMUAH" else prayer.name] ?: defaultRule(if (jumuah) "JUMUAH" else prayer.name)
        jamaat[prayer] = when {
            printed != null -> LocalTime.parse(printed)
            rule is JamaatRule.AfterAzan -> time.plusMinutes(rule.minutes.coerceIn(1, 60).toLong())
            else -> {
                val fixed = LocalTime.parse((rule as JamaatRule.Fixed).time)
                if (fixed > time) fixed else time.plusMinutes(15).also { warnings.add(prayer) }
            }
        }
    }
    val exactHijri = day.hijri.takeIf { source == ScheduleSource.TABLE }
    return DaySchedule(
        date = date, zone = ZoneId.of(place.zone), source = source, azan = azan, jamaat = jamaat,
        hijri = exactHijri ?: androidHijri(date), hijriApproximate = exactHijri == null,
        isFriday = friday, fixedTimeBeforeAzanWarnings = warnings
    )
}

private fun androidHijri(date: LocalDate): HijriDate? = runCatching {
    val h = HijrahDate.from(date)
    HijriDate(h.get(ChronoField.DAY_OF_MONTH), h.get(ChronoField.MONTH_OF_YEAR), h.get(ChronoField.YEAR))
}.getOrNull()

enum class NextPhase { BEFORE_AZAN, BEFORE_JAMAAT }

data class NextPrayer(
    val day: DaySchedule,
    val prayer: Prayer,
    val phase: NextPhase,
    val azan: ZonedDateTime,
    val jamaat: ZonedDateTime
) {
    val isJumuah get() = day.isFriday && prayer == Prayer.DHUHR
    val target get() = if (phase == NextPhase.BEFORE_AZAN) azan else jamaat
}

/** The first prayer whose jamaat is still ahead. Pass yesterday too: its Isha may fall after midnight. */
fun nextPrayer(now: Instant, days: List<DaySchedule>): NextPrayer? {
    for (day in days.sortedBy { it.date }) {
        for (prayer in Prayer.entries) {
            val azan = day.at(prayer) ?: continue
            val jamaat = day.jamaatAt(prayer) ?: continue
            val phase = when {
                now < azan.toInstant() -> NextPhase.BEFORE_AZAN
                now < jamaat.toInstant() -> NextPhase.BEFORE_JAMAAT
                else -> continue
            }
            return NextPrayer(day, prayer, phase, azan, jamaat)
        }
    }
    return null
}
