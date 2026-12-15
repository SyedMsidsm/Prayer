package com.syedmsidsm.prayerreminder.data

import com.syedmsidsm.prayerreminder.core.Role
import com.syedmsidsm.prayerreminder.core.day
import com.syedmsidsm.prayerreminder.core.place
import com.syedmsidsm.prayerreminder.core.table
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class StoreTest {
    @get:Rule val tmp = TemporaryFolder()

    @Test fun deletingThePlaceInUseHandsOverAndRemovesItsTables() {
        val store = Store(tmp.root)
        store.savePlace(place("a", role = Role.HIDDEN)); store.savePlace(place("b"))
        store.save(table(day("2026-03-24"), placeId = "b"))
        store.deletePlace("b")
        val reloaded = Store(tmp.root)
        assertEquals(listOf("a" to Role.MAIN), reloaded.places().map { it.id to it.role })
        assertEquals(0, reloaded.timetables("b").size)
    }

    @Test fun twoPlacesSameMonthBothSurviveReload() {
        val store = Store(tmp.root)
        store.savePlace(place("a")); store.savePlace(place("b", role = Role.SECOND))
        store.save(table(day("2026-03-24"), placeId = "a"))
        store.save(table(day("2026-03-24"), placeId = "b"))
        val reloaded = Store(tmp.root)
        assertEquals(1, reloaded.timetables("a").size)
        assertEquals(1, reloaded.timetables("b").size)
    }

    @Test fun onlyOneMainAndOneSecond() {
        val store = Store(tmp.root)
        store.savePlace(place("a")); store.savePlace(place("b"))
        assertEquals(mapOf("a" to Role.HIDDEN, "b" to Role.MAIN), store.places().associate { it.id to it.role })
        store.savePlace(place("c", role = Role.SECOND)); store.savePlace(place("a", role = Role.SECOND))
        assertEquals(listOf("a"), store.places().filter { it.role == Role.SECOND }.map { it.id })
    }

    @Test fun sameRangeIsReplaced() {
        val store = Store(tmp.root)
        store.save(table(day("2026-03-24", asr = "15:00"), importedAt = 1))
        store.save(table(day("2026-03-24", asr = "16:00"), importedAt = 2))
        assertEquals(listOf(2L), store.timetables("p").map { it.importedAt })
        store.delete("p", "2026-03-24")
        assertEquals(0, store.timetables("p").size)
    }

    @Test fun corruptFileIsSkipped() {
        Store(tmp.root).save(table(day("2026-03-24")))
        File(tmp.root, "tables/p/bad.json").writeText("{ not json")
        assertEquals(1, Store(tmp.root).timetables("p").size)
    }
}
