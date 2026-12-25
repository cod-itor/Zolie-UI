package com.zolie.app.core.perf

import coil.intercept.Interceptor
import coil.request.ImageResult
import coil.size.Dimension
import coil.size.Size
import kotlin.math.roundToInt

/** In Lite mode pictures decode smaller and in 16-bit colour where they have no transparency. */
class LiteImageInterceptor(private val enabled: () -> Boolean = { LiteMode.enabled }) : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        if (!enabled()) return chain.proceed(chain.request)
        val request = chain.request.newBuilder().allowRgb565(true).build()
        return chain.withSize(LiteImageSizes.cap(chain.size)).proceed(request)
    }
}

object LiteImageSizes {
    const val MAX_SIDE_PX = 720

    fun cap(size: Size): Size {
        val width = (size.width as? Dimension.Pixels)?.px
        val height = (size.height as? Dimension.Pixels)?.px
        if (width == null && height == null) return Size(MAX_SIDE_PX, MAX_SIDE_PX)
        val longest = maxOf(width ?: 0, height ?: 0)
        if (longest <= MAX_SIDE_PX) return size
        val scale = MAX_SIDE_PX.toFloat() / longest
        return Size(
            width?.let { Dimension.Pixels((it * scale).roundToInt().coerceAtLeast(1)) } ?: Dimension.Undefined,
            height?.let { Dimension.Pixels((it * scale).roundToInt().coerceAtLeast(1)) } ?: Dimension.Undefined
        )
    }
}
