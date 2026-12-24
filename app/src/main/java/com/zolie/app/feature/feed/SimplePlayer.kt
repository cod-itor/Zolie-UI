package com.zolie.app.feature.feed

import android.graphics.SurfaceTexture
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleResumeEffect
import java.io.IOException
import kotlinx.coroutines.delay

/** A small MediaPlayer holder for short feed and story clips. */
@Stable
class SimplePlayer(private val url: String) {
    var isReady by mutableStateOf(false)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var hasFailed by mutableStateOf(false)
        private set
    var progress by mutableFloatStateOf(0f)
        private set
    var aspectRatio by mutableFloatStateOf(0f)
        private set
    var completions by mutableIntStateOf(0)
        private set

    private var player: MediaPlayer? = null
    private var surface: Surface? = null
    private var wantsToPlay = false
    private var muted = false

    fun play() {
        wantsToPlay = true
        if (hasFailed) release(keepIntent = true)
        val current = player ?: prepare()
        if (isReady && current != null) {
            current.start()
            isPlaying = true
        }
    }

    fun pause() {
        wantsToPlay = false
        if (isReady) player?.takeIf { it.isPlaying }?.pause()
        isPlaying = false
    }

    fun changeMuted(value: Boolean) {
        muted = value
        val volume = if (value) 0f else 1f
        player?.setVolume(volume, volume)
    }

    fun attach(next: Surface?) {
        surface?.release()
        surface = next
        player?.setSurface(next)
    }

    fun updateProgress() {
        val current = player?.takeIf { isReady } ?: return
        val duration = current.duration
        if (duration > 0) progress = (current.currentPosition.toFloat() / duration).coerceIn(0f, 1f)
    }

    private fun prepare(): MediaPlayer? = try {
        MediaPlayer().also { next ->
            player = next
            next.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                    .build()
            )
            next.setDataSource(url)
            next.setSurface(surface)
            changeMuted(muted)
            next.setOnVideoSizeChangedListener { _, width, height ->
                if (width > 0 && height > 0) aspectRatio = width.toFloat() / height
            }
            next.setOnPreparedListener {
                isReady = true
                if (wantsToPlay) play()
            }
            next.setOnCompletionListener {
                isPlaying = false
                wantsToPlay = false
                progress = 1f
                completions++
            }
            next.setOnErrorListener { _, _, _ ->
                fail()
                true
            }
            next.prepareAsync()
        }
    } catch (_: IOException) {
        fail()
        null
    }

    private fun fail() {
        hasFailed = true
        isReady = false
        isPlaying = false
    }

    fun release(keepIntent: Boolean = false) {
        player?.release()
        player = null
        isReady = false
        isPlaying = false
        hasFailed = false
        if (!keepIntent) wantsToPlay = false
    }

    fun dispose() {
        release()
        surface?.release()
        surface = null
    }
}

@Composable
fun rememberSimplePlayer(url: String): SimplePlayer {
    val player = remember(url) { SimplePlayer(url) }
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
