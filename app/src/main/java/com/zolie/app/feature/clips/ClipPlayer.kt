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
import androidx.media3.exoplayer.ExoPlayer
import com.zolie.app.core.media.VideoLoadControl
import com.zolie.app.core.media.mediaCacheKey
import com.zolie.app.core.media.videoCache
import kotlin.math.roundToInt

/** Sound choice for this app run: once muted, every clip stays muted until it is turned on again. */
object ClipSound {
    var muted by mutableStateOf(false)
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

    private val videoCache = context.videoCache
    private val loadControl = VideoLoadControl()

    val exo: ExoPlayer = videoCache.player(loadControl)
        .also {
            it.repeatMode = Player.REPEAT_MODE_ONE
            it.addListener(this)
        }

    val positionMs: Long get() = exo.currentPosition
    /** Enough is loaded to play on while another video is loaded too. */
    val hasReserve: Boolean
        get() = exo.playbackState == Player.STATE_READY &&
            (exo.bufferedPosition - exo.currentPosition >= RESERVE_MS || (durationMs > 0 && exo.bufferedPosition >= durationMs))
    val durationMs: Long get() = exo.duration.takeIf { it != C.TIME_UNSET } ?: 0L

    fun prepare(id: String, videoUrl: String, startAtMs: Long) {
        // A link that was only signed again is still the same video; after an error [url] is null.
        if (clipId == id && url?.let(::mediaCacheKey) == mediaCacheKey(videoUrl)) return
        if (clipId != id) {
            hasFrame = false
            aspect = 0f
        }
        clipId = id
        url = videoUrl
        exo.setMediaItem(MediaItem.fromUri(videoUrl), startAtMs)
        exo.prepare()
    }

    /** @param ahead nobody watches it yet, so only its first seconds are loaded. */
    fun setPlaying(playing: Boolean, muted: Boolean, ahead: Boolean = false) {
        loadControl.ahead = ahead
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
        videoCache.setLoading(this, false)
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

    override fun onIsLoadingChanged(isLoading: Boolean) = videoCache.setLoading(this, isLoading)

    override fun onPlayerError(error: PlaybackException) {
        url?.let { videoCache.onPlaybackError(it, error) }
        val failed = clipId ?: return
        url = null
        onError(failed)
    }

    private companion object {
        const val RESERVE_MS = 8_000L
    }
}

/** Two players: the clip on screen and the next one, already loaded. */
class ClipPlayerPool(private val context: Context, private val onError: (clipId: String) -> Unit) {
    private val players = mutableStateListOf<ClipPlayer>()
    private val positions = HashMap<String, Long>()

    fun playerFor(clipId: String): ClipPlayer? = players.firstOrNull { it.clipId == clipId }

    fun show(id: String, url: String, playing: Boolean, muted: Boolean) {
        val current = playerFor(id) ?: free(keep = null)
        players.filter { it !== current }.forEach { it.setPlaying(playing = false, muted = true, ahead = true) }
        current.prepare(id, url, positions.remove(id) ?: 0L)
        current.setPlaying(playing, muted)
    }

    /** Gets the next clip ready to start, without taking the player of the clip on screen. */
    fun prepareNext(id: String, url: String, currentId: String) {
        val next = playerFor(id) ?: free(keep = currentId)
        next.setPlaying(playing = false, muted = true, ahead = true)
        next.prepare(id, url, 0L)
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
