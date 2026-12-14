package com.syedmsidsm.prayerreminder.scan

import com.syedmsidsm.prayerreminder.core.Day
import com.syedmsidsm.prayerreminder.core.FlagReason
import com.syedmsidsm.prayerreminder.core.Timetable
import com.syedmsidsm.prayerreminder.core.validate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** Real ML Kit output (see DumpOcrTest) against times typed by hand from the same pictures. */
class ScanGoldenTest {
    private val root = if (File("src/test").exists()) File("..") else File(".")

    private fun tokens(name: String) =
        File(root, "app/src/test/resources/ocr/$name.tsv").readLines().map { line ->
            val (l, t, r, b, text) = line.split('\t')
            OcrToken(text, l.toInt(), t.toInt(), r.toInt(), b.toInt())
        }

    private fun expected(path: String): List<Pair<String, Map<String, String>>> =
        Json.parseToJsonElement(File(root, "test-fixtures/$path").readText()).jsonObject.getValue("days").jsonArray.map { d ->
            d.jsonObject.getValue("date").jsonPrimitive.content to
                d.jsonObject.getValue("times").jsonObject.mapValues { it.value.jsonPrimitive.content }
        }

    private fun read(vararg names: String): Pair<ScanTable, List<Day>> {
        val (table, flags) = merge(names.map { readTable(tokens(it))!! })
        assertEquals(emptyList<Any>(), flags)
        val roles = table.columns.map { it.guess ?: ColumnRole.IGNORE }
        return table to buildDays(table, roles, guessFirstDate(table, LocalDate.of(2027, 1, 5)))
    }

    /** [unread] cells the phone's reader gets wrong must be left blank and flagged, never guessed. */
    private fun assertDays(path: String, days: List<Day>, unread: Map<String, String> = emptyMap()) {
        val want = expected(path).map { (date, cells) -> date to cells - setOfNotNull(unread[date]) }
        assertEquals(want.map { it.first }, days.map { it.date })
        for ((day, cells) in days.zip(want)) {
            assertEquals(day.date, cells.second, day.times.map { it.key.name.lowercase() to it.value }.toMap())
        }
        val timetable = Timetable(placeId = "p", placeName = "p", timeZone = "Asia/Kolkata", importedAt = 0, days = days)
        assertEquals(unread.keys.toList(), validate(timetable).map { it.date })
        for (flag in validate(timetable)) {
            assertEquals(FlagReason.MISSING, flag.reason)
            assertEquals(expected(path).toMap().getValue(flag.date)[unread[flag.date]], flag.suggestion)
        }
    }

    @Test fun sharjahThreeScreenshotsInAnyOrder() {
        val (table, days) = read("sharjah-dec-2023-part3", "sharjah-dec-2023-part1", "sharjah-dec-2023-part2")
        assertDays("saff/sharjah-dec-2023.expected.json", days)
        assertEquals("Sharjah", guessPlace(table.banner))
        assertEquals(5 to 17, days.first().hijri!!.month to days.first().hijri!!.day)
        assertEquals(6, days.last().hijri!!.month)
    }

    @Test fun dubaiTwoScreenshotsNeedTheYearFromToday() {
        val (table, days) = read("dubai-jan-part1", "dubai-jan-part2")
        assertDays("saff/dubai-jan.expected.json", days)
        assertEquals("Dubai", guessPlace(table.banner))
    }

    @Test fun aJanuarySheetReadInDecemberMeansNextJanuary() {
        val table = readTable(tokens("dubai-jan-part1"))!!
        assertEquals(LocalDate.of(2027, 1, 1), guessFirstDate(table, LocalDate.of(2026, 12, 14)))
        assertEquals(LocalDate.of(2027, 1, 1), guessFirstDate(table, LocalDate.of(2027, 2, 14)))
    }

    @Test fun bhatkalRajab() {
        val (table, days) = read("bhatkal-rajab-1448")
        assertDays("saff/bhatkal-rajab-1448.expected.json", days, mapOf("2026-12-19" to "asr"))
        assertEquals("Bhatkal", guessPlace(table.banner))
        assertEquals(1 to 7, days.first().hijri!!.day to days.first().hijri!!.month)
    }

    @Test fun bhatkalShawwal() {
        val (_, days) = read("bhatkal-timetable-shawwal-1447")
        assertDays("bhatkal-shawwal-1447.expected.json", days)
        val hijri = Json.parseToJsonElement(File(root, "test-fixtures/bhatkal-shawwal-1447.expected.json").readText())
            .jsonObject.getValue("days").jsonArray.map { it.jsonObject.getValue("hijriDay").jsonPrimitive.int }
        // Every Hijri day the reader did pick up is the printed one.
        days.forEachIndexed { i, day -> day.hijri?.let { assertEquals(day.date, hijri[i], it.day) } }
    }

    @Test fun picturesThatDisagreeAreFlagged() {
        val part = readTable(tokens("dubai-jan-part1"))!!
        val changed = part.copy(rows = part.rows.mapIndexed { i, row -> if (i == 2) row.dropLast(1) + "7:19" else row })
        assertEquals(listOf(FlagReason.PICTURES_DISAGREE), merge(listOf(part, changed)).second.map { it.reason })
    }

    @Test fun aSheetInEasternArabicDigitsIsNotGuessedAt() {
        val garbage = (0 until 40).map { OcrToken("٥:١٨", (it % 6) * 100, (it / 6) * 40, (it % 6) * 100 + 60, (it / 6) * 40 + 25) }
        assertNull(readTable(garbage))
        assertNull(readTable(emptyList()))
    }
}
