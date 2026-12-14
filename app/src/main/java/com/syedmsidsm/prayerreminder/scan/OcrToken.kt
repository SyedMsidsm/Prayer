package com.syedmsidsm.prayerreminder.scan

/** One word and its box, in picture pixels. */
data class OcrToken(val text: String, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val centerX get() = (left + right) / 2
    val centerY get() = (top + bottom) / 2
    val height get() = bottom - top
}
