package com.syedmsidsm.prayerreminder.remind

import com.syedmsidsm.prayerreminder.core.Event
import com.syedmsidsm.prayerreminder.core.Kind
import com.syedmsidsm.prayerreminder.core.Prayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class VoiceClipsTest {
    private val assets = listOf(File("src/main/assets"), File("app/src/main/assets")).first { it.exists() }

    private fun event(kind: Kind, prayer: Prayer, minutes: Int = 0, jumuah: Boolean = false) =
        Event(1, 0, kind, prayer = prayer, minutes = minutes, isJumuah = jumuah)

    @Test fun everyReminderHasItsRecordingsInEveryLanguage() {
        val events = Prayer.entries.filter { it != Prayer.SUNRISE }.flatMap { prayer ->
            listOf(false, true).filter { !it || prayer == Prayer.DHUHR }.flatMap { jumuah ->
                listOf(event(Kind.AT_AZAN, prayer, jumuah = jumuah)) +
                    listOf(5, 10, 15, 20, 30).map { event(Kind.BEFORE_AZAN, prayer, it, jumuah) } +
                    listOf(2, 5, 10, 15).map { event(Kind.BEFORE_JAMAAT, prayer, it, jumuah) }
            }
        } + event(Kind.AT_AZAN, Prayer.SUNRISE)
        for (language in listOf("en", "ar", "ur")) for (reciter in listOf("ali_mala", "najee_qazaz", "nurdin_hamza")) {
            for (short in listOf(false, true)) for (e in events) {
                val found = clips(e, VoiceSettings(language = language, reciter = reciter, shortAzan = short))
                assertTrue(found.size > 1)
                found.forEach { assertTrue("Missing ${it.path}", File(assets, it.path).length() > 1000) }
            }
        }
    }

    @Test fun anUnrecordedNumberGetsOnlyTheChime() {
        assertEquals(
            listOf("audio/samples/chime.mp3"),
            clips(event(Kind.BEFORE_AZAN, Prayer.ASR, 7), VoiceSettings()).map { it.path }
        )
    }

    @Test fun jumuahIsNeverAnnouncedAsZuhr() {
        val path = clips(event(Kind.BEFORE_AZAN, Prayer.DHUHR, 30, jumuah = true), VoiceSettings()).last().path
        assertTrue(path.endsWith("ur/before_azan_jumuah_30.mp3"))
    }

    @Test fun noVoiceForTheSecondPlaceOrWhenOff() {
        val e = event(Kind.AT_AZAN, Prayer.ASR)
        assertTrue(clips(e.copy(secondPlace = true), VoiceSettings()).isEmpty())
        assertTrue(clips(e, VoiceSettings(enabled = false)).isEmpty())
    }
}
