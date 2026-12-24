package com.zolie.app.core.ui

import android.graphics.Bitmap
import coil.size.Size
import coil.transform.Transformation

object MediaFrame {
    const val MIN_RATIO = 0.8f
    const val MAX_RATIO = 1.91f
    const val FALLBACK_RATIO = 1f
    private const val BAR_ROW_DARK_SHARE = 0.97f
    private const val DARK_LUMA = 28
    private const val MIN_BAR_SHARE = 0.3f
    private const val MIN_BAND_SHARE = 0.15f

    fun rawRatio(width: Int?, height: Int?): Float? {
        val w = width ?: return null
        val h = height ?: return null
        if (w <= 0 || h <= 0) return null
        return w.toFloat() / h
    }

    fun frameRatio(raw: Float?): Float = (raw ?: FALLBACK_RATIO).coerceIn(MIN_RATIO, MAX_RATIO)

    fun needsLetterbox(raw: Float?): Boolean = raw != null && (raw < MIN_RATIO || raw > MAX_RATIO)

    /**
     * Given, per line, whether it is a near-black bar line, returns the start and end (exclusive) of the content band
     * to keep, or null when the image has no clear bars on both sides.
     */
    fun contentBand(barLines: BooleanArray): IntRange? {
        val total = barLines.size
        if (total == 0) return null
        var bestStart = -1
        var bestLength = 0
        var runStart = -1
        for (i in 0..total) {
            val content = i < total && !barLines[i]
            if (content && runStart < 0) runStart = i
            if (!content && runStart >= 0) {
                val length = i - runStart
                if (length > bestLength) {
                    bestLength = length
                    bestStart = runStart
                }
                runStart = -1
            }
        }
        if (bestStart < 0) return null
        val end = bestStart + bestLength
        val barsAbove = (0 until bestStart).count { barLines[it] }
        val barsBelow = (end until total).count { barLines[it] }
        if (barsAbove == 0 || barsBelow == 0) return null
        if ((barsAbove + barsBelow).toFloat() / total < MIN_BAR_SHARE) return null
        if (bestLength.toFloat() / total < MIN_BAND_SHARE) return null
        return bestStart until end
    }

    fun isDark(pixel: Int): Boolean {
        val r = (pixel shr 16) and 0xFF
        val g = (pixel shr 8) and 0xFF
        val b = pixel and 0xFF
        return (299 * r + 587 * g + 114 * b) / 1000 < DARK_LUMA
    }

    fun isBarLine(pixels: IntArray): Boolean {
        if (pixels.isEmpty()) return false
        val dark = pixels.count(::isDark)
        return dark.toFloat() / pixels.size >= BAR_ROW_DARK_SHARE
    }
}

class TrimBlackBarsTransformation : Transformation {
    override val cacheKey: String = "trim-black-bars-v1"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val rows = trimRows(input)
        return trimColumns(rows)
    }

    private fun trimRows(bitmap: Bitmap): Bitmap {
        val width = bitmap.width
        val line = IntArray(width)
        val bars = BooleanArray(bitmap.height) { y ->
            bitmap.getPixels(line, 0, width, 0, y, width, 1)
            MediaFrame.isBarLine(line)
        }
        val band = MediaFrame.contentBand(bars) ?: return bitmap
        return Bitmap.createBitmap(bitmap, 0, band.first, width, band.last - band.first + 1)
    }

    private fun trimColumns(bitmap: Bitmap): Bitmap {
        val height = bitmap.height
        val line = IntArray(height)
        val bars = BooleanArray(bitmap.width) { x ->
            bitmap.getPixels(line, 0, 1, x, 0, 1, height)
            MediaFrame.isBarLine(line)
        }
        val band = MediaFrame.contentBand(bars) ?: return bitmap
        return Bitmap.createBitmap(bitmap, band.first, 0, band.last - band.first + 1, height)
    }

    override fun equals(other: Any?): Boolean = other is TrimBlackBarsTransformation
    override fun hashCode(): Int = cacheKey.hashCode()
}
