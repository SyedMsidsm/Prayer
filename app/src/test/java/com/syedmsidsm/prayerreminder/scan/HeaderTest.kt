package com.syedmsidsm.prayerreminder.scan

import org.junit.Assert.assertEquals
import org.junit.Test

class HeaderTest {
    @Test fun digitsReadForLetters() {
        val columns = guessColumns(listOf("1SHA", "5EHRI"), listOf(listOf("07:12", "05:07")))
        assertEquals(listOf(ColumnRole.ISHA, ColumnRole.SEHRI), columns.map { it.guess })
    }
}
