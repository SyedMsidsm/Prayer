package com.syedmsidsm.prayerreminder.core

import com.syedmsidsm.prayerreminder.scan.ColumnRole
import com.syedmsidsm.prayerreminder.scan.parseTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class ValidatorTest {
    private val month = days("2026-03-01", 30)
    private fun flags(days: Array<Day>, zone: String = "Asia/Kolkata", bhatkal: Boolean = false) =
        validate(table(*days).copy(timeZone = zone), bhatkal)

    private fun changed(i: Int, edit: (Day) -> Day) = month.copyOf().also { it[i] = edit(it[i]) }
    private fun Day.with(prayer: Prayer, time: String) = copy(times = times + (prayer to time))

    @Test fun aGoodMonthHasNoFlags() = assertEquals(emptyList<Flag>(), flags(month, bhatkal = true))

    @Test fun oneMisreadTimeIsTheOnlyFlag() {
        for (i in listOf(0, 1, 15, 29)) {
            val found = flags(changed(i) { it.with(Prayer.ASR, "15:19") })
            assertEquals(listOf(month[i].date to Prayer.ASR), found.map { it.date to it.prayer })
            assertEquals("15:59", found.single().suggestion)
        }
    }

    @Test fun outOfOrderAndMissing() {
        val order = flags(changed(4) { it.with(Prayer.DHUHR, "06:00") })
        assertEquals(FlagReason.ORDER, order.first().reason)
        val missing = flags(changed(4) { it.copy(times = it.times - Prayer.FAJR) })
        assertEquals(listOf(FlagReason.MISSING), missing.map { it.reason })
        assertEquals("05:18", missing.single().suggestion)
    }

    @Test fun gapsRepeatsAndShortTables() {
        assertEquals(listOf(FlagReason.GAP), flags((month.toList() - month[10]).toTypedArray()).map { it.reason })
        val twice = month.toMutableList().apply { add(11, month[10]) }.toTypedArray()
        assertEquals(FlagReason.SAME_DATE, flags(twice).first().reason)
        assertEquals(listOf(FlagReason.LENGTH), flags(days("2026-03-01", 10)).map { it.reason })
    }

    @Test fun ishaAfterMidnightAndBritishSummerPass() {
        val summer = Array(30) {
            day(LocalDate.parse("2026-06-01").plusDays(it.toLong()).toString(),
                "02:30", "04:45", "13:05", "17:30", "21:20", "00:15")
        }
        assertEquals(emptyList<Flag>(), flags(summer, "Europe/London"))
    }

    @Test fun aClockChangeIsNotAJump() {
        // 29 March 2026: London goes forward an hour.
        val days = Array(30) {
            val date = LocalDate.parse("2026-03-15").plusDays(it.toLong())
            val h = if (date >= LocalDate.parse("2026-03-29")) 1 else 0
            day(date.toString(), "0${4 + h}:20", "0${6 + h}:00", "${12 + h}:10", "${15 + h}:30", "${18 + h}:20", "${19 + h}:50")
        }
        assertEquals(emptyList<Flag>(), flags(days, "Europe/London"))
    }

    @Test fun timesWithoutAmPmFollowThePrayer() {
        fun t(cell: String, role: ColumnRole) = parseTime(cell, role)
        assertEquals(LocalTime.of(5, 40), t("5:40", ColumnRole.FAJR))
        assertEquals(LocalTime.of(12, 22), t("12:22", ColumnRole.DHUHR))
        assertEquals(LocalTime.of(13, 5), t("1:05", ColumnRole.DHUHR))
        assertEquals(LocalTime.of(15, 21), t("3:21", ColumnRole.ASR))
        assertEquals(LocalTime.of(19, 10), t("7:10", ColumnRole.ISHA))
        assertEquals(LocalTime.of(0, 15), t("12:15", ColumnRole.ISHA))
        assertEquals(LocalTime.of(7, 0), t("7 AM", ColumnRole.SUNRISE))
        assertEquals(LocalTime.of(19, 0), t("7 PM", ColumnRole.ISHA))
        assertNull(t("7", ColumnRole.ISHA))
        assertNull(t("5:75", ColumnRole.FAJR))
        assertNull(t("Fri", ColumnRole.FAJR))
    }
}
