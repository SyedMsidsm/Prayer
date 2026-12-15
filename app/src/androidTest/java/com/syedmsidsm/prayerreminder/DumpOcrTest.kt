package com.syedmsidsm.prayerreminder

import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.syedmsidsm.prayerreminder.scan.OcrEngine
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Not a check: writes what ML Kit reads in each fixture picture, for the JVM reader tests.
 * Run with `am instrument`, then pull files/ocr/ into app/src/test/resources/ocr/.
 */
@RunWith(AndroidJUnit4::class)
class DumpOcrTest {
    @Test fun dump() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val images = instrumentation.context.assets
        val out = File(instrumentation.targetContext.getExternalFilesDir(null), "ocr").apply { mkdirs() }
        for (folder in listOf("", "saff")) {
            for (name in images.list(folder).orEmpty().filter { it.substringAfterLast('.') in setOf("png", "jpg", "webp") }) {
                val path = if (folder.isEmpty()) name else "$folder/$name"
                val bitmap = images.open(path).use(BitmapFactory::decodeStream)
                val lines = OcrEngine.recognise(OcrEngine.prepare(bitmap))
                    .joinToString("\n") { "${it.left}\t${it.top}\t${it.right}\t${it.bottom}\t${it.text}" }
                File(out, name.substringBeforeLast('.') + ".tsv").writeText(lines)
            }
        }
    }
}
