package com.zolie.app.feature.chat

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.feature.people.rememberReducedMotion

private const val REVIEW_KEY = "review"

@Composable
internal fun KeepScreenOn(active: Boolean) {
    val view = LocalView.current
    DisposableEffect(view, active) {
        if (active) view.keepScreenOn = true
        onDispose { if (active) view.keepScreenOn = false }
    }
}

/** A short buzz when recording starts, locks and stops. */
@Composable
internal fun RecorderHaptics(recorder: VoiceRecorder) {
    val haptic = LocalHapticFeedback.current
    var last by remember { mutableStateOf(recorder.phase) }
    LaunchedEffect(recorder.phase) {
        val before = last
        last = recorder.phase
        when {
            before == recorder.phase -> Unit
            recorder.phase == VoicePhase.HOLDING -> haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            recorder.phase == VoicePhase.LOCKED -> haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            before == VoicePhase.HOLDING || before == VoicePhase.LOCKED -> haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        }
    }
}

/** Hold to record. With a screen reader a double tap starts hands-free recording instead. */
@Composable
internal fun MicButton(recorder: VoiceRecorder, canRecord: () -> Boolean, onStart: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    val label = stringResource(R.string.chat_voice_record)
    val mayRecord by rememberUpdatedState(canRecord)
    val starting by rememberUpdatedState(onStart)
    val holding = recorder.phase == VoicePhase.HOLDING
    val scale by animateFloatAsState(if (holding) 1.35f else 1f, label = "mic")
    Box(modifier.size(48.dp), contentAlignment = Alignment.Center) {
        AnimatedVisibility(
            visible = holding,
            enter = fadeIn() + scaleIn(),
            exit = fadeOut() + scaleOut(),
            modifier = Modifier.offset(y = (-76).dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .graphicsLayer { translationY = -recorder.lockProgress * 12.dp.toPx() }
                    .clip(CircleShape)
                    .background(colors.surfaceContainer)
                    .padding(vertical = ZolieSpacing.sm, horizontal = ZolieSpacing.xs)
            ) {
                Icon(
                    Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = if (recorder.lockProgress > 0.6f) colors.brandPrimary else colors.iconDefault,
                    modifier = Modifier.size(20.dp)
                )
                Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = null, tint = colors.iconInactive, modifier = Modifier.size(20.dp))
            }
        }
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .semantics {
                    contentDescription = label
                    role = Role.Button
                    onClick {
                        if (mayRecord()) {
                            starting()
                            recorder.press()
                            recorder.lock()
                        }
                        true
                    }
                }
                .pointerInput(recorder) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        if (!mayRecord()) return@awaitEachGesture
                        starting()
                        recorder.press()
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) break
                            change.consume()
                            val moved = change.position - down.position
                            recorder.drag(moved.x.toDp().value, moved.y.toDp().value)
                        }
                        recorder.release()
                    }
                }
                // Comes after the touch input: moving that too would shorten the distances it measures.
                .graphicsLayer {
                    translationX = -recorder.cancelProgress * VoiceRecorder.CANCEL_DP.dp.toPx() * 0.6f
                    translationY = -recorder.lockProgress * VoiceRecorder.LOCK_DP.dp.toPx() * 0.4f
                }
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                    .background(if (holding) colors.brandPrimary else Color.Transparent, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.Mic, contentDescription = null, tint = if (holding) colors.brandOnPrimary else colors.brandPrimary)
            }
        }
    }
}

/** Takes the place of the text field while a voice note is recorded or checked. */
@Composable
internal fun RecorderStrip(recorder: VoiceRecorder, player: VoicePlayer, modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    val review = recorder.review
    val note = review?.let { VoiceNote(REVIEW_KEY, REVIEW_KEY, it.uri, it.durationMs, mine = true) }
    val current = note != null && player.currentKey == note.key
    DisposableEffect(review) {
        onDispose { if (player.currentKey == REVIEW_KEY) player.stop() }
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(colors.surfaceContainer)
    ) {
        if (recorder.phase == VoicePhase.HOLDING) {
            Spacer(Modifier.width(ZolieSpacing.lg))
        } else {
            IconButton(onClick = recorder::cancel) {
                Icon(Icons.Outlined.Delete, contentDescription = stringResource(R.string.chat_voice_delete), tint = colors.statusError)
            }
        }
        if (recorder.phase == VoicePhase.REVIEW) {
            IconButton(onClick = { note?.let(player::toggle) }, enabled = note != null) {
                val playing = current && player.isPlaying
                Icon(
                    if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(if (playing) R.string.chat_voice_pause else R.string.chat_voice_play),
                    tint = colors.brandPrimary
                )
            }
        } else {
            RecordingDot()
            Spacer(Modifier.width(ZolieSpacing.sm))
        }
        Text(
            ChatMediaRules.clock(if (current) player.positionMs else recorder.elapsedMs),
            style = MaterialTheme.typography.labelLarge,
            color = colors.textPrimary
        )
        Spacer(Modifier.width(ZolieSpacing.sm))
        val fraction = if (current && player.durationMs > 0) player.positionMs / player.durationMs.toFloat() else 0f
        val live = recorder.phase != VoicePhase.REVIEW
        val holding = recorder.phase == VoicePhase.HOLDING
        val liveBars = if (holding) HOLDING_BARS else VoiceRecorder.BARS
        Bars(
            bars = if (live) recorder.levels.takeLast(liveBars) else review?.waveform.orEmpty(),
            fraction = if (live) 1f else fraction,
            color = colors.brandPrimary,
            rest = colors.brandPrimary.copy(alpha = 0.35f),
            count = if (live) liveBars else VoiceRecorder.BARS,
            modifier = Modifier.weight(1f).height(28.dp)
        )
        if (holding) {
            Text(
                stringResource(R.string.chat_voice_slide_cancel),
                style = MaterialTheme.typography.labelMedium,
                color = colors.textSecondary,
                maxLines = 1,
                modifier = Modifier
                    .padding(start = ZolieSpacing.sm)
                    .graphicsLayer {
                        translationX = -recorder.cancelProgress * 40.dp.toPx()
                        alpha = 1f - recorder.cancelProgress
                    }
            )
        }
        if (recorder.phase == VoicePhase.LOCKED) {
            IconButton(onClick = recorder::stop) {
                Icon(Icons.Rounded.Stop, contentDescription = stringResource(R.string.chat_voice_stop), tint = colors.brandPrimary)
            }
        } else {
            Spacer(Modifier.width(ZolieSpacing.md))
        }
    }
}

@Composable
private fun RecordingDot() {
    val color = ZolieTheme.colors.statusError
    if (rememberReducedMotion()) {
        Box(Modifier.size(10.dp).background(color, CircleShape))
        return
    }
    val pulse by rememberInfiniteTransition(label = "recording")
        .animateFloat(1f, 0.3f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "recordingDot")
    Box(Modifier.size(10.dp).graphicsLayer { alpha = pulse }.background(color, CircleShape))
}

/** What a voice message looks like inside its bubble. */
@Composable
internal fun VoiceBubbleContent(note: VoiceNote?, durationMs: Int, waveform: List<Float>, player: VoicePlayer, tint: Color, onLongPress: () -> Unit) {
    val colors = ZolieTheme.colors
    val current = note != null && player.currentKey == note.key
    val playing = current && player.isPlaying
    val length = if (current && player.durationMs > 0) player.durationMs else durationMs.toLong()
    val fraction = if (current && length > 0) (player.positionMs / length.toFloat()).coerceIn(0f, 1f) else 0f
    val bars = remember(note?.messageId, waveform) { waveform.ifEmpty { note?.let(player::waveform).orEmpty() } }
    val seekLabel = stringResource(R.string.chat_voice_position)
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.xs),
        modifier = Modifier.padding(horizontal = ZolieSpacing.xs, vertical = ZolieSpacing.xs)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable(enabled = note != null, role = Role.Button) { note?.let(player::toggle) }
        ) {
            if (current && player.isBuffering) {
                CircularProgressIndicator(color = tint, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
            } else {
                Icon(
                    if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(if (playing) R.string.chat_voice_pause else R.string.chat_voice_play),
                    tint = tint,
                    modifier = Modifier.size(32.dp)
                )
            }
        }
        val longPress by rememberUpdatedState(onLongPress)
        // While a finger drags, the bar follows it; the player jumps once it is lifted.
        var dragged by remember { mutableStateOf<Float?>(null) }
        Bars(
            bars = bars,
            fraction = dragged ?: fraction,
            color = tint,
            rest = tint.copy(alpha = 0.35f),
            modifier = Modifier
                .weight(1f, fill = false)
                .widthIn(max = 140.dp)
                .fillMaxWidth()
                .height(48.dp)
                .padding(vertical = 10.dp)
                .clearAndSetSemantics {
                    contentDescription = seekLabel
                    progressBarRangeInfo = ProgressBarRangeInfo(fraction, 0f..1f)
                    setProgress { target ->
                        note?.let { player.seek(it, target) }
                        note != null
                    }
                }
                .pointerInput(note) {
                    if (note == null) return@pointerInput
                    detectTapGestures(onLongPress = { longPress() }, onTap = { player.seek(note, it.x / size.width) })
                }
                .pointerInput(note) {
                    if (note == null) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = { dragged = (it.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = {
                            dragged?.let { player.seek(note, it) }
                            dragged = null
                        },
                        onDragCancel = { dragged = null }
                    ) { change, _ ->
                        change.consume()
                        dragged = (change.position.x / size.width).coerceIn(0f, 1f)
                    }
                }
        )
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(min = 44.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    ChatMediaRules.clock(if (current) dragged?.let { (it * length).toLong() } ?: player.positionMs else length),
                    style = MaterialTheme.typography.labelMedium,
                    color = tint
                )
                if (note != null && player.isUnplayed(note)) {
                    val unplayed = stringResource(R.string.chat_voice_unplayed)
                    Box(Modifier.size(8.dp).background(colors.brandPrimary, CircleShape).semantics { contentDescription = unplayed })
                }
            }
            if (current) {
                val speed = if (player.speed % 1f == 0f) player.speed.toInt().toString() else player.speed.toString()
                val label = stringResource(R.string.chat_voice_speed, speed)
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(width = 48.dp, height = 32.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = player::nextSpeed)
                        .semantics { contentDescription = label }
                ) {
                    Text(
                        "$speed×",
                        style = MaterialTheme.typography.labelMedium,
                        color = tint,
                        modifier = Modifier
                            .clearAndSetSemantics { }
                            .background(tint.copy(alpha = 0.18f), CircleShape)
                            .padding(horizontal = ZolieSpacing.sm, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

/** A waveform. Without one, as for notes recorded on another phone, all bars are equally low. */
@Composable
private fun Bars(bars: List<Float>, fraction: Float, color: Color, rest: Color, modifier: Modifier = Modifier, count: Int = VoiceRecorder.BARS) {
    Canvas(modifier) {
        val step = size.width / count
        val width = step * 0.6f
        repeat(count) { index ->
            val level = bars.getOrNull(index) ?: 0f
            val height = (size.height * (0.12f + 0.88f * level)).coerceAtLeast(width)
            drawRoundRect(
                color = if ((index + 0.5f) / count <= fraction) color else rest,
                topLeft = Offset(index * step + (step - width) / 2, (size.height - height) / 2),
                size = Size(width, height),
                cornerRadius = CornerRadius(width / 2)
            )
        }
    }
}

private const val HOLDING_BARS = 16
