package com.zolie.app.feature.clips

import android.content.Context
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.zolie.app.core.image.StableImageCacheKeys
import java.io.File
import kotlin.math.roundToInt

/** Sound choice for this app run: once muted, every clip stays muted until it is turned on again. */
object ClipSound {
    var muted by mutableStateOf(false)
}

/** One video cache per process (SimpleCache allows only one per folder). Oldest videos go first. */
@OptIn(UnstableApi::class)
private object ClipCache {
    private const val MAX_BYTES = 100L * 1024 * 1024
    private var cache: SimpleCache? = null

    @Synchronized
    fun get(context: Context): SimpleCache = cache ?: SimpleCache(
        File(context.cacheDir, "clips"),
        LeastRecentlyUsedCacheEvictor(MAX_BYTES),
        StandaloneDatabaseProvider(context.applicationContext)
    ).also { cache = it }
}

/** One player and what the screen needs to know about it. */
@OptIn(UnstableApi::class)
class ClipPlayer(context: Context, private val onError: (clipId: String) -> Unit) : Player.Listener {
    var clipId by mutableStateOf<String?>(null)
        private set
    var hasFrame by mutableStateOf(false)
        private set
    var isBuffering by mutableStateOf(false)
        private set
    var aspect by mutableFloatStateOf(0f)
        private set
    private var url: String? = null
    private var audible = false

    val exo: ExoPlayer = ExoPlayer.Builder(context)
        .setMediaSourceFactory(
            DefaultMediaSourceFactory(
                CacheDataSource.Factory()
                    .setCache(ClipCache.get(context))
                    .setUpstreamDataSourceFactory(DefaultDataSource.Factory(context))
                    .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
            )
        )
        .setLoadControl(DefaultLoadControl.Builder().setBufferDurationsMs(8_000, 20_000, 500, 1_500).build())
        .build()
        .also {
            it.repeatMode = Player.REPEAT_MODE_ONE
            it.addListener(this)
        }

    val positionMs: Long get() = exo.currentPosition
    val durationMs: Long get() = exo.duration.takeIf { it != C.TIME_UNSET } ?: 0L

    fun prepare(id: String, videoUrl: String, startAtMs: Long) {
        if (clipId == id && url == videoUrl) return
        if (clipId != id) {
            hasFrame = false
            aspect = 0f
        }
        clipId = id
        url = videoUrl
        val item = MediaItem.Builder().setUri(videoUrl).setCustomCacheKey(StableImageCacheKeys.keyFor(videoUrl)).build()
        exo.setMediaItem(item, startAtMs)
        exo.prepare()
    }

    fun setPlaying(playing: Boolean, muted: Boolean) {
        exo.volume = if (muted) 0f else 1f
        // Take audio focus (and pause the person's music) only when this clip is really heard.
        val nextAudible = playing && !muted
        if (nextAudible != audible) {
            audible = nextAudible
            val attributes = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                .build()
            exo.setAudioAttributes(attributes, nextAudible)
        }
        exo.playWhenReady = playing
    }

    fun release() {
        exo.removeListener(this)
        exo.release()
    }

    override fun onRenderedFirstFrame() {
        hasFrame = true
    }

    override fun onVideoSizeChanged(videoSize: VideoSize) {
        if (videoSize.height > 0) aspect = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        isBuffering = playbackState == Player.STATE_BUFFERING
    }

    override fun onPlayerError(error: PlaybackException) {
        val failed = clipId ?: return
        url = null
        onError(failed)
    }
}

/** Two players: the clip on screen and the next one, already loaded. */
class ClipPlayerPool(private val context: Context, private val onError: (clipId: String) -> Unit) {
    private val players = mutableStateListOf<ClipPlayer>()
    private val positions = HashMap<String, Long>()

    fun playerFor(clipId: String): ClipPlayer? = players.firstOrNull { it.clipId == clipId }

    /** @param next the clip to load ahead, or null to save data. */
    fun show(currentId: String, currentUrl: String, next: Pair<String, String>?, playing: Boolean, muted: Boolean) {
        val current = playerFor(currentId) ?: free(keep = next?.first)
        players.filter { it !== current }.forEach { it.setPlaying(playing = false, muted = true) }
        current.prepare(currentId, currentUrl, positions.remove(currentId) ?: 0L)
        current.setPlaying(playing, muted)
        if (next != null) {
            val ahead = playerFor(next.first) ?: free(keep = currentId)
            ahead.prepare(next.first, next.second, 0L)
            ahead.setPlaying(playing = false, muted = true)
        }
    }

    fun pauseAll() = players.forEach { it.setPlaying(playing = false, muted = true) }

    /** Frees both decoders and remembers where the clip on screen was. */
    fun releaseAll() {
        players.forEach { player ->
            player.clipId?.let { if (player.positionMs > 0) positions[it] = player.positionMs }
            player.release()
        }
        players.clear()
    }

    private fun free(keep: String?): ClipPlayer {
        if (players.size < 2) return ClipPlayer(context, onError).also { players.add(it) }
        return players.first { it.clipId != keep }
    }
}

/** The video itself: portrait clips fill the frame, others fit inside it. */
@Composable
fun ClipVideo(player: ClipPlayer, modifier: Modifier = Modifier) {
    Box(modifier.clipToBounds(), contentAlignment = Alignment.Center) {
        AndroidView(
            factory = { TextureView(it) },
            update = { player.exo.setVideoTextureView(it) },
            onRelease = { player.exo.clearVideoTextureView(it) },
            modifier = Modifier.videoFrame { player.aspect }
        )
    }
}

private fun Modifier.videoFrame(aspect: () -> Float) = layout { measurable, constraints ->
    val width = constraints.maxWidth
    val height = constraints.maxHeight
    val video = aspect()
    val frame = width / height.toFloat()
    val (w, h) = when {
        video <= 0f -> width to height
        (video < 0.8f) == (video > frame) -> (height * video).roundToInt() to height
        else -> width to (width / video).roundToInt()
    }
    val placeable = measurable.measure(Constraints.fixed(w.coerceAtLeast(1), h.coerceAtLeast(1)))
    layout(width, height) { placeable.place((width - w) / 2, (height - h) / 2) }
}
