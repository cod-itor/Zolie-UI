package com.zolie.app.core.image

import android.net.Uri
import coil.intercept.Interceptor
import coil.memory.MemoryCache
import coil.request.ImageResult
import com.zolie.app.core.media.versionQuery
import okhttp3.HttpUrl

object StableImageCacheKeys {
    private val SIGNATURE_PARAMS = listOf("x-amz-signature", "x-amz-credential", "x-amz-expires")

    fun keyFor(url: String): String? {
        val queryStart = url.indexOf('?')
        if (queryStart < 0) return null
        val parameterNames = url.substring(queryStart + 1)
            .split('&')
            .map { it.substringBefore('=').lowercase() }
        if (SIGNATURE_PARAMS.none { it in parameterNames }) return null
        val path = url.substring(0, queryStart)
        return versionQuery(url)?.let { "$path?$it" } ?: path
    }
}

class StableCacheKeyInterceptor : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val url = when (val data = request.data) {
            is String -> data
            is Uri -> data.toString()
            is HttpUrl -> data.toString()
            else -> null
        }
        val stableKey = url?.let(StableImageCacheKeys::keyFor) ?: return chain.proceed(request)
        val updated = request.newBuilder()
            .apply {
                if (request.memoryCacheKey == null) {
                    // As Coil does itself: an edited picture (trimmed bars) must not be taken for the original.
                    val edits = request.transformations.mapIndexed { index, edit -> "edit$index" to edit.cacheKey }.toMap()
                    memoryCacheKey(MemoryCache.Key(stableKey, if (edits.isEmpty()) edits else edits + ("size" to chain.size.toString())))
                }
                if (request.diskCacheKey == null) diskCacheKey(stableKey)
            }
            .build()
        return chain.proceed(updated)
    }
}
