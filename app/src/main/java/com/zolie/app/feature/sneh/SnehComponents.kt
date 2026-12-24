package com.zolie.app.feature.sneh

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.ui.CursorPager

internal val SnehDockSpace = 112.dp

@Composable
internal fun SnehPhoto(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    iconSize: Dp = 40.dp
) {
    val colors = ZolieTheme.colors
    Box(
        modifier = modifier.background(colors.brandPrimaryContainer),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Outlined.Person,
            contentDescription = if (url.isNullOrBlank()) contentDescription else null,
            tint = colors.brandPrimary.copy(alpha = 0.6f),
            modifier = Modifier.size(iconSize)
        )
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = contentDescription,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

@Composable
internal fun SnehPanel(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = ZolieTheme.colors
    val shape = RoundedCornerShape(ZolieRadius.xl)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surfaceDefault)
            .border(1.dp, colors.borderSubtle, shape)
            .padding(ZolieSpacing.lg),
        content = content
    )
}

@Composable
internal fun SnehTag(text: String, modifier: Modifier = Modifier, highlighted: Boolean = false) {
    val colors = ZolieTheme.colors
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = if (highlighted) colors.brandAccent else colors.textPrimary,
        modifier = modifier
            .clip(CircleShape)
            .background(if (highlighted) colors.brandAccentContainer else colors.surfaceContainer)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SnehTagFlow(tags: List<String>, modifier: Modifier = Modifier, highlighted: Boolean = false) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
    ) {
        tags.forEach { SnehTag(text = it, highlighted = highlighted) }
    }
}

@Composable
internal fun SnehChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    singleChoice: Boolean = false
) {
    val colors = ZolieTheme.colors
    val container by animateColorAsState(
        targetValue = if (selected) colors.brandPrimaryContainer else colors.surfaceDefault,
        animationSpec = tween(ZolieMotion.FAST_MS),
        label = "snehChipContainer"
    )
    val content = if (selected) colors.brandOnPrimaryContainer else colors.textPrimary
    val interaction = if (singleChoice) {
        Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
    } else {
        Modifier.toggleable(value = selected, role = Role.Checkbox, onValueChange = { onClick() })
    }
    Row(
        modifier = modifier
            .heightIn(min = 40.dp)
            .clip(CircleShape)
            .background(container)
            .border(1.dp, if (selected) colors.brandPrimary else colors.borderDefault, CircleShape)
            .then(interaction)
            .padding(horizontal = ZolieSpacing.lg),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (selected) {
            Icon(
                imageVector = Icons.Outlined.Check,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = content
        )
    }
}

@Composable
internal fun SnehMessageState(
    icon: ImageVector,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    footnote: String? = null,
    primaryLabel: String? = null,
    onPrimary: () -> Unit = {},
    primaryLoading: Boolean = false,
    secondaryLabel: String? = null,
    onSecondary: () -> Unit = {}
) {
    val colors = ZolieTheme.colors
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = ZolieSpacing.xxl)
            .padding(top = ZolieSpacing.xxl, bottom = SnehDockSpace),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        SnehIconBubble(icon)
        Spacer(modifier = Modifier.height(ZolieSpacing.lg))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = colors.textPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(ZolieSpacing.sm))
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.Center
        )
        if (footnote != null) {
            Spacer(modifier = Modifier.height(ZolieSpacing.md))
            Text(
                text = footnote,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary,
                textAlign = TextAlign.Center
            )
        }
        if (primaryLabel != null) {
            Spacer(modifier = Modifier.height(ZolieSpacing.xl))
            ZolieButton(
                text = primaryLabel,
                onClick = onPrimary,
                modifier = Modifier.fillMaxWidth(),
                size = ZolieButtonSize.Pill,
                loading = primaryLoading
            )
        }
        if (secondaryLabel != null) {
            Spacer(modifier = Modifier.height(ZolieSpacing.sm))
            ZolieButton(
                text = secondaryLabel,
                onClick = onSecondary,
                modifier = Modifier.fillMaxWidth(),
                style = ZolieButtonStyle.Tonal,
                size = ZolieButtonSize.Pill
            )
        }
    }
}

@Composable
internal fun SnehIconBubble(icon: ImageVector, modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    Box(
        modifier = modifier
            .size(84.dp)
            .clip(CircleShape)
            .background(colors.brandAccentContainer),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.brandAccent,
            modifier = Modifier.size(36.dp)
        )
    }
}

@Composable
internal fun SnehSkeletonBlock(modifier: Modifier = Modifier, shape: Shape = RoundedCornerShape(ZolieRadius.md)) {
    val colors = ZolieTheme.colors
    val transition = rememberInfiniteTransition(label = "snehSkeleton")
    val pulse by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse),
        label = "snehSkeletonAlpha"
    )
    Box(
        modifier = modifier
            .alpha(pulse)
            .clip(shape)
            .background(if (colors.isDark) colors.surfaceContainer else colors.borderSubtle)
    )
}

@Composable
internal fun SnehDeckSkeleton(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(ZolieSpacing.md)
    ) {
        SnehSkeletonBlock(modifier = Modifier.width(180.dp).height(12.dp), shape = CircleShape)
        SnehSkeletonBlock(modifier = Modifier.fillMaxWidth().height(400.dp), shape = RoundedCornerShape(ZolieRadius.xl))
        SnehSkeletonBlock(modifier = Modifier.fillMaxWidth().height(110.dp), shape = RoundedCornerShape(ZolieRadius.xl))
    }
}

@Composable
internal fun SnehListSkeleton(modifier: Modifier = Modifier, rows: Int = 4, rowHeight: Dp = 96.dp) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(ZolieSpacing.md)
    ) {
        repeat(rows) {
            SnehSkeletonBlock(modifier = Modifier.fillMaxWidth().height(rowHeight), shape = RoundedCornerShape(ZolieRadius.xl))
        }
    }
}

@Composable
internal fun <T, K> SnehPagerEffects(
    pager: CursorPager<T, K>,
    listState: LazyListState,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val showMessage by rememberUpdatedState(onShowMessage)
    val nearEnd by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: return@derivedStateOf false
            last >= info.totalItemsCount - LOAD_MORE_THRESHOLD
        }
    }
    LaunchedEffect(nearEnd, pager.items.size) {
        if (nearEnd) pager.loadMore()
    }
    LaunchedEffect(pager.loadMoreError) {
        pager.loadMoreError?.let {
            showMessage(it.snehMessage(context))
            pager.consumeLoadMoreError()
        }
    }
}

@Composable
internal fun SnehLoadMoreFooter(isLoading: Boolean) {
    if (!isLoading) return
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(ZolieSpacing.md),
        contentAlignment = Alignment.Center
    ) {
        CircularProgressIndicator(
            color = ZolieTheme.colors.brandPrimary,
            strokeWidth = 2.dp,
            modifier = Modifier.size(22.dp)
        )
    }
}

private const val LOAD_MORE_THRESHOLD = 4
