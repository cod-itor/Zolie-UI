package com.zolie.app.feature.chat

import android.graphics.Bitmap
import android.media.AudioManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.zolie.app.R
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.media.rememberStalled
import com.zolie.app.feature.feed.PlayerSurface
import com.zolie.app.feature.feed.SimplePlayer
import com.zolie.app.feature.feed.ZoomRules
import com.zolie.app.feature.feed.rememberSimplePlayer
import com.zolie.app.feature.media.videoLength
import kotlin.math.abs
import kotlinx.coroutines.launch

/** The poster of a video message with a play sign and its length. */
@Composable
internal fun VideoPoster(message: ChatMessage, loadFrame: suspend (String) -> Bitmap?, modifier: Modifier = Modifier) {
    val poster = message.dto.media?.posterUrl?.takeIf { it.isNotBlank() }
    val localUri = message.local?.uri
    val label = stringResource(R.string.chat_preview_video)
    Box(modifier.background(Color(0xFF1B1526)).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        // Until the server has made a poster, the sender sees a frame of the file on this phone.
        val frame by produceState<Bitmap?>(null, localUri) { value = localUri?.let { loadFrame(it) } }
        frame?.let { Image(it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
        if (localUri == null && poster != null) {
            AsyncImage(model = poster, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        if (!message.isLocal) {
            Box(Modifier.size(52.dp).background(Color.Black.copy(alpha = 0.5f), CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
            }
        }
        videoLength(message.dto.media?.durationMs ?: message.local?.durationMs)?.let {
            Text(
                it,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(ZolieSpacing.sm)
                    .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )
        }
    }
}

/** Progress of an upload, with a cross to stop it while that is still possible. */
@Composable
internal fun UploadRing(progress: Float, tint: Color, onCancel: (() -> Unit)?, modifier: Modifier = Modifier) {
    Box(modifier.size(48.dp).background(Color.Black.copy(alpha = 0.5f), CircleShape), contentAlignment = Alignment.Center) {
        if (progress > 0f && progress < 1f) {
            CircularProgressIndicator(progress = { progress }, color = tint, trackColor = tint.copy(alpha = 0.25f), strokeWidth = 3.dp, modifier = Modifier.size(42.dp))
        } else {
            CircularProgressIndicator(color = tint, strokeWidth = 3.dp, modifier = Modifier.size(42.dp))
        }
        if (onCancel != null) {
            IconButton(onClick = onCancel, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.chat_upload_cancel), tint = tint, modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** Plays a video over the whole screen. Swiping it up or down closes it. */
@Composable
internal fun ChatVideoViewer(url: String, posterUrl: String?, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val player = rememberSimplePlayer(url)
        val drag = remember { Animatable(0f) }
        val scope = rememberCoroutineScope()
        LaunchedEffect(player) { player.play() }
        KeepScreenOn(player.isPlaying)
        VideoSoundFocus(player.isPlaying && !player.isMuted)
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = (1f - abs(drag.value) / 900f).coerceIn(0.35f, 1f)))
                .pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (ZoomRules.shouldDismiss(drag.value, size.height.toFloat())) onDismiss()
                            else scope.launch { drag.animateTo(0f, spring()) }
                        },
                        onDragCancel = { scope.launch { drag.animateTo(0f, spring()) } }
                    ) { change, delta ->
                        change.consume()
                        scope.launch { drag.snapTo(drag.value + delta) }
                    }
                }
        ) {
            VideoFrame(player, posterUrl, Modifier.fillMaxSize().graphicsLayer { translationY = drag.value })
            IconButton(onClick = onDismiss, modifier = Modifier.statusBarsPadding().padding(ZolieSpacing.sm)) {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.chat_action_close), tint = Color.White)
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = ZolieSpacing.sm, vertical = ZolieSpacing.sm)
            ) {
                IconButton(onClick = { if (player.isPlaying) player.pause() else player.play() }) {
                    Icon(
                        if (player.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = stringResource(if (player.isPlaying) R.string.chat_voice_pause else R.string.chat_voice_play),
                        tint = Color.White
                    )
                }
                val position = stringResource(R.string.chat_video_position)
                Slider(
                    value = player.progress,
                    onValueChange = player::seekTo,
                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = 0.3f)),
                    modifier = Modifier.weight(1f).semantics { contentDescription = position }
                )
                MuteButton(player)
            }
        }
    }
}

/** The picture, its poster until the first frame, and what goes wrong. A tap plays or pauses. */
@Composable
internal fun VideoFrame(player: SimplePlayer, posterUrl: String?, modifier: Modifier = Modifier) {
    val label = stringResource(if (player.isPlaying) R.string.chat_voice_pause else R.string.chat_voice_play)
    Box(
        modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = label) {
            if (player.isPlaying) player.pause() else player.play()
        },
        contentAlignment = Alignment.Center
    ) {
        PlayerSurface(player, fit = true)
        if (!player.hasFrame && posterUrl != null) {
            AsyncImage(model = posterUrl, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
        }
        when {
            player.hasFailed -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(ZolieSpacing.xxl)) {
                Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = Color.White)
                Text(
                    stringResource(R.string.chat_video_play_failed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White,
                    modifier = Modifier.padding(start = ZolieSpacing.sm)
                )
            }
            rememberStalled(player.isPlaying && (player.isBuffering || !player.hasFrame)) -> CircularProgressIndicator(color = Color.White)
            !player.isPlaying -> Icon(
                Icons.Rounded.PlayArrow,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(64.dp).background(Color.Black.copy(alpha = 0.45f), CircleShape).padding(ZolieSpacing.sm)
            )
        }
    }
}

@Composable
internal fun MuteButton(player: SimplePlayer, modifier: Modifier = Modifier) {
    IconButton(onClick = { player.mute(!player.isMuted) }, modifier = modifier) {
        Icon(
            if (player.isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
            contentDescription = stringResource(if (player.isMuted) R.string.chat_video_unmute else R.string.chat_video_mute),
            tint = Color.White
        )
    }
}

/** Pauses music from other apps while a video is heard. */
@Composable
internal fun VideoSoundFocus(audible: Boolean) {
    val context = LocalContext.current
    DisposableEffect(audible) {
        val focus = if (audible) AudioFocus(context).also { it.request(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT) } else null
        onDispose { focus?.abandon() }
    }
}
