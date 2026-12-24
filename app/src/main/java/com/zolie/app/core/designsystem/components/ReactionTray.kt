package com.zolie.app.core.designsystem.components

import android.view.HapticFeedbackConstants
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.zolie.app.R
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.ui.rememberAnimationsOff
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal val PILL_EMOJI_SIZE = 15.sp
internal val TRAY_HOVER_SLOP = 20.dp
private val EMOJI_SIZE = 30.dp
private val LIFT = 28.dp
private const val STAGGER_MS = 25L
private const val FLIGHT_MS = 380

/** What a reaction is called, for the bubble over the tray and for TalkBack. */
@StringRes
fun reactionLabelRes(emoji: String): Int? = when (emoji) {
    "🙏" -> R.string.reaction_thanks
    "💜" -> R.string.reaction_love
    "😂" -> R.string.reaction_haha
    "🔥" -> R.string.reaction_fire
    "👏" -> R.string.reaction_bravo
    "😍" -> R.string.reaction_adore
    "😮" -> R.string.reaction_wow
    else -> null
}

internal enum class TrayPhase {
    /** The finger that opened the tray is still down on the button. */
    DRAGGING,

    /** Waiting for a tap. */
    OPEN,

    /** The chosen emoji is on its way to the button. */
    FLYING,
    CLOSING
}

@Stable
internal class ReactionTrayState {
    var layout by mutableStateOf<ReactionTrayLayout?>(null)
        private set
    var phase by mutableStateOf(TrayPhase.CLOSING)
        private set
    var hovered by mutableIntStateOf(ReactionTrayLayout.NONE)
    var session by mutableIntStateOf(0)
        private set
    private var pending: (() -> Unit)? = null

    fun open(layout: ReactionTrayLayout, dragging: Boolean) {
        settle()
        session++
        hovered = ReactionTrayLayout.NONE
        phase = if (dragging) TrayPhase.DRAGGING else TrayPhase.OPEN
        this.layout = layout
    }

    fun keepOpen() {
        phase = TrayPhase.OPEN
    }

    fun close() {
        if (phase == TrayPhase.FLYING) return
        hovered = ReactionTrayLayout.NONE
        phase = TrayPhase.CLOSING
    }

    /** [apply] runs once the emoji has landed, or at once if the button leaves the screen before that. */
    fun select(index: Int, fly: Boolean, apply: () -> Unit) {
        if (pending != null) return
        pending = apply
        hovered = index
        phase = if (fly) TrayPhase.FLYING else TrayPhase.CLOSING
    }

    fun settle() {
        layout = null
        val apply = pending
        pending = null
        apply?.invoke()
    }
}

/** Follows one finger until it lifts. Null means the system took the gesture away. */
internal suspend fun AwaitPointerEventScope.trackReactionDrag(
    pointer: PointerId,
    gesture: ReactionGesture,
    toOverlay: (Offset) -> Offset,
    onHover: (Int) -> Unit
): ReactionRelease? {
    while (true) {
        val change = awaitPointerEvent().changes.firstOrNull { it.id == pointer } ?: return null
        if (change.isConsumed) return null
        if (!change.pressed) {
            change.consume()
            return gesture.release()
        }
        val at = toOverlay(change.position)
        if (gesture.moveTo(at.x, at.y)) onHover(gesture.hovered)
        change.consume()
    }
}

/** Enter, space and the d-pad centre, for people who use a keyboard. */
internal fun Modifier.onActivateKey(action: () -> Unit): Modifier = onKeyEvent {
    val activates = it.key == Key.Enter || it.key == Key.NumPadEnter || it.key == Key.DirectionCenter || it.key == Key.Spacebar
    if (activates && it.type == KeyEventType.KeyUp) action()
    activates
}

/** The tray, its label bubble and the flight to the button, drawn in one overlay above the screen. */
@Composable
internal fun ReactionTrayPopup(
    state: ReactionTrayState,
    emojis: List<String>,
    selected: String?,
    onSelect: (Int) -> Unit
) {
    val layout = state.layout ?: return
    val position = remember(layout) {
        object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) =
                IntOffset(0, layout.overlayTop.roundToInt())
        }
    }
    Popup(
        popupPositionProvider = position,
        onDismissRequest = { if (state.phase == TrayPhase.OPEN) state.close() },
        // Taking focus while the finger is still on the button could end its gesture.
        properties = PopupProperties(focusable = state.phase == TrayPhase.OPEN, clippingEnabled = false)
    ) {
        key(state.session) { TrayOverlay(state, layout, emojis, selected, onSelect) }
    }
}

@Composable
private fun TrayOverlay(
    state: ReactionTrayState,
    layout: ReactionTrayLayout,
    emojis: List<String>,
    selected: String?,
    onSelect: (Int) -> Unit
) {
    val colors = ZolieTheme.colors
    val density = LocalDensity.current
    val view = LocalView.current
    val animationsOff = rememberAnimationsOff()
    val currentOnSelect by rememberUpdatedState(onSelect)
    val tray = remember { Animatable(0f) }
    val fade = remember { Animatable(1f) }
    val flight = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        tray.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium))
    }
    LaunchedEffect(state.phase) {
        when (state.phase) {
            TrayPhase.FLYING -> {
                launch { fade.animateTo(0f, tween(ZolieMotion.FAST_MS)) }
                flight.animateTo(1f, tween(FLIGHT_MS, easing = FastOutSlowInEasing))
                state.settle()
            }
            TrayPhase.CLOSING -> {
                fade.animateTo(0f, tween(ZolieMotion.FAST_MS))
                state.settle()
            }
            else -> Unit
        }
    }
    val session = state.session
    DisposableEffect(Unit) {
        onDispose { if (state.session == session) state.settle() }
    }

    val paneName = stringResource(R.string.reaction_tray)
    with(density) {
        Box(
            Modifier
                .size(layout.overlayWidth.toDp(), layout.overlayHeight.toDp())
                .semantics { paneTitle = paneName }
                .pointerInput(layout) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        if (state.phase != TrayPhase.OPEN) return@awaitEachGesture
                        down.consume()
                        val gesture = ReactionGesture(viewConfiguration.touchSlop, TRAY_HOVER_SLOP.toPx())
                        gesture.pressTray(layout, down.position.x, down.position.y)
                        state.hovered = gesture.hovered
                        val release = trackReactionDrag(down.id, gesture, { it }) {
                            state.hovered = it
                            if (it != ReactionTrayLayout.NONE) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                        if (release is ReactionRelease.Select) currentOnSelect(release.index) else state.close()
                    }
                }
        ) {
            Box(
                Modifier
                    .graphicsLayer {
                        translationX = layout.left
                        translationY = layout.top
                        transformOrigin = TransformOrigin(
                            ((layout.targetX - layout.left) / layout.width).coerceIn(0f, 1f),
                            if (layout.targetY > layout.top) 1f else 0f
                        )
                        val scale = 0.6f + 0.4f * tray.value
                        scaleX = scale
                        scaleY = scale
                        alpha = tray.value.coerceIn(0f, 1f) * fade.value
                        shadowElevation = 10.dp.toPx()
                        shape = CircleShape
                        clip = true
                        ambientShadowColor = colors.brandPrimary
                        spotShadowColor = colors.brandPrimary
                    }
                    .size(layout.width.toDp(), layout.height.toDp())
                    .background(Brush.verticalGradient(listOf(colors.surfaceDefault, lerp(colors.surfaceDefault, colors.brandPrimaryContainer, 0.45f))))
                    .border(1.dp, colors.brandPrimary.copy(alpha = 0.16f), CircleShape)
            )
            emojis.forEachIndexed { index, emoji ->
                TrayEmoji(state, layout, index, emoji, emoji == selected, animationsOff, { fade.value }, { flight.value }) { onSelect(index) }
            }
            HoverLabel(state, layout, emojis) { fade.value }
        }
    }
}

@Composable
private fun TrayEmoji(
    state: ReactionTrayState,
    layout: ReactionTrayLayout,
    index: Int,
    emoji: String,
    selected: Boolean,
    animationsOff: Boolean,
    fade: () -> Float,
    flight: () -> Float,
    onSelect: () -> Unit
) {
    val colors = ZolieTheme.colors
    val label = reactionLabelRes(emoji)?.let { stringResource(it) } ?: emoji
    val centerX = remember { Animatable(layout.centerOf(index, ReactionTrayLayout.NONE)) }
    val scale = remember { Animatable(1f) }
    val lift = remember { Animatable(0f) }
    // Drives the springs straight from the hovered index, so a moving finger redraws the tray without recomposing it.
    LaunchedEffect(Unit) {
        val follow = spring<Float>(dampingRatio = 0.72f, stiffness = 650f)
        snapshotFlow { state.hovered }.collect { hovered ->
            launch { centerX.animateTo(layout.centerOf(index, hovered), follow) }
            launch { scale.animateTo(layout.scaleOf(index, hovered), follow) }
            launch { lift.animateTo(if (hovered == index) 1f else 0f, follow) }
        }
    }
    val enter = remember { Animatable(if (animationsOff) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!animationsOff) {
            delay(index * STAGGER_MS)
            enter.animateTo(1f, spring(dampingRatio = 0.6f, stiffness = 500f))
        }
    }
    with(LocalDensity.current) {
        Box(
            Modifier
                .graphicsLayer {
                    val flies = state.phase == TrayPhase.FLYING && state.hovered == index
                    val x = centerX.value
                    val y = layout.centerY - lift.value * LIFT.toPx() + (1f - enter.value) * 18.dp.toPx()
                    val shown = scale.value * (0.3f + 0.7f * enter.value)
                    if (flies) {
                        val t = flight()
                        // A quadratic curve that rises a little before it drops onto the button.
                        val topY = minOf(y, layout.targetY) - 44.dp.toPx()
                        val midX = (x + layout.targetX) / 2
                        val u = 1f - t
                        translationX = u * u * x + 2 * u * t * midX + t * t * layout.targetX - size.width / 2
                        translationY = u * u * y + 2 * u * t * topY + t * t * layout.targetY - size.height / 2
                        val end = PILL_EMOJI_SIZE.toPx() / EMOJI_SIZE.toPx()
                        scaleX = shown + (end - shown) * t
                        scaleY = scaleX
                    } else {
                        translationX = x - size.width / 2
                        translationY = y - size.height / 2
                        scaleX = shown
                        scaleY = shown
                        alpha = enter.value.coerceIn(0f, 1f) * fade()
                    }
                }
                .size(layout.slot.toDp())
                .drawBehind {
                    if (selected && state.phase != TrayPhase.FLYING) drawCircle(colors.brandPrimaryContainer, radius = size.minDimension * 0.44f)
                }
                .onActivateKey(onSelect)
                .focusable()
                .clearAndSetSemantics {
                    role = Role.Button
                    contentDescription = label
                    this.selected = selected
                    onClick { onSelect(); true }
                },
            contentAlignment = Alignment.Center
        ) {
            // Sized in dp: a larger system font must not push emojis out of the tray.
            Text(emoji, fontSize = EMOJI_SIZE.toSp(), lineHeight = (EMOJI_SIZE * 1.2f).toSp(), softWrap = false)
        }
    }
}

/** The name of the hovered reaction. It is decoration: TalkBack reads the emoji buttons instead. */
@Composable
private fun HoverLabel(state: ReactionTrayState, layout: ReactionTrayLayout, emojis: List<String>, fade: () -> Float) {
    val colors = ZolieTheme.colors
    val hovered = state.hovered
    var last by remember { mutableIntStateOf(ReactionTrayLayout.NONE) }
    if (hovered != ReactionTrayLayout.NONE && last != hovered) last = hovered
    val text = emojis.getOrNull(last)?.let(::reactionLabelRes)?.let { stringResource(it) } ?: return
    val shown = animateFloatAsState(
        if (hovered != ReactionTrayLayout.NONE && state.phase != TrayPhase.FLYING) 1f else 0f,
        spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMedium),
        label = "labelShown"
    )
    val centerX = animateFloatAsState(layout.centerOf(last, last), spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium), label = "labelX")
    Box(
        Modifier
            .graphicsLayer {
                val edge = 8.dp.toPx()
                val right = (layout.left + layout.width - size.width).coerceAtLeast(edge)
                translationX = (centerX.value - size.width / 2).coerceIn(minOf(edge, right), right)
                // Just over the top of the lifted emoji.
                translationY = layout.centerY - LIFT.toPx() - EMOJI_SIZE.toPx() * ReactionTrayLayout.HOVER_SCALE * 0.6f - 4.dp.toPx() - size.height
                transformOrigin = TransformOrigin(0.5f, 1f)
                val scale = 0.7f + 0.3f * shown.value
                scaleX = scale
                scaleY = scale
                alpha = shown.value.coerceIn(0f, 1f) * fade()
            }
            .clearAndSetSemantics { }
            .background(colors.surfaceInverse, CircleShape)
            .padding(horizontal = 10.dp, vertical = 3.dp)
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = colors.surfaceDefault,
            maxLines = 1,
            softWrap = false
        )
    }
}
