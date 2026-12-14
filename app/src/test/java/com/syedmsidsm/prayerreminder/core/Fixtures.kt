package com.syedmsidsm.prayerreminder.core

import java.time.LocalDate
import java.time.ZonedDateTime

fun place(id: String = "p", zone: String = "Asia/Kolkata", role: Role = Role.MAIN, rules: Map<String, JamaatRule> = emptyMap()) =
    Place(id, id, zone, Source.MINE, role, jamaatRules = rules)

fun day(date: String, fajr: String = "05:18", sunrise: String = "06:33", dhuhr: String = "12:44",
        asr: String = "15:59", maghrib: String = "18:46", isha: String = "19:50") = Day(
    date, mapOf(Prayer.FAJR to fajr, Prayer.SUNRISE to sunrise, Prayer.DHUHR to dhuhr,
        Prayer.ASR to asr, Prayer.MAGHRIB to maghrib, Prayer.ISHA to isha)
)

fun table(vararg days: Day, placeId: String = "p", importedAt: Long = 0) =
    Timetable(placeId = placeId, placeName = placeId, timeZone = "Asia/Kolkata", importedAt = importedAt, days = days.toList())

fun days(from: String, count: Int) = Array(count) { day(LocalDate.parse(from).plusDays(it.toLong()).toString()) }

fun at(local: String, zone: String = "Asia/Kolkata") =
    ZonedDateTime.parse("$local:00+00:00").withZoneSameLocal(java.time.ZoneId.of(zone)).toInstant()
