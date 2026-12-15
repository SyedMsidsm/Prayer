package com.syedmsidsm.prayerreminder.i18n

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class TranslationsTest {
    private fun names(folder: String) =
        Regex("""<(string|plurals|string-array) name="([^"]+)"(?![^>]*translatable="false")""")
            .findAll(File("src/main/res/$folder/strings.xml").readText()).map { it.groupValues[2] }.toSet()

    @Test fun arabicAndUrduHaveEveryString() {
        for (folder in listOf("values-ar", "values-ur")) assertEquals(folder, emptySet<String>(), names("values") - names(folder))
    }
}
