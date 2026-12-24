package com.zolie.app.core.media

import android.content.Context
import android.util.Log
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Space used by the videos and pictures kept on this phone. */
@OptIn(ExperimentalCoilApi::class)
suspend fun mediaCacheBytes(context: Context): Long = withContext(Dispatchers.IO) {
    context.videoCache.sizeBytes() + (context.imageLoader.diskCache?.size ?: 0L)
}

/** Returns false when something couldn't be removed. */
@OptIn(ExperimentalCoilApi::class)
suspend fun clearMediaCache(context: Context): Boolean = withContext(Dispatchers.IO) {
    try {
        context.videoCache.clear()
        context.imageLoader.memoryCache?.clear()
        context.imageLoader.diskCache?.clear()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w("MediaCache", "Could not clear the cache", e)
        false
    }
}
