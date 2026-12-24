package com.zolie.app.feature.home

import android.content.Intent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.DeleteOutline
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.zolie.app.R
import com.zolie.app.core.demo.DemoContentStore
import com.zolie.app.core.demo.DemoEvent
import com.zolie.app.core.demo.DemoStory
import com.zolie.app.core.demo.HomeFeedFilter
import com.zolie.app.core.designsystem.components.ReactionPillWithPicker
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
import com.zolie.app.core.network.dto.FollowStatusValues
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
    demoStore: DemoContentStore,
    me: MeDto?,
    newestCreatedPost: PostDto?,
    onLogInClick: () -> Unit,
    onRequireAuth: () -> Unit,
    onProfileClick: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenMessages: () -> Unit,
    onOpenActivity: () -> Unit,
    onOpenStory: (Int) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val isGuest = me == null
    val isKhmer = LocaleController.current() == AppLocale.KHMER
    val scope = rememberCoroutineScope()
    // DEMO: replaced by Feed+Stories+Events (stories, events, demo post actions) and Chat+Notifications+Sneh (unread badges)
    val demoState by demoStore.state.collectAsStateWithLifecycle()
    val viewModel = viewModel(key = if (isGuest) "home_guest" else "home_member") {
        HomeViewModel(feedRepository, isGuest)
    }
    val listState = rememberLazyListState()

    val apiPosts = viewModel.posts
    val nextCursor = viewModel.nextCursor
    val isInitialLoading = viewModel.isInitialLoading
    val isRefreshing = viewModel.isRefreshing
    val isLoadingMore = viewModel.isLoadingMore
    val errorMessage = viewModel.error?.resolveMessage(context)

    var activeFilter by rememberSaveable { mutableStateOf(HomeFeedFilter.FOR_YOU) }
    var commentTargetId by rememberSaveable { mutableStateOf<String?>(null) }

    val savedToast = stringResource(R.string.post_saved_toast)
    val unsavedToast = stringResource(R.string.post_unsaved_toast)
    val deletedToast = stringResource(R.string.post_deleted_toast)

    LaunchedEffect(newestCreatedPost?.id) {
        if (newestCreatedPost != null) {
            viewModel.prependPost(newestCreatedPost)
        }
    }

    fun loadInitial(refresh: Boolean) {
        viewModel.load(refresh)
    }

    fun loadMore() {
        viewModel.loadMore()
    }

    LaunchedEffect(viewModel.loadMoreError) {
        viewModel.loadMoreError?.let {
            onShowMessage(it.resolveMessage(context))
            viewModel.consumeLoadMoreError()
        }
    }

    fun handleReaction(post: PostDto, chosenEmoji: String?) {
        if (isGuest) {
            onRequireAuth()
            return
        }
        if (demoStore.isDemoId(post.id)) {
            if (chosenEmoji != null) {
                demoStore.reactToDemoPost(post.id, chosenEmoji)
            } else {
                demoStore.toggleDemoPostLike(post.id)
            }
            return
        }
        val prev = post
        val removing = (chosenEmoji == null && post.likedByMe) || (chosenEmoji != null && post.likedByMe && post.myReaction == chosenEmoji)
        val nextEmoji = if (removing) null else (chosenEmoji ?: "💜")
        val countDelta = when {
            removing -> -1
            !post.likedByMe -> 1
            else -> 0
        }
        val optimistic = post.copy(
            likedByMe = !removing,
            myReaction = nextEmoji,
            topReactions = if (nextEmoji != null) (listOf(nextEmoji) + post.topReactions).distinct().take(3) else post.topReactions,
            likeCount = (post.likeCount + countDelta).coerceAtLeast(0)
        )
        viewModel.updatePost(post.id) { optimistic }
        scope.launch {
            val res = if (removing) {
                feedRepository.unlikePost(post.id)
            } else {
                feedRepository.reactToPost(post.id, nextEmoji ?: "💜")
            }
            when (res) {
                is ApiResult.Success -> {
                    viewModel.updatePost(post.id) {
                        it.copy(
                            likedByMe = res.data.liked,
                            myReaction = res.data.reaction,
                            likeCount = res.data.likeCount
                        )
                    }
                }
                is ApiResult.Failure -> {
                    viewModel.updatePost(post.id) { prev }
                    onShowMessage(res.error.resolveMessage(context))
                }
            }
        }
    }

    fun handleSave(post: PostDto) {
        if (isGuest) {
            onRequireAuth()
            return
        }
        if (demoStore.isDemoId(post.id)) {
            val willSave = !post.savedByMe
            demoStore.toggleDemoPostSave(post.id)
            onShowMessage(if (willSave) savedToast else unsavedToast)
            return
        }
        val prev = post
        val willSave = !post.savedByMe
        viewModel.updatePost(post.id) { it.copy(savedByMe = willSave) }
        scope.launch {
            when (val res = feedRepository.toggleSave(post.id, currentlySaved = prev.savedByMe)) {
                is ApiResult.Success -> {
                    viewModel.updatePost(post.id) { it.copy(savedByMe = res.data.saved) }
                    onShowMessage(if (res.data.saved) savedToast else unsavedToast)
                }
                is ApiResult.Failure -> {
                    viewModel.updatePost(post.id) { prev }
                    onShowMessage(res.error.resolveMessage(context))
                }
            }
        }
    }

    fun handleVotePoll(post: PostDto, optionId: String) {
        if (isGuest) {
            onRequireAuth()
            return
        }
        if (demoStore.isDemoId(post.id)) {
            demoStore.voteDemoPoll(post.id, optionId)
            return
        }
        scope.launch {
            when (val res = feedRepository.votePoll(post.id, optionId)) {
                is ApiResult.Success -> {
                    viewModel.updatePost(post.id) { it.copy(poll = res.data) }
                }
                is ApiResult.Failure -> onShowMessage(res.error.resolveMessage(context))
            }
        }
    }

    fun handleDeletePost(post: PostDto) {
        if (demoStore.isDemoId(post.id)) return
        scope.launch {
            when (val res = feedRepository.deletePost(post.id)) {
                is ApiResult.Success -> {
                    viewModel.removePost(post.id)
                    onShowMessage(deletedToast)
                }
                is ApiResult.Failure -> onShowMessage(res.error.resolveMessage(context))
            }
        }
    }

    fun handleShare(post: PostDto) {
        val shareBody = context.getString(
            R.string.post_share_text,
            post.author.username,
            post.caption.orEmpty().take(120)
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareBody)
        }
        context.startActivity(Intent.createChooser(intent, null))
    }

    val combinedPosts = remember(apiPosts, activeFilter) {
        val all = apiPosts.distinctBy { it.id }
        when (activeFilter) {
            HomeFeedFilter.FOR_YOU -> all
            HomeFeedFilter.FRIENDS -> all.filter { it.isMine || it.author.followStatus == FollowStatusValues.FOLLOWING }
            HomeFeedFilter.NEARBY -> all.filter { it.place != null }
        }
    }

    val screenBackground = if (colors.isDark) colors.surfaceBackground else colors.surfaceContainerTint
    // DEMO: replaced by Chat+Notifications+Sneh
    val hasUnreadMessages = demoState.conversations.any { it.unreadCount > 0 }
    val hasUnreadActivity = demoState.notifications.any { it.unread }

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
                hasUnreadMessages = hasUnreadMessages,
                hasUnreadActivity = hasUnreadActivity,
                onAvatarClick = onProfileClick,
                onSearchClick = onOpenSearch,
                onInboxClick = onOpenMessages,
                onActivityClick = onOpenActivity
            )
        } else {
            GuestHomeHeader(
                onSearchClick = onOpenSearch,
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
                isInitialLoading && apiPosts.isEmpty() -> HomeBodyState.LOADING
                errorMessage != null && apiPosts.isEmpty() -> HomeBodyState.OFFLINE
                else -> HomeBodyState.CONTENT
            }

            Crossfade(
                targetState = bodyState,
                animationSpec = tween(ZolieMotion.STANDARD_MS, easing = FastOutSlowInEasing),
                label = "homeBodyCrossfade"
            ) { state ->
                when (state) {
                    HomeBodyState.LOADING -> HomeLoadingSkeleton()
                    HomeBodyState.OFFLINE -> HomeOfflineState(
                        message = errorMessage.orEmpty(),
                        onRetry = { loadInitial(refresh = false) }
                    )
                    HomeBodyState.CONTENT -> {
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = ZolieSpacing.lg,
                                end = ZolieSpacing.lg,
                                top = ZolieSpacing.xs,
                                bottom = 120.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(ZolieSpacing.lg)
                        ) {
                            item(key = "feed_tabs") {
                                FeedFilterBar(
                                    selected = activeFilter,
                                    onSelect = { filter ->
                                        if (filter == HomeFeedFilter.FRIENDS && isGuest) {
                                            onRequireAuth()
                                        } else {
                                            activeFilter = filter
                                        }
                                    }
                                )
                            }

                            // DEMO: replaced by Feed+Stories+Events
                            item(key = "stories_row") {
                                MomentsSection(
                                    stories = demoState.stories,
                                    me = me,
                                    onAddMoment = {
                                        if (isGuest) onRequireAuth() else onOpenStory(0)
                                    },
                                    onStoryClick = onOpenStory
                                )
                            }

                            item(key = "festival_banner") {
                                FestivalBannerCard(
                                    onJoinClick = {
                                        if (isGuest) onRequireAuth() else onOpenStory(0)
                                    }
                                )
                            }

                            if (combinedPosts.isEmpty()) {
                                item(key = "empty_feed") {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(320.dp)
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
                                items(items = combinedPosts, key = { it.id }) { post ->
                                    HomePostCard(
                                        post = post,
                                        isKhmer = isKhmer,
                                        onLikeClick = { handleReaction(post, null) },
                                        onSelectReaction = { emoji -> handleReaction(post, emoji) },
                                        onCommentClick = { commentTargetId = post.id },
                                        onShareClick = { handleShare(post) },
                                        onBookmarkClick = { handleSave(post) },
                                        onVotePollOption = { optId -> handleVotePoll(post, optId) },
                                        onDeleteClick = if (post.isMine && !demoStore.isDemoId(post.id)) {
                                            { handleDeletePost(post) }
                                        } else null
                                    )
                                }

                                // DEMO: replaced by Feed+Stories+Events
                                if (demoState.events.isNotEmpty()) {
                                    item(key = "events_section") {
                                        HappeningNearYouSection(
                                            events = demoState.events,
                                            onToggleInterested = { eventId ->
                                                if (isGuest) onRequireAuth() else demoStore.toggleEventInterested(eventId)
                                            }
                                        )
                                    }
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

    val activeCommentId = commentTargetId
    if (activeCommentId != null) {
        CommentsSheet(
            targetId = activeCommentId,
            me = me,
            feedRepository = feedRepository,
            demoStore = demoStore,
            onRequireAuth = onRequireAuth,
            onCommentAdded = {
                if (!demoStore.isDemoId(activeCommentId)) {
                    viewModel.updatePost(activeCommentId) { it.copy(commentCount = it.commentCount + 1) }
                }
            },
            onDismiss = { commentTargetId = null }
        )
    }
}

@Composable
private fun MomentsSection(
    stories: List<DemoStory>,
    me: MeDto?,
    onAddMoment: () -> Unit,
    onStoryClick: (Int) -> Unit
) {
    val colors = ZolieTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.home_moments_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = stringResource(R.string.home_moments_see_all),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = colors.brandPrimary,
                modifier = Modifier.clickable { if (stories.isNotEmpty()) onStoryClick(0) }
            )
        }

        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm),
            contentPadding = PaddingValues(vertical = 2.dp)
        ) {
            // Add Moment Card (Home v2)
            item(key = "add_moment") {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .width(92.dp)
                        .height(128.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(colors.surfaceDefault)
                        .border(1.dp, colors.borderDefault, RoundedCornerShape(18.dp))
                        .clickable(onClick = onAddMoment)
                        .padding(ZolieSpacing.sm)
                ) {
                    Box(contentAlignment = Alignment.BottomEnd) {
                        UserAvatarCircle(
                            avatarUrl = me?.avatarUrl,
                            displayName = me?.displayName ?: "Z",
                            size = 44.dp
                        )
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(CircleShape)
                                .background(colors.brandPrimary)
                                .border(2.dp, colors.surfaceDefault, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Add,
                                contentDescription = null,
                                tint = colors.brandOnPrimary,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(ZolieSpacing.sm))
                    Text(
                        text = stringResource(R.string.home_moments_add),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            itemsIndexed(stories, key = { _, s -> s.id }) { index, story ->
                Box(
                    modifier = Modifier
                        .width(92.dp)
                        .height(128.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .border(
                            width = if (story.seen) 1.dp else 2.5.dp,
                            color = if (story.seen) colors.borderDefault else colors.brandPrimary,
                            shape = RoundedCornerShape(18.dp)
                        )
                        .clickable { onStoryClick(index) }
                ) {
                    Image(
                        painter = painterResource(id = story.imageRes),
                        contentDescription = story.author.displayName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    Surface(
                        shape = RoundedCornerShape(ZolieRadius.sm),
                        color = Color.Black.copy(alpha = 0.56f),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(6.dp)
                    ) {
                        Text(
                            text = story.author.displayName.substringBefore(" "),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FestivalBannerCard(onJoinClick: () -> Unit) {
    val colors = ZolieTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ZolieRadius.xl))
            .background(colors.brandPrimaryContainer)
            .border(1.dp, colors.brandPrimary.copy(alpha = 0.25f), RoundedCornerShape(ZolieRadius.xl))
            .padding(ZolieSpacing.lg),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.home_festival_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = stringResource(R.string.home_festival_body),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
        Spacer(modifier = Modifier.width(ZolieSpacing.md))
        ZolieButton(
            text = stringResource(R.string.home_festival_join),
            onClick = onJoinClick,
            style = ZolieButtonStyle.Primary,
            size = ZolieButtonSize.Small
        )
    }
}

@Composable
private fun HappeningNearYouSection(
    events: List<DemoEvent>,
    onToggleInterested: (String) -> Unit
) {
    val colors = ZolieTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
        Column {
            Text(
                text = stringResource(R.string.home_events_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary
            )
            Text(
                text = stringResource(R.string.home_events_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.md)) {
            items(events, key = { it.id }) { event ->
                Column(
                    modifier = Modifier
                        .width(240.dp)
                        .clip(RoundedCornerShape(ZolieRadius.xl))
                        .background(colors.surfaceDefault)
                        .border(1.dp, colors.borderSubtle, RoundedCornerShape(ZolieRadius.xl))
                ) {
                    Image(
                        painter = painterResource(id = event.imageRes),
                        contentDescription = event.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(116.dp)
                    )
                    Column(modifier = Modifier.padding(ZolieSpacing.md)) {
                        Text(
                            text = event.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.LocationOn,
                                contentDescription = null,
                                tint = colors.textSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = event.placeLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(modifier = Modifier.height(ZolieSpacing.sm))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = event.goingLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textTertiary,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                shape = CircleShape,
                                color = if (event.interested) colors.brandPrimary else colors.brandPrimaryContainer,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onToggleInterested(event.id) }
                            ) {
                                Text(
                                    text = stringResource(
                                        if (event.interested) R.string.home_event_going else R.string.home_event_interested
                                    ),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (event.interested) colors.brandOnPrimary else colors.brandPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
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
    hasUnreadMessages: Boolean,
    hasUnreadActivity: Boolean,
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
        ZolieHeaderIconButton(
            icon = Icons.Outlined.Search,
            onClick = onSearchClick,
            contentDescription = stringResource(R.string.a11y_search)
        )
        Spacer(modifier = Modifier.width(ZolieSpacing.sm))
        BadgedHeaderIcon(
            icon = Icons.Outlined.MailOutline,
            contentDescription = stringResource(R.string.a11y_messages),
            showDot = hasUnreadMessages,
            onClick = onInboxClick
        )
        Spacer(modifier = Modifier.width(ZolieSpacing.sm))
        BadgedHeaderIcon(
            icon = Icons.Outlined.NotificationsNone,
            contentDescription = stringResource(R.string.a11y_activity),
            showDot = hasUnreadActivity,
            onClick = onActivityClick
        )
    }
}

@Composable
private fun BadgedHeaderIcon(
    icon: ImageVector,
    contentDescription: String,
    showDot: Boolean,
    onClick: () -> Unit
) {
    val colors = ZolieTheme.colors
    Box {
        ZolieHeaderIconButton(
            icon = icon,
            onClick = onClick,
            contentDescription = contentDescription
        )
        if (showDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(2.dp)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(colors.brandAccent)
            )
        }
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
        ZolieHeaderIconButton(
            icon = Icons.Outlined.Search,
            onClick = onSearchClick,
            contentDescription = stringResource(R.string.a11y_search)
        )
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
    selected: HomeFeedFilter,
    onSelect: (HomeFeedFilter) -> Unit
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
        FeedFilterItem(
            label = stringResource(R.string.home_tab_for_you),
            selected = selected == HomeFeedFilter.FOR_YOU,
            onClick = { onSelect(HomeFeedFilter.FOR_YOU) },
            modifier = Modifier.weight(1f)
        )
        FeedFilterItem(
            label = stringResource(R.string.home_tab_friends),
            selected = selected == HomeFeedFilter.FRIENDS,
            onClick = { onSelect(HomeFeedFilter.FRIENDS) },
            modifier = Modifier.weight(1f)
        )
        FeedFilterItem(
            label = stringResource(R.string.home_tab_nearby),
            selected = selected == HomeFeedFilter.NEARBY,
            leadingIcon = Icons.Outlined.LocationOn,
            onClick = { onSelect(HomeFeedFilter.NEARBY) },
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun FeedFilterItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null
) {
    val colors = ZolieTheme.colors
    val bg by animateColorAsState(
        targetValue = if (selected) colors.brandPrimary else Color.Transparent,
        animationSpec = tween(ZolieMotion.FAST_MS),
        label = "feedFilterBg"
    )
    val content by animateColorAsState(
        targetValue = if (selected) colors.brandOnPrimary else colors.textSecondary,
        animationSpec = tween(ZolieMotion.FAST_MS),
        label = "feedFilterContent"
    )
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                tint = content,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = content,
            maxLines = 1
        )
    }
}

@Composable
fun HomePostCard(
    post: PostDto,
    isKhmer: Boolean,
    onLikeClick: () -> Unit,
    onSelectReaction: (String) -> Unit = { onLikeClick() },
    onCommentClick: () -> Unit,
    onShareClick: () -> Unit,
    onBookmarkClick: () -> Unit,
    onVotePollOption: (String) -> Unit,
    onDeleteClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val cardShape = RoundedCornerShape(ZolieRadius.xl)
    val firstImageUrl = post.media.firstOrNull { !it.url.isNullOrBlank() }?.url
    val timeLabel = RelativeTimeFormatter.format(context, post.createdAt)
    val placeLabel = post.place?.let { if (isKhmer) it.nameKm else it.nameEn }

    Column(
        modifier = modifier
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
                if (onDeleteClick != null) {
                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(ZolieSpacing.sm)
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceDefault.copy(alpha = 0.9f))
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.account_delete),
                            tint = colors.statusError,
                            modifier = Modifier.size(18.dp)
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
                if (onDeleteClick != null) {
                    IconButton(onClick = onDeleteClick) {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.account_delete),
                            tint = colors.statusError,
                            modifier = Modifier.size(20.dp)
                        )
                    }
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

        // Interactive Poll Options
        if (post.poll != null && post.poll.options.isNotEmpty()) {
            Spacer(modifier = Modifier.height(ZolieSpacing.md))
            Column(verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
                post.poll.options.forEach { option ->
                    val isVoted = option.id in post.poll.votedOptionIds
                    val optionBg = if (isVoted) colors.brandPrimaryContainer else colors.surfaceContainer
                    val optionBorder = if (isVoted) colors.brandPrimary else Color.Transparent
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(ZolieRadius.md))
                            .background(optionBg)
                            .border(1.dp, optionBorder, RoundedCornerShape(ZolieRadius.md))
                            .clickable { onVotePollOption(option.id) }
                            .padding(horizontal = ZolieSpacing.md, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = option.text,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (isVoted) FontWeight.SemiBold else FontWeight.Normal
                            ),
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

        // Interactions Row (Home v2: Reactions pill left, stats right)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ZolieSpacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ReactionPillWithPicker(
                likedByMe = post.likedByMe,
                myReaction = post.myReaction,
                topReactions = post.topReactions,
                count = if (post.hideLikeCount) null else post.likeCount,
                accessibilityLabel = stringResource(R.string.a11y_like),
                onQuickToggle = onLikeClick,
                onSelectReaction = onSelectReaction
            )
            Spacer(modifier = Modifier.weight(1f))
            PostActionChip(
                icon = Icons.Outlined.ChatBubbleOutline,
                iconTint = colors.iconInactive,
                label = stringResource(R.string.a11y_comment),
                count = post.commentCount,
                onClick = onCommentClick
            )
            Spacer(modifier = Modifier.width(ZolieSpacing.sm))
            PostActionChip(
                icon = Icons.Outlined.Share,
                iconTint = colors.iconInactive,
                label = stringResource(R.string.a11y_share),
                count = post.shareCount,
                onClick = onShareClick
            )
            IconButton(onClick = onBookmarkClick) {
                Icon(
                    imageVector = if (post.savedByMe) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    contentDescription = stringResource(R.string.a11y_save_post),
                    tint = if (post.savedByMe) colors.brandPrimary else colors.iconInactive,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun PostActionChip(
    icon: ImageVector,
    iconTint: Color,
    label: String,
    count: Int?,
    onClick: () -> Unit
) {
    val colors = ZolieTheme.colors
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(colors.surfaceContainer)
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = iconTint,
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
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(CircleShape)
                .background(colors.surfaceDefault)
        )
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