package com.syedmsidsm.prayerreminder.scan

import com.syedmsidsm.prayerreminder.core.Flag
import com.syedmsidsm.prayerreminder.core.FlagReason

/**
 * Joins screenshots of one long table. A row seen twice is kept once; if the two copies disagree
 * the first is kept and the user is told. Parts are given in any order.
 */
fun merge(parts: List<ScanTable>): Pair<ScanTable, List<Flag>> {
    // The part that still has its header says what the columns are.
    val base = parts.maxBy { part -> part.columns.count { it.confident } }
    val flags = mutableListOf<Flag>()
    val dateColumn = base.columns.indexOfFirst { it.guess == ColumnRole.DATE }
    val timeColumns = base.columns.indices.filter { c -> base.rows.count { isTime(it[c]) } * 2 > base.rows.size }
    fun key(row: List<String>) = row.getOrElse(dateColumn) { "" }.filter(Char::isLetterOrDigit).lowercase()

    val rows = mutableListOf<List<String>>()
    parts.forEachIndexed { number, part ->
        if (part.columns.size != base.columns.size) {
            flags += Flag("", null, "${number + 1}", null, FlagReason.PICTURE_MISMATCH)
            return@forEachIndexed
        }
        for (row in part.rows) {
            val k = key(row)
            val seen = if (k.isEmpty()) -1 else rows.indexOfFirst { key(it) == k }
            if (seen < 0) {
                rows += row
                continue
            }
            val old = rows[seen]
            if (timeColumns.any { old[it].isNotBlank() && row[it].isNotBlank() && old[it] != row[it] }) {
                flags += Flag(row[dateColumn], null, row.joinToString(" "), null, FlagReason.PICTURES_DISAGREE)
            }
            // A cell cut off at the edge of one picture is filled from the other.
            rows[seen] = old.mapIndexed { c, cell -> cell.ifBlank { row[c] } }
        }
    }

    // Plain day numbers or full dates say the order themselves, whatever order the pictures came in.
    val order = rows.map { row ->
        val cell = row.getOrElse(dateColumn) { "" }.trim()
        fullDate(cell)?.toEpochDay() ?: cell.toIntOrNull()?.toLong()
    }
    val sorted = if (parts.size > 1 && order.all { it != null }) rows.indices.sortedBy { order[it] }.map { rows[it] } else rows

    return ScanTable(base.columns, sorted, parts.joinToString(" ") { it.banner }.trim()) to flags
}
