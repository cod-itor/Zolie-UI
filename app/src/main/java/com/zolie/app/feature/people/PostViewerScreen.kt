package com.zolie.app.feature.people

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.ReportTargetTypeValues
import com.zolie.app.core.ui.OptimisticToggles
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.ZolieStateContent
import com.zolie.app.core.ui.dataOrNull
import com.zolie.app.feature.home.FeedRepository
import com.zolie.app.feature.home.HomePostCard
import kotlinx.coroutines.launch

class PostViewerViewModel(
    private val id: String,
    private val content: ProfileContentRepository,
    private val feed: FeedRepository
) : PeopleViewModel() {
    var state by mutableStateOf<UiState<PostDto>>(UiState.Loading)
        private set
    var deleted by mutableStateOf(false)
        private set

    private val toggles = OptimisticToggles<String>(viewModelScope)

    init {
        load()
    }

    fun load() {
        state = UiState.Loading
        viewModelScope.launch {
            state = when (val result = content.post(id)) {
                is ApiResult.Success -> UiState.Content(result.data)
                is ApiResult.Failure -> UiState.Error(result.error)
            }
        }
    }

    /** A null emoji, or the one already chosen, takes the reaction back. */
    fun react(emoji: String?) {
        val post = state.dataOrNull() ?: return
        val next = emoji?.takeUnless { post.likedByMe && post.myReaction == it }
        val delta = (if (next != null) 1 else 0) - (if (post.likedByMe) 1 else 0)
        toggles.toggle(
            key = "like", current = post,
            optimistic = post.copy(
                likedByMe = next != null, myReaction = next, likeCount = (post.likeCount + delta).coerceAtLeast(0)
            ),
            apply = { value ->
                update { it.copy(likedByMe = value.likedByMe, myReaction = value.myReaction, likeCount = value.likeCount) }
            },
            request = {
                val result = if (next != null) feed.reactToPost(id, next) else feed.unlikePost(id)
                result.alsoSuccess { res ->
                    update { it.copy(likedByMe = res.liked, myReaction = res.reaction, likeCount = res.likeCount) }
                }
            },
            onError = ::showError
        )
    }

    fun toggleSave() {
        val post = state.dataOrNull() ?: return
        toggles.toggle(
            key = "save", current = post.savedByMe, optimistic = !post.savedByMe,
            apply = { value -> update { it.copy(savedByMe = value) } },
            request = {
                feed.toggleSave(id, post.savedByMe).alsoSuccess {
                    showText(if (post.savedByMe) R.string.post_unsaved_toast else R.string.post_saved_toast)
                }
            },
            onError = ::showError
        )
    }

    fun vote(optionId: String) {
        viewModelScope.launch {
            when (val result = feed.votePoll(id, optionId)) {
                is ApiResult.Success -> update { it.copy(poll = result.data) }
                is ApiResult.Failure -> showError(result.error)
            }
        }
    }

    fun delete() {
        viewModelScope.launch {
            when (val result = feed.deletePost(id)) {
                is ApiResult.Success -> {
                    showText(R.string.post_deleted_toast)
                    deleted = true
                }
                is ApiResult.Failure -> showError(result.error)
            }
        }
    }

    fun changeCommentCount(delta: Int) = update { it.copy(commentCount = (it.commentCount + delta).coerceAtLeast(0)) }

    private fun update(transform: (PostDto) -> PostDto) {
        state.dataOrNull()?.let { state = UiState.Content(transform(it)) }
    }
}

/** One post, opened from a grid. The only place in this area that uses the feed's post card. */
@Composable
fun PostViewerScreen(id: String, container: AppContainer, onBack: () -> Unit) {
    val host = LocalPeopleHost.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val viewModel = viewModel { PostViewerViewModel(id, container.profileContentRepository(), container.feedRepository) }
    MessageEffect(viewModel)
    var showComments by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(viewModel.deleted) {
        if (viewModel.deleted) {
            host.markDeleted(id)
            host.me?.let { container.sessionManager.updateCachedMe(it.copy(postCount = (it.postCount - 1).coerceAtLeast(0))) }
            onBack()
        }
    }

    var menuOpen by rememberSaveable { mutableStateOf(false) }
    var reporting by rememberSaveable { mutableStateOf(false) }
    val loaded = viewModel.state.dataOrNull()
    PeopleScaffold(
        title = stringResource(R.string.people_post_title),
        onBack = onBack,
        actions = {
            if (loaded != null) {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(ZolieIcons.MoreHoriz, contentDescription = stringResource(R.string.feed_a11y_more), tint = ZolieTheme.colors.iconDefault)
                }
            }
        }
    ) {
        ZolieStateContent(state = viewModel.state, onRetry = viewModel::load, loading = { PostSkeleton() }) { post ->
            Column(Modifier.verticalScroll(rememberScrollState()).padding(ZolieSpacing.lg)) {
                HomePostCard(
                    post = post,
                    onAuthorClick = { host.openProfile(post.author.username) },
                    isKhmer = isKhmerLocale(),
                    onLikeClick = { host.ifSignedIn { viewModel.react(if (post.likedByMe) post.myReaction else "💜") } },
                    onSelectReaction = { host.ifSignedIn { viewModel.react(it) } },
                    onCommentClick = { showComments = true },
                    onShareClick = {
                        context.shareText(
                            resources.getString(R.string.post_share_text, post.author.username, post.caption.orEmpty())
                        )
                    },
                    onBookmarkClick = { host.ifSignedIn(viewModel::toggleSave) },
                    onVotePollOption = { host.ifSignedIn { viewModel.vote(it) } }
                )
            }
        }
    }

    val post = viewModel.state.dataOrNull()
    if (showComments && post != null) {
        ContentCommentsSheet(
            targetId = id, isClip = false, commentsEnabled = post.commentsEnabled, container = container,
            onCountChange = viewModel::changeCommentCount, onDismiss = { showComments = false },
            ownsContent = post.isMine
        )
    }
    if (menuOpen && loaded != null) {
        PeopleSheet(onDismiss = { menuOpen = false }) {
            SheetAction(ZolieIcons.Share, stringResource(R.string.a11y_share)) {
                menuOpen = false
                context.shareText(resources.getString(R.string.post_share_text, loaded.author.username, loaded.caption.orEmpty()))
            }
            if (loaded.isMine) {
                SheetAction(Icons.Outlined.DeleteOutline, stringResource(R.string.people_delete), destructive = true) {
                    menuOpen = false
                    confirmDelete = true
                }
            } else {
                SheetAction(Icons.Outlined.Flag, stringResource(R.string.people_report), destructive = true) {
                    menuOpen = false
                    host.ifSignedIn { reporting = true }
                }
            }
        }
    }
    if (reporting) {
        ReportSheet(ReportTargetTypeValues.POST, id, remember { container.peopleRepository() }) { reporting = false }
    }
    if (confirmDelete) {
        ConfirmDialog(
            title = stringResource(R.string.people_delete_post_title),
            body = stringResource(R.string.people_delete_body),
            confirmLabel = stringResource(R.string.people_delete),
            onConfirm = viewModel::delete,
            onDismiss = { confirmDelete = false }
        )
    }
}

@Composable
private fun PostSkeleton() {
    Column(Modifier.padding(ZolieSpacing.lg)) {
        Box(Modifier.width(160.dp).height(20.dp).skeleton())
        Spacer(Modifier.height(ZolieSpacing.lg))
        Box(Modifier.fillMaxWidth().aspectRatio(4f / 3f).skeleton(RoundedCornerShape(ZolieRadius.xl)))
    }
}
