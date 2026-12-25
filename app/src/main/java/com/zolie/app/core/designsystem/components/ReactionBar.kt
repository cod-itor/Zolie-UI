package com.zolie.app.core.designsystem.components

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.ui.rememberAnimationsOff
import com.zolie.app.core.ui.rememberPopScale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

val ZOLIE_REACTIONS: List<String> = listOf("🙏", "💜", "😂", "🔥", "👏", "😍", "😮")

private val PILL_PADDING = 12.dp

/** Tap to like. Hold for the reaction tray, then slide to an emoji and let go, or lift and tap one. */
@Composable
fun ReactionPillWithPicker(
    likedByMe: Boolean,
    myReaction: String?,
    topReactions: List<String>,
    count: Int?,
    accessibilityLabel: String,
    onQuickToggle: () -> Unit,
    onSelectReaction: (String) -> Unit,
    modifier: Modifier = Modifier,
    plain: Boolean = false,
    likedTint: Color = Color.Unspecified,
    label: String? = null
) {
    val colors = ZolieTheme.colors
    val haptic = LocalHapticFeedback.current
    val view = LocalView.current
    val density = LocalDensity.current
    val screenWidth = LocalWindowInfo.current.containerSize.width
    val topInset = WindowInsets.statusBars.getTop(density)
    val animationsOff = rememberAnimationsOff()
    val scope = rememberCoroutineScope()
    val interactions = remember { MutableInteractionSource() }
    val tray = remember { ReactionTrayState() }
    val button = remember { ButtonPlace() }

    val activeEmoji = myReaction ?: if (likedByMe) "💜" else null
    val pop = rememberPopScale(activeEmoji)
    val displayEmojis = remember(activeEmoji, topReactions) {
        buildList {
            if (activeEmoji != null) add(activeEmoji)
            if ((count ?: 0) > 0 || activeEmoji != null) topReactions.forEach { if (it !in this && size < 2) add(it) }
        }
    }

    val quickToggle by rememberUpdatedState {
        if (activeEmoji == null) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        onQuickToggle()
    }
    val select by rememberUpdatedState { index: Int ->
        val emoji = ZOLIE_REACTIONS[index]
        val apply = onSelectReaction
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        // Choosing the current reaction takes it back, so nothing flies to the button.
        tray.select(index, fly = !animationsOff && emoji != activeEmoji) { apply(emoji) }
    }
    val openTray by rememberUpdatedState { dragging: Boolean ->
        button.coordinates?.takeIf { it.isAttached }?.let { place ->
            val at = place.positionInWindow()
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            with(density) {
                ReactionTrayLayout.place(
                    anchorLeft = at.x,
                    anchorTop = at.y,
                    anchorWidth = place.size.width.toFloat(),
                    anchorHeight = place.size.height.toFloat(),
                    screenWidth = screenWidth.toFloat(),
                    topInset = topInset.toFloat(),
                    count = ZOLIE_REACTIONS.size,
                    maxSlot = 48.dp.toPx(),
                    height = 56.dp.toPx(),
                    padding = 4.dp.toPx(),
                    margin = 8.dp.toPx(),
                    gap = 8.dp.toPx(),
                    headroom = 72.dp.toPx(),
                    targetInset = PILL_PADDING.toPx() + PILL_EMOJI_SIZE.toPx() * 0.6f
                )
            }.also { tray.open(it, dragging) }
        }
    }
    val reactLabel = stringResource(R.string.reaction_a11y_react)

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .onGloballyPositioned { button.coordinates = it }
                .pointerInput(density) {
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        val press = PressInteraction.Press(down.position)
                        scope.launch { interactions.emit(press) }
                        // Ready before the long press opens the tray.
                        scope.launch(Dispatchers.Default) { ReactionEmojiImages.warmUp(ZOLIE_REACTIONS, largestEmojiPx(density)) }
                        val gesture = ReactionGesture(viewConfiguration.touchSlop, TRAY_HOVER_SLOP.toPx())
                        var done = false
                        try {
                            val held = try {
                                withTimeout(viewConfiguration.longPressTimeoutMillis) {
                                    waitForUpOrCancellation()?.let {
                                        it.consume()
                                        if (gesture.release() == ReactionRelease.Tap) quickToggle()
                                    }
                                }
                                false
                            } catch (_: PointerEventTimeoutCancellationException) {
                                true
                            }
                            val layout = if (held) openTray(true) else null
                            if (layout == null) {
                                done = true
                                return@awaitEachGesture
                            }
                            fun toOverlay(local: Offset): Offset {
                                val window = button.coordinates?.takeIf { it.isAttached }?.localToWindow(local) ?: local
                                return Offset(window.x, window.y - layout.overlayTop)
                            }
                            val start = toOverlay(down.position)
                            gesture.longPress(layout, start.x, start.y)
                            val release = trackReactionDrag(down.id, gesture, ::toOverlay) {
                                tray.hovered = it
                                if (it != ReactionTrayLayout.NONE) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            }
                            done = true
                            when (release) {
                                is ReactionRelease.Select -> select(release.index)
                                ReactionRelease.KeepOpen -> tray.keepOpen()
                                else -> tray.close()
                            }
                        } finally {
                            if (!done) tray.close()
                            scope.launch { interactions.emit(PressInteraction.Release(press)) }
                        }
                    }
                }
                .onActivateKey { quickToggle() }
                .focusable(interactionSource = interactions)
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    onClick(accessibilityLabel) { quickToggle(); true }
                    onLongClick(reactLabel) { openTray(false) != null }
                    customActions = listOf(CustomAccessibilityAction(reactLabel) { openTray(false) != null })
                }
                .graphicsLayer {
                    scaleX = pop
                    scaleY = pop
                }
                .clip(CircleShape)
                .then(
                    if (plain) {
                        Modifier
                    } else {
                        Modifier
                            .background(if (activeEmoji != null) colors.brandPrimaryContainer else colors.surfaceContainer)
                            .border(
                                width = 1.dp,
                                color = if (activeEmoji != null) colors.brandPrimary.copy(alpha = 0.45f) else colors.borderSubtle,
                                shape = CircleShape
                            )
                    }
                )
                .indication(interactions, LocalIndication.current)
                .padding(horizontal = if (plain) 6.dp else PILL_PADDING, vertical = if (plain) 11.dp else 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (plain) {
                val iconSize = if (label != null) 20.dp else 26.dp
                when (activeEmoji) {
                    null -> Icon(Icons.Outlined.FavoriteBorder, contentDescription = null, tint = if (label != null) colors.textSecondary else colors.iconDefault, modifier = Modifier.size(iconSize))
                    "💜" -> Icon(Icons.Filled.Favorite, contentDescription = null, tint = likedTint.takeOrElse { colors.brandAccent }, modifier = Modifier.size(iconSize))
                    else -> Text(text = activeEmoji, fontSize = PILL_EMOJI_SIZE)
                }
                if (label != null) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = if (activeEmoji != null) likedTint.takeOrElse { colors.brandAccent } else colors.textSecondary
                    )
                }
            } else if (displayEmojis.isEmpty()) {
                Icon(
                    imageVector = Icons.Outlined.FavoriteBorder,
                    contentDescription = null,
                    tint = colors.iconDefault,
                    modifier = Modifier.size(20.dp)
                )
            } else {
                Text(
                    text = displayEmojis.joinToString(""),
                    fontSize = PILL_EMOJI_SIZE
                )
            }
            if (count != null && count > 0 && label == null) {
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = formatCompactCount(count),
                    style = if (plain) MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold) else MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (activeEmoji != null && !plain) colors.brandPrimary else colors.textPrimary
                )
            }
        }

        ReactionTrayPopup(tray, ZOLIE_REACTIONS, activeEmoji) { select(it) }
    }
}

/** Not state: only read when a gesture needs it, so scrolling a list doesn't recompose the buttons. */
private class ButtonPlace {
    var coordinates: LayoutCoordinates? = null
}

private fun formatCompactCount(count: Int): String = when {
    count >= 1000 -> String.format("%.1fK", count / 1000f)
    else -> count.toString()
}
