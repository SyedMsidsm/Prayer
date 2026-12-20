package com.syedmsidsm.prayerreminder.ui

import com.syedmsidsm.prayerreminder.core.JamaatRule
import com.syedmsidsm.prayerreminder.core.NextPhase
import com.syedmsidsm.prayerreminder.core.Prayer
import com.syedmsidsm.prayerreminder.core.Role
import com.syedmsidsm.prayerreminder.core.at
import com.syedmsidsm.prayerreminder.core.day
import com.syedmsidsm.prayerreminder.core.days
import com.syedmsidsm.prayerreminder.core.place
import com.syedmsidsm.prayerreminder.core.table
import com.syedmsidsm.prayerreminder.data.Stored
import com.syedmsidsm.prayerreminder.ui.home.Banner
import com.syedmsidsm.prayerreminder.ui.home.StopKind
import com.syedmsidsm.prayerreminder.ui.home.homeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class HomeStateTest {
    private val india = ZoneId.of("Asia/Kolkata")
    private val stored = Stored(listOf(place()), listOf(table(*days("2026-03-20", 30))))
    private fun state(local: String, s: Stored = stored, phone: ZoneId = india) = homeState(at(local), s, phone)!!

    @Test fun afternoonBeforeAsr() {
        val s = state("2026-03-24T14:35")
        assertEquals(Prayer.ASR, s.next!!.prayer)
        assertEquals(at("2026-03-24T15:59"), s.next!!.target.toInstant())
        assertEquals(
            listOf(StopKind.PAST, StopKind.PAST, StopKind.NEXT, StopKind.FUTURE, StopKind.FUTURE),
            s.stops.map { it.kind })
        assertEquals(Prayer.entries, s.rows.map { it.prayer })
        assertNull(s.banner)
        assertFalse(s.phoneZoneDiffers)
    }

    @Test fun betweenAzanAndJamaatCountsToJamaat() {
        val next = state("2026-03-24T16:05").next!!
        assertEquals(NextPhase.BEFORE_JAMAAT, next.phase)
        assertEquals(at("2026-03-24T16:14"), next.target.toInstant())
    }

    @Test fun islamicDateMovesOnAtMaghrib() {
        val before = state("2026-03-24T18:45")
        assertFalse(before.hijriAhead)
        val after = state("2026-03-24T18:46")
        assertTrue(after.hijriAhead)
        assertEquals(state("2026-03-25T12:00").hijri, after.hijri)
        assertEquals(before.today, after.today)
        // After midnight the two dates are in step again.
        assertFalse(state("2026-03-25T00:00").hijriAhead)
        assertEquals(after.hijri, state("2026-03-25T00:00").hijri)
    }

    @Test fun countdownGoesAzanThenJamaatThenNextPrayer() {
        fun next(time: String) = state(time).next!!.let { it.prayer to it.phase }
        assertEquals(Prayer.ASR to NextPhase.BEFORE_AZAN, next("2026-03-24T15:58"))
        assertEquals(Prayer.ASR to NextPhase.BEFORE_JAMAAT, next("2026-03-24T15:59"))
        assertEquals(Prayer.MAGHRIB to NextPhase.BEFORE_AZAN, next("2026-03-24T16:14"))
    }

    @Test fun fridayShowsJumuahWithItsOwnJamaat() {
        val s = stored.copy(places = listOf(place(rules = mapOf("JUMUAH" to JamaatRule.Fixed("13:15")))))
        val next = state("2026-03-27T12:00", s).next!!
        assertTrue(next.isJumuah)
        assertEquals(at("2026-03-27T13:15"), next.jamaat.toInstant())
    }

    @Test fun sunriseIsNotPastUntilItHappens() {
        fun sunrise(time: String) = state(time).rows.first { it.prayer == Prayer.SUNRISE }.kind
        assertEquals(StopKind.FUTURE, sunrise("2026-03-24T06:00"))
        assertEquals(StopKind.PAST, sunrise("2026-03-24T07:00"))
    }

    @Test fun afterIshaShowsTomorrowsRow() {
        val s = state("2026-03-24T21:00")
        assertEquals(LocalDate.parse("2026-03-24"), s.today)
        assertEquals(LocalDate.parse("2026-03-25"), s.next!!.day.date)
        assertEquals(StopKind.NEXT, s.stops.first().kind)
    }

    @Test fun lateIshaFromYesterdayIsStillNext() {
        val late = Stored(listOf(place()), listOf(table(
            day("2026-03-23", maghrib = "22:00", isha = "00:15"), day("2026-03-24", maghrib = "22:00", isha = "00:15"))))
        val next = state("2026-03-24T00:05", late).next!!
        assertEquals(Prayer.ISHA, next.prayer)
        assertEquals(at("2026-03-24T00:15"), next.target.toInstant())
    }

    @Test fun banners() {
        assertEquals(Banner.ENDING, state("2026-04-17T10:00").banner)
        assertEquals(Banner.ESTIMATED, state("2026-04-20T10:00").banner)
        val none = state("2026-07-01T10:00")
        assertEquals(Banner.NO_TIMES, none.banner)
        assertNull(none.next)
    }

    @Test fun flagsAPhoneInAnotherZone() {
        assertTrue(state("2026-03-24T14:35", phone = ZoneId.of("Asia/Dubai")).phoneZoneDiffers)
    }

    @Test fun secondPlaceUsesItsOwnClock() {
        val two = Stored(
            listOf(place(), place("dxb", "Asia/Dubai", Role.SECOND)),
            stored.tables + table(*days("2026-03-20", 30), placeId = "dxb"))
        val line = state("2026-03-24T14:35", two).second!!
        // 14:35 in India is 13:05 in Dubai, so Dubai's next is Asr.
        assertEquals(Prayer.ASR, line.next.prayer)
        assertEquals("13:05", line.timeNow.toString())
    }
}
