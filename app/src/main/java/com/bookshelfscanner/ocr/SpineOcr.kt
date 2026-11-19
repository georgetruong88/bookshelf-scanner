package com.bookshelfscanner.ocr

import android.graphics.Bitmap
import android.graphics.Matrix
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * Runs ML Kit text recognition on a single spine crop. Book-spine text is
 * usually rotated 90 degrees (title running top-to-bottom or bottom-to-top),
 * occasionally horizontal on thick spines, so we try all three orientations
 * and keep whichever produced the most recognized text.
 */
@Singleton
class SpineOcr @Inject constructor() {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    suspend fun recognizeSpine(crop: Bitmap): String {
        val orientations = listOf(crop, rotate(crop, 90f), rotate(crop, -90f))
        var best = ""
        for (candidate in orientations) {
            val text = runCatching { recognizeText(candidate) }.getOrDefault("")
            if (text.length > best.length) best = text
        }
        return best.trim()
    }

    private suspend fun recognizeText(bitmap: Bitmap): String =
        suspendCancellableCoroutine { cont ->
            val image = InputImage.fromBitmap(bitmap, 0)
            recognizer.process(image)
                .addOnSuccessListener { visionText -> cont.resume(visionText.text) }
                .addOnFailureListener { cont.resume("") }
        }

    private fun rotate(bitmap: Bitmap, degrees: Float): Bitmap {
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}
