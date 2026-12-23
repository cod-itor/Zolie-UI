package com.zolie.app.core.image

import android.net.Uri
import coil.intercept.Interceptor
import coil.request.ImageResult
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
        return url.substring(0, queryStart)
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
                if (request.memoryCacheKey == null) memoryCacheKey(stableKey)
                if (request.diskCacheKey == null) diskCacheKey(stableKey)
            }
            .build()
        return chain.proceed(updated)
    }
}
