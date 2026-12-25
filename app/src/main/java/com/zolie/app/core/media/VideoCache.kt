package com.zolie.app.core.media

import android.content.Context
import android.net.ConnectivityManager
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheKeyFactory
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.zolie.app.core.perf.LiteMode
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.DefaultAllocator
import com.zolie.app.ZolieApp
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Call
import okhttp3.OkHttpClient

/**
 * Keeps videos on the phone, for the whole app: Clips, posts, stories and sounds all play through [player],
 * so what was watched once is never downloaded again.
 *
 * @param client a client without sign-in: media links carry their own signature.
 */
@OptIn(UnstableApi::class)
class VideoCache(context: Context, private val client: OkHttpClient, private val dataSaver: () -> Boolean) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val connectivity = appContext.getSystemService(ConnectivityManager::class.java)
    private val keys = CacheKeyFactory { spec -> spec.key ?: mediaCacheKey(spec.uri.toString()) }
    private val preloads = ConcurrentHashMap<String, Job>()
    private val feedTurn = Mutex()
    private val loadingPlayers = MutableStateFlow(emptySet<Any>())

    // SimpleCache allows only one instance per folder. The oldest videos go first.
    private val cache: SimpleCache by lazy {
        val database = StandaloneDatabaseProvider(appContext)
        // Clips had a cache of their own before.
        File(appContext.cacheDir, "clips").takeIf { it.exists() }?.let { old -> scope.launch { SimpleCache.delete(old, database) } }
        SimpleCache(
            File(appContext.cacheDir, "videos"),
            LeastRecentlyUsedCacheEvictor(videoCacheBytes(appContext.cacheDir.usableSpace, LiteMode.enabled)),
            database
        )
    }

    /** How many videos may be loaded ahead right now. */
    val preloadLimit: Int get() = if (LiteMode.enabled) 0 else preloadLimit(dataSaver(), connectivity?.isActiveNetworkMetered ?: true)

    /** How many clips may be loaded ahead in Clips. Lite mode keeps just the next one. */
    val clipPreloadLimit: Int
        get() = preloadLimit(dataSaver(), connectivity?.isActiveNetworkMetered ?: true).let { if (LiteMode.enabled) it.coerceAtMost(1) else it }

    /** A player that reads from the cache first. It starts early and then keeps a longer reserve for slow networks. */
    fun player(loadControl: LoadControl = VideoLoadControl()): ExoPlayer = ExoPlayer.Builder(appContext)
        .setMediaSourceFactory(DefaultMediaSourceFactory(source(client, CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)))
        .setLoadControl(loadControl)
        .build()

    private fun source(calls: Call.Factory, flags: Int): CacheDataSource.Factory = CacheDataSource.Factory()
        .setCache(cache)
        .setCacheKeyFactory(keys)
        .setUpstreamDataSourceFactory(DefaultDataSource.Factory(appContext, OkHttpDataSource.Factory(calls) as DataSource.Factory))
        .setFlags(flags)

    /** Loads the start of a video. Returns when it is there, when it failed or after [stopPreload]. */
    suspend fun preload(url: String) = coroutineScope {
        val key = mediaCacheKey(url)
        val job = launch(start = CoroutineStart.LAZY) { write(url) }
        if (preloads.putIfAbsent(key, job) != null) {
            job.cancel()
            return@coroutineScope
        }
        job.invokeOnCompletion { preloads.remove(key, job) }
        job.start()
    }

    /**
     * For a post near the screen. Posts take turns, and wait until the videos being watched have what they need.
     * On mobile data a post is skipped when another one is already loading.
     */
    suspend fun preloadPost(url: String) {
        val limit = preloadLimit
        if (limit == 0) return
        if (limit == 1) {
            if (!feedTurn.tryLock()) return
        } else {
            feedTurn.lock()
        }
        try {
            loadingPlayers.first { it.isEmpty() }
            preload(url)
        } finally {
            feedTurn.unlock()
        }
    }

    /** Call before playing [url]: a preload still writing it would keep the player from saving what it loads. */
    suspend fun stopPreload(url: String) {
        val job = preloads[mediaCacheKey(url)] ?: return
        withTimeoutOrNull(STOP_WAIT_MS) { job.cancelAndJoin() }
    }

    fun setLoading(player: Any, loading: Boolean) = loadingPlayers.update { if (loading) it + player else it - player }

    private suspend fun write(url: String) = coroutineScope {
        val calls = ConcurrentHashMap.newKeySet<Call>()
        val source = source({ request -> client.newCall(request).also(calls::add) }, CacheDataSource.FLAG_BLOCK_ON_CACHE)
        val spec = DataSpec.Builder().setUri(Uri.parse(url)).setLength(PRELOAD_BYTES).build()
        val writer = CacheWriter(source.createDataSourceForDownloading(), spec, null, null)
        // Closing the connection ends a read that is waiting for a slow server.
        val stopper = launch(Dispatchers.IO, CoroutineStart.UNDISPATCHED) {
            try {
                awaitCancellation()
            } finally {
                writer.cancel()
                calls.forEach { it.cancel() }
            }
        }
        try {
            runInterruptible(Dispatchers.IO) { writer.cache() }
        } catch (e: IOException) {
            // Only a head start is lost: the player loads the video itself and reports a real problem.
            Log.d(TAG, "Preload stopped: ${e.javaClass.simpleName}")
        } finally {
            stopper.cancel()
        }
    }

    /** A video that can't be read may be damaged on the phone, so the next try downloads it again. */
    fun onPlaybackError(url: String, error: PlaybackException) {
        if (error.errorCode !in PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED until PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED) return
        scope.launch { cache.removeResource(mediaCacheKey(url)) }
    }

    suspend fun sizeBytes(): Long = withContext(Dispatchers.IO) { cache.cacheSpace }

    /** Safe while a video plays: its open files stay readable until it closes them. */
    suspend fun clear() = withContext(Dispatchers.IO) { cache.keys.toList().forEach(cache::removeResource) }

    private companion object {
        const val TAG = "VideoCache"
        const val STOP_WAIT_MS = 500L
    }
}

/** Starts after one second of video. With [ahead] on, it loads only the first seconds of a video nobody watches yet. */
@OptIn(UnstableApi::class)
class VideoLoadControl : DefaultLoadControl(
    DefaultAllocator(true, 64 * 1024), 15_000, 30_000, 1_000, 2_500, -1, false, 0, false
) {
    @Volatile
    var ahead = false

    override fun shouldContinueLoading(parameters: LoadControl.Parameters): Boolean =
        !(ahead && parameters.bufferedDurationUs >= AHEAD_US) && super.shouldContinueLoading(parameters)

    private companion object {
        const val AHEAD_US = 3_000_000L
    }
}

val Context.videoCache: VideoCache get() = (applicationContext as ZolieApp).container.videoCache

/** True once [waiting] has lasted long enough to be worth showing, so short waits don't flash a spinner. */
@Composable
fun rememberStalled(waiting: Boolean): Boolean {
    var stalled by remember { mutableStateOf(false) }
    LaunchedEffect(waiting) {
        if (waiting) delay(STALL_MS)
        stalled = waiting
    }
    return stalled && waiting
}

private const val STALL_MS = 600L
