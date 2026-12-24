package com.zolie.app.core.designsystem.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme

val ZOLIE_REACTIONS: List<String> = listOf("🙏", "💜", "😂", "🔥", "👏", "😍", "😮")

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ReactionPillWithPicker(
    likedByMe: Boolean,
    myReaction: String?,
    topReactions: List<String>,
    count: Int?,
    accessibilityLabel: String,
    onQuickToggle: () -> Unit,
    onSelectReaction: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    var showTray by remember { mutableStateOf(false) }

    val activeEmoji = myReaction ?: if (likedByMe) "💜" else null
    val pop = com.zolie.app.core.ui.rememberPopScale(activeEmoji)
    val displayEmojis = remember(activeEmoji, topReactions) {
        buildList {
            if (activeEmoji != null) add(activeEmoji)
            if ((count ?: 0) > 0 || activeEmoji != null) topReactions.forEach { if (it !in this && size < 2) add(it) }
        }
    }

    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .graphicsLayer {
                    scaleX = pop
                    scaleY = pop
                }
                .clip(CircleShape)
                .background(if (activeEmoji != null) colors.brandPrimaryContainer else colors.surfaceContainer)
                .border(
                    width = 1.dp,
                    color = if (activeEmoji != null) colors.brandPrimary.copy(alpha = 0.45f) else colors.borderSubtle,
                    shape = CircleShape
                )
                .combinedClickable(
                    role = Role.Button,
                    onClickLabel = accessibilityLabel,
                    onClick = {
                        if (activeEmoji == null) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onQuickToggle()
                    },
                    onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        showTray = true
                    }
                )
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (displayEmojis.isEmpty()) {
                Icon(
                    imageVector = Icons.Outlined.FavoriteBorder,
                    contentDescription = null,
                    tint = colors.iconDefault,
                    modifier = Modifier.size(20.dp)
                )
            } else {
                Text(
                    text = displayEmojis.joinToString(""),
                    fontSize = 15.sp
                )
            }
            if (count != null && count > 0) {
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = formatCompactCount(count),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (activeEmoji != null) colors.brandPrimary else colors.textPrimary
                )
            }
        }

        if (showTray) {
            val yOffsetPx = with(density) { (-62).dp.roundToPx() }
            Popup(
                alignment = Alignment.TopStart,
                offset = IntOffset(0, yOffsetPx),
                onDismissRequest = { showTray = false },
                properties = PopupProperties(focusable = true)
            ) {
                AnimatedVisibility(
                    visible = true,
                    enter = scaleIn(
                        animationSpec = spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        )
                    ) + fadeIn(),
                    exit = scaleOut() + fadeOut()
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colors.surfaceDefault,
                        shadowElevation = 8.dp,
                        modifier = Modifier
                            .border(1.dp, colors.borderDefault, CircleShape)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = ZolieSpacing.sm, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ZOLIE_REACTIONS.forEach { emoji ->
                                val selected = activeEmoji == emoji
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (selected) colors.brandPrimaryContainer else colors.surfaceDefault
                                        )
                                        .clickable {
                                            showTray = false
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onSelectReaction(emoji)
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = emoji,
                                        fontSize = if (selected) 23.sp else 21.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatCompactCount(count: Int): String = when {
    count >= 1000 -> String.format("%.1fK", count / 1000f)
    else -> count.toString()
}