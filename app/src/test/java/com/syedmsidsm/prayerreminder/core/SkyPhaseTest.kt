package com.syedmsidsm.prayerreminder.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.TimeZone
import kotlin.math.pow

class SkyPhaseTest {
    private val date = LocalDate.parse("2026-03-24")
    private val today = resolve(date, place(), listOf(table(day("2026-03-24"))))

    @Test fun changesExactlyAtEachBoundary() {
        val boundaries = listOf(
            "2026-03-24T06:33" to (SkyPhase.BEFORE_DAWN to SkyPhase.MORNING),
            "2026-03-24T12:44" to (SkyPhase.MORNING to SkyPhase.AFTERNOON),
            "2026-03-24T15:59" to (SkyPhase.AFTERNOON to SkyPhase.SUNSET),
            "2026-03-24T18:46" to (SkyPhase.SUNSET to SkyPhase.NIGHT),
        )
        for ((time, phases) in boundaries) {
            assertEquals(time, phases.first, skyPhase(at(time).minusSeconds(1), today))
            assertEquals(time, phases.second, skyPhase(at(time), today))
        }
        assertEquals(SkyPhase.BEFORE_DAWN, skyPhase(at("2026-03-24T00:00"), today))
        assertEquals(SkyPhase.NIGHT, skyPhase(at("2026-03-24T23:59"), today))
    }

    @Test fun phoneZoneDoesNotMatter() {
        val before = TimeZone.getDefault()
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("America/New_York"))
            val s = resolve(date, place(), listOf(table(day("2026-03-24"))))
            assertEquals(SkyPhase.SUNSET, skyPhase(at("2026-03-24T16:00"), s))
        } finally {
            TimeZone.setDefault(before)
        }
    }

    @Test fun textReadsOnEveryGradientStop() {
        for (phase in SkyPhase.entries) for ((_, stop) in phase.gradient) {
            for (text in listOf(phase.text, phase.secondaryText)) {
                val ratio = contrast(text, stop)
                assertTrue("$phase %06X on %06X = $ratio".format(text and 0xFFFFFF, stop and 0xFFFFFF), ratio >= 4.5)
            }
        }
    }

    @Test fun widgetHighlightReads() {
        assertTrue(contrast(HIGHLIGHT_TEXT, HIGHLIGHT_FILL) >= 4.5)
    }

    private fun contrast(a: Long, b: Long): Double {
        fun lum(c: Long): Double {
            fun channel(shift: Int): Double {
                val v = ((c shr shift) and 0xFF) / 255.0
                return if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
            }
            return 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
        }
        val (hi, lo) = listOf(lum(a), lum(b)).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }
}
