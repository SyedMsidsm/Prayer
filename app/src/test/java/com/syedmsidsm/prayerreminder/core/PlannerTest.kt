package com.syedmsidsm.prayerreminder.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class PlannerTest {
    private fun planOf(
        place: Place, now: Instant, vararg tables: Timetable, lastDate: LocalDate? = null
    ): PlacePlan {
        val today = now.atZone(java.time.ZoneId.of(place.zone)).toLocalDate()
        return PlacePlan(place, (-1L..2L).map { resolve(today.plusDays(it), place, tables.toList()) }, lastDate)
    }

    private val home = place()
    private val march = table(*days("2026-03-20", 20))
    private fun second(zone: String = "Asia/Dubai", azan: Boolean = true) =
        place("d", zone, Role.SECOND).copy(secondAzan = azan)

    private fun List<Event>.of(date: String, prayer: Prayer, kind: Kind, placeId: String = "p") =
        singleOrNull { it.date == date && it.prayer == prayer && it.kind == kind && it.placeId == placeId }

    private fun epoch(local: String, zone: String = "Asia/Kolkata") = at(local, zone).epochSecond

    @Test fun standardDayKeepsOnlyWhatIsAhead() {
        val now = at("2026-03-24T14:00")
        val events = plan(now, planOf(home, now, march))
        assertTrue(events.none { it.fireAt <= now.epochSecond })
        assertTrue(events.none { it.date == "2026-03-24" && it.prayer == Prayer.DHUHR })
        // Azan 15:59, jamaat 16:14.
        assertEquals(epoch("2026-03-24T15:49"), events.of("2026-03-24", Prayer.ASR, Kind.BEFORE_AZAN)!!.fireAt)
        assertEquals(epoch("2026-03-24T15:59"), events.of("2026-03-24", Prayer.ASR, Kind.AT_AZAN)!!.fireAt)
        assertEquals(epoch("2026-03-24T16:09"), events.of("2026-03-24", Prayer.ASR, Kind.BEFORE_JAMAAT)!!.fireAt)
        assertEquals(epoch("2026-03-24T16:14"), events.of("2026-03-24", Prayer.ASR, Kind.PHASE)!!.fireAt)
        assertEquals(epoch("2026-03-25T00:00") + 30, events.single { it.kind == Kind.MIDNIGHT }.fireAt)
    }

    @Test fun jamaatReminderNeverComesBeforeTheAzan() {
        val now = at("2026-03-24T14:00")
        val events = plan(now, planOf(home, now, march), settings = ReminderSettings(beforeJamaat = setOf(15)))
        assertNull(events.of("2026-03-24", Prayer.ASR, Kind.BEFORE_JAMAAT))
    }

    @Test fun fridayUsesJumuahMinutesAndSunriseHasOnlyItsTime() {
        val now = at("2026-03-27T05:00")
        val events = plan(now, planOf(home, now, march))
        val jumuah = events.of("2026-03-27", Prayer.DHUHR, Kind.BEFORE_AZAN)!!
        assertTrue(jumuah.isJumuah)
        assertEquals(30, jumuah.minutes)
        assertEquals(epoch("2026-03-27T12:14"), jumuah.fireAt)
        assertEquals(listOf(Kind.AT_AZAN), events.filter { it.date == "2026-03-27" && it.prayer == Prayer.SUNRISE }.map { it.kind })
    }

    @Test fun switchedOffAndMutedReminders() {
        val now = at("2026-03-24T14:00")
        val events = plan(
            now, planOf(home, now, march), settings = ReminderSettings(off = setOf("ASR|AT_AZAN")),
            muted = setOf(muteKey("p", "2026-03-24", Prayer.MAGHRIB))
        )
        assertNull(events.of("2026-03-24", Prayer.ASR, Kind.AT_AZAN))
        // The widgets still change at that azan.
        assertNotNull(events.singleOrNull { it.kind == Kind.PHASE && it.fireAt == epoch("2026-03-24T15:59") })
        assertNotNull(events.of("2026-03-24", Prayer.ASR, Kind.BEFORE_AZAN))
        assertTrue(events.none { it.date == "2026-03-24" && it.prayer == Prayer.MAGHRIB && it.isReminder })
        assertNotNull(events.of("2026-03-25", Prayer.MAGHRIB, Kind.AT_AZAN))
    }

    @Test fun timetableEndingIsAnnouncedOnItsLastThreeDays() {
        val now = at("2026-04-07T08:00")
        val events = plan(now, planOf(home, now, march, lastDate = LocalDate.parse("2026-04-08")))
        assertEquals(listOf(1, 0), events.filter { it.kind == Kind.ENDING }.map { it.daysLeft })
    }

    @Test fun codesAreUniqueAcrossAYearPlacesAndOffsets() {
        val codes = mutableSetOf<Int>()
        var count = 0
        for (slot in 0..1) for (d in 0 until 365) for (prayer in Prayer.entries)
            for (kind in listOf(Kind.BEFORE_AZAN, Kind.AT_AZAN, Kind.BEFORE_JAMAAT, Kind.PHASE))
                for (offset in listOf(0, 5, 10, 999)) {
                    codes += eventCode(slot, LocalDate.of(2026, 1, 1).plusDays(d.toLong()), prayer, kind, offset)
                    count++
                }
        assertEquals(count, codes.size)
        assertTrue(codes.all { it > 0 })
    }

    @Test fun secondPlaceIsAzanOnlyInItsOwnZone() {
        val now = at("2026-03-24T03:00")
        val dubai = second()
        val events = plan(now, planOf(home, now, march), planOf(dubai, now, table(*days("2026-03-20", 20), placeId = "d")))
        val theirs = events.filter { it.placeId == "d" }
        assertTrue(theirs.isNotEmpty())
        assertTrue(theirs.all { it.kind == Kind.AT_AZAN && it.prayer != Prayer.SUNRISE && it.secondPlace })
        assertEquals(epoch("2026-03-24T15:59", "Asia/Dubai"), events.of("2026-03-24", Prayer.ASR, Kind.AT_AZAN, "d")!!.fireAt)
        assertEquals(epoch("2026-03-24T15:59"), events.of("2026-03-24", Prayer.ASR, Kind.AT_AZAN)!!.fireAt)
    }

    @Test fun secondPlaceStaysQuietUntilSwitchedOn() {
        val now = at("2026-03-24T03:00")
        val events = plan(now, planOf(home, now, march), planOf(second(azan = false), now, table(*days("2026-03-20", 20), placeId = "d")))
        assertTrue(events.none { it.placeId == "d" })
    }

    @Test fun aSecondPlaceAzanCloseToAMainReminderIsMerged() {
        val now = at("2026-03-24T03:00")
        // Dubai 14:20 is 15:50 in India, one minute after the "10 minutes to Asr" reminder.
        val dubai = table(day("2026-03-24", asr = "14:20"), placeId = "d")
        val events = plan(now, planOf(home, now, march), planOf(second(), now, dubai))
        assertNull(events.of("2026-03-24", Prayer.ASR, Kind.AT_AZAN, "d"))
        assertEquals(Also("d", Prayer.ASR, false, "14:20"), events.of("2026-03-24", Prayer.ASR, Kind.BEFORE_AZAN)!!.also)
    }

    @Test fun mutingOnePlaceLeavesTheOther() {
        val now = at("2026-03-24T03:00")
        val events = plan(
            now, planOf(home, now, march), planOf(second(), now, table(*days("2026-03-20", 20), placeId = "d")),
            muted = setOf(muteKey("d", "2026-03-24", Prayer.ASR))
        )
        assertNull(events.of("2026-03-24", Prayer.ASR, Kind.AT_AZAN, "d"))
        assertNotNull(events.of("2026-03-24", Prayer.ASR, Kind.AT_AZAN))
    }

    @Test fun ishaAfterMidnightFiresOnTheNextDate() {
        val summer = table(day("2026-06-20", maghrib = "22:30", isha = "00:15"), day("2026-06-21", maghrib = "22:30", isha = "00:15"))
        val now = at("2026-06-20T23:00")
        val events = plan(now, planOf(home, now, summer))
        assertEquals(epoch("2026-06-21T00:15"), events.of("2026-06-20", Prayer.ISHA, Kind.AT_AZAN)!!.fireAt)
    }

    @Test fun clockChangesKeepEveryReminderOnTheWallTime() {
        val london = place(zone = "Europe/London")
        for (change in listOf("2027-03-28", "2026-10-25")) {
            val start = LocalDate.parse(change).minusDays(1).toString()
            val now = at("${start}T12:00", "Europe/London")
            val events = plan(now, planOf(london, now, table(*days(start, 4))))
            val fajr = events.of(change, Prayer.FAJR, Kind.AT_AZAN)!!
            assertEquals(epoch("${change}T05:18", "Europe/London"), fajr.fireAt)
            assertNotNull(events.of(change, Prayer.FAJR, Kind.BEFORE_AZAN))
            assertNotNull(events.of(change, Prayer.FAJR, Kind.BEFORE_JAMAAT))
        }
    }

    @Test fun missedMeansPastAndNeverFired() {
        val now = at("2026-03-24T03:00")
        val events = plan(now, planOf(home, now, march))
        val fajr = events.of("2026-03-24", Prayer.FAJR, Kind.BEFORE_AZAN)!!
        val later = Instant.ofEpochSecond(fajr.fireAt + 119)
        assertTrue(missed(events, emptySet(), later).isEmpty())
        assertEquals(listOf(fajr), missed(events, emptySet(), later.plusSeconds(1)))
        assertTrue(missed(events, setOf(fajr.code), later.plusSeconds(1)).isEmpty())
    }
}
