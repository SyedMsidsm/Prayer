package com.syedmsidsm.prayerreminder.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TimetableFileTest {
    private val official = table(*days("2026-12-10", 30), placeId = OFFICIAL_ID)

    private val old = """
        {"schemaVersion":1,"kind":"prayerreminder.timetable","place":"Bhatkal","hijriMonth":10,"hijriMonthName":"Shawwal",
         "hijriYear":1447,"firstDate":"2026-03-20","lastDate":"2026-03-20",
         "days":[{"date":"2026-03-20","hijriDay":1,"times":{"fajr":"05:21","sunrise":"06:36","dhuhr":"12:45","asr":"16:00","maghrib":"18:46","isha":"19:49"}}]}
    """

    @Test fun roundTrip() = assertEquals(official, decode(encode(official)).getOrThrow())

    @Test fun oldAppFileBecomesMyOwnBhatkal() {
        val read = decode(old).getOrThrow()
        assertEquals("Bhatkal", read.placeName)
        assertTrue(read.placeId != OFFICIAL_ID)
        assertEquals("05:21", read.days[0].times[Prayer.FAJR])
        assertEquals(HijriDate(1, 10, 1447), read.days[0].hijri)
    }

    @Test fun badFilesAreRefused() {
        assertTrue(decode("hello").isFailure)
        assertTrue(decode(old.replace("prayerreminder.timetable", "other")).isFailure)
        assertTrue(decode(old.replace("05:21", "07:00")).isFailure) // Fajr after sunrise
        assertTrue(decode(old.replace("05:21", "5 o'clock")).isFailure)
        assertTrue(decode(encode(official).replace("Asia/Kolkata", "Mars/Base")).isFailure)
        assertTrue(decode(encode(official) + " ".repeat(MAX_FILE_BYTES)).isFailure)
    }

    @Test fun replacing() {
        val second = official.copy(revision = 2)
        assertEquals(Replace.YES, shouldReplace(null, official))
        assertEquals(Replace.YES, shouldReplace(official, second))
        assertEquals(Replace.NO, shouldReplace(second, official))
        assertEquals(Replace.NO, shouldReplace(official, official))
        assertEquals(Replace.OFFER, shouldReplace(official.copy(edited = true), second))
        val mine = official.copy(placeId = "mine")
        assertEquals(Replace.YES, shouldReplace(mine, mine))
    }
}
