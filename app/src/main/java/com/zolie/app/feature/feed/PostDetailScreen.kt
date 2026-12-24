package com.zolie.app.feature.feed

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.dto.FollowStatusValues
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.ui.ZolieStateContent
import com.zolie.app.core.ui.callingName
import com.zolie.app.core.ui.dataOrNull
import com.zolie.app.core.ui.rememberAnimationsOff
import com.zolie.app.feature.people.FollowButton
import com.zolie.app.feature.people.MediaTileView
import com.zolie.app.feature.people.VerifiedBadge
import com.zolie.app.feature.people.toTile
import kotlinx.coroutines.launch

private const val COMMENTS_BAR_INDEX = 1
private const val FIRST_COMMENT_INDEX = 2

@Composable
fun PostDetailScreen(postId: String, focusComments: Boolean, env: FeedEnv, onBack: () -> Unit, focusCommentId: String? = null) {
    val colors = ZolieTheme.colors
    val vm = viewModel(key = "post") {
        PostDetailViewModel(postId, null, env.feed, env.isGuest, env.realtime)
    }
    val ui = rememberPostUi(env, vm.actions)
    LaunchedEffect(vm.removed) { if (vm.removed) onBack() }
    val listState = rememberLazyListState()
    val scrolledPastAuthor by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > PostDetailRules.TOP_BAR_AUTHOR_AFTER_PX
        }
    }
    val loaded = vm.state.dataOrNull()
    Column(
        Modifier
            .fillMaxSize()
            .background(colors.surfaceDefault)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        PostDetailTopBar(
            post = loaded,
            showAuthor = scrolledPastAuthor && loaded != null,
            onBack = onBack,
            onAuthor = loaded?.let { env.profileClick(it.author) },
            onMenu = loaded?.let { { ui.show(PostSheetKind.MENU, it.id) } }
        )
        HorizontalDivider(color = colors.borderSubtle, modifier = Modifier.alpha(if (scrolledPastAuthor) 1f else 0f))
        ZolieStateContent(
            state = vm.state,
            onRetry = vm::load,
            modifier = Modifier.weight(1f),
            loading = { PostCardSkeleton(Modifier.padding(ZolieSpacing.lg)) }
        ) { post -> PostWithComments(post, vm, focusComments, focusCommentId, ui, env, listState) }
    }
    PostSheets(ui) { id -> vm.state.dataOrNull()?.takeIf { it.id == id } }
}

@Composable
private fun PostDetailTopBar(post: PostDto?, showAuthor: Boolean, onBack: () -> Unit, onAuthor: (() -> Unit)?, onMenu: (() -> Unit)?) {
    val colors = ZolieTheme.colors
    val animationsOff = rememberAnimationsOff()
    Row(
        modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = ZolieSpacing.xs),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(ZolieIcons.ArrowBack, contentDescription = stringResource(R.string.people_back), tint = colors.iconDefault)
        }
        AnimatedContent(
            targetState = showAuthor,
            transitionSpec = { if (animationsOff) fadeIn(snap()) togetherWith fadeOut(snap()) else fadeIn() togetherWith fadeOut() },
            modifier = Modifier.weight(1f),
            label = "postTopBar"
        ) { author ->
            if (author && post != null) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(ZolieRadius.md))
                        .then(onAuthor?.let { Modifier.clickable(onClick = it) } ?: Modifier)
                        .padding(horizontal = ZolieSpacing.xs, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    UserAvatarCircle(avatarUrl = post.author.avatarUrl, displayName = post.author.displayName, size = 28.dp)
                    Spacer(Modifier.width(ZolieSpacing.sm))
                    Text(
                        post.author.displayName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (post.author.verified) {
                        Spacer(Modifier.width(4.dp))
                        VerifiedBadge(size = 14.dp)
                    }
                }
            } else {
                Text(
                    stringResource(R.string.feed_post_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(horizontal = ZolieSpacing.xs)
                )
            }
        }
        if (onMenu != null) {
            IconButton(onClick = onMenu) {
                Icon(ZolieIcons.MoreHoriz, contentDescription = stringResource(R.string.feed_a11y_more), tint = colors.iconDefault)
            }
        }
    }
}

private fun <T> snap() = androidx.compose.animation.core.snap<T>()

@Composable
private fun PostWithComments(
    post: PostDto,
    detail: PostDetailViewModel,
    focusComments: Boolean,
    focusCommentId: String?,
    ui: PostUi,
    env: FeedEnv,
    listState: LazyListState
) {
    val vm = viewModel(key = "comments") { CommentsViewModel(post.id, env.me, post.isMine, env.feed, env.realtime) }
    val comments = remember(vm, env) { CommentsUi(vm, env.me, post.isMine, env, env.onRequireAuth) }
    val scope = rememberCoroutineScope()
    val hidden = post.id in ui.actions.hiddenIds
    LoadMoreEffect(listState, enabled = vm.pager.loadMoreError == null, onLoadMore = vm.pager::loadMore)

    LaunchedEffect(focusCommentId) { focusCommentId?.let(vm::focus) }
    var openedAtComments by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(focusComments) {
        if (focusComments && focusCommentId == null && !openedAtComments) {
            openedAtComments = true
            listState.animateScrollToItem(COMMENTS_BAR_INDEX)
        }
    }
    val focused = vm.focusedId
    LaunchedEffect(focused, vm.pager.items.size) {
        val row = focused?.let(vm::rowFor) ?: return@LaunchedEffect
        val index = vm.pager.items.indexOfFirst { it.id == row }
        if (index >= 0) listState.animateScrollToItem(FIRST_COMMENT_INDEX + index)
    }

    val showFollow = !post.isMine && post.author.isMe != true && post.author.followStatus == FollowStatusValues.NONE
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = ZolieSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            item(key = "post") {
                if (hidden) {
                    HiddenPostCard(onUndo = { ui.actions.setHidden(post.id, false) }, modifier = Modifier.padding(ZolieSpacing.lg))
                } else {
                    Column {
                        PostCard(
                            post = post,
                            callbacks = ui.callbacks(post, canOpen = false) {
                                comments.requestComposer()
                                scope.launch { listState.animateScrollToItem(COMMENTS_BAR_INDEX) }
                            }.copy(onMenu = null),
                            expanded = true,
                            showPinned = true,
                            detail = true,
                            likers = detail.likers,
                            headerAction = if (showFollow) ({ FollowButton(post.author) }) else null
                        )
                        HorizontalDivider(color = ZolieTheme.colors.borderSubtle, modifier = Modifier.padding(top = ZolieSpacing.sm))
                    }
                }
            }
            if (!hidden) {
                commentItems(comments, count = post.commentCount, commentsEnabled = post.commentsEnabled)
                if (PostDetailRules.showsMoreFrom(post.commentCount, detail.moreFromAuthor)) {
                    moreFromItems(post, detail.moreFromAuthor)
                }
            }
        }
        if (!hidden) {
            if (post.commentsEnabled) {
                CommentComposer(
                    comments,
                    placeholder = if (post.isMine) null
                    else stringResource(R.string.comments_hint_for, callingName(post.author.displayName).ifBlank { post.author.username })
                )
            } else {
                CommentsOff()
            }
        }
    }
    CommentsDialogs(comments)
}

private fun androidx.compose.foundation.lazy.LazyListScope.moreFromItems(post: PostDto, posts: List<PostDto>) {
    item(key = "more_from_title") {
        Text(
            text = stringResource(R.string.post_more_from, post.author.username),
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = ZolieTheme.colors.textPrimary,
            modifier = Modifier.padding(start = ZolieSpacing.lg, end = ZolieSpacing.lg, top = ZolieSpacing.xl, bottom = ZolieSpacing.sm)
        )
    }
    itemsIndexed(posts.chunked(3), key = { index, _ -> "more_from_$index" }) { _, row ->
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            row.forEach { item -> MediaTileView(item.toTile(), Modifier.weight(1f).aspectRatio(1f)) }
            repeat(3 - row.size) { Box(Modifier.weight(1f)) }
        }
    }
}
