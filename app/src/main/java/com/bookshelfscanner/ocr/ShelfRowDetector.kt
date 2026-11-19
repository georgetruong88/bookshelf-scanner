package com.bookshelfscanner.ocr

import android.graphics.Bitmap
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.core.MatOfInt4
import org.opencv.imgproc.Imgproc
import kotlin.math.abs
import kotlin.math.atan2

/**
 * Splits a full bookcase photo (multiple shelves stacked vertically) into
 * one horizontal band per shelf row, so spine segmentation only ever looks
 * within a single shelf at a time instead of slicing through all of them.
 *
 * Detects shelf boards as long, near-horizontal lines via Hough transform.
 * Works on frontal-ish shots with visible shelf boards; heavy perspective
 * tilt or shelves without visible boards (open cubes stacked flush) will
 * under-detect and fall back to treating the photo as one row.
 */
object ShelfRowDetector {

    data class Row(val top: Int, val bottom: Int)

    fun detectRows(bitmap: Bitmap): List<Row> {
        val src = Mat()
        Utils.bitmapToMat(bitmap, src)
        val gray = Mat()
        Imgproc.cvtColor(src, gray, Imgproc.COLOR_RGBA2GRAY)
        Imgproc.GaussianBlur(gray, gray, org.opencv.core.Size(5.0, 5.0), 0.0)

        val edges = Mat()
        Imgproc.Canny(gray, edges, 50.0, 150.0)

        val width = bitmap.width
        val height = bitmap.height

        val lines = MatOfInt4()
        Imgproc.HoughLinesP(
            edges, lines,
            1.0, Math.PI / 180,
            (width * 0.25).toInt().coerceAtLeast(50),
            width * 0.45,
            width * 0.03
        )

        val boundaryYs = mutableListOf<Int>()
        val data = lines.toArray()
        var i = 0
        while (i + 3 < data.size) {
            val x1 = data[i]; val y1 = data[i + 1]; val x2 = data[i + 2]; val y2 = data[i + 3]
            i += 4
            val angleDeg = Math.toDegrees(atan2((y2 - y1).toDouble(), (x2 - x1).toDouble()))
            if (abs(angleDeg) <= 12.0) {
                boundaryYs.add((y1 + y2) / 2)
            }
        }

        src.release(); gray.release(); edges.release()

        if (boundaryYs.isEmpty()) return listOf(Row(0, height))

        boundaryYs.sort()
        val minGap = (height * 0.08).toInt().coerceAtLeast(20)
        val merged = mutableListOf<Int>()
        for (y in boundaryYs) {
            if (merged.isEmpty() || y - merged.last() >= minGap) {
                merged.add(y)
            }
        }

        val allBoundaries = (listOf(0) + merged + listOf(height)).distinct().sorted()
        val rows = mutableListOf<Row>()
        for (idx in 0 until allBoundaries.size - 1) {
            val top = allBoundaries[idx]
            val bottom = allBoundaries[idx + 1]
            if (bottom - top >= (height * 0.06).toInt().coerceAtLeast(30)) {
                rows.add(Row(top, bottom))
            }
        }
        return if (rows.isEmpty()) listOf(Row(0, height)) else rows
    }
}
