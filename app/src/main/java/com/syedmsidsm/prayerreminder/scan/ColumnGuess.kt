package com.syedmsidsm.prayerreminder.scan

import com.syedmsidsm.prayerreminder.core.Prayer

enum class ColumnRole {
    DATE, DAY, HIJRI, FAJR, SUNRISE, DHUHR, ASR, MAGHRIB, ISHA, SEHRI, IFTAR, ZAWAL, ISHRAQ,
    JAMAAT_FAJR, JAMAAT_DHUHR, JAMAAT_ASR, JAMAAT_MAGHRIB, JAMAAT_ISHA, JUMUAH, IGNORE;

    val prayer: Prayer? get() = Prayer.entries.firstOrNull { it.name == name }
}

/** [confident] is true when the printed header named the column, not just its contents. */
data class Column(val header: String, val guess: ColumnRole?, val confident: Boolean)

private val ALIASES = mapOf(
    ColumnRole.DATE to listOf("date", "dates", "tarikh", "tareekh"),
    ColumnRole.DAY to listOf("day", "days"),
    ColumnRole.FAJR to listOf("fajr", "fajir", "fajar", "subh", "subah"),
    ColumnRole.SUNRISE to listOf("sunrise", "shurooq", "shuruq", "shorouk", "shurouq", "tulu"),
    ColumnRole.DHUHR to listOf("dhuhr", "zuhr", "zohar", "zuhar", "duhr", "zohr", "noon"),
    ColumnRole.ASR to listOf("asr", "asar", "asrr"),
    ColumnRole.MAGHRIB to listOf("maghrib", "magrib", "maghreb", "sunset"),
    ColumnRole.ISHA to listOf("isha", "ishaa", "esha"),
    ColumnRole.SEHRI to listOf("sehri", "sahri", "suhoor", "imsak"),
    ColumnRole.IFTAR to listOf("iftar"),
    ColumnRole.ZAWAL to listOf("zawal"),
    ColumnRole.ISHRAQ to listOf("ishraq"),
    ColumnRole.JUMUAH to listOf("jumuah", "jumma", "juma", "khutbah")
)
private val JAMAAT_WORDS = listOf("jamaat", "jamat", "iqamah", "iqama")
private val JAMAAT_AFTER = mapOf(
    ColumnRole.FAJR to ColumnRole.JAMAAT_FAJR, ColumnRole.DHUHR to ColumnRole.JAMAAT_DHUHR,
    ColumnRole.ASR to ColumnRole.JAMAAT_ASR, ColumnRole.MAGHRIB to ColumnRole.JAMAAT_MAGHRIB,
    ColumnRole.ISHA to ColumnRole.JAMAAT_ISHA
)
private val PRAYER_ORDER = listOf(
    ColumnRole.FAJR, ColumnRole.SUNRISE, ColumnRole.DHUHR, ColumnRole.ASR, ColumnRole.MAGHRIB, ColumnRole.ISHA
)

private val WEEKDAY = Regex("""(mon|tue|wed|thu|fri|sat|sun)[a-z]*""", RegexOption.IGNORE_CASE)
private val DAY_NUMBER = Regex("""([A-Za-z]{0,3} ?)?([1-9]|[12]\d|3[01])( [A-Za-z]{3,9})?""")

private fun List<String>.mostly(test: (String) -> Boolean): Boolean {
    val filled = filter { it.isNotBlank() }
    return filled.isNotEmpty() && filled.count(test) * 10 >= filled.size * 6
}

private fun distance(a: String, b: String): Int {
    var previous = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        val row = IntArray(b.length + 1)
        row[0] = i
        for (j in 1..b.length) {
            row[j] = minOf(row[j - 1] + 1, previous[j] + 1, previous[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
        }
        previous = row
    }
    return previous[b.length]
}

private fun fromHeader(raw: String): ColumnRole? {
    // The text reader often puts a digit where a letter is: "1SHA", "5EHRI".
    val header = raw.replace('1', 'i').replace('5', 's').replace('0', 'o')
    val joined = header.lowercase().filter { it in 'a'..'z' }
    if (listOf("islamic", "hijri", "isdate", "arabicdate").any { it in joined }) return ColumnRole.HIJRI
    val words = header.lowercase().split(' ', '.', '/', '-', '\'').map { w -> w.filter { it in 'a'..'z' } }
    fun named(aliases: List<String>) = (words + joined).any { word ->
        aliases.any { word == it || (it.length >= 4 && word.length >= 4 && distance(word, it) <= 1) }
    }
    // "ishraq" is one letter from "isha": exact names win over near misses.
    return ALIASES.entries.firstOrNull { (_, a) -> (words + joined).any { it in a } }?.key
        ?: ALIASES.entries.firstOrNull { named(it.value) }?.key
}

internal fun guessColumns(headers: List<String>, rows: List<List<String>>): List<Column> {
    val values = headers.indices.map { c -> rows.map { it.getOrElse(c) { "" }.trim() } }
    val isTimes = values.map { it.mostly(::isTime) }
    var previous: ColumnRole? = null

    val columns = headers.indices.map { c ->
        val cells = values[c]
        val jamaat = JAMAAT_WORDS.any { it in headers[c].lowercase() }
        val named = fromHeader(headers[c])
        val column = when {
            // "Zuhr Iqamah", or a bare "Iqamah" beside its prayer.
            jamaat -> Column(headers[c], JAMAAT_AFTER[named ?: previous], named != null)
            // A column headed "Day" that holds 1, 2, 3 is the date.
            named == ColumnRole.DAY && cells.mostly { DAY_NUMBER.matches(it) } -> Column(headers[c], ColumnRole.DATE, true)
            named != null -> Column(headers[c], named, true)
            cells.mostly { fullDate(it) != null } -> Column(headers[c], ColumnRole.DATE, false)
            cells.mostly { WEEKDAY.matches(it) } -> Column(headers[c], ColumnRole.DAY, false)
            cells.mostly { cell -> hijriMonthOf(cell) != null } -> Column(headers[c], ColumnRole.HIJRI, false)
            else -> Column(headers[c], null, false)
        }
        column.guess?.let { previous = it }
        column
    }.toMutableList()

    if (columns.none { it.guess == ColumnRole.DATE }) {
        val c = columns.indices.firstOrNull { columns[it].guess == null && values[it].mostly { v -> DAY_NUMBER.matches(v) } }
        if (c != null) columns[c] = columns[c].copy(guess = ColumnRole.DATE)
    }
    // Six unnamed time columns can only sensibly be the six in order; the user still confirms.
    val timeColumns = headers.indices.filter { isTimes[it] }
    if (timeColumns.size == PRAYER_ORDER.size && timeColumns.all { columns[it].guess == null }) {
        timeColumns.forEachIndexed { i, c -> columns[c] = columns[c].copy(guess = PRAYER_ORDER[i]) }
    }
    return columns
}
