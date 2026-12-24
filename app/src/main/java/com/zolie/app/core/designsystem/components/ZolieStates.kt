package com.zolie.app.core.designsystem.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumTopAppBar
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.zolie.app.R
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.InterFontFamily
import com.zolie.app.core.designsystem.theme.KantumruyProFontFamily
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.preferences.AppLocale

@Composable
fun ZolieLogo(
    modifier: Modifier = Modifier,
    size: Dp = 64.dp
) {
    Image(
        painter = painterResource(id = R.drawable.ic_zolie_logo),
        contentDescription = stringResource(R.string.app_name),
        modifier = modifier.size(size)
    )
}

@Composable
fun ZolieHeaderIconButton(
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String? = null
) {
    val colors = ZolieTheme.colors
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(colors.surfaceDefault)
            .border(1.dp, colors.borderSubtle, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = colors.iconDefault,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
fun ZolieCircleBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(colors.surfaceContainer)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = ZolieIcons.ArrowBack,
            contentDescription = stringResource(R.string.action_back),
            tint = colors.iconDefault,
            modifier = Modifier.size(20.dp)
        )
    }
}

/** A large title that shrinks into a compact bar as the content scrolls. Hook [nestedScrollConnection] to the screen. */
@OptIn(ExperimentalMaterial3Api::class)
class ZolieBarState internal constructor(internal val behavior: TopAppBarScrollBehavior) {
    val nestedScrollConnection: NestedScrollConnection get() = behavior.nestedScrollConnection
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun rememberZolieBar(): ZolieBarState {
    val behavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    return remember(behavior) { ZolieBarState(behavior) }
}

/**
 * The app bar every screen shares. With [scrollBehavior] the title starts large and collapses into the bar,
 * which turns into a soft frosted surface once content scrolls under it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ZolieTopBar(
    title: String,
    modifier: Modifier = Modifier,
    containerColor: Color = ZolieTheme.colors.surfaceBackground,
    onBack: (() -> Unit)? = null,
    scrollBehavior: ZolieBarState? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val colors = ZolieTheme.colors
    val barColors = TopAppBarDefaults.topAppBarColors(
        containerColor = containerColor,
        scrolledContainerColor = colors.surfaceDefault.copy(alpha = 0.96f),
        titleContentColor = colors.textPrimary
    )
    val navigation: @Composable () -> Unit = {
        if (onBack != null) {
            ZolieBarIconButton(ZolieIcons.ArrowBack, stringResource(R.string.action_back), onBack)
        }
    }
    if (scrollBehavior != null) {
        MediumTopAppBar(
            modifier = modifier,
            windowInsets = WindowInsets(0, 0, 0, 0),
            title = { Text(text = title, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold) },
            navigationIcon = navigation,
            actions = actions,
            colors = barColors,
            scrollBehavior = scrollBehavior.behavior
        )
    } else {
        CenterAlignedTopAppBar(
            modifier = modifier,
            windowInsets = WindowInsets(0, 0, 0, 0),
            title = {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            },
            navigationIcon = navigation,
            actions = actions,
            colors = barColors
        )
    }
}

/** A 44 dp round icon button on a soft tint, used in app bars. */
@Composable
fun ZolieBarIconButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    Box(
        modifier = modifier
            .padding(horizontal = 4.dp)
            .size(44.dp)
            .clip(CircleShape)
            .background(colors.surfaceContainer.copy(alpha = 0.7f))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = colors.iconDefault, modifier = Modifier.size(22.dp))
    }
}

@Composable
fun ZolieLanguagePicker(
    selected: AppLocale,
    onSelect: (AppLocale) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(CircleShape)
            .background(colors.surfaceDefault)
            .border(1.dp, colors.borderSubtle, CircleShape)
            .padding(ZolieSpacing.xs)
    ) {
        val segmentWidth = maxWidth / 2
        val thumbOffset by animateDpAsState(
            targetValue = if (selected == AppLocale.KHMER) 0.dp else segmentWidth,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = Spring.StiffnessMediumLow
            ),
            label = "langThumbOffset"
        )

        // Sliding Active Pill
        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(segmentWidth)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(colors.brandPrimary)
        )

        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LanguageSegment(
                label = stringResource(R.string.language_khmer),
                selected = selected == AppLocale.KHMER,
                isKhmerLabel = true,
                onClick = { onSelect(AppLocale.KHMER) },
                modifier = Modifier.weight(1f)
            )
            LanguageSegment(
                label = stringResource(R.string.language_english),
                selected = selected == AppLocale.ENGLISH,
                isKhmerLabel = false,
                onClick = { onSelect(AppLocale.ENGLISH) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun LanguageSegment(
    label: String,
    selected: Boolean,
    isKhmerLabel: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val textColor by animateColorAsState(
        targetValue = if (selected) colors.brandOnPrimary else colors.textSecondary,
        animationSpec = tween(ZolieMotion.FAST_MS),
        label = "langTextColor"
    )
    val interactionSource = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .fillMaxHeight()
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall.copy(
                fontFamily = if (isKhmerLabel) KantumruyProFontFamily else InterFontFamily,
                fontWeight = FontWeight.SemiBold
            ),
            maxLines = 1,
            color = textColor
        )
    }
}

@Composable
fun ZolieLoadingState(
    modifier: Modifier = Modifier,
    message: String = stringResource(R.string.state_loading)
) {
    val colors = ZolieTheme.colors
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(ZolieSpacing.xxl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        ZolieLoadingIndicator(modifier = Modifier.size(56.dp))
        Spacer(modifier = Modifier.height(ZolieSpacing.md))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary
        )
    }
}

@Composable
fun ZolieEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    iconTint: Color = ZolieTheme.colors.brandPrimary,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val colors = ZolieTheme.colors
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(ZolieSpacing.xxl),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
            tint = iconTint
        )
        Spacer(modifier = Modifier.height(ZolieSpacing.lg))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = colors.textPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(ZolieSpacing.sm))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.textSecondary,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(ZolieSpacing.xl))
            ZolieButton(
                text = actionLabel,
                onClick = onAction,
                style = ZolieButtonStyle.Primary,
                size = ZolieButtonSize.Pill
            )
        }
    }
}

@Composable
fun ZolieErrorState(
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    title: String = stringResource(R.string.state_offline_title),
    message: String = stringResource(R.string.state_offline_body)
) {
    ZolieEmptyState(
        icon = Icons.Outlined.CloudOff,
        title = title,
        subtitle = message,
        modifier = modifier,
        actionLabel = stringResource(R.string.action_retry),
        onAction = onRetry
    )
}

@Composable
fun UserAvatarCircle(
    avatarUrl: String?,
    displayName: String,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val initial = displayName.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "Z"

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(colors.brandPrimaryContainer),
        contentAlignment = Alignment.Center
    ) {
        if (!avatarUrl.isNullOrBlank()) {
            AsyncImage(
                model = avatarUrl,
                contentDescription = displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val initialFontSize = (size.value * 0.38f).coerceIn(11f, 32f).sp
            Text(
                text = initial,
                style = MaterialTheme.typography.titleSmall.copy(
                    fontSize = initialFontSize,
                    lineHeight = initialFontSize,
                    fontWeight = FontWeight.Bold
                ),
                color = colors.brandPrimary
            )
        }
    }
}

@Composable
fun DeletionPendingCard(
    deleteAfter: String,
    loading: Boolean,
    onCancelDeletion: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ZolieRadius.lg))
            .background(colors.brandAccentContainer)
            .padding(ZolieSpacing.lg)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = colors.statusError,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(ZolieSpacing.sm))
            Text(
                text = stringResource(R.string.profile_deletion_banner_title),
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary
            )
        }
        Spacer(modifier = Modifier.height(ZolieSpacing.xs))
        Text(
            text = stringResource(R.string.profile_deletion_banner_body, deleteAfter),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary
        )
        Spacer(modifier = Modifier.height(ZolieSpacing.md))
        ZolieButton(
            text = stringResource(R.string.profile_deletion_cancel),
            onClick = onCancelDeletion,
            style = ZolieButtonStyle.Primary,
            size = ZolieButtonSize.Small,
            loading = loading
        )
    }
}