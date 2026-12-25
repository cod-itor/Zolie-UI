package com.zolie.app.core.image

import android.graphics.Bitmap
import coil.size.Size
import coil.transform.Transformation

/**
 * Blurs a picture that was decoded very small. Drawn stretched over a large area it looks like a live blur,
 * but it costs one tiny bitmap instead of a full-size image plus a blur pass on every frame.
 */
class SmallBlurTransformation(private val radius: Int = 3, private val passes: Int = 3) : Transformation {
    override val cacheKey: String = "smallBlur($radius,$passes)"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val width = input.width
        val height = input.height
        val pixels = IntArray(width * height)
        val source = if (input.config == Bitmap.Config.ARGB_8888) input else input.copy(Bitmap.Config.ARGB_8888, false)
        source.getPixels(pixels, 0, width, 0, 0, width, height)
        val scratch = IntArray(pixels.size)
        repeat(passes) {
            BoxBlur.horizontal(pixels, scratch, width, height, radius)
            BoxBlur.vertical(scratch, pixels, width, height, radius)
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }
}

object BoxBlur {
    fun horizontal(src: IntArray, dst: IntArray, width: Int, height: Int, radius: Int) {
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                var a = 0
                var r = 0
                var g = 0
                var b = 0
                var n = 0
                for (k in -radius..radius) {
                    val p = src[row + (x + k).coerceIn(0, width - 1)]
                    a += p ushr 24
                    r += (p shr 16) and 0xFF
                    g += (p shr 8) and 0xFF
                    b += p and 0xFF
                    n++
                }
                dst[row + x] = ((a / n) shl 24) or ((r / n) shl 16) or ((g / n) shl 8) or (b / n)
            }
        }
    }

    fun vertical(src: IntArray, dst: IntArray, width: Int, height: Int, radius: Int) {
        for (x in 0 until width) {
            for (y in 0 until height) {
                var a = 0
                var r = 0
                var g = 0
                var b = 0
                var n = 0
                for (k in -radius..radius) {
                    val p = src[(y + k).coerceIn(0, height - 1) * width + x]
                    a += p ushr 24
                    r += (p shr 16) and 0xFF
                    g += (p shr 8) and 0xFF
                    b += p and 0xFF
                    n++
                }
                dst[y * width + x] = ((a / n) shl 24) or ((r / n) shl 16) or ((g / n) shl 8) or (b / n)
            }
        }
    }
}
