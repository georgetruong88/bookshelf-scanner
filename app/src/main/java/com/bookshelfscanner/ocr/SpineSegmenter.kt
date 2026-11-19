package com.bookshelfscanner.ocr

import android.graphics.Bitmap
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.max
import kotlin.math.sqrt

/**
 * Splits a photo of one shelf row into candidate book-spine strips.
 *
 * Heuristic: gaps/edges between spines show up as strong vertical gradients
 * (color/shadow discontinuities), so we project a vertical Sobel filter onto
 * columns and treat local-maxima peaks in that column-energy profile as spine
 * boundaries. Works best on a photo framed to a single shelf level, evenly
 * lit, with spines packed upright. Tightly wedged or heavily slanted spines
 * will under/over-segment and are the main thing to tune if results are off.
 */
object SpineSegmenter {

    data class SpineRect(val x: Int, val y: Int, val width: Int, val height: Int)

    fun segment(bitmap: Bitmap): List<SpineRect> {
        val src = Mat()
        Utils.bitmapToMat(bitmap, src)
        val gray = Mat()
        Imgproc.cvtColor(src, gray, Imgproc.COLOR_RGBA2GRAY)
        Imgproc.GaussianBlur(gray, gray, Size(5.0, 5.0), 0.0)

        val sobel = Mat()
        Imgproc.Sobel(gray, sobel, CvType.CV_32F, 1, 0, 3)
        Core.convertScaleAbs(sobel, sobel)

        val width = sobel.cols()
        val height = sobel.rows()
        val columnEnergy = DoubleArray(width)
        for (x in 0 until width) {
            columnEnergy[x] = Core.sumElems(sobel.col(x)).`val`[0]
        }

        src.release(); gray.release(); sobel.release()

        val smoothed = movingAverage(columnEnergy, windowSize = max(5, width / 200))
        val mean = smoothed.average()
        val variance = smoothed.sumOf { (it - mean) * (it - mean) } / smoothed.size
        val threshold = mean + 0.5 * sqrt(variance)

        val minSpacing = max(10, (width * 0.02).toInt())
        val boundaries = mutableListOf(0)
        var lastPeak = -minSpacing
        for (x in 1 until width - 1) {
            if (smoothed[x] > threshold &&
                smoothed[x] >= smoothed[x - 1] &&
                smoothed[x] >= smoothed[x + 1] &&
                x - lastPeak >= minSpacing
            ) {
                boundaries.add(x)
                lastPeak = x
            }
        }
        boundaries.add(width)

        val minSpineWidth = max(12, (width * 0.015).toInt())
        val maxSpineWidth = (width * 0.35).toInt()

        val rects = mutableListOf<SpineRect>()
        for (i in 0 until boundaries.size - 1) {
            val x0 = boundaries[i]
            val x1 = boundaries[i + 1]
            val w = x1 - x0
            if (w in minSpineWidth..maxSpineWidth) {
                rects.add(SpineRect(x0, 0, w, height))
            }
        }
        return rects
    }

    private fun movingAverage(data: DoubleArray, windowSize: Int): DoubleArray {
        if (windowSize <= 1) return data
        val result = DoubleArray(data.size)
        var runningSum = 0.0
        for (i in data.indices) {
            runningSum += data[i]
            if (i >= windowSize) runningSum -= data[i - windowSize]
            val count = if (i >= windowSize) windowSize else i + 1
            result[i] = runningSum / count
        }
        return result
    }
}
