package com.zolie.app.feature.feed

import android.provider.Settings
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.components.ZolieAlertDialog
import com.zolie.app.core.designsystem.components.ZolieSwitch
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.PlaceDto
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.core.preferences.AppLocale
import com.zolie.app.core.preferences.LocaleController
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun isKhmer(): Boolean = LocaleController.current() == AppLocale.KHMER

@Composable
fun feedLocale(): Locale = if (isKhmer()) Locale("km") else Locale.ENGLISH

@Composable
fun PlaceDto.localName(): String = if (isKhmer()) nameKm.ifBlank { nameEn } else nameEn

@Composable
fun rememberMotionEnabled(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
    }
}

/** The current time, updated every [periodMs]. */
@Composable
fun rememberNow(periodMs: Long): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(periodMs) {
        while (true) {
            now = System.currentTimeMillis()
            delay(periodMs)
        }
    }
    return now
}

fun compactCount(count: Long): String = when {
    count >= 1_000_000 -> "%.1fM".format(count / 1_000_000f).replace(".0", "")
    count >= 1_000 -> "%.1fK".format(count / 1_000f).replace(".0", "")
    else -> count.toString()
}

/** Text post and story backgrounds. Unknown values fall back to sunrise, `#hex` colours are kept. */
object FeedBackgrounds {
    val keys = listOf("sunrise", "mekong", "lotus", "jungle", "night")
    val storyKeys = keys + "purple"

    fun brush(value: String?): Brush {
        val key = value.orEmpty().trim().lowercase()
        if (key.startsWith("#")) {
            val color = runCatching { Color(android.graphics.Color.parseColor(key)) }.getOrNull()
            if (color != null) return Brush.linearGradient(listOf(color, color))
        }
        return Brush.linearGradient(
            when (key) {
                "mekong" -> listOf(Color(0xFF0B8483), Color(0xFF3B82F6), Color(0xFF7B2FF2))
                "lotus" -> listOf(Color(0xFFE11D57), Color(0xFF7B2FF2))
                "jungle" -> listOf(Color(0xFF15803D), Color(0xFF0B8483))
                "night" -> listOf(Color(0xFF1E1B4B), Color(0xFF7B2FF2))
                "purple" -> listOf(Color(0xFF7B2FF2), Color(0xFF4C1D95))
                else -> listOf(Color(0xFFD97706), Color(0xFFE11D57), Color(0xFF7B2FF2))
            }
        )
    }
}

@Composable
fun BackgroundSwatch(
    value: String?,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    val colors = ZolieTheme.colors
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(if (selected) 40.dp else 34.dp)
                .clip(CircleShape)
                .then(
                    if (value == null) Modifier.background(colors.surfaceContainer)
                    else Modifier.background(FeedBackgrounds.brush(value))
                )
                .border(if (selected) 3.dp else 1.dp, if (selected) colors.brandPrimary else colors.borderDefault, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (value == null) {
                Icon(ZolieIcons.Close, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
fun Modifier.skeletonPulse(): Modifier {
    val alpha = rememberInfiniteTransition(label = "skeleton").animateFloat(
        initialValue = 0.45f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(tween(850), RepeatMode.Reverse),
        label = "skeletonAlpha"
    )
    return graphicsLayer { this.alpha = alpha.value }
}

@Composable
fun SkeletonBox(modifier: Modifier = Modifier, radius: Dp = ZolieRadius.sm) {
    Box(modifier.clip(RoundedCornerShape(radius)).background(ZolieTheme.colors.surfaceContainer))
}

@Composable
fun PostCardSkeleton(modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ZolieRadius.xl))
            .background(colors.surfaceDefault)
            .padding(ZolieSpacing.lg)
            .skeletonPulse(),
        verticalArrangement = Arrangement.spacedBy(ZolieSpacing.md)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SkeletonBox(Modifier.size(40.dp), 20.dp)
            Spacer(Modifier.width(ZolieSpacing.md))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                SkeletonBox(Modifier.width(120.dp).height(14.dp))
                SkeletonBox(Modifier.width(80.dp).height(10.dp))
            }
        }
        SkeletonBox(Modifier.fillMaxWidth().height(210.dp), 18.dp)
        SkeletonBox(Modifier.fillMaxWidth(0.7f).height(14.dp))
        SkeletonBox(Modifier.fillMaxWidth(0.4f).height(14.dp))
    }
}

@Composable
fun PersonRowsSkeleton(count: Int = 5) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(ZolieSpacing.lg).skeletonPulse(),
        verticalArrangement = Arrangement.spacedBy(ZolieSpacing.lg)
    ) {
        repeat(count) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SkeletonBox(Modifier.size(40.dp), 20.dp)
                Spacer(Modifier.width(ZolieSpacing.md))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SkeletonBox(Modifier.width(140.dp).height(14.dp))
                    SkeletonBox(Modifier.width(90.dp).height(10.dp))
                }
            }
        }
    }
}

@Composable
fun FeedTopBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    closeIcon: Boolean = false,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val colors = ZolieTheme.colors
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = ZolieSpacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = if (closeIcon) ZolieIcons.Close else ZolieIcons.ArrowBack,
                contentDescription = stringResource(if (closeIcon) R.string.action_close else R.string.action_back),
                tint = colors.iconDefault
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = ZolieSpacing.xs)
        )
        actions()
    }
}

@Composable
fun PersonRow(
    user: UserSummaryDto,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    subtitle: String = "@${user.username}",
    trailing: @Composable () -> Unit = {}
) {
    val colors = ZolieTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 56.dp)
            .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        UserAvatarCircle(avatarUrl = user.avatarUrl, displayName = user.displayName, size = 40.dp)
        Spacer(Modifier.width(ZolieSpacing.md))
        Column(Modifier.weight(1f)) {
            DisplayName(user)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        trailing()
    }
}

@Composable
fun DisplayName(user: UserSummaryDto, modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = user.displayName,
            style = MaterialTheme.typography.titleSmall,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false)
        )
        if (user.verified) {
            Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Rounded.Verified,
                contentDescription = stringResource(R.string.feed_a11y_verified),
                tint = colors.brandPrimary,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

@Composable
fun FeedChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true
) {
    val colors = ZolieTheme.colors
    Box(
        modifier = modifier
            .heightIn(min = 48.dp)
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.Tab,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(if (selected) colors.brandPrimary else colors.surfaceContainer)
                .border(1.dp, if (selected) colors.brandPrimary else colors.borderSubtle, CircleShape)
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val tint = if (selected) colors.brandOnPrimary else colors.textPrimary
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = tint,
                maxLines = 1
            )
        }
    }
}

@Composable
fun SwitchRow(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    helper: String? = null,
    enabled: Boolean = true
) {
    val colors = ZolieTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 52.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f).padding(end = ZolieSpacing.md)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
            if (helper != null) Text(helper, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
        ZolieSwitch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

@Composable
fun FieldLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = ZolieTheme.colors.textSecondary,
        modifier = modifier.padding(bottom = ZolieSpacing.xs)
    )
}

@Composable
fun ErrorNote(text: String, modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = colors.statusError,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ZolieRadius.md))
            .background(colors.statusError.copy(alpha = 0.1f))
            .padding(ZolieSpacing.md)
    )
}

@Composable
fun InlineRetry(error: AppError, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = ZolieSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = error.feedMessage(LocalContext.current),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onRetry) { Text(stringResource(R.string.action_retry), color = colors.brandPrimary) }
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = ZolieTheme.colors
    ZolieAlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceDefault,
        title = { Text(title, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary) },
        text = { Text(body, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary) },
        confirmButton = {
            TextButton(onClick = { onDismiss(); onConfirm() }) { Text(confirmLabel, color = colors.statusError) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = colors.textSecondary) }
        }
    )
}

/** Loads the next page shortly before the end is reached. */
@Composable
fun LoadMoreEffect(listState: LazyListState, enabled: Boolean, onLoadMore: () -> Unit) {
    val load by rememberUpdatedState(onLoadMore)
    LaunchedEffect(listState, enabled) {
        if (!enabled) return@LaunchedEffect
        snapshotFlow {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount to (last >= info.totalItemsCount - 4)
        }.distinctUntilChanged().collect { (total, nearEnd) -> if (nearEnd && total > 0) load() }
    }
}

@Composable
fun ListFooter(loading: Boolean, endLabel: String? = null) {
    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
        if (loading) {
            CircularProgressIndicator(Modifier.size(24.dp), color = ZolieTheme.colors.brandPrimary, strokeWidth = 2.dp)
        } else if (endLabel != null) {
            Text(endLabel, style = MaterialTheme.typography.bodySmall, color = ZolieTheme.colors.textTertiary)
        }
    }
}

@Composable
fun SheetTitle(text: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit = {}) {
    Column(modifier.fillMaxWidth().padding(horizontal = ZolieSpacing.lg).padding(bottom = ZolieSpacing.md)) {
        Text(text, style = MaterialTheme.typography.titleMedium, color = ZolieTheme.colors.textPrimary)
        content()
    }
}
