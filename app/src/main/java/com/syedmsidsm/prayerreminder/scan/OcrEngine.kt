package com.syedmsidsm.prayerreminder.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Turns a picture into words with their places on the page. Runs on the phone, no network. */
object OcrEngine {
    private const val MAX_SIDE = 4000

    suspend fun read(context: Context, uri: Uri): List<OcrToken> =
        withContext(Dispatchers.IO) { recognise(prepare(load(context, uri))) }

    suspend fun recognise(bitmap: Bitmap): List<OcrToken> = suspendCancellableCoroutine { done ->
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
            .process(InputImage.fromBitmap(bitmap, 0))
            .addOnSuccessListener { text ->
                done.resume(text.textBlocks.flatMap { it.lines }.flatMap { it.elements }.mapNotNull { word ->
                    word.boundingBox?.let { OcrToken(word.text, it.left, it.top, it.right, it.bottom) }
                })
            }
            .addOnFailureListener { done.resumeWithException(it) }
    }

    /** Small screenshots read much better at twice the size. */
    fun prepare(bitmap: Bitmap): Bitmap =
        if (minOf(bitmap.width, bitmap.height) >= 1000) bitmap
        else Bitmap.createScaledBitmap(bitmap, bitmap.width * 2, bitmap.height * 2, true)

    private fun load(context: Context, uri: Uri): Bitmap {
        // ImageDecoder turns camera photos the right way up by itself.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val side = maxOf(info.size.width, info.size.height)
                if (side > MAX_SIDE) {
                    decoder.setTargetSize(info.size.width * MAX_SIDE / side, info.size.height * MAX_SIDE / side)
                }
            }
        }
        // shortcut: on Android 8 a sideways camera photo is not turned; screenshots are unaffected.
        return context.contentResolver.openInputStream(uri)?.use(BitmapFactory::decodeStream)
            ?: throw IOException("Cannot open the picture")
    }
}
