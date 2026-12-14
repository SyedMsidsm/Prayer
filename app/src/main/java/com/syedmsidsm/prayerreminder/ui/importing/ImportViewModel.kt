package com.syedmsidsm.prayerreminder.ui.importing

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.syedmsidsm.prayerreminder.SaffApp
import com.syedmsidsm.prayerreminder.core.Day
import com.syedmsidsm.prayerreminder.core.Flag
import com.syedmsidsm.prayerreminder.core.Place
import com.syedmsidsm.prayerreminder.core.Role
import com.syedmsidsm.prayerreminder.core.Source
import com.syedmsidsm.prayerreminder.core.Timetable
import com.syedmsidsm.prayerreminder.core.validate
import com.syedmsidsm.prayerreminder.scan.ColumnRole
import com.syedmsidsm.prayerreminder.scan.OcrEngine
import com.syedmsidsm.prayerreminder.scan.ScanTable
import com.syedmsidsm.prayerreminder.scan.buildDays
import com.syedmsidsm.prayerreminder.scan.guessFirstDate
import com.syedmsidsm.prayerreminder.scan.guessPlace
import com.syedmsidsm.prayerreminder.scan.merge
import com.syedmsidsm.prayerreminder.scan.readTable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import com.syedmsidsm.prayerreminder.core.MAX_FILE_BYTES
import com.syedmsidsm.prayerreminder.core.OFFICIAL_ID
import com.syedmsidsm.prayerreminder.core.Replace
import com.syedmsidsm.prayerreminder.core.decode
import com.syedmsidsm.prayerreminder.core.shouldReplace
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

enum class Step { CLOSED, READING, UNREADABLE, COLUMNS, DETAILS, REVIEW, FILE }

/** One timetable on its way in, from pictures or typed. Survives turning the phone. */
class ImportViewModel(app: Application) : AndroidViewModel(app) {
    private val store = (app as SaffApp).store

    var step by mutableStateOf(Step.CLOSED)
    var table by mutableStateOf<ScanTable?>(null)       // null while typing one in
        private set
    var roles by mutableStateOf<List<ColumnRole>>(emptyList())
    var unreadable by mutableStateOf(0)                 // which picture, from 1
        private set
    var name by mutableStateOf("")
    var zone by mutableStateOf(ZoneId.systemDefault().id)
    var firstDate by mutableStateOf(LocalDate.now())
    var dayCount by mutableStateOf(30)                  // typing only
    var role by mutableStateOf(Role.MAIN)
    var days by mutableStateOf<List<Day>>(emptyList())
        private set
    var incoming by mutableStateOf<Timetable?>(null)    // from a .prtt file; null = not one of ours
        private set
    private var pictureFlags = emptyList<Flag>()
    private var job: Job? = null

    fun read(uris: List<Uri>) {
        if (uris.isEmpty()) return
        reset()
        step = Step.READING
        job = viewModelScope.launch {
            val parts = uris.mapIndexed { i, uri ->
                val part = try {
                    readTable(OcrEngine.read(getApplication(), uri))
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("Import", "Cannot read picture", e)
                    null
                }
                part ?: run {
                    unreadable = i + 1
                    step = Step.UNREADABLE
                    return@launch
                }
            }
            val (merged, flags) = merge(parts)
            pictureFlags = flags
            table = merged
            roles = merged.columns.map { it.guess ?: ColumnRole.IGNORE }
            name = guessPlace(merged.banner)
            firstDate = guessFirstDate(merged, LocalDate.now())
            step = Step.COLUMNS
        }
    }

    /** A timetable someone sent. Nothing is saved until the person says so. */
    fun openFile(uri: Uri) {
        reset()
        step = Step.READING
        job = viewModelScope.launch {
            val read = withContext(Dispatchers.IO) {
                runCatching {
                    getApplication<Application>().contentResolver.openInputStream(uri)!!.use { input ->
                        // One byte past the limit is enough to know it is too big.
                        decode(String(input.readUpTo(MAX_FILE_BYTES + 1))).getOrThrow()
                    }
                }.onFailure { Log.w("Import", "Not a timetable file", it) }.getOrNull()
            }
            incoming = read
            if (read != null) {
                name = read.placeName
                zone = read.timeZone
                role = Role.SECOND.takeIf { store.places().any { p -> p.role == Role.MAIN } } ?: Role.MAIN
            }
            step = Step.FILE
        }
    }

    private fun InputStream.readUpTo(limit: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (out.size() < limit) {
            val n = read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    }

    /** The place a received file belongs to, if it is already here. */
    fun placeFor(table: Timetable): Place? =
        if (table.placeId == OFFICIAL_ID) store.places().firstOrNull { it.id == OFFICIAL_ID }
        else store.places().firstOrNull { it.source == Source.MINE && (it.id == table.placeId || it.name.equals(table.placeName, true)) }

    /** False when what is saved is the same or newer. */
    fun wouldAdd(table: Timetable): Boolean {
        val id = placeFor(table)?.id ?: return true
        val first = table.days.minOf { it.date }
        val existing = store.timetables(id).firstOrNull { t -> t.days.minOf { it.date } == first }
        // shortcut: a user-edited month is simply kept; nothing in the app edits saved months yet.
        return shouldReplace(existing, table.copy(placeId = id)) == Replace.YES
    }

    fun saveFile() {
        val table = incoming ?: return close()
        val now = System.currentTimeMillis()
        val old = placeFor(table)
        val place = old ?: Place(
            table.placeId.takeIf { it != OFFICIAL_ID } ?: OFFICIAL_ID, table.placeName, table.timeZone,
            if (table.placeId == OFFICIAL_ID) Source.OFFICIAL else Source.MINE, role
        )
        store.save(table.copy(placeId = place.id, importedAt = now))
        if (old == null) store.savePlace(place)
        close()
    }

    fun typeIn() {
        reset()
        firstDate = LocalDate.now().withDayOfMonth(1)
        dayCount = firstDate.lengthOfMonth()
        step = Step.DETAILS
    }

    fun close() = reset()

    private fun reset() {
        job?.cancel()
        step = Step.CLOSED
        table = null
        roles = emptyList()
        days = emptyList()
        pictureFlags = emptyList()
        incoming = null
        name = ""
        zone = ZoneId.systemDefault().id
        role = Role.MAIN
    }

    /** The user's own place of this name, so next month joins it. The official one is never touched. */
    private fun existing(): Place? =
        store.places().firstOrNull { it.source == Source.MINE && it.name.equals(name.trim(), ignoreCase = true) }

    fun review() {
        val scanned = table
        days = if (scanned != null) buildDays(scanned, roles, firstDate)
        else (0 until dayCount).map { Day(firstDate.plusDays(it.toLong()).toString(), emptyMap()) }
        step = Step.REVIEW
    }

    fun flags(): List<Flag> = pictureFlags + validate(draft("", 0))

    fun change(index: Int, day: Day) {
        days = days.toMutableList().also { it[index] = day }
    }

    private fun draft(placeId: String, importedAt: Long) =
        Timetable(placeId = placeId, placeName = name.trim(), timeZone = zone, importedAt = importedAt, days = days)

    fun save() {
        val old = existing()
        val now = System.currentTimeMillis()
        val place = (old ?: Place("mine-$now", name.trim(), zone, Source.MINE, role)).copy(zone = zone, role = role)
        store.save(draft(place.id, now))
        store.savePlace(place)
        close()
    }
}
