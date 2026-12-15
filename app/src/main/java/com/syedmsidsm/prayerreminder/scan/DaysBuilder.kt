package com.syedmsidsm.prayerreminder.scan

import com.syedmsidsm.prayerreminder.core.Day
import com.syedmsidsm.prayerreminder.core.HijriDate
import com.syedmsidsm.prayerreminder.core.Prayer
import java.time.LocalDate
import java.time.LocalTime
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import java.time.temporal.ChronoUnit
import kotlin.math.abs

private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
// The reader sometimes loses the slashes: "18122023".
private val FULL_DATE = Regex("""(\d{1,2})[/.-](\d{1,2})[/.-](\d{2,4})|(\d{2})(\d{2})(20\d\d)""")

/** A day/month/year date, or null. */
internal fun fullDate(text: String): LocalDate? {
    val (d, m, y) = FULL_DATE.matchEntire(text.trim())?.groupValues?.drop(1)?.filter { it.isNotEmpty() } ?: return null
    return runCatching { LocalDate.of(y.toInt().let { if (it < 100) it + 2000 else it }, m.toInt(), d.toInt()) }.getOrNull()
}
private val TIME = Regex("""(\d{1,2})(?:[:.](\d{2}))? ?([AP])?\.?M?\.?""", RegexOption.IGNORE_CASE)

private fun monthIn(text: String): Int? {
    val words = text.lowercase().split(Regex("[^a-z]+"))
    return words.firstNotNullOfOrNull { word ->
        MONTHS.indexOfFirst { word.length >= 3 && word.startsWith(it) }.takeIf { it >= 0 }?.plus(1)
    }
}

/**
 * The 24-hour time printed in a cell. AM/PM is used when printed; otherwise the prayer says which
 * half of the day it is. Null when the cell is not a time: nothing is ever filled in.
 */
fun parseTime(cell: String, role: ColumnRole): LocalTime? {
    val match = TIME.matchEntire(cell.trim()) ?: return null
    val (h, m, half) = match.destructured
    if (m.isEmpty() && half.isEmpty()) return null
    var hour = h.toInt()
    val minute = m.ifEmpty { "0" }.toInt()
    if (hour > 23 || minute > 59) return null

    if (half.isNotEmpty()) {
        if (hour !in 1..12) return null
        hour = hour % 12 + if (half.equals("p", true)) 12 else 0
    } else {
        hour = when (role) {
            ColumnRole.FAJR, ColumnRole.SUNRISE, ColumnRole.SEHRI, ColumnRole.ISHRAQ, ColumnRole.JAMAAT_FAJR ->
                if (hour == 12) 0 else hour
            ColumnRole.DHUHR, ColumnRole.JAMAAT_DHUHR, ColumnRole.JUMUAH, ColumnRole.ZAWAL ->
                if (hour in 1..4) hour + 12 else hour
            // Isha printed as 12, 1 or 2 is after midnight.
            ColumnRole.ISHA, ColumnRole.JAMAAT_ISHA -> when {
                hour == 12 -> 0
                hour in 4..11 -> hour + 12
                else -> hour
            }
            else -> if (hour < 12) hour + 12 else hour
        }
    }
    return LocalTime.of(hour, minute)
}

private val HIJRI_NAMES = listOf(
    "muharram" to 1, "safar" to 2, "rabi" to 3, "jumada" to 5, "rajab" to 7, "shaban" to 8, "shabaan" to 8,
    "ramadan" to 9, "ramzan" to 9, "shawwal" to 10, "shawal" to 10, "qadah" to 11, "qidah" to 11, "hijjah" to 12, "hijja" to 12
)
/** The short markers the Bhatkal sheet prints beside its first day. */
private val HIJRI_MARKERS = mapOf("mh" to 1, "sf" to 2, "rj" to 7, "sb" to 8, "rm" to 9, "s" to 10, "sw" to 10)

internal fun hijriMonthOf(cell: String): Int? {
    val text = cell.lowercase().filter { it in 'a'..'z' }
    val month = HIJRI_NAMES.firstOrNull { it.first in text }?.second
        ?: return HIJRI_MARKERS[text.removeSuffix("i").removeSuffix("l")]
    val second = listOf("thani", "akhir", "akhar", "ii").any { it in text }
    return if ((month == 3 || month == 5) && second) month + 1 else month
}

/** "17 Jumada al-awwal 1445", "RJ 1" or a bare "2". */
private fun hijriDay(cell: String): Int? {
    // "RJ 1" is often read as "RJI" or "RJ l".
    val fixed = cell.replace(Regex("""(?<=^(RJ|SB|RM|SF|MH|S)) ?[Il]\b"""), " 1")
    return Regex("""(?<!\d)([1-9]|[12]\d|30)(?!\d)""").find(fixed)?.value?.toInt()
}

private fun hijriYearOf(date: LocalDate) = runCatching { HijrahDate.from(date).get(ChronoField.YEAR) }.getOrNull()

/** The date of the first row as far as the sheet tells it; the user confirms it. */
fun guessFirstDate(table: ScanTable, today: LocalDate): LocalDate {
    val cell = table.columns.indexOfFirst { it.guess == ColumnRole.DATE }
        .let { c -> table.rows.firstOrNull()?.getOrNull(c) }.orEmpty()
    fullDate(cell)?.let { return it }
    val month = monthIn(cell) ?: monthIn(table.banner) ?: today.monthValue
    val day = Regex("""\d{1,2}""").findAll(cell).lastOrNull()?.value?.toInt() ?: 1
    fun on(year: Int) = runCatching { LocalDate.of(year, month, day) }.getOrDefault(LocalDate.of(year, month, 1))
    Regex("""20\d\d""").find(table.banner)?.value?.toInt()?.let { return on(it) }
    // No year on the sheet: the nearest one, so a January sheet photographed in December is next month's.
    return (today.year - 1..today.year + 1).map(::on).minBy { abs(ChronoUnit.DAYS.between(today, it)) }
}

/** The town, when the sheet names it ("City: Sharjah", "DUBAI PRAYER TIMES"). Empty when unsure. */
fun guessPlace(banner: String): String {
    val found = Regex("""C\w*ty ?: ?([A-Za-z]+)""").find(banner)?.groupValues?.get(1)
        ?: Regex("""([A-Za-z]{3,}) (PRAYER|AZAN|SALAH|NAMAZ)""", RegexOption.IGNORE_CASE).find(banner)?.groupValues?.get(1)
            ?.takeUnless { it.lowercase() in setOf("monthly", "daily", "the") }
    return found?.lowercase()?.replaceFirstChar { it.uppercase() }.orEmpty()
}

/** One [Day] per row, using the roles the user confirmed. Unreadable cells are left out. */
fun buildDays(table: ScanTable, roles: List<ColumnRole>, firstDate: LocalDate): List<Day> {
    fun column(role: ColumnRole) = roles.indexOf(role)
    var previous: LocalDate? = null
    var hijriMonth: Int? = null
    var lastHijriDay = 0

    return table.rows.map { row ->
        fun cell(role: ColumnRole) = row.getOrNull(column(role))?.trim().orEmpty()

        val text = cell(ColumnRole.DATE)
        val full = fullDate(text)
        val number = Regex("""\d{1,2}""").findAll(text).lastOrNull()?.value?.toInt()?.takeIf { it in 1..31 }
        val before = previous
        val date = full ?: number?.let { day ->
            runCatching {
                val named = monthIn(text)
                when {
                    before == null -> (if (named == null) firstDate else firstDate.withMonth(named)).withDayOfMonth(day)
                    // A printed month wins; otherwise a smaller number means the next month began.
                    named != null -> LocalDate.of(before.year + if (named < before.monthValue) 1 else 0, named, day)
                    day < before.dayOfMonth -> before.plusMonths(1).withDayOfMonth(day)
                    else -> before.withDayOfMonth(day)
                }
            }.getOrNull()
        } ?: before?.plusDays(1) ?: firstDate
        previous = date

        val hijriText = cell(ColumnRole.HIJRI)
        val hijriNumber = hijriDay(hijriText)
        val namedMonth = hijriMonthOf(hijriText.filter { it.isLetter() })
        if (namedMonth != null) hijriMonth = namedMonth
        else if (hijriNumber != null && hijriNumber < lastHijriDay) hijriMonth = hijriMonth?.let { it % 12 + 1 }
        hijriNumber?.let { lastHijriDay = it }
        val year = Regex("""1[34]\d\d""").find(hijriText)?.value?.toInt() ?: hijriYearOf(date)
        val hijri = if (hijriNumber != null && hijriMonth != null && year != null) {
            HijriDate(hijriNumber, hijriMonth!!, year)
        } else null

        fun time(role: ColumnRole) = parseTime(cell(role), role)?.toString()
        Day(
            date = date.toString(),
            times = Prayer.entries.mapNotNull { p -> time(ColumnRole.valueOf(p.name))?.let { p to it } }.toMap(),
            hijri = hijri,
            jamaat = Prayer.entries.filter { it != Prayer.SUNRISE }
                .mapNotNull { p -> time(ColumnRole.valueOf("JAMAAT_${p.name}"))?.let { p to it } }.toMap(),
            extras = listOf(ColumnRole.SEHRI, ColumnRole.IFTAR, ColumnRole.ZAWAL, ColumnRole.ISHRAQ, ColumnRole.JUMUAH)
                .mapNotNull { role -> time(role)?.let { role.name.lowercase() to it } }.toMap()
        )
    }
}
