package com.zolie.app.feature.main

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.CountBadge
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.ui.rememberAnimationsOff

enum class MainTab(
    @param:StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME(R.string.tab_home, ZolieIcons.HomeFilled, ZolieIcons.Home),
    CLIPS(R.string.tab_clips, ZolieIcons.VideoLibraryFilled, ZolieIcons.VideoLibrary),
    SNEH(R.string.tab_sneh, ZolieIcons.FavoriteFilled, ZolieIcons.Favorite),
    ME(R.string.tab_me, ZolieIcons.PersonFilled, ZolieIcons.Person)
}

/** What a bar item shows on top of its icon: a number, or just a dot. */
data class DockBadge(val count: Long = 0, val dot: Boolean = false)

@Composable
fun ZolieDock(
    selectedTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    onCreateClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ZolieDock(
        items = DockRules.DEFAULT,
        selected = DockItem.entries.firstOrNull { it.tab == selectedTab },
        onSelect = { item -> item.tab?.let(onSelectTab) },
        onCreateClick = onCreateClick,
        modifier = modifier
    )
}

private val DOCK_HEIGHT = 64.dp
private val CREATE_SIZE = 52.dp

/**
 * The floating bar: one translucent pill that holds the tabs and the create button. A soft gradient blob
 * slides behind the active tab; only the active tab shows its name.
 */
@Composable
fun ZolieDock(
    items: List<DockItem>,
    selected: DockItem?,
    onSelect: (DockItem) -> Unit,
    onCreateClick: () -> Unit,
    modifier: Modifier = Modifier,
    badges: Map<DockItem, DockBadge> = emptyMap(),
    applyInsets: Boolean = true,
    compact: Boolean = false,
    showCreate: Boolean = true,
    indicatorShift: Float = 0f
) {
    val colors = ZolieTheme.colors
    val haptic = LocalHapticFeedback.current
    val reduced = rememberAnimationsOff()
    val glow = colors.brandPrimary.copy(alpha = if (colors.isDark) 0.35f else 0.22f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .then(if (applyInsets) Modifier.navigationBarsPadding() else Modifier)
            .padding(horizontal = if (compact) ZolieSpacing.sm else ZolieSpacing.lg, vertical = ZolieSpacing.md)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(DOCK_HEIGHT)
                .shadow(elevation = 18.dp, shape = CircleShape, clip = false, ambientColor = glow, spotColor = glow)
                .clip(CircleShape)
                .background(colors.surfaceDefault.copy(alpha = 0.94f))
                .background(
                    Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = if (colors.isDark) 0.07f else 0.55f), Color.Transparent)
                    )
                )
                .border(
                    1.dp,
                    Brush.verticalGradient(listOf(Color.White.copy(alpha = if (colors.isDark) 0.16f else 0.9f), colors.borderSubtle)),
                    CircleShape
                )
                .padding(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                val slot = if (items.isEmpty()) maxWidth else maxWidth / items.size
                val index = items.indexOf(selected)
                val indicatorX by animateDpAsState(
                    targetValue = slot * index.coerceAtLeast(0),
                    animationSpec = if (reduced) snap() else spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
                    label = "dockIndicator"
                )
                if (index >= 0) {
                    Box(
                        Modifier
                            .offset(x = indicatorX + slot * indicatorShift)
                            .width(slot)
                            .fillMaxHeight()
                            .padding(horizontal = 2.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(colors.brandPrimary.copy(alpha = 0.24f), colors.brandAccent.copy(alpha = 0.16f))
                                )
                            )
                    )
                }
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    items.forEach { item ->
                        key(item) {
                            DockButton(
                                item = item,
                                selected = item == selected,
                                badge = badges[item],
                                onClick = {
                                    if (item != selected) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                    onSelect(item)
                                },
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.width(6.dp))
            if (showCreate) CreateButton(onCreateClick) else Spacer(Modifier.size(CREATE_SIZE))
        }
    }
}

@Composable
private fun CreateButton(onClick: () -> Unit) {
    val colors = ZolieTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.9f else 1f, spring(stiffness = Spring.StiffnessMediumLow), label = "createScale")
    Box(
        modifier = Modifier
            .size(CREATE_SIZE)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(colors.brandAccent, colors.brandPrimary)))
            .clickable(interactionSource = interaction, indication = LocalIndication.current, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(ZolieIcons.Add, contentDescription = stringResource(R.string.composer_title), tint = Color.White, modifier = Modifier.size(28.dp))
    }
}

@Composable
private fun DockButton(item: DockItem, selected: Boolean, badge: DockBadge?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    val contentColor by animateColorAsState(
        targetValue = if (selected) colors.brandPrimary else colors.iconInactive,
        animationSpec = tween(ZolieMotion.FAST_MS),
        label = "dockContent"
    )
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.88f else 1f, spring(stiffness = Spring.StiffnessMedium), label = "dockPress")
    val label = stringResource(item.labelRes)
    Column(
        modifier = modifier
            .clip(CircleShape)
            .clickable(interactionSource = interaction, indication = null, role = Role.Tab, onClickLabel = label, onClick = onClick)
            .semantics { this.selected = selected }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box {
            Icon(
                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(24.dp)
            )
            when {
                badge == null -> Unit
                badge.count > 0 -> CountBadge(count = badge.count, modifier = Modifier.align(Alignment.TopEnd).offset(x = 10.dp, y = (-6).dp))
                badge.dot -> Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 3.dp, y = (-1).dp)
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(colors.brandAccent)
                )
            }
        }
        AnimatedVisibility(
            visible = selected,
            enter = fadeIn(tween(ZolieMotion.FAST_MS)) + expandVertically(tween(ZolieMotion.STANDARD_MS, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(ZolieMotion.FAST_MS)) + shrinkVertically(tween(ZolieMotion.FAST_MS, easing = FastOutSlowInEasing))
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = contentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}
