package com.syedmsidsm.prayerreminder.data

import com.syedmsidsm.prayerreminder.core.Prayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.LocalTime

class BundledDataTest {
    private val tables = File("src/main/assets/official").listFiles()!!.map { decodeTimetable(it.readText()) }

    @Test fun threeFullMonths() {
        assertEquals(3, tables.size)
        for (t in tables) {
            assertEquals(30, t.days.size)
            assertEquals((1..30).toList(), t.days.map { it.hijri!!.day })
            t.days.zipWithNext { a, b -> assertEquals(LocalDate.parse(a.date).plusDays(1), LocalDate.parse(b.date)) }
        }
    }

    /** Guards the hand-typed values: in order within a day, and never more than 3 minutes from the day before. */
    @Test fun timesAreOrderedAndSmooth() {
        fun minutes(s: String) = LocalTime.parse(s).toSecondOfDay() / 60
        for (t in tables) {
            for (d in t.days) {
                val times = Prayer.entries.map { minutes(d.times.getValue(it)) }
                assertEquals(d.date, times.sorted(), times)
            }
            t.days.zipWithNext { a, b ->
                for (p in Prayer.entries) {
                    val jump = kotlin.math.abs(minutes(b.times.getValue(p)) - minutes(a.times.getValue(p)))
                    assertTrue("${b.date} $p jumps $jump", jump <= 3)
                }
            }
        }
    }
}
