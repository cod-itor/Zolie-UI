package com.zolie.app.core.designsystem.components

import android.view.HapticFeedbackConstants
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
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
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastFirstOrNull
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.zolie.app.R
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.ui.rememberAnimationsOff
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

internal val PILL_EMOJI_SIZE = 15.sp
internal val TRAY_HOVER_SLOP = 20.dp
private val EMOJI_SIZE = 30.dp
private val LIFT = 28.dp
private const val FLIGHT_MS = 380
private const val LANDED_MS = 120L

internal fun largestEmojiPx(density: Density): Float = with(density) { EMOJI_SIZE.toPx() } * ReactionTrayLayout.HOVER_SCALE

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

    /** The emoji has reached the button: the reaction counts now. */
    fun land() {
        val apply = pending
        pending = null
        apply?.invoke()
    }

    fun settle() {
        layout = null
        land()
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
        val change = awaitPointerEvent().changes.fastFirstOrNull { it.id == pointer } ?: return null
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
    val motion = remember { ReactionTrayMotion(layout, animationsOff) }

    LaunchedEffect(Unit) { motion.enter() }
    LaunchedEffect(Unit) { snapshotFlow { state.hovered }.collectLatest { motion.follow(it) } }
    LaunchedEffect(Unit) {
        tray.animateTo(1f, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium))
    }
    LaunchedEffect(state.phase) {
        when (state.phase) {
            TrayPhase.FLYING -> {
                launch { fade.animateTo(0f, tween(ZolieMotion.FAST_MS)) }
                flight.animateTo(1f, tween(FLIGHT_MS, easing = FastOutSlowInEasing))
                state.land()
                // The button shows the new emoji a few frames later; until then the landed one stays in its place.
                delay(LANDED_MS)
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
                        compositingStrategy = CompositingStrategy.ModulateAlpha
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
                TrayEmoji(state, layout, motion, index, emoji, emoji == selected, { fade.value }, { flight.value }) { onSelect(index) }
            }
            HoverLabel(state, layout, motion, emojis) { fade.value }
        }
    }
}

@Composable
private fun TrayEmoji(
    state: ReactionTrayState,
    layout: ReactionTrayLayout,
    motion: ReactionTrayMotion,
    index: Int,
    emoji: String,
    selected: Boolean,
    fade: () -> Float,
    flight: () -> Float,
    onSelect: () -> Unit
) {
    val colors = ZolieTheme.colors
    val label = reactionLabelRes(emoji)?.let { stringResource(it) } ?: emoji
    val density = LocalDensity.current
    val image = remember(emoji, density) { ReactionEmojiImages.get(emoji, largestEmojiPx(density)) }
    // The picture is drawn at its resting size; the layer does all the scaling.
    val side = with(density) { ReactionEmojiImages.sideFor(EMOJI_SIZE.toPx()) }
    Box(
        Modifier
            .graphicsLayer {
                val entered = motion.entrance(index)
                val x = motion.centerX(index)
                val y = layout.centerY - motion.lift(index) * LIFT.toPx() + (1f - entered) * 18.dp.toPx()
                val shown = motion.scale(index) * (0.3f + 0.7f * entered)
                compositingStrategy = CompositingStrategy.ModulateAlpha
                if (state.phase == TrayPhase.FLYING && state.hovered == index) {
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
                    alpha = entered.coerceIn(0f, 1f) * fade()
                }
            }
            .size(with(density) { layout.slot.toDp() })
            .drawBehind {
                if (selected && state.phase != TrayPhase.FLYING) drawCircle(colors.brandPrimaryContainer, radius = size.minDimension * 0.44f)
                val drawn = side.roundToInt()
                drawImage(
                    image,
                    dstOffset = IntOffset(((size.width - drawn) / 2).roundToInt(), ((size.height - drawn) / 2).roundToInt()),
                    dstSize = IntSize(drawn, drawn)
                )
            }
            .onActivateKey(onSelect)
            .focusable()
            .clearAndSetSemantics {
                role = Role.Button
                contentDescription = label
                this.selected = selected
                onClick { onSelect(); true }
            }
    )
}

/** The name of the hovered reaction. It is decoration: TalkBack reads the emoji buttons instead. */
@Composable
private fun HoverLabel(state: ReactionTrayState, layout: ReactionTrayLayout, motion: ReactionTrayMotion, emojis: List<String>, fade: () -> Float) {
    val colors = ZolieTheme.colors
    val style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold, color = colors.surfaceDefault)
    val measurer = rememberTextMeasurer(cacheSize = emojis.size)
    val names = emojis.map { emoji -> reactionLabelRes(emoji)?.let { stringResource(it) }.orEmpty() }
    // Every name is measured up front, so hovering only swaps which one is drawn.
    val texts = remember(names, style, measurer) { names.map { measurer.measure(it, style, maxLines = 1, softWrap = false) } }
    with(LocalDensity.current) {
        val width = texts.maxOf { it.size.width } + 20.dp.toPx()
        val height = texts.maxOf { it.size.height } + 6.dp.toPx()
        Box(
            Modifier
                .graphicsLayer {
                    val half = (texts.getOrNull(motion.labelled)?.size?.width ?: 0) / 2f + 10.dp.toPx()
                    val left = minOf(8.dp.toPx(), layout.left) + half
                    val right = maxOf(left, layout.left + layout.width - half)
                    translationX = motion.labelX().coerceIn(left, right) - size.width / 2
                    // Just over the top of the lifted emoji.
                    translationY = layout.centerY - LIFT.toPx() - EMOJI_SIZE.toPx() * ReactionTrayLayout.HOVER_SCALE * 0.6f - 4.dp.toPx() - size.height
                    transformOrigin = TransformOrigin(0.5f, 1f)
                    compositingStrategy = CompositingStrategy.ModulateAlpha
                    val shown = motion.labelShown()
                    scaleX = 0.7f + 0.3f * shown
                    scaleY = scaleX
                    alpha = if (state.phase == TrayPhase.FLYING) 0f else shown.coerceIn(0f, 1f) * fade()
                }
                .size(width.toDp(), height.toDp())
                .drawBehind {
                    val text = texts.getOrNull(motion.labelled) ?: return@drawBehind
                    val pill = Size(text.size.width + 20.dp.toPx(), size.height)
                    drawRoundRect(colors.surfaceInverse, Offset((size.width - pill.width) / 2, 0f), pill, CornerRadius(pill.height / 2))
                    drawText(text, topLeft = Offset((size.width - text.size.width) / 2, (size.height - text.size.height) / 2))
                }
        )
    }
}
