package com.syedmsidsm.prayerreminder.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class ResolverTest {
    private val tue = LocalDate.parse("2026-03-24")
    private fun t(h: Int, m: Int) = LocalTime.of(h, m)

    @Test fun tableDayWithDefaultJamaat() {
        val s = resolve(tue, place(), listOf(table(day("2026-03-24"))))
        assertEquals(ScheduleSource.TABLE, s.source)
        assertEquals(t(15, 59), s.azan[Prayer.ASR])
        assertEquals(t(16, 14), s.jamaat[Prayer.ASR])
        assertNull(s.jamaat[Prayer.SUNRISE])
    }

    @Test fun newestImportWins() {
        val old = table(day("2026-03-24", asr = "15:00"), importedAt = 1)
        val new = table(day("2026-03-24", asr = "16:00"), importedAt = 2)
        assertEquals(t(16, 0), resolve(tue, place(), listOf(new, old)).azan[Prayer.ASR])
        assertEquals(t(16, 0), resolve(tue, place(), listOf(old, new)).azan[Prayer.ASR])
    }

    @Test fun printedJamaatBeatsRule() {
        val d = day("2026-03-24").copy(jamaat = mapOf(Prayer.ASR to "16:30"))
        val s = resolve(tue, place(rules = mapOf("ASR" to JamaatRule.AfterAzan(5))), listOf(table(d)))
        assertEquals(t(16, 30), s.jamaat[Prayer.ASR])
    }

    @Test fun fixedRuleBeforeAzanFallsBackAndWarns() {
        val rules = mapOf("ASR" to JamaatRule.Fixed("15:45"), "ISHA" to JamaatRule.Fixed("20:15"))
        val s = resolve(tue, place(rules = rules), listOf(table(day("2026-03-24"))))
        assertEquals(t(16, 14), s.jamaat[Prayer.ASR])
        assertEquals(t(20, 15), s.jamaat[Prayer.ISHA])
        assertEquals(setOf(Prayer.ASR), s.fixedTimeBeforeAzanWarnings)
    }

    @Test fun jumuahRuleOnFridayOnly() {
        val rules = mapOf("JUMUAH" to JamaatRule.Fixed("13:15"))
        val s = resolve(LocalDate.parse("2026-03-20"), place(rules = rules), listOf(table(day("2026-03-20"))))
        assertEquals(t(13, 15), s.jamaat[Prayer.DHUHR])
    }

    @Test fun carriesForwardSevenDaysThenNothing() {
        val tables = listOf(table(day("2026-03-24", asr = "15:30")))
        val seventh = resolve(tue.plusDays(7), place(), tables)
        assertEquals(ScheduleSource.ESTIMATED_CARRY_FORWARD, seventh.source)
        assertEquals(t(15, 30), seventh.azan[Prayer.ASR])
        val eighth = resolve(tue.plusDays(8), place(), tables)
        assertEquals(ScheduleSource.NONE, eighth.source)
        assertTrue(eighth.azan.isEmpty())
    }

    @Test fun usesLastYearWithinThreeDays() {
        val tables = listOf(table(day("2026-03-24", asr = "15:30")))
        assertEquals(ScheduleSource.ESTIMATED_LAST_YEAR, resolve(tue.plusYears(1).plusDays(3), place(), tables).source)
        assertEquals(ScheduleSource.NONE, resolve(tue.plusYears(1).plusDays(4), place(), tables).source)
    }

    @Test fun ignoresOtherPlacesTables() {
        val s = resolve(tue, place("a"), listOf(table(day("2026-03-24"), placeId = "b")))
        assertEquals(ScheduleSource.NONE, s.source)
    }

    @Test fun hijriFromTableElseApproximate() {
        val h = HijriDate(5, 10, 1447)
        val exact = resolve(tue, place(), listOf(table(day("2026-03-24").copy(hijri = h))))
        assertEquals(h, exact.hijri)
        assertEquals(false, exact.hijriApproximate)
        val guess = resolve(tue, place(), listOf(table(day("2026-03-24"))))
        assertEquals(true, guess.hijriApproximate)
        assertEquals(1447, guess.hijri?.year)
    }

    @Test fun ishaAfterMidnightIsNextDay() {
        val s = resolve(tue, place(), listOf(table(day("2026-03-24", maghrib = "22:00", isha = "00:15"))))
        assertEquals(at("2026-03-25T00:15"), s.at(Prayer.ISHA)!!.toInstant())
        assertEquals(at("2026-03-25T00:30"), s.jamaatAt(Prayer.ISHA)!!.toInstant())
    }

    @Test fun jamaatCrossingMidnightIsNextDay() {
        val s = resolve(tue, place(), listOf(table(day("2026-03-24", isha = "23:55"))))
        assertEquals(at("2026-03-25T00:10"), s.jamaatAt(Prayer.ISHA)!!.toInstant())
    }
}
