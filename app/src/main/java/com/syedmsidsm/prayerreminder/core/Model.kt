package com.syedmsidsm.prayerreminder.core

import kotlinx.serialization.Serializable
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

enum class Prayer { FAJR, SUNRISE, DHUHR, ASR, MAGHRIB, ISHA }
enum class Source { OFFICIAL, MINE }
enum class Role { MAIN, SECOND, HIDDEN }

@Serializable
sealed interface JamaatRule {
    @Serializable data class AfterAzan(val minutes: Int = 15) : JamaatRule
    @Serializable data class Fixed(val time: String) : JamaatRule
}

/** What jamaat follows the azan by until the masjid's own rule is set. */
fun defaultRule(key: String): JamaatRule = JamaatRule.AfterAzan(when (key) { "FAJR" -> 20; "MAGHRIB" -> 5; else -> 15 })

@Serializable
data class Place(
    val id: String,
    val name: String,
    val zone: String,
    val source: Source,
    val role: Role,
    val autoUpdate: Boolean = false,
    val secondAzan: Boolean = false,
    /** Keys are prayer names plus "JUMUAH". */
    val jamaatRules: Map<String, JamaatRule> = emptyMap()
)

@Serializable
data class HijriDate(val day: Int, val month: Int, val year: Int)

@Serializable
data class Day(
    val date: String,                                   // ISO
    val times: Map<Prayer, String>,                     // "HH:mm"
    val hijri: HijriDate? = null,
    val jamaat: Map<Prayer, String> = emptyMap(),       // printed on the sheet; beats the rule
    val extras: Map<String, String> = emptyMap()        // sehri, iftar, zawal, ishraq, jumuah
)

@Serializable
data class Timetable(
    val schemaVersion: Int = 2,
    val kind: String = "prayerreminder.timetable",
    val placeId: String,
    val placeName: String,
    val timeZone: String,
    val revision: Int = 1,
    val edited: Boolean = false,
    val importedAt: Long,
    val days: List<Day>
)

enum class ScheduleSource {
    TABLE, ESTIMATED_CARRY_FORWARD, ESTIMATED_LAST_YEAR, NONE;

    val isEstimated get() = this == ESTIMATED_CARRY_FORWARD || this == ESTIMATED_LAST_YEAR
}

/** One date at one place, with jamaat rules applied. */
data class DaySchedule(
    val date: LocalDate,
    val zone: ZoneId,
    val source: ScheduleSource,
    val azan: Map<Prayer, LocalTime> = emptyMap(),
    val jamaat: Map<Prayer, LocalTime> = emptyMap(),
    val hijri: HijriDate? = null,
    val hijriApproximate: Boolean = false,
    val isFriday: Boolean = false,
    val fixedTimeBeforeAzanWarnings: Set<Prayer> = emptySet()
) {
    /** The absolute moment of a prayer. An Isha printed earlier than Maghrib belongs to the next date. */
    fun at(prayer: Prayer): ZonedDateTime? {
        val time = azan[prayer] ?: return null
        val afterMidnight = prayer == Prayer.ISHA && azan[Prayer.MAGHRIB]?.let { time < it } == true
        return (if (afterMidnight) date.plusDays(1) else date).atTime(time).atZone(zone)
    }

    fun jamaatAt(prayer: Prayer): ZonedDateTime? {
        val start = at(prayer) ?: return null
        val time = jamaat[prayer] ?: return null
        val gap = Duration.between(azan.getValue(prayer), time).let { if (it.isNegative) it.plusDays(1) else it }
        val date = if (start.toLocalTime() + gap < start.toLocalTime()) start.toLocalDate().plusDays(1) else start.toLocalDate()
        return date.atTime(time).atZone(zone)
    }
}

private operator fun LocalTime.plus(d: Duration): LocalTime = plusSeconds(d.seconds)
