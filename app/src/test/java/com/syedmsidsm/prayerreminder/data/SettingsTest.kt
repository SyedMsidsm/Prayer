package com.syedmsidsm.prayerreminder.data

import com.syedmsidsm.prayerreminder.core.JamaatRule
import com.syedmsidsm.prayerreminder.core.defaultRule
import com.syedmsidsm.prayerreminder.core.Role
import com.syedmsidsm.prayerreminder.core.place
import com.syedmsidsm.prayerreminder.ui.settings.Maker
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SettingsTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun settingsSurviveAReload() {
        val store = Store(tmp.root)
        store.saveSettings {
            it.copy(onboarded = true, reminders = it.reminders.copy(beforeAzan = setOf(5, 20), off = setOf("FAJR|AT_AZAN")),
                voice = it.voice.copy(language = "ar"))
        }
        val settings = Store(tmp.root).state.value.settings
        assertEquals(setOf(5, 20), settings.reminders.beforeAzan)
        assertEquals("ar", settings.voice.language)
        assertEquals(true, settings.onboarded)
    }

    @Test fun jamaatChangeOnOnePlaceLeavesTheOther() {
        val store = Store(tmp.root)
        store.savePlace(place("a")); store.savePlace(place("b", role = Role.SECOND))
        store.savePlace(store.places().first { it.id == "a" }.copy(jamaatRules = mapOf("ASR" to JamaatRule.Fixed("16:30"))))
        assertEquals(emptyMap<String, JamaatRule>(), Store(tmp.root).places().first { it.id == "b" }.jamaatRules)
    }

    @Test fun phoneMakers() {
        assertEquals(Maker.XIAOMI, Maker.of("Redmi"))
        assertEquals(Maker.OPPO, Maker.of("OnePlus"))
        assertEquals(Maker.OTHER, Maker.of("Google"))
    }

    @Test fun jamaatDefaultsFollowTheMasjid() {
        assertEquals(JamaatRule.AfterAzan(20), defaultRule("FAJR"))
        assertEquals(JamaatRule.AfterAzan(5), defaultRule("MAGHRIB"))
        assertEquals(JamaatRule.AfterAzan(15), defaultRule("ASR"))
    }
}

