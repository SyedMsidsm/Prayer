package com.syedmsidsm.prayerreminder.scan

/** One table as read from one or more pictures: cells as printed, nothing converted yet. */
data class ScanTable(val columns: List<Column>, val rows: List<List<String>>, val banner: String)

private val TIME = Regex("""\d{1,2}[:.]\d{2}( ?[AP]\.?M\.?)?|\d{1,2} ?[AP]\.?M\.?""", RegexOption.IGNORE_CASE)
private val AM_PM = Regex("""[AP]\.?M\.?""", RegexOption.IGNORE_CASE)
private const val TIMES_IN_A_ROW = 3
private const val MIN_ROWS = 3

internal fun isTime(text: String) = TIME.matches(text)

/** Letters the reader mistakes for digits, fixed only when the result is clearly a time. */
private fun fixDigits(text: String): String {
    if (text.none(Char::isDigit)) return text
    val fixed = text.replace('O', '0').replace('o', '0').replace('l', '1').replace('I', '1').replace(';', ':')
    return if (isTime(fixed)) fixed else text
}

private fun join(a: OcrToken, b: OcrToken) =
    OcrToken("${a.text} ${b.text}", a.left, minOf(a.top, b.top), b.right, maxOf(a.bottom, b.bottom))

/** Words on the same printed line, top to bottom, each line left to right. */
private fun lines(tokens: List<OcrToken>, height: Int): List<List<OcrToken>> {
    val lines = mutableListOf<MutableList<OcrToken>>()
    for (token in tokens.sortedBy { it.centerY }) {
        val last = lines.lastOrNull()
        if (last != null && token.centerY - last.first().centerY < height * 0.6) last.add(token)
        else lines.add(mutableListOf(token))
    }
    return lines.map { line ->
        // "5:25" "AM" is one cell.
        line.sortedBy { it.left }.fold(mutableListOf<OcrToken>()) { out, token ->
            val previous = out.lastOrNull()
            if (previous != null && AM_PM.matches(token.text) && previous.text.all { it.isDigit() || it in ":." } &&
                token.left - previous.right < height
            ) out[out.lastIndex] = join(previous, token)
            else out.add(token)
            out
        }
    }
}

/**
 * Finds the table: rows are lines with several times, columns are the vertical strips their words
 * fall in, headers are the line just above. Null when too little reads as a timetable.
 */
fun readTable(tokens: List<OcrToken>): ScanTable? {
    if (tokens.isEmpty()) return null
    val height = tokens.map { it.height }.sorted()[tokens.size / 2].coerceAtLeast(1)
    val lines = lines(tokens.map { it.copy(text = fixDigits(it.text)) }, height)
    val anchors = lines.indices.filter { i -> lines[i].count { isTime(it.text) } >= TIMES_IN_A_ROW }
    if (anchors.size < MIN_ROWS) return null

    fun y(line: Int) = lines[line].first().centerY
    val gaps = anchors.zipWithNext { a, b -> y(b) - y(a) }.sorted()
    val pitch = gaps[gaps.size / 2]

    // A row is its line of times plus any wrapped text just below it.
    val rows = anchors.map { anchor ->
        lines.indices.filter { it == anchor || (it > anchor && it !in anchors && y(it) - y(anchor) < pitch * 0.6) }
            .flatMap { lines[it] }
    }

    val pad = (height * 0.35).toInt()
    val strips = mutableListOf<IntRange>()
    for (token in rows.flatten().sortedBy { it.left }) {
        val range = token.left - pad..token.right + pad
        val last = strips.lastOrNull()
        if (last != null && range.first <= last.last) strips[strips.lastIndex] = last.first..maxOf(last.last, range.last)
        else strips.add(range)
    }
    fun column(token: OcrToken) = strips.indexOfFirst { token.centerX in it }

    val cells = rows.map { row ->
        strips.indices.map { c -> row.filter { column(it) == c }.joinToString(" ") { it.text } }
    }

    // The header is the line just above the first row, and a second header line touching it.
    val first = anchors.first()
    var top = first
    if (first > 0 && y(first) - y(first - 1) < pitch * 1.4) {
        top = first - 1
        while (top > 0 && y(top) - y(top - 1) < height * 1.6) top--
    }
    // "Is. Date" is one label: join touching words, then give each label to the column it covers most.
    val labels = (top until first).flatMap { line ->
        lines[line].fold(mutableListOf<OcrToken>()) { out, word ->
            val previous = out.lastOrNull()
            if (previous != null && word.left - previous.right < height * 0.8) out[out.lastIndex] = join(previous, word)
            else out.add(word)
            out
        }
    }
    fun overlap(label: OcrToken, strip: IntRange) = minOf(label.right, strip.last) - maxOf(label.left, strip.first)
    val placed = labels.groupBy { label -> strips.indices.maxBy { overlap(label, strips[it]) } }
    val headers = strips.indices.map { c ->
        placed[c].orEmpty().filter { overlap(it, strips[c]) > 0 }.joinToString(" ") { it.text }
    }
    val banner = (0 until top).flatMap { lines[it] }.joinToString(" ") { it.text }

    return ScanTable(guessColumns(headers, cells), cells, banner)
}
