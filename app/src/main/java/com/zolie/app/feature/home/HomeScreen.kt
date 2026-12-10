package com.zolie.app.feature.home

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import coil.compose.AsyncImage
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieEmptyState
import com.zolie.app.core.designsystem.components.ZolieHeaderIconButton
import com.zolie.app.core.designsystem.components.ZolieLogo
import com.zolie.app.core.designsystem.theme.InterFontFamily
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.resolveMessage
import com.zolie.app.core.preferences.AppLocale
import com.zolie.app.core.preferences.LocaleController
import java.util.Calendar
import kotlinx.coroutines.launch

private enum class HomeBodyState { LOADING, OFFLINE, CONTENT }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    feedRepository: FeedRepository,
    me: MeDto?,
    onLogInClick: () -> Unit,
    onRequireAuth: () -> Unit,
    onProfileClick: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isGuest = me == null
    val isKhmer = LocaleController.current() == AppLocale.KHMER

    var posts by remember { mutableStateOf<List<PostDto>>(emptyList()) }
    var nextCursor by rememberSaveable { mutableStateOf<String?>(null) }
    var isInitialLoading by rememberSaveable { mutableStateOf(true) }
    var isRefreshing by rememberSaveable { mutableStateOf(false) }
    var isLoadingMore by rememberSaveable { mutableStateOf(false) }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }

    val searchMsg = stringResource(R.string.home_coming_soon_search)
    val inboxMsg = stringResource(R.string.home_coming_soon_inbox)
    val activityMsg = stringResource(R.string.home_coming_soon_activity)
    val interactMsg = stringResource(R.string.home_coming_soon_interact)
    val tabSoonMsg = stringResource(R.string.home_coming_soon_tab)

    fun loadInitial(refresh: Boolean) {
        scope.launch {
            if (refresh) {
                isRefreshing = true
            } else {
                isInitialLoading = true
            }
            errorMessage = null
            when (val result = feedRepository.loadFeed(isGuest = isGuest)) {
                is ApiResult.Success -> {
                    posts = result.data.items
                    nextCursor = result.data.nextCursor
                }
                is ApiResult.Failure -> {
                    errorMessage = result.error.resolveMessage(context)
                }
            }
            isInitialLoading = false
            isRefreshing = false
        }
    }

    fun loadMore() {
        val cursor = nextCursor ?: return
        if (isLoadingMore) return
        scope.launch {
            isLoadingMore = true
            when (val result = feedRepository.loadFeed(isGuest = isGuest, cursor = cursor)) {
                is ApiResult.Success -> {
                    posts = posts + result.data.items
                    nextCursor = result.data.nextCursor
                }
                is ApiResult.Failure -> {
                    onShowMessage(result.error.resolveMessage(context))
                }
            }
            isLoadingMore = false
        }
    }

    LaunchedEffect(isGuest) {
        loadInitial(refresh = false)
    }

    val screenBackground = if (colors.isDark) colors.surfaceBackground else colors.surfaceContainerTint

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(screenBackground)
            .statusBarsPadding()
    ) {
        // Header
        if (me != null) {
            SignedInHomeHeader(
                me = me,
                onAvatarClick = onProfileClick,
                onSearchClick = { onShowMessage(searchMsg) },
                onInboxClick = { onShowMessage(inboxMsg) },
                onActivityClick = { onShowMessage(activityMsg) }
            )
        } else {
            GuestHomeHeader(
                onSearchClick = { onShowMessage(searchMsg) },
                onLogInClick = onLogInClick
            )
        }

        // Feed Body
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { loadInitial(refresh = true) },
            modifier = Modifier.weight(1f)
        ) {
            val bodyState = when {
                isInitialLoading && posts.isEmpty() -> HomeBodyState.LOADING
                errorMessage != null && posts.isEmpty() -> HomeBodyState.OFFLINE
                else -> HomeBodyState.CONTENT
            }

            Crossfade(
                targetState = bodyState,
                animationSpec = tween(ZolieMotion.STANDARD_MS, easing = FastOutSlowInEasing),
                label = "homeBodyCrossfade"
            ) { state ->
                when (state) {
                    HomeBodyState.LOADING -> {
                        HomeLoadingSkeleton()
                    }
                    HomeBodyState.OFFLINE -> {
                        HomeOfflineState(
                            message = errorMessage.orEmpty(),
                            onRetry = { loadInitial(refresh = false) }
                        )
                    }
                    HomeBodyState.CONTENT -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = ZolieSpacing.lg,
                                end = ZolieSpacing.lg,
                                top = ZolieSpacing.sm,
                                bottom = 120.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(ZolieSpacing.lg)
                        ) {
                            item(key = "feed_tabs") {
                                FeedFilterBar(
                                    onFriendsClick = {
                                        if (isGuest) onRequireAuth() else onShowMessage(tabSoonMsg)
                                    },
                                    onNearbyClick = { onShowMessage(tabSoonMsg) }
                                )
                            }

                            if (posts.isEmpty()) {
                                item(key = "empty_feed") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(360.dp)
                                    ) {
                                        ZolieEmptyState(
                                            icon = Icons.Outlined.Forum,
                                            title = stringResource(R.string.home_empty_title),
                                            subtitle = stringResource(R.string.home_empty_body),
                                            actionLabel = stringResource(R.string.action_retry),
                                            onAction = { loadInitial(refresh = true) }
                                        )
                                    }
                                }
                            } else {
                                items(items = posts, key = { it.id }) { post ->
                                    HomePostCard(
                                        post = post,
                                        isKhmer = isKhmer,
                                        onInteract = {
                                            if (isGuest) onRequireAuth() else onShowMessage(interactMsg)
                                        }
                                    )
                                }

                                if (nextCursor != null) {
                                    item(key = "load_more") {
                                        ZolieButton(
                                            text = stringResource(R.string.home_load_more),
                                            onClick = ::loadMore,
                                            modifier = Modifier.fillMaxWidth(),
                                            style = ZolieButtonStyle.Tonal,
                                            size = ZolieButtonSize.Pill,
                                            loading = isLoadingMore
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
}

@Composable
private fun SignedInHomeHeader(
    me: MeDto,
    onAvatarClick: () -> Unit,
    onSearchClick: () -> Unit,
    onInboxClick: () -> Unit,
    onActivityClick: () -> Unit
) {
    val colors = ZolieTheme.colors
    val firstName = me.displayName.trim().substringBefore(" ").ifEmpty { me.username }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        UserAvatarCircle(
            avatarUrl = me.avatarUrl,
            displayName = me.displayName,
            size = 44.dp,
            modifier = Modifier
                .clip(CircleShape)
                .clickable(onClick = onAvatarClick)
        )
        Spacer(modifier = Modifier.width(ZolieSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = timeOfDayGreeting(),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary,
                maxLines = 1
            )
            Text(
                text = firstName,
                style = MaterialTheme.typography.headlineSmall,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        ZolieHeaderIconButton(icon = Icons.Outlined.Search, onClick = onSearchClick)
        Spacer(modifier = Modifier.width(ZolieSpacing.sm))
        ZolieHeaderIconButton(icon = Icons.Outlined.MailOutline, onClick = onInboxClick)
        Spacer(modifier = Modifier.width(ZolieSpacing.sm))
        ZolieHeaderIconButton(icon = Icons.Outlined.NotificationsNone, onClick = onActivityClick)
    }
}

@Composable
private fun GuestHomeHeader(
    onSearchClick: () -> Unit,
    onLogInClick: () -> Unit
) {
    val colors = ZolieTheme.colors

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        ZolieLogo(size = 34.dp)
        Spacer(modifier = Modifier.width(ZolieSpacing.sm))
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineSmall.copy(
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.ExtraBold
            ),
            color = colors.brandPrimary,
            modifier = Modifier.weight(1f)
        )
        ZolieHeaderIconButton(icon = Icons.Outlined.Search, onClick = onSearchClick)
        Spacer(modifier = Modifier.width(ZolieSpacing.sm))
        ZolieButton(
            text = stringResource(R.string.welcome_log_in),
            onClick = onLogInClick,
            style = ZolieButtonStyle.Primary,
            size = ZolieButtonSize.Small
        )
    }
}

@Composable
private fun FeedFilterBar(
    onFriendsClick: () -> Unit,
    onNearbyClick: () -> Unit
) {
    val colors = ZolieTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(colors.surfaceDefault)
            .border(1.dp, colors.borderSubtle, CircleShape)
            .padding(ZolieSpacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .clip(CircleShape)
                .background(colors.brandPrimary)
                .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.home_tab_for_you),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.brandOnPrimary,
                maxLines = 1
            )
        }
        Box(
            modifier = Modifier
                .weight(1f)
                .clip(CircleShape)
                .clickable(onClick = onFriendsClick)
                .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.home_tab_friends),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textSecondary,
                maxLines = 1
            )
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(CircleShape)
                .clickable(onClick = onNearbyClick)
                .padding(vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.LocationOn,
                contentDescription = null,
                tint = colors.textSecondary,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = stringResource(R.string.home_tab_nearby),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun HomePostCard(
    post: PostDto,
    isKhmer: Boolean,
    onInteract: () -> Unit
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val cardShape = RoundedCornerShape(ZolieRadius.xl)
    val firstImageUrl = post.media.firstOrNull { !it.url.isNullOrBlank() }?.url
    val timeLabel = RelativeTimeFormatter.format(context, post.createdAt)
    val placeLabel = post.place?.let { if (isKhmer) it.nameKm else it.nameEn }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(colors.surfaceDefault)
            .border(1.dp, colors.borderSubtle, cardShape)
            .padding(ZolieSpacing.md)
    ) {
        if (firstImageUrl != null) {
            // Photo Card Style (Home v2)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(4f / 3f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(colors.surfaceContainer)
            ) {
                AsyncImage(
                    model = firstImageUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                // Floating Author Pill
                Surface(
                    shape = CircleShape,
                    color = colors.surfaceDefault.copy(alpha = 0.92f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(ZolieSpacing.md)
                ) {
                    Row(
                        modifier = Modifier.padding(start = 6.dp, end = 12.dp, top = 5.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        UserAvatarCircle(
                            avatarUrl = post.author.avatarUrl,
                            displayName = post.author.displayName,
                            size = 24.dp
                        )
                        Spacer(modifier = Modifier.width(ZolieSpacing.sm))
                        Text(
                            text = if (timeLabel.isNotEmpty()) {
                                "${post.author.username} · $timeLabel"
                            } else {
                                post.author.username
                            },
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textPrimary,
                            maxLines = 1
                        )
                    }
                }
                if (!placeLabel.isNullOrBlank()) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.55f),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(ZolieSpacing.md)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.LocationOn,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = placeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                }
            }
        } else {
            // Text / Poll Card Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ZolieSpacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                UserAvatarCircle(
                    avatarUrl = post.author.avatarUrl,
                    displayName = post.author.displayName,
                    size = 38.dp
                )
                Spacer(modifier = Modifier.width(ZolieSpacing.md))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = post.author.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = listOfNotNull(
                        "@${post.author.username}",
                        timeLabel.takeIf { it.isNotEmpty() },
                        placeLabel
                    ).joinToString(" · ")
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (!post.caption.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(ZolieSpacing.md))
            Text(
                text = post.caption,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
                modifier = Modifier.padding(horizontal = ZolieSpacing.xs)
            )
        }

        // Poll Options Preview (if present)
        if (post.poll != null && post.poll.options.isNotEmpty()) {
            Spacer(modifier = Modifier.height(ZolieSpacing.md))
            Column(verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
                post.poll.options.forEach { option ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(ZolieRadius.md))
                            .background(colors.surfaceContainer)
                            .clickable(onClick = onInteract)
                            .padding(horizontal = ZolieSpacing.md, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = option.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${option.percent}%",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.brandPrimary
                        )
                    }
                }
                Text(
                    text = stringResource(R.string.home_poll_votes, post.poll.totalVotes),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textTertiary,
                    modifier = Modifier.padding(horizontal = ZolieSpacing.xs)
                )
            }
        }

        Spacer(modifier = Modifier.height(ZolieSpacing.md))

        // Interactions Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ZolieSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PostActionChip(
                icon = Icons.Outlined.FavoriteBorder,
                count = if (post.hideLikeCount) null else post.likeCount,
                onClick = onInteract
            )
            Spacer(modifier = Modifier.width(ZolieSpacing.md))
            PostActionChip(
                icon = Icons.Outlined.ChatBubbleOutline,
                count = post.commentCount,
                onClick = onInteract
            )
            Spacer(modifier = Modifier.width(ZolieSpacing.md))
            PostActionChip(
                icon = Icons.Outlined.Share,
                count = post.shareCount,
                onClick = onInteract
            )
            Spacer(modifier = Modifier.weight(1f))
            IconButton(onClick = onInteract) {
                Icon(
                    imageVector = Icons.Outlined.BookmarkBorder,
                    contentDescription = null,
                    tint = colors.iconInactive,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun PostActionChip(
    icon: ImageVector,
    count: Int?,
    onClick: () -> Unit
) {
    val colors = ZolieTheme.colors
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(colors.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.iconInactive,
            modifier = Modifier.size(18.dp)
        )
        if (count != null) {
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.textPrimary
            )
        }
    }
}

@Composable
private fun HomeLoadingSkeleton() {
    val colors = ZolieTheme.colors
    val pulse by rememberInfiniteTransition(label = "skeletonPulse").animateFloat(
        initialValue = 0.45f,
        targetValue = 0.9f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850),
            repeatMode = RepeatMode.Reverse
        ),
        label = "skeletonAlpha"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm)
            .alpha(pulse),
        verticalArrangement = Arrangement.spacedBy(ZolieSpacing.lg)
    ) {
        // Tabs Skeleton
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(CircleShape)
                .background(colors.surfaceDefault)
        )
        // Post Card Skeletons
        repeat(2) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(ZolieRadius.xl))
                    .background(colors.surfaceDefault)
                    .padding(ZolieSpacing.md)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(colors.surfaceContainer)
                )
                Spacer(modifier = Modifier.height(ZolieSpacing.md))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.75f)
                        .height(16.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceContainer)
                )
                Spacer(modifier = Modifier.height(ZolieSpacing.sm))
                Box(
                    modifier = Modifier
                        .fillMaxWidth(0.45f)
                        .height(14.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceContainer)
                )
            }
        }
    }
}

@Composable
private fun HomeOfflineState(
    message: String,
    onRetry: () -> Unit
) {
    val colors = ZolieTheme.colors
    Box(modifier = Modifier.fillMaxSize()) {
        ZolieEmptyState(
            icon = Icons.Outlined.CloudOff,
            title = stringResource(R.string.home_offline_title),
            subtitle = message.ifBlank { stringResource(R.string.home_offline_body) },
            actionLabel = stringResource(R.string.action_retry),
            onAction = onRetry,
            modifier = Modifier.padding(bottom = 120.dp)
        )
        Surface(
            shape = CircleShape,
            color = colors.surfaceInverse,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 112.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.WifiOff,
                    contentDescription = null,
                    tint = colors.surfaceDefault,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(ZolieSpacing.sm))
                Text(
                    text = stringResource(R.string.home_offline_badge),
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.surfaceDefault
                )
            }
        }
    }
}

@Composable
private fun timeOfDayGreeting(): String {
    var hour by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) }
    LifecycleResumeEffect(Unit) {
        hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        onPauseOrDispose {}
    }
    return when (hour) {
        in 5..11 -> stringResource(R.string.home_greeting_morning)
        in 12..17 -> stringResource(R.string.home_greeting_afternoon)
        else -> stringResource(R.string.home_greeting_evening)
    }
}