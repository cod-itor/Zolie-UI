package com.zolie.app.feature.feed

import android.graphics.SurfaceTexture
import android.view.Surface
import android.view.TextureView
import androidx.annotation.OptIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.zolie.app.core.media.VideoCache
import com.zolie.app.core.media.mediaCacheKey
import com.zolie.app.core.media.videoCache
import kotlinx.coroutines.delay

/** A small player for feed and story videos and for sounds. The real player is made on the first [play]. */
@OptIn(UnstableApi::class)
@Stable
class SimplePlayer(private val videoCache: VideoCache, var url: String) : Player.Listener {
    var isReady by mutableStateOf(false)
        private set
    /** True from [play] until a pause or the end, also while it waits for the network. */
    var isPlaying by mutableStateOf(false)
        private set
    var isBuffering by mutableStateOf(false)
        private set
    /** Until then the poster belongs on screen. */
    var hasFrame by mutableStateOf(false)
        private set
    var hasFailed by mutableStateOf(false)
        private set
    var progress by mutableFloatStateOf(0f)
        private set
    var aspectRatio by mutableFloatStateOf(0f)
        private set
    var completions by mutableIntStateOf(0)
        private set

    var isMuted by mutableStateOf(false)
        private set

    private var player: ExoPlayer? = null
    private var surface: Surface? = null

    fun play() {
        if (hasFailed) release()
        val current = player ?: prepare()
        if (current.playbackState == Player.STATE_ENDED) current.seekTo(0)
        current.playWhenReady = true
        isPlaying = true
    }

    fun pause() {
        player?.playWhenReady = false
        isPlaying = false
    }

    fun mute(muted: Boolean) {
        isMuted = muted
        player?.volume = if (muted) 0f else 1f
    }

    /** [fraction] is 0..1 of the whole length. */
    fun seekTo(fraction: Float) {
        val current = player?.takeIf { it.duration > 0 } ?: return
        current.seekTo((current.duration * fraction.coerceIn(0f, 1f)).toLong())
        progress = fraction.coerceIn(0f, 1f)
    }

    fun attach(next: Surface?) {
        player?.setVideoSurface(next)
        surface?.release()
        surface = next
    }

    fun updateProgress() {
        val current = player?.takeIf { isReady } ?: return
        val duration = current.duration
        if (duration > 0) progress = (current.currentPosition.toFloat() / duration).coerceIn(0f, 1f)
    }

    private fun prepare(): ExoPlayer = videoCache.player().also { next ->
        player = next
        next.addListener(this)
        next.setAudioAttributes(
            AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), false
        )
        if (isMuted) next.volume = 0f
        next.setVideoSurface(surface)
        next.setMediaItem(MediaItem.fromUri(url))
        next.prepare()
    }

    override fun onPlaybackStateChanged(playbackState: Int) {
        isBuffering = playbackState == Player.STATE_BUFFERING
        if (playbackState == Player.STATE_READY) isReady = true
        if (playbackState == Player.STATE_ENDED && isPlaying) {
            pause()
            progress = 1f
            completions++
        }
    }

    override fun onVideoSizeChanged(videoSize: VideoSize) {
        if (videoSize.height > 0) aspectRatio = videoSize.width * videoSize.pixelWidthHeightRatio / videoSize.height
    }

    override fun onRenderedFirstFrame() {
        hasFrame = true
    }

    override fun onIsLoadingChanged(isLoading: Boolean) = videoCache.setLoading(this, isLoading)

    override fun onPlayerError(error: PlaybackException) {
        videoCache.onPlaybackError(url, error)
        hasFailed = true
        isReady = false
        isPlaying = false
    }

    private fun release() {
        videoCache.setLoading(this, false)
        player?.removeListener(this)
        player?.release()
        player = null
        isReady = false
        isPlaying = false
        isBuffering = false
        hasFrame = false
        hasFailed = false
    }

    fun dispose() {
        release()
        surface?.release()
        surface = null
    }
}

@Composable
fun rememberSimplePlayer(url: String): SimplePlayer {
    val videoCache = LocalContext.current.videoCache
    // A link that was only signed again keeps its player; the new link is used when it has to load again.
    val player = remember(mediaCacheKey(url)) { SimplePlayer(videoCache, url) }
    SideEffect { player.url = url }
    DisposableEffect(player) { onDispose { player.dispose() } }
    LifecycleResumeEffect(player) { onPauseOrDispose { player.pause() } }
    LaunchedEffect(player, player.isPlaying) {
        while (player.isPlaying) {
            player.updateProgress()
            delay(100)
        }
    }
    return player
}

/** The picture of [player]. It fills its box and is cropped, or with [fit] is shown whole. */
@Composable
fun PlayerSurface(player: SimplePlayer, modifier: Modifier = Modifier, fit: Boolean = false) {
    val ratio = player.aspectRatio
    key(player) {
        AndroidView(
            modifier = modifier.fillMaxSize().clipToBounds(),
            factory = { context ->
                TextureView(context).apply {
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
                            player.attach(Surface(texture))
                            scale(player.aspectRatio, fit)
                        }

                        override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) =
                            scale(player.aspectRatio, fit)

                        override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
                            player.attach(null)
                            return true
                        }

                        override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
                    }
                }
            },
            update = { it.scale(ratio, fit) }
        )
    }
}

private fun TextureView.scale(videoRatio: Float, fit: Boolean) {
    if (videoRatio <= 0f || width == 0 || height == 0) return
    val viewRatio = width.toFloat() / height
    val wider = videoRatio > viewRatio
    val scaleX = if (wider == fit) 1f else videoRatio / viewRatio
    val scaleY = if (wider == fit) viewRatio / videoRatio else 1f
    setTransform(android.graphics.Matrix().apply { setScale(scaleX, scaleY, width / 2f, height / 2f) })
}
