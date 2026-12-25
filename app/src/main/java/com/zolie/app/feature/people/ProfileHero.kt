package com.zolie.app.feature.people

import kotlin.math.roundToInt
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.KantumruyProFontFamily
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.ui.rememberAnimationsOff
import com.zolie.app.feature.home.RelativeTimeFormatter

val PROFILE_COVER_HEIGHT = 196.dp
val PROFILE_BAR_HEIGHT = 56.dp
private val AVATAR_SIZE = 104.dp
private val AVATAR_RING = 4.dp

/** How far the profile hero has scrolled away, from 0 (cover in full view) to 1 (gone under the bar). */
@Composable
fun rememberHeroProgress(state: LazyGridState): State<Float> {
    val density = LocalDensity.current
    val distance = with(density) { (PROFILE_COVER_HEIGHT - PROFILE_BAR_HEIGHT).toPx() }
    return remember(state, distance) {
        derivedStateOf {
            if (state.firstVisibleItemIndex > 0) 1f else (state.firstVisibleItemScrollOffset / distance).coerceIn(0f, 1f)
        }
    }
}

/**
 * Reads the hero progress and pinned state in its own scope, so scrolling only recomposes the bar and not the
 * whole profile screen and grid.
 */
@Composable
fun ProfileChrome(state: LazyGridState, tabsKey: String, content: @Composable (progress: Float, pinned: Boolean) -> Unit) {
    val progress by rememberHeroProgress(state)
    val pinned by rememberTabsPinned(state, tabsKey)
    content(progress, pinned)
}

/** True once the tabs row has slid under the top bar, so a pinned copy should show. */
@Composable
fun rememberTabsPinned(state: LazyGridState, tabsKey: String): State<Boolean> {
    val density = LocalDensity.current
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val barPx = with(density) { (top + PROFILE_BAR_HEIGHT).toPx() }
    return remember(state, barPx) {
        derivedStateOf {
            val tabs = state.layoutInfo.visibleItemsInfo.firstOrNull { it.key == tabsKey }
            if (tabs == null) state.firstVisibleItemIndex > 1 else tabs.offset.y < barPx
        }
    }
}

/**
 * The top of a profile: a full-bleed cover that stretches when pulled, the avatar overlapping it with the brand ring,
 * the name, handle, bio, info chips, stat chips and the main actions.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileHero(
    data: ProfileHeaderData,
    pullPx: () -> Float,
    modifier: Modifier = Modifier,
    onFollowers: (() -> Unit)? = null,
    onFollowing: (() -> Unit)? = null,
    highlights: @Composable () -> Unit = {},
    banner: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val host = LocalPeopleHost.current
    val khmer = isKhmerLocale()
    val reduced = rememberAnimationsOff()
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val appear = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(420)) }

    Column(modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .layout { measurable, constraints ->
                    val height = (PROFILE_COVER_HEIGHT + statusTop).roundToPx() + pullPx().roundToInt().coerceAtLeast(0)
                    val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
                    layout(placeable.width, height) { placeable.place(0, 0) }
                }
                .zIndex(1f)
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Brush.linearGradient(listOf(colors.brandPrimary, colors.brandAccent)))
            ) {
                if (!data.coverUrl.isNullOrBlank()) {
                    AsyncImage(data.coverUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0f to Color.Black.copy(alpha = 0.38f),
                                0.42f to Color.Transparent,
                                0.75f to Color.Transparent,
                                1f to colors.surfaceBackground.copy(alpha = 0.55f)
                            )
                        )
                )
            }
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = ZolieSpacing.lg)
                    .offset(y = AVATAR_SIZE / 2)
            ) {
                Box(
                    Modifier
                        .requiredSize(AVATAR_SIZE)
                        .clip(CircleShape)
                        .background(colors.surfaceBackground)
                        .border(AVATAR_RING, Brush.sweepGradient(listOf(colors.brandAccent, colors.brandPrimary, colors.brandAccent)), CircleShape)
                        .padding(AVATAR_RING + 3.dp)
                ) {
                    UserAvatarCircle(data.avatarUrl, data.displayName, size = AVATAR_SIZE - (AVATAR_RING + 3.dp) * 2)
                }
                if (data.isOnline) {
                    val online = stringResource(R.string.people_online)
                    Box(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = (-6).dp, y = (-6).dp)
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceBackground)
                            .padding(3.dp)
                            .clip(CircleShape)
                            .background(colors.statusSuccess)
                            .semantics { contentDescription = online }
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = ZolieSpacing.lg + AVATAR_SIZE + ZolieSpacing.md, end = ZolieSpacing.lg, top = ZolieSpacing.md)
                .height(48.dp),
            horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm, Alignment.End),
            verticalAlignment = Alignment.CenterVertically,
            content = actions
        )

        Column(
            Modifier
                .padding(horizontal = ZolieSpacing.lg)
                .padding(top = ZolieSpacing.md)
                .graphicsLayer {
                    alpha = appear.value
                    translationY = (1f - appear.value) * 18.dp.toPx()
                }
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = data.displayName,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (data.verified) VerifiedBadge(size = 22.dp)
                if (data.isCloseFriend) {
                    Icon(ZolieIcons.StarFilled, contentDescription = stringResource(R.string.people_close_friend), tint = colors.statusSuccess, modifier = Modifier.size(20.dp))
                }
                if (data.isPrivate) {
                    Icon(ZolieIcons.Lock, contentDescription = stringResource(R.string.people_private_account), tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                }
            }
            if (!data.khmerName.isNullOrBlank()) {
                Text(data.khmerName, style = MaterialTheme.typography.titleMedium.copy(fontFamily = KantumruyProFontFamily), color = colors.textSecondary)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("@${data.username}", style = MaterialTheme.typography.bodyLarge, color = colors.textSecondary, modifier = Modifier.weight(1f, fill = false))
                if (data.followsMe) {
                    Spacer(Modifier.width(ZolieSpacing.sm))
                    Text(
                        text = stringResource(R.string.people_follows_you),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.brandPrimary,
                        modifier = Modifier.clip(CircleShape).background(colors.brandPrimaryContainer).padding(horizontal = 10.dp, vertical = 3.dp)
                    )
                }
            }
            if (!data.bio.isNullOrBlank()) {
                Spacer(Modifier.height(ZolieSpacing.sm))
                RichCaption(data.bio, color = colors.textPrimary)
            }
            val joined = joinedLabel(data.joinedAt)
            val hasInfo = !data.city.isNullOrBlank() || !data.websiteUrl.isNullOrBlank() || joined != null || data.places.isNotEmpty()
            if (hasInfo) {
                Spacer(Modifier.height(ZolieSpacing.md))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm), verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
                    data.city?.takeIf { it.isNotBlank() }?.let { InfoChip(ZolieIcons.LocationOn, it) }
                    data.websiteUrl?.takeIf { it.isNotBlank() }?.let { url ->
                        val failed = stringResource(R.string.profile_website_open_failed)
                        InfoChip(ZolieIcons.Link, url.removePrefix("https://").removePrefix("http://"), link = true) {
                            if (!context.openWebLink(url)) host.showMessage(failed)
                        }
                    }
                    joined?.let { InfoChip(ZolieIcons.CalendarMonth, stringResource(R.string.profile_joined, it)) }
                    data.places.forEach { place ->
                        val open = host.openPlaceAction
                        InfoChip(ZolieIcons.LocationOn, if (khmer) place.nameKm else place.nameEn, tinted = true, onClick = open?.let { { it(place) } })
                    }
                }
            }
            if (data.mutuals.isNotEmpty()) {
                Spacer(Modifier.height(ZolieSpacing.md))
                MutualLine(data.mutuals, data.mutualCount)
            }
            Spacer(Modifier.height(ZolieSpacing.lg))
            Row(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
                StatChip(data.postCount, stringResource(R.string.profile_posts), null, Modifier.weight(1f))
                StatChip(data.followerCount, stringResource(R.string.profile_followers), onFollowers, Modifier.weight(1f))
                StatChip(data.followingCount, stringResource(R.string.profile_following), onFollowing, Modifier.weight(1f))
            }
            banner()
            highlights()
            Spacer(Modifier.height(ZolieSpacing.md))
        }
    }
}

@Composable
private fun joinedLabel(raw: String?): String? {
    val locale = LocalConfiguration.current.locales[0]
    return remember(raw, locale) {
        raw?.let(RelativeTimeFormatter::parseIsoMillis)?.let { java.text.SimpleDateFormat("MMMM yyyy", locale).format(java.util.Date(it)) }
    }
}

@Composable
private fun InfoChip(icon: ImageVector, text: String, link: Boolean = false, tinted: Boolean = false, onClick: (() -> Unit)? = null) {
    val colors = ZolieTheme.colors
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (tinted) colors.brandPrimaryContainer else colors.surfaceContainer)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = if (link || tinted) colors.brandPrimary else colors.textSecondary, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = if (link) colors.textLink else if (tinted) colors.brandOnPrimaryContainer else colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StatChip(count: Int, label: String, onClick: (() -> Unit)?, modifier: Modifier) {
    val colors = ZolieTheme.colors
    val shape = RoundedCornerShape(ZolieRadius.lg)
    Column(
        modifier = modifier
            .clip(shape)
            .background(Brush.linearGradient(listOf(colors.brandPrimary.copy(alpha = 0.12f), colors.brandAccent.copy(alpha = 0.08f))))
            .border(1.dp, colors.brandPrimary.copy(alpha = 0.14f), shape)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .padding(vertical = ZolieSpacing.md),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(compactCount(count.toLong()), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = colors.textPrimary)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary, maxLines = 1)
    }
}

/** The bar over a profile: clear over the cover, then a soft surface with the person's small avatar and name. */
@Composable
fun ProfileTopBar(
    progress: Float,
    title: String,
    avatarUrl: String?,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val colors = ZolieTheme.colors
    Box(
        modifier
            .fillMaxWidth()
            .background(colors.surfaceDefault.copy(alpha = 0.97f * progress))
            .statusBarsPadding()
            .height(PROFILE_BAR_HEIGHT)
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = ZolieSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) {
                ProfileBarButton(ZolieIcons.ArrowBack, stringResource(R.string.action_back), progress, onBack)
                Spacer(Modifier.width(ZolieSpacing.xs))
            }
            Row(
                Modifier
                    .weight(1f)
                    .padding(start = if (onBack == null) ZolieSpacing.sm else 0.dp)
                    .graphicsLayer {
                        alpha = progress
                        translationY = (1f - progress) * 10.dp.toPx()
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                UserAvatarCircle(avatarUrl, title, size = 30.dp)
                Spacer(Modifier.width(ZolieSpacing.sm))
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.xs), verticalAlignment = Alignment.CenterVertically, content = actions)
        }
    }
}

/** A 44 dp round button that reads over a photo and over the plain bar. */
@Composable
fun ProfileBarButton(icon: ImageVector, label: String, progress: Float, onClick: () -> Unit) {
    val colors = ZolieTheme.colors
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(lerp(Color.Black.copy(alpha = 0.32f), colors.surfaceContainer, progress))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = lerp(Color.White, colors.iconDefault, progress), modifier = Modifier.size(22.dp))
    }
}

/** Tabs with a gradient bar that slides under the chosen one. */
@Composable
fun <T> ProfileTabs(tabs: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit, modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    val reduced = rememberAnimationsOff()
    Column(modifier.fillMaxWidth().background(colors.surfaceBackground)) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(50.dp)) {
            val slot: Dp = maxWidth / tabs.size.coerceAtLeast(1)
            val index = tabs.indexOfFirst { it.first == selected }.coerceAtLeast(0)
            val x by animateDpAsState(
                slot * index,
                if (reduced) snap() else spring(dampingRatio = 0.75f, stiffness = Spring.StiffnessMediumLow),
                label = "profileTab"
            )
            Row(Modifier.fillMaxSize()) {
                tabs.forEach { (value, label) ->
                    val isSelected = value == selected
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .clickable(role = Role.Tab) { onSelect(value) }
                            .semantics { this.selected = isSelected },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            label,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium),
                            color = if (isSelected) colors.textPrimary else colors.textSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = x + slot * 0.2f)
                    .width(slot * 0.6f)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(Brush.horizontalGradient(listOf(colors.brandPrimary, colors.brandAccent)))
            )
        }
        HorizontalDivider(color = colors.borderSubtle)
    }
}
