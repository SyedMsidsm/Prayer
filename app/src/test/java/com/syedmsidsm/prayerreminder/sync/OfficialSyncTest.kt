package com.syedmsidsm.prayerreminder.sync

import com.syedmsidsm.prayerreminder.core.Day
import com.syedmsidsm.prayerreminder.core.OFFICIAL_ID
import com.syedmsidsm.prayerreminder.core.Prayer
import com.syedmsidsm.prayerreminder.core.Role
import com.syedmsidsm.prayerreminder.core.Timetable
import com.syedmsidsm.prayerreminder.core.encode
import com.syedmsidsm.prayerreminder.core.place
import com.syedmsidsm.prayerreminder.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.LocalTime

class OfficialSyncTest {
    @get:Rule val tmp = TemporaryFolder()

    private val today = "2026-12-15"

    private fun month(first: String, placeId: String = OFFICIAL_ID) = encode(
        Timetable(
            placeId = placeId, placeName = "Bhatkal", timeZone = "Asia/Kolkata", importedAt = 0,
            days = listOf(Day(first, Prayer.entries.zip(listOf("05:30", "06:50", "12:30", "15:45", "18:10", "19:20")).toMap()))
        )
    )

    private fun index(vararg files: String, version: Int = 7, urgent: Boolean = false) = """
        {"places":[{"id":"$OFFICIAL_ID","tables":[${files.joinToString { """{"file":"$it","firstDate":"2027-01-09","lastDate":"2027-02-07"}""" }}]}],
         "app":{"versionCode":$version,"url":"https://example.invalid/releases","urgent":$urgent}}"""

    private fun store() = Store(tmp.newFolder()).also { it.savePlace(place(OFFICIAL_ID)) }

    @Test fun savesANewMonth() {
        val store = store()
        val files = mapOf("index.json" to index("bhatkal/next.prtt"), "bhatkal/next.prtt" to month("2027-01-09"))
        assertEquals(1, sync(store, today, true, files::getValue))
        assertNull(prompt(store.state.value, 7, today))
        assertEquals(0, sync(store, today, true, files::getValue))
    }

    @Test fun refusesBadFiles() {
        val tooBig = " ".repeat(1_000_001)
        for (bad in listOf("not json", tooBig, month("2027-01-09", placeId = "elsewhere"), month("2027-03-01"))) {
            val store = store()
            val files = mapOf("index.json" to index("bhatkal/next.prtt"), "bhatkal/next.prtt" to bad)
            assertEquals(0, sync(store, today, true, files::getValue))
            assertEquals(emptyList<Timetable>(), store.timetables(OFFICIAL_ID))
        }
        assertEquals(0, sync(store(), today, true) { if (it == "index.json") index("../x.prtt") else error("fetched") })
    }

    @Test fun switchOffFetchesOnlyTheIndexAndAsks() {
        val store = store()
        val asked = mutableListOf<String>()
        sync(store, today, false) { asked += it; index("bhatkal/next.prtt") }
        assertEquals(listOf("index.json"), asked)
        assertEquals(Prompt(month = true, app = null), prompt(store.state.value, 7, today))
    }

    @Test fun peopleOnTheirOwnTimetableAreNotAskedForMonths() {
        val store = Store(tmp.newFolder())
        store.savePlace(place(OFFICIAL_ID, role = Role.HIDDEN))
        sync(store, today, false) { index("bhatkal/next.prtt") }
        assertNull(prompt(store.state.value, 7, today))
    }

    @Test fun onlyAHigherVersionIsNew() {
        val store = store()
        sync(store, today, false) { index(version = 8, urgent = true) }
        assertNull(prompt(store.state.value, 8, today))
        assertEquals(true, prompt(store.state.value, 7, today)!!.urgent)
    }

    @Test fun whenToRemind() {
        val urgent = Prompt(month = true, app = null)
        val normal = Prompt(month = false, app = AppInfo(8, "https://example.invalid"))
        fun at(prompt: Prompt?, time: String, done: Boolean = false) = nudge(
            prompt, LocalTime.parse(time), LocalTime.parse("05:30"), LocalTime.parse("12:30"), LocalTime.parse("19:20"), done
        )
        assertEquals(Nudge.URGENT, at(urgent, "09:00"))
        assertEquals(Nudge.NONE, at(urgent, "20:00"))
        assertEquals(Nudge.NONE, at(urgent, "03:00"))
        assertEquals(Nudge.NONE, at(normal, "09:00"))
        assertEquals(Nudge.QUIET, at(normal, "14:00"))
        assertEquals(Nudge.NONE, at(normal, "17:00", done = true))
        assertEquals(Nudge.NONE, at(null, "14:00"))
    }
}
