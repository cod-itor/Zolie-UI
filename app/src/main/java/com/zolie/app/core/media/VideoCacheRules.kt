package com.zolie.app.core.media

/** Enough of a video to start playing at once: about three seconds. */
const val PRELOAD_BYTES = 1_500_000L

private const val MB = 1024L * 1024
private const val LOW_STORAGE_BYTES = 1024 * MB
private val VERSION_PARAMS = setOf("v", "version")

/**
 * The same video keeps the same key although every API response signs its link again: only the path counts,
 * plus a version such as `v=2`, which the server can change after re-encoding. Local files keep their full address.
 */
fun mediaCacheKey(url: String): String {
    val scheme = url.substringBefore("://", "")
    if (!scheme.equals("http", ignoreCase = true) && !scheme.equals("https", ignoreCase = true)) return url
    val address = url.substringAfter("://").substringBefore('#')
    val path = "/" + address.substringBefore('?').substringAfter('/', "")
    val version = versionQuery(url)
    return if (version == null) path else "$path?$version"
}

/** The version part of a link's query (`v=2`), or null when it has none. */
fun versionQuery(url: String): String? = url.substringBefore('#').substringAfter('?', "")
    .split('&')
    .filter { it.substringBefore('=').lowercase() in VERSION_PARAMS && it.substringAfter('=', "").isNotEmpty() }
    .sorted()
    .joinToString("&")
    .ifEmpty { null }

/** Room for the video cache: less on a phone that is nearly full, and less again in Lite mode. */
fun videoCacheBytes(freeBytes: Long, lite: Boolean = false): Long = when {
    lite -> 100 * MB
    freeBytes < LOW_STORAGE_BYTES -> 150 * MB
    else -> 400 * MB
}

/** How many videos may be loaded ahead: none with Data saver, one on mobile data, otherwise two. */
fun preloadLimit(dataSaver: Boolean, metered: Boolean): Int = when {
    dataSaver -> 0
    metered -> 1
    else -> 2
}
