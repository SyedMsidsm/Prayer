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
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId

enum class Step { CLOSED, READING, UNREADABLE, COLUMNS, DETAILS, REVIEW }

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
