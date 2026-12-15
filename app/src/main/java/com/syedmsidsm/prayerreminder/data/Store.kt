package com.syedmsidsm.prayerreminder.data

import com.syedmsidsm.prayerreminder.core.Place
import com.syedmsidsm.prayerreminder.core.Role
import com.syedmsidsm.prayerreminder.core.Timetable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }
private val places = ListSerializer(Place.serializer())

fun decodeTimetable(text: String): Timetable = json.decodeFromString(Timetable.serializer(), text)

data class Stored(val places: List<Place>, val tables: List<Timetable>, val settings: Settings = Settings()) {
    val main get() = places.firstOrNull { it.role == Role.MAIN }
    val second get() = places.firstOrNull { it.role == Role.SECOND }
    fun tables(placeId: String) = tables.filter { it.placeId == placeId }
}

/** Places and timetables as JSON files under [dir]. One file per place and first date. */
class Store(private val dir: File) {
    private val placesFile = File(dir, "places.json")
    private val tablesDir = File(dir, "tables")
    private val settingsFile = File(dir, "settings.json")

    private val _state = MutableStateFlow(load())
    val state: StateFlow<Stored> = _state

    fun places() = state.value.places
    fun timetables(placeId: String) = state.value.tables(placeId)

    @Synchronized
    fun saveSettings(change: (Settings) -> Settings) {
        write(settingsFile, json.encodeToString(Settings.serializer(), change(state.value.settings)))
        _state.value = load()
    }

    @Synchronized
    fun savePlace(place: Place) {
        // Exactly one main and at most one second: whoever held the role steps back.
        val others = places().filter { it.id != place.id }.map {
            if (it.role == place.role && place.role != Role.HIDDEN) it.copy(role = Role.HIDDEN) else it
        }
        write(placesFile, json.encodeToString(places, others + place))
        _state.value = load()
    }

    /** Removes a place and its timetables. If it was the one in use, another takes over. */
    @Synchronized
    fun deletePlace(placeId: String) {
        val (gone, left) = places().partition { it.id == placeId }
        val next = if (gone.any { it.role == Role.MAIN }) left.firstOrNull() else null
        write(placesFile, json.encodeToString(places, left.map { if (it.id == next?.id) it.copy(role = Role.MAIN) else it }))
        _state.value.tables(placeId).forEach { delete(placeId, it.days.minOf { day -> day.date }) }
        _state.value = load()
    }

    @Synchronized
    fun save(table: Timetable) {
        val first = table.days.minOf { it.date }
        write(file(table.placeId, first), json.encodeToString(Timetable.serializer(), table))
        _state.value = load()
    }

    @Synchronized
    fun delete(placeId: String, firstDate: String) {
        file(placeId, firstDate).delete()
        _state.value = load()
    }

    private fun file(placeId: String, firstDate: String): File {
        fun safe(s: String) = s.replace(Regex("[^A-Za-z0-9_-]"), "_")
        return File(tablesDir, "${safe(placeId)}/${safe(firstDate)}.json")
    }

    // Write beside, then rename, so a killed process never leaves half a file.
    private fun write(target: File, text: String) {
        target.parentFile?.mkdirs()
        val temp = File(target.path + ".tmp")
        temp.writeText(text)
        if (!temp.renameTo(target)) {
            target.delete()
            check(temp.renameTo(target)) { "Could not save ${target.name}" }
        }
    }

    private fun load(): Stored {
        val saved = runCatching { json.decodeFromString(places, placesFile.readText()) }.getOrDefault(emptyList())
        val tables = tablesDir.walkTopDown().filter { it.isFile && it.extension == "json" }
            .mapNotNull { runCatching { decodeTimetable(it.readText()) }.getOrNull() }
            .filter { it.days.isNotEmpty() }
            .toList()
        val settings = runCatching { json.decodeFromString(Settings.serializer(), settingsFile.readText()) }
            .getOrDefault(Settings())
        return Stored(saved, tables, settings)
    }
}
