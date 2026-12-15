package com.syedmsidsm.prayerreminder.core

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** The `.prtt` file that travels between phones and comes from the official download. */

const val OFFICIAL_ID = "bhatkal-official"
const val MAX_FILE_BYTES = 1_000_000

private const val KIND = "prayerreminder.timetable"
private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }

fun encode(table: Timetable): String = json.encodeToString(Timetable.serializer(), table)

/** Refuses anything that is not a whole, believable timetable. Version 1 files of the old app still open. */
fun decode(text: String): Result<Timetable> = runCatching {
    require(text.length <= MAX_FILE_BYTES) { "Too large" }
    val root = json.parseToJsonElement(text).jsonObject
    require(root["kind"]?.jsonPrimitive?.content == KIND) { "Not a timetable" }
    val table = when (root["schemaVersion"]?.jsonPrimitive?.int) {
        1 -> fromVersion1(root)
        2 -> json.decodeFromJsonElement(Timetable.serializer(), root)
        else -> error("Unknown version")
    }
    check(table)
    table
}

private fun check(table: Timetable) {
    require(table.days.size in 1..62) { "Wrong number of days" }
    require(table.placeId.isNotBlank() && table.placeName.isNotBlank() && table.placeName.length <= 80) { "No place" }
    ZoneId.of(table.timeZone)
    for (day in table.days) {
        LocalDate.parse(day.date)
        (day.times.values + day.jamaat.values).forEach(LocalTime::parse)
        day.extras["jumuah"]?.let(LocalTime::parse)
    }
    val wrong = validate(table).filter { it.reason == FlagReason.ORDER || it.reason == FlagReason.SAME_DATE }
    require(wrong.isEmpty()) { "Times out of order" }
}

private fun fromVersion1(root: JsonObject): Timetable {
    fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content
    val name = root.text("place")
    val month = root["hijriMonth"]?.jsonPrimitive?.int
    val year = root["hijriYear"]?.jsonPrimitive?.int
    val days = (root.getValue("days") as JsonArray).jsonArray.map { element ->
        val day = element.jsonObject
        val times = day.getValue("times").jsonObject
        val hijriDay = day["hijriDay"]?.jsonPrimitive?.int
        Day(
            date = day.text("date"),
            times = Prayer.entries.mapNotNull { p -> times[p.name.lowercase()]?.let { p to it.jsonPrimitive.content } }.toMap(),
            hijri = if (hijriDay != null && month != null && year != null) HijriDate(hijriDay, month, year) else null
        )
    }
    // The old app only ever shared Bhatkal's times; they stay the user's own, never "official".
    return Timetable(placeId = "mine-v1-${name.lowercase()}", placeName = name, timeZone = "Asia/Kolkata", importedAt = 0, days = days)
}

enum class Replace { YES, NO, OFFER }

/** [existing] is what is saved for the same place and first date, if anything. */
fun shouldReplace(existing: Timetable?, incoming: Timetable): Replace = when {
    existing == null -> Replace.YES
    incoming.revision < existing.revision -> Replace.NO
    // Between equal revisions an official file is the same file; of the user's own, the newest wins.
    incoming.revision == existing.revision -> if (incoming.placeId == OFFICIAL_ID) Replace.NO else Replace.YES
    existing.edited -> Replace.OFFER
    else -> Replace.YES
}
