package com.syedmsidsm.prayerreminder.core

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt

enum class FlagReason { MISSING, ORDER, RANGE, JUMP, GAP, SAME_DATE, LENGTH, PICTURES_DISAGREE, PICTURE_MISMATCH }

/** Something the user should look at. [suggestion] is offered, never applied by itself. */
data class Flag(val date: String, val prayer: Prayer?, val value: String, val suggestion: String?, val reason: FlagReason)

private const val DAY = 1440
private const val MAX_STEP = 3.0
private const val NEIGHBOURS = 6

private fun range(from: String, to: String) = minutes(from)..minutes(to)
private fun minutes(time: String) = LocalTime.parse(time).toSecondOfDay() / 60

/** Wide enough for any inhabited latitude, including British summers. */
private val ANYWHERE = mapOf(
    Prayer.FAJR to range("00:30", "07:30"), Prayer.SUNRISE to range("02:30", "10:00"),
    Prayer.DHUHR to range("11:00", "14:30"), Prayer.ASR to range("12:30", "19:30"),
    Prayer.MAGHRIB to range("14:30", "23:59"), Prayer.ISHA to minutes("16:00")..DAY + minutes("02:00")
)
private val BHATKAL = mapOf(
    Prayer.FAJR to range("03:30", "06:30"), Prayer.SUNRISE to range("05:00", "07:30"),
    Prayer.DHUHR to range("11:30", "13:30"), Prayer.ASR to range("14:30", "17:30"),
    Prayer.MAGHRIB to range("17:00", "20:00"), Prayer.ISHA to range("18:00", "21:30")
)

/** Checks that work for any place. Nothing is changed here. */
fun validate(table: Timetable, bhatkal: Boolean = false): List<Flag> {
    val days = table.days
    if (days.isEmpty()) return emptyList()
    val flags = mutableListOf<Flag>()
    val dates = days.map { LocalDate.parse(it.date) }

    if (days.size !in 28..31) flags += Flag(days.first().date, null, "${days.size}", null, FlagReason.LENGTH)
    for (i in 1 until days.size) {
        if (dates[i] != dates[i - 1].plusDays(1)) {
            val reason = if (days.take(i).any { it.date == days[i].date }) FlagReason.SAME_DATE else FlagReason.GAP
            flags += Flag(days[i].date, null, days[i].date, dates[i - 1].plusDays(1).toString(), reason)
        }
    }

    // Minutes of the day, with an Isha past midnight counted on the same day.
    val times = days.map { day ->
        val raw = day.times.mapValues { minutes(it.value) }
        raw.mapValues { (prayer, m) ->
            if (prayer == Prayer.ISHA && m <= minutes("02:00") && m < (raw[Prayer.MAGHRIB] ?: 0)) m + DAY else m
        }
    }
    // A clock change moves every time by an hour; take it out before comparing days.
    val rules = ZoneId.of(table.timeZone).rules
    val offsets = dates.map { rules.getOffset(it.atTime(12, 0).atZone(ZoneId.of(table.timeZone)).toInstant()).totalSeconds / 60 }
    val ranges = if (bhatkal) BHATKAL else ANYWHERE

    days.forEachIndexed { i, day ->
        var latest = -1
        for (prayer in Prayer.entries) {
            val expected = predict(times, offsets, i, prayer)
            // Offer the value between the two days around it when they agree; else the trend's.
            val before = times.getOrNull(i - 1)?.get(prayer)?.minus(offsets.getOrElse(i - 1) { 0 })
            val after = times.getOrNull(i + 1)?.get(prayer)?.minus(offsets.getOrElse(i + 1) { 0 })
            val between = if (before != null && after != null && abs(before - after) <= 2 * MAX_STEP) {
                (before + after) / 2 + offsets[i]
            } else expected?.roundToInt()
            val suggestion = between?.let { LocalTime.ofSecondOfDay(it.mod(DAY) * 60L).toString() }
            fun flag(reason: FlagReason) {
                val value = day.times[prayer].orEmpty()
                flags += Flag(day.date, prayer, value, suggestion?.takeIf { it != value }, reason)
            }
            val time = times[i][prayer]
            if (time == null) {
                flag(FlagReason.MISSING)
                continue
            }
            when {
                time <= latest -> flag(FlagReason.ORDER)
                time !in ranges.getValue(prayer) -> flag(FlagReason.RANGE)
                expected != null && abs(time - expected) > MAX_STEP -> flag(FlagReason.JUMP)
            }
            latest = maxOf(latest, time)
        }
    }
    return flags.distinctBy { it.date to it.prayer }
}

/**
 * What day [i] should read, from the lines through pairs of nearby days (the middle one), so that
 * one bad neighbour does not decide it and steady seasonal change is followed, at the ends too.
 */
private fun predict(times: List<Map<Prayer, Int>>, offsets: List<Int>, i: Int, prayer: Prayer): Double? {
    val near = times.indices.filter { it != i && times[it][prayer] != null }
        .sortedBy { abs(it - i) }.take(NEIGHBOURS)
    fun standard(j: Int) = (times[j].getValue(prayer) - offsets[j]).toDouble()
    val guesses = near.flatMap { a ->
        near.filter { it > a }.map { b -> standard(a) + (standard(b) - standard(a)) * (i - a) / (b - a) }
    }.sorted()
    if (guesses.size < 3) return null
    return (guesses[(guesses.size - 1) / 2] + guesses[guesses.size / 2]) / 2 + offsets[i]
}
