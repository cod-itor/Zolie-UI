package com.zolie.app.feature.people

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.components.ZolieAlertDialog
import com.zolie.app.core.designsystem.components.ZolieModalBottomSheet
import com.zolie.app.core.designsystem.components.ZolieTopBar
import com.zolie.app.core.designsystem.components.rememberZolieBar
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.dto.FollowStatusValues
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.core.preferences.AppLocale
import com.zolie.app.core.preferences.LocaleController
import com.zolie.app.core.ui.CursorPager
import com.zolie.app.feature.home.RelativeTimeFormatter
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.distinctUntilChanged

@Composable
fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

@Composable
fun isKhmerLocale(): Boolean = LocaleController.current() == AppLocale.KHMER

/** 950, 1.2K, 34K, 1.5M */
fun compactCount(value: Long): String {
    fun scaled(unit: Long, suffix: String): String {
        val tenths = value * 10 / unit
        return if (tenths >= 100 || tenths % 10 == 0L) "${tenths / 10}$suffix" else "${tenths / 10}.${tenths % 10}$suffix"
    }
    return when {
        value < 1_000L -> value.coerceAtLeast(0L).toString()
        value < 1_000_000L -> scaled(1_000L, "K")
        else -> scaled(1_000_000L, "M")
    }
}

@Composable
fun formatDateTime(isoInstant: String?): String {
    val millis = isoInstant?.let(RelativeTimeFormatter::parseIsoMillis) ?: return ""
    val locale = Locale.forLanguageTag(LocaleController.current().tag)
    return DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, locale).format(Date(millis))
}


/** Pulses in the draw phase only, so skeletons never recompose. Still when animations are off. */
fun Modifier.skeleton(shape: Shape = RoundedCornerShape(ZolieRadius.sm)): Modifier = composed {
    val color = ZolieTheme.colors.surfaceContainer
    if (rememberReducedMotion()) return@composed clip(shape).background(color)
    val alpha = rememberInfiniteTransition(label = "skeleton").animateFloat(
        initialValue = 1f,
        targetValue = 0.45f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "skeletonAlpha"
    )
    graphicsLayer { this.alpha = alpha.value }.clip(shape).background(color)
}

@Composable
fun PeopleScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = ZolieTheme.colors.surfaceBackground,
    actions: @Composable RowScope.() -> Unit = {},
    content: @Composable () -> Unit
) {
    val bar = rememberZolieBar()
    Column(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(bar.nestedScrollConnection)
            .background(containerColor)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        ZolieTopBar(title = title, containerColor = containerColor, onBack = onBack, scrollBehavior = bar, actions = actions)
        Box(modifier = Modifier.weight(1f)) { content() }
    }
}

@Composable
fun VerifiedBadge(modifier: Modifier = Modifier, size: Dp = 16.dp) {
    Icon(
        imageVector = Icons.Filled.Verified,
        contentDescription = stringResource(R.string.people_verified),
        tint = ZolieTheme.colors.brandPrimary,
        modifier = modifier.size(size)
    )
}

@Composable
fun FollowButton(
    user: UserSummaryDto,
    modifier: Modifier = Modifier,
    followsMe: Boolean = false,
    isPrivate: Boolean = false,
    onDark: Boolean = false
) {
    val host = LocalPeopleHost.current
    if (user.isMe == true || user.id == host.me?.id) return
    val context = LocalContext.current
    val resources = LocalResources.current
    val haptics = LocalHapticFeedback.current
    val colors = ZolieTheme.colors
    val status = host.follows.status(user.id, user.followStatus)
    val filled = status == FollowStatusValues.NONE
    val container by animateColorAsState(
        targetValue = when {
            filled -> colors.brandPrimary
            onDark -> Color.White.copy(alpha = 0.22f)
            else -> colors.surfaceContainer
        },
        animationSpec = tween(ZolieMotion.FAST_MS),
        label = "followContainer"
    )
    val content = if (filled) colors.brandOnPrimary else if (onDark) Color.White else colors.textPrimary
    val description = stringResource(
        when (status) {
            FollowStatusValues.FOLLOWING -> R.string.people_a11y_unfollow
            FollowStatusValues.REQUESTED -> R.string.people_a11y_cancel_request
            else -> R.string.people_a11y_follow
        },
        user.displayName
    )
    Surface(
        onClick = {
            host.ifSignedIn {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                host.follows.toggle(
                    userId = user.id,
                    fallback = user.followStatus,
                    isPrivate = isPrivate,
                    onRequested = {
                        host.showMessage(resources.getString(R.string.people_request_sent, user.displayName))
                    },
                    onError = { host.showMessage(PeopleMessage.Error(it).resolve(context)) }
                )
            }
        },
        shape = CircleShape,
        color = container,
        contentColor = content,
        modifier = modifier.semantics { contentDescription = description }
    ) {
        AnimatedContent(
            targetState = status,
            transitionSpec = {
                (fadeIn(tween(ZolieMotion.FAST_MS)) + scaleIn(tween(ZolieMotion.FAST_MS), initialScale = 0.85f))
                    .togetherWith(fadeOut(tween(90)))
            },
            contentAlignment = Alignment.Center,
            label = "followLabel"
        ) { current ->
            Text(
                text = stringResource(
                    when {
                        current == FollowStatusValues.FOLLOWING -> R.string.action_following
                        current == FollowStatusValues.REQUESTED -> R.string.people_requested
                        followsMe -> R.string.people_follow_back
                        else -> R.string.action_follow
                    }
                ),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                modifier = Modifier.padding(horizontal = ZolieSpacing.lg, vertical = 9.dp)
            )
        }
    }
}

@Composable
fun UserRow(
    user: UserSummaryDto,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = { FollowButton(user) }
) {
    val colors = ZolieTheme.colors
    val host = LocalPeopleHost.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .clickable { onClick?.invoke() ?: host.openProfile(user.username) }
            .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        UserAvatarCircle(avatarUrl = user.avatarUrl, displayName = user.displayName, size = 48.dp)
        Spacer(Modifier.width(ZolieSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = user.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (user.verified) {
                    Spacer(Modifier.width(ZolieSpacing.xs))
                    VerifiedBadge(size = 14.dp)
                }
            }
            Text(
                text = "@${user.username}",
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.width(ZolieSpacing.sm))
        trailing()
    }
}

@Composable
fun UserRowsSkeleton(modifier: Modifier = Modifier, count: Int = 8) {
    Column(modifier = modifier.fillMaxWidth()) {
        repeat(count) {
            Row(
                modifier = Modifier.padding(horizontal = ZolieSpacing.lg, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(48.dp).skeleton(CircleShape))
                Spacer(Modifier.width(ZolieSpacing.md))
                Column(modifier = Modifier.weight(1f)) {
                    Box(Modifier.width(130.dp).height(14.dp).skeleton())
                    Spacer(Modifier.height(ZolieSpacing.sm))
                    Box(Modifier.width(84.dp).height(12.dp).skeleton())
                }
                Box(Modifier.width(84.dp).height(34.dp).skeleton(CircleShape))
            }
        }
    }
}

@Composable
fun LoadingMoreFooter(visible: Boolean) {
    if (!visible) return
    Box(Modifier.fillMaxWidth().padding(ZolieSpacing.lg), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp, color = ZolieTheme.colors.brandPrimary)
    }
}

/** Loads the next page shortly before the end of the list is reached. */
@Composable
fun LoadMoreEffect(state: LazyListState, pager: CursorPager<*, *>) {
    LaunchedEffect(state, pager) {
        snapshotFlow {
            val info = state.layoutInfo
            Pair((info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 6, pager.items.size)
        }.distinctUntilChanged().collect { (nearEnd, _) -> if (nearEnd && pager.items.isNotEmpty()) pager.loadMore() }
    }
}

@Composable
fun LoadMoreEffect(state: LazyGridState, pager: CursorPager<*, *>) {
    LaunchedEffect(state, pager) {
        snapshotFlow {
            val info = state.layoutInfo
            Pair((info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 9, pager.items.size)
        }.distinctUntilChanged().collect { (nearEnd, _) -> if (nearEnd && pager.items.isNotEmpty()) pager.loadMore() }
    }
}

@Composable
fun <T> PillTabs(
    tabs: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val index = tabs.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(colors.surfaceContainer)
            .padding(ZolieSpacing.xs)
    ) {
        val slot = maxWidth / tabs.size.coerceAtLeast(1)
        val offset by animateDpAsState(
            targetValue = slot * index,
            animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow),
            label = "pillIndicator"
        )
        Box(
            Modifier
                .offset { IntOffset(offset.roundToPx(), 0) }
                .width(slot)
                .heightIn(min = 40.dp)
                .height(40.dp)
                .clip(CircleShape)
                .background(colors.brandPrimary)
        )
        Row(Modifier.selectableGroup()) {
            tabs.forEach { (tab, label) ->
                val active = tab == selected
                val content by animateColorAsState(
                    if (active) colors.brandOnPrimary else colors.textSecondary,
                    tween(ZolieMotion.FAST_MS),
                    label = "tabContent"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(CircleShape)
                        .selectable(selected = active, role = Role.Tab) { onSelect(tab) }
                        .height(40.dp)
                        .padding(horizontal = ZolieSpacing.xs),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = content,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeopleSheet(onDismiss: () -> Unit, title: String? = null, content: @Composable () -> Unit) {
    val colors = ZolieTheme.colors
    ZolieModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = ZolieRadius.sheet, topEnd = ZolieRadius.sheet),
        containerColor = colors.surfaceDefault
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = ZolieSpacing.lg)) {
            if (title != null) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(horizontal = ZolieSpacing.xl).padding(bottom = ZolieSpacing.md)
                )
            }
            content()
        }
    }
}

@Composable
fun SheetAction(icon: ImageVector, label: String, destructive: Boolean = false, onClick: () -> Unit) {
    val colors = ZolieTheme.colors
    val tint = if (destructive) colors.statusError else colors.textPrimary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = ZolieSpacing.xl),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(ZolieSpacing.lg))
        Text(text = label, style = MaterialTheme.typography.titleSmall, color = tint)
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    body: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = true
) {
    val colors = ZolieTheme.colors
    ZolieAlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.surfaceDefault,
        title = { Text(title, style = MaterialTheme.typography.titleLarge, color = colors.textPrimary) },
        text = { Text(body, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary) },
        confirmButton = {
            TextButton(onClick = { onDismiss(); onConfirm() }) {
                Text(
                    confirmLabel,
                    color = if (destructive) colors.statusError else colors.brandPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = colors.textSecondary) }
        }
    )
}

private val CAPTION_LINKS = Regex("""(?<![\p{L}\p{N}_])([#@])([\p{L}\p{M}\p{N}_](?:[\p{L}\p{M}\p{N}_.]*[\p{L}\p{M}\p{N}_])?)""")

/** The #tags and @people in a caption, in order. */
fun captionLinks(text: String): List<MatchResult> = CAPTION_LINKS.findAll(text).toList()

@Composable
fun RichCaption(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    linkColor: Color = ZolieTheme.colors.textLink,
    maxLines: Int = Int.MAX_VALUE
) {
    val host = LocalPeopleHost.current
    val annotated = remember(text, linkColor) {
        buildAnnotatedString {
            var index = 0
            captionLinks(text).forEach { match ->
                append(text, index, match.range.first)
                val name = match.groupValues[2]
                val isTag = match.groupValues[1] == "#"
                val style = TextLinkStyles(SpanStyle(color = linkColor, fontWeight = FontWeight.SemiBold))
                withLink(LinkAnnotation.Clickable(match.value, style) {
                    if (isTag) host.openHashtag(name) else host.openProfile(name)
                }) { append(match.value) }
                index = match.range.last + 1
            }
            append(text, index, text.length)
        }
    }
    Text(
        text = annotated,
        style = MaterialTheme.typography.bodyMedium,
        color = color,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
    )
}

fun Context.relativeTime(iso: String?): String = iso?.let { RelativeTimeFormatter.format(this, it) }.orEmpty()
