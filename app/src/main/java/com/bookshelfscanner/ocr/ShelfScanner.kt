package com.bookshelfscanner.ocr

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Orchestrates the shelf photo -> per-spine text pipeline: segment the shelf
 * into spine strips, OCR each strip, drop strips that yielded nothing usable.
 */
@Singleton
class ShelfScanner @Inject constructor(
    private val spineOcr: SpineOcr,
    @ApplicationContext private val context: Context
) {
    suspend fun scan(bitmap: Bitmap): List<String> {
        val debugDir = File(context.getExternalFilesDir(null), "debug").apply { mkdirs() }
        debugDir.listFiles()?.forEach { it.delete() }
        saveDebugBitmap(debugDir, "00_full.jpg", bitmap)

        // The camera screen crops each photo to the on-screen guide box, so the
        // photo we get here is already meant to be a single shelf row. Multi-row
        // auto-detection (ShelfRowDetector) added a slow/unreliable extra pass
        // for a case we no longer need to support - skip it.
        val rows = listOf(ShelfRowDetector.Row(0, bitmap.height))

        val texts = mutableListOf<String>()
        for ((rowIndex, row) in rows.withIndex()) {
            val rowHeight = row.bottom - row.top
            if (rowHeight <= 0) continue
            val rowBitmap = Bitmap.createBitmap(bitmap, 0, row.top, bitmap.width, rowHeight)
            saveDebugBitmap(debugDir, "row_%02d.jpg".format(rowIndex), rowBitmap)

            val rects = SpineSegmenter.segment(rowBitmap)
            for ((spineIndex, rect) in rects.withIndex()) {
                val safeWidth = rect.width.coerceAtMost(rowBitmap.width - rect.x)
                val safeHeight = rect.height.coerceAtMost(rowBitmap.height - rect.y)
                if (safeWidth <= 0 || safeHeight <= 0) continue
                val crop = Bitmap.createBitmap(rowBitmap, rect.x, rect.y, safeWidth, safeHeight)
                saveDebugBitmap(
                    debugDir,
                    "row%02d_spine%02d_x%d_w%d.jpg".format(rowIndex, spineIndex, rect.x, rect.width),
                    crop
                )
                val text = spineOcr.recognizeSpine(crop)
                Log.d("ShelfScanner", "row[$rowIndex] spine[$spineIndex] x=${rect.x} w=${rect.width} -> \"$text\"")
                if (text.isNotBlank() && text.length >= 3) {
                    texts.add(text)
                }
            }
        }
        return texts
    }

    private fun saveDebugBitmap(dir: File, name: String, bitmap: Bitmap) {
        runCatching {
            FileOutputStream(File(dir, name)).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
            }
        }
    }
}
