package com.zolie.app.feature.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.R
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.ui.ZolieStateContent
import com.zolie.app.core.ui.dataOrNull
import kotlinx.coroutines.launch

@Composable
fun PostDetailScreen(postId: String, focusComments: Boolean, env: FeedEnv, onBack: () -> Unit) {
    val vm = viewModel(key = "post") {
        PostDetailViewModel(postId, null, env.feed, env.isGuest, env.realtime)
    }
    val ui = rememberPostUi(env, vm.actions)
    LaunchedEffect(vm.removed) { if (vm.removed) onBack() }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        FeedTopBar(stringResource(R.string.feed_post_title), onBack)
        ZolieStateContent(
            state = vm.state,
            onRetry = vm::load,
            modifier = Modifier.weight(1f),
            loading = { PostCardSkeleton(Modifier.padding(ZolieSpacing.lg)) }
        ) { post -> PostWithComments(post, focusComments, ui, env) }
    }
    PostSheets(ui) { id -> vm.state.dataOrNull()?.takeIf { it.id == id } }
}

@Composable
private fun PostWithComments(post: PostDto, focusComments: Boolean, ui: PostUi, env: FeedEnv) {
    val vm = viewModel(key = "comments") { CommentsViewModel(post.id, env.me, post.isMine, env.feed, env.realtime) }
    val comments = remember(vm, env) { CommentsUi(vm, env.me, post.isMine, env, env.onRequireAuth) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var focus by rememberSaveable { mutableStateOf(focusComments) }
    val hidden = post.id in ui.actions.hiddenIds
    LoadMoreEffect(listState, enabled = vm.pager.loadMoreError == null, onLoadMore = vm.pager::loadMore)
    Column(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(vertical = ZolieSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            item(key = "post") {
                val modifier = Modifier.padding(horizontal = ZolieSpacing.lg).padding(bottom = ZolieSpacing.md)
                if (hidden) {
                    HiddenPostCard(onUndo = { ui.actions.setHidden(post.id, false) }, modifier = modifier)
                } else {
                    PostCard(
                        post = post,
                        callbacks = ui.callbacks(post, canOpen = false) {
                            focus = true
                            scope.launch { listState.animateScrollToItem(1) }
                        },
                        modifier = modifier,
                        expanded = true,
                        showPinned = true
                    )
                }
            }
            if (!hidden) commentItems(comments)
        }
        if (!hidden) {
            if (post.commentsEnabled) CommentComposer(comments, requestFocus = focus && !env.isGuest) else CommentsOff()
        }
    }
    CommentsDialogs(comments)
}
