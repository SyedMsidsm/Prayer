package com.syedmsidsm.prayerreminder.sync

import com.syedmsidsm.prayerreminder.core.MAX_FILE_BYTES
import com.syedmsidsm.prayerreminder.core.OFFICIAL_ID
import com.syedmsidsm.prayerreminder.core.Replace
import com.syedmsidsm.prayerreminder.core.Role
import com.syedmsidsm.prayerreminder.core.decode
import com.syedmsidsm.prayerreminder.core.shouldReplace
import com.syedmsidsm.prayerreminder.data.Store
import com.syedmsidsm.prayerreminder.data.Stored
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.net.URL
import java.time.LocalTime
import javax.net.ssl.HttpsURLConnection

/** The official months and the latest app version, published as plain files in a public repository. */
const val SOURCE = "https://raw.githubusercontent.com/SyedMsidsm/saff-timetables/main/"

@Serializable
data class IndexTable(val file: String, val firstDate: String, val lastDate: String, val revision: Int = 1)

@Serializable
data class IndexPlace(val id: String, val tables: List<IndexTable> = emptyList())

@Serializable
data class AppInfo(val versionCode: Int, val url: String, val urgent: Boolean = false)

@Serializable
data class Index(val places: List<IndexPlace> = emptyList(), val app: AppInfo? = null)

/** What the last look at the index said, kept so prompts work without a connection. */
@Serializable
data class Updates(val app: AppInfo? = null, val months: List<IndexTable> = emptyList(), val lastQuiet: String = "")

private val json = Json { ignoreUnknownKeys = true }
private val SAFE_PATH = Regex("[A-Za-z0-9_-]+(/[A-Za-z0-9_-]+)*\\.prtt")

fun download(path: String): String {
    val connection = URL(SOURCE + path).openConnection() as HttpsURLConnection
    connection.connectTimeout = 15_000
    connection.readTimeout = 15_000
    try {
        check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        connection.inputStream.use { stream ->
            while (true) {
                val read = stream.read(buffer)
                if (read < 0) break
                out.write(buffer, 0, read)
                require(out.size() <= MAX_FILE_BYTES) { "Too large" }
            }
        }
        return out.toString("UTF-8")
    } finally {
        connection.disconnect()
    }
}

fun usesOfficial(stored: Stored) = stored.places.any { it.id == OFFICIAL_ID && it.role != Role.HIDDEN }

/** Published months, not yet over, that this phone lacks or holds in an older revision. */
fun missingMonths(stored: Stored, today: String): List<IndexTable> {
    val have = stored.tables(OFFICIAL_ID).associateBy { table -> table.days.minOf { it.date } }
    return stored.settings.updates.months.filter { entry ->
        val mine = have[entry.firstDate]
        // A month the user corrected by hand is left as they made it.
        entry.lastDate >= today && (mine == null || (!mine.edited && mine.revision < entry.revision))
    }
}

/** Reads the index and, with [months], saves the official months the phone lacks. Returns how many. */
fun sync(store: Store, today: String, months: Boolean, fetch: (String) -> String = ::download): Int {
    val index = json.decodeFromString<Index>(fetch("index.json"))
    val published = index.places.firstOrNull { it.id == OFFICIAL_ID }?.tables.orEmpty()
    store.saveSettings { it.copy(updates = it.updates.copy(app = index.app, months = published)) }
    if (!months) return 0
    var saved = 0
    for (entry in missingMonths(store.state.value, today)) {
        // One bad file must not stop the others.
        runCatching {
            require(SAFE_PATH.matches(entry.file)) { "Bad path" }
            val table = decode(fetch(entry.file)).getOrThrow()
            require(table.placeId == OFFICIAL_ID && table.days.minOf { it.date } == entry.firstDate) { "Wrong file" }
            val existing = store.timetables(OFFICIAL_ID).firstOrNull { it.days.minOf { day -> day.date } == entry.firstDate }
            if (shouldReplace(existing, table) == Replace.YES) {
                store.save(table)
                saved++
            }
        }
    }
    return saved
}

/** Something the user should act on. [month] is always urgent; the app's urgency comes from the index. */
data class Prompt(val month: Boolean, val app: AppInfo?) {
    val urgent get() = month || app?.urgent == true
}

fun prompt(stored: Stored, versionCode: Long, today: String): Prompt? {
    val month = usesOfficial(stored) && missingMonths(stored, today).isNotEmpty()
    val app = stored.settings.updates.app?.takeIf { it.versionCode > versionCode && it.url.startsWith("https://") }
    return if (month || app != null) Prompt(month, app) else null
}

enum class Nudge { NONE, URGENT, QUIET }

/** Urgent: every run between Fajr and Isha. Otherwise one quiet note a day, after Dhuhr. */
fun nudge(prompt: Prompt?, now: LocalTime, fajr: LocalTime, dhuhr: LocalTime, isha: LocalTime, quietDone: Boolean) = when {
    prompt == null || now >= isha -> Nudge.NONE
    prompt.urgent -> if (now >= fajr) Nudge.URGENT else Nudge.NONE
    !quietDone && now >= dhuhr -> Nudge.QUIET
    else -> Nudge.NONE
}
