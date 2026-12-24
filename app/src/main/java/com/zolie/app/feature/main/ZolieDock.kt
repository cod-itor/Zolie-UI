package com.zolie.app.feature.main

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PersonOutline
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.CountBadge
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme

enum class MainTab(
    @param:StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME(R.string.tab_home, Icons.Filled.Home, Icons.Outlined.Home),
    CLIPS(R.string.tab_clips, Icons.Filled.VideoLibrary, Icons.Outlined.VideoLibrary),
    SNEH(R.string.tab_sneh, Icons.Filled.Favorite, Icons.Outlined.FavoriteBorder),
    ME(R.string.tab_me, Icons.Filled.Person, Icons.Outlined.PersonOutline)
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

@Composable
fun ZolieDock(
    items: List<DockItem>,
    selected: DockItem?,
    onSelect: (DockItem) -> Unit,
    onCreateClick: () -> Unit,
    modifier: Modifier = Modifier,
    badges: Map<DockItem, DockBadge> = emptyMap(),
    applyInsets: Boolean = true,
    compact: Boolean = false
) {
    val colors = ZolieTheme.colors
    val many = items.size >= DockRules.MAX

    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (applyInsets) Modifier.navigationBarsPadding() else Modifier)
            .padding(horizontal = if (compact) ZolieSpacing.sm else ZolieSpacing.lg, vertical = ZolieSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(if (compact) ZolieSpacing.sm else ZolieSpacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .shadow(elevation = 10.dp, shape = CircleShape, clip = false)
                .clip(CircleShape)
                .background(colors.surfaceDefault)
                .border(1.dp, colors.borderSubtle, CircleShape)
                .animateContentSize()
                .padding(ZolieSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            items.forEach { item ->
                key(item) {
                    DockButton(item, item == selected, badges[item], showLabel = !many, onClick = { onSelect(item) })
                }
            }
        }

        // Create FAB
        val fabInteraction = remember { MutableInteractionSource() }
        val fabPressed by fabInteraction.collectIsPressedAsState()
        val fabScale by animateFloatAsState(
            targetValue = if (fabPressed) 0.92f else 1f,
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            label = "fabScale"
        )
        Box(
            modifier = Modifier
                .size(64.dp)
                .graphicsLayer {
                    scaleX = fabScale
                    scaleY = fabScale
                }
                .shadow(elevation = 12.dp, shape = CircleShape, clip = false)
                .clip(CircleShape)
                .background(colors.brandPrimary)
                .clickable(
                    interactionSource = fabInteraction,
                    indication = LocalIndication.current,
                    onClick = onCreateClick
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = stringResource(R.string.composer_title),
                tint = colors.brandOnPrimary,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}

@Composable
private fun RowScope.DockButton(item: DockItem, selected: Boolean, badge: DockBadge?, showLabel: Boolean, onClick: () -> Unit) {
    val colors = ZolieTheme.colors
    val tabWeight by animateFloatAsState(
        targetValue = if (selected && showLabel) 1.85f else 1f,
        animationSpec = tween(ZolieMotion.STANDARD_MS, easing = FastOutSlowInEasing),
        label = "dockWeight"
    )
    val pillBg by animateColorAsState(
        targetValue = if (selected) colors.brandPrimaryContainer else Color.Transparent,
        animationSpec = tween(ZolieMotion.FAST_MS),
        label = "dockPillBg"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) colors.brandPrimary else colors.iconInactive,
        animationSpec = tween(ZolieMotion.FAST_MS),
        label = "dockContent"
    )
    val label = stringResource(item.labelRes)
    Row(
        modifier = Modifier
            .weight(tabWeight)
            .height(48.dp)
            .clip(CircleShape)
            .background(pillBg)
            .clickable(role = Role.Tab, onClickLabel = label, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = if (selected && showLabel) 12.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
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
                badge.count > 0 -> CountBadge(count = badge.count, modifier = Modifier.align(Alignment.TopEnd).offset(x = 8.dp, y = (-6).dp))
                badge.dot -> Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 2.dp, y = (-1).dp)
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(colors.brandAccent)
                )
            }
        }
        AnimatedVisibility(
            visible = selected && showLabel,
            enter = fadeIn(tween(ZolieMotion.FAST_MS)) + expandHorizontally(tween(ZolieMotion.STANDARD_MS, easing = FastOutSlowInEasing)),
            exit = fadeOut(tween(ZolieMotion.FAST_MS)) + shrinkHorizontally(tween(ZolieMotion.FAST_MS, easing = FastOutSlowInEasing))
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = contentColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

