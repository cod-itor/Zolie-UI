package com.zolie.app.feature.people

import androidx.compose.foundation.background
import androidx.compose.runtime.remember
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.api.PostsApi
import com.zolie.app.core.network.api.ReelsApi
import com.zolie.app.core.network.dto.CommentDto
import com.zolie.app.core.network.dto.CommentReviewStatusValues
import com.zolie.app.core.network.dto.CommentSortValues
import com.zolie.app.core.network.dto.CreateCommentRequestDto
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.LikeResponseDto
import com.zolie.app.core.network.resolveMessage
import com.zolie.app.core.network.safeApiCall
import com.zolie.app.core.network.safeEmptyApiCall
import com.zolie.app.core.ui.CursorPager
import com.zolie.app.core.ui.OptimisticToggles
import com.zolie.app.core.ui.ZolieStateContent
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

/** Comments of one post or one clip. */
class CommentsRepository(
    private val targetId: String,
    private val isClip: Boolean,
    private val postsApi: PostsApi,
    private val reelsApi: ReelsApi,
    private val json: Json
) {
    suspend fun list(cursor: String?): ApiResult<CursorPageDto<CommentDto>> = safeApiCall(json) {
        if (isClip) {
            reelsApi.listComments(targetId, CommentSortValues.NEWEST, cursor, PAGE)
        } else {
            postsApi.listCommentsPage(targetId, CommentSortValues.NEWEST, cursor, PAGE)
        }
    }

    suspend fun add(text: String): ApiResult<CommentDto> = safeApiCall(json) {
        val body = CreateCommentRequestDto(text = text)
        if (isClip) reelsApi.addComment(targetId, body) else postsApi.addComment(targetId, body)
    }

    suspend fun setLiked(id: String, liked: Boolean): ApiResult<LikeResponseDto> =
        safeApiCall(json) { if (liked) postsApi.likeComment(id) else postsApi.unlikeComment(id) }

    suspend fun delete(id: String): ApiResult<Unit> = safeEmptyApiCall(json) { postsApi.deleteComment(id) }

    suspend fun replies(parentId: String): ApiResult<CursorPageDto<CommentDto>> =
        safeApiCall(json) { postsApi.listReplies(parentId, limit = PAGE) }

    private companion object {
        const val PAGE = 30
    }
}

class CommentsViewModel(
    private val repository: CommentsRepository,
    private val onCountChange: (Int) -> Unit
) : PeopleViewModel() {
    val comments = CursorPager<CommentDto, String>(viewModelScope, { it.id }) { repository.list(it) }
    var draft by mutableStateOf("")
    var isSending by mutableStateOf(false)
        private set
    var error by mutableStateOf<AppError?>(null)
        private set

    var focusedId by mutableStateOf<String?>(null)
        private set
    private var focusRequested: String? = null

    private val toggles = OptimisticToggles<String>(viewModelScope)

    init {
        comments.refresh()
    }

    /** Finds a comment (or a reply inside a thread) from a notification, then marks it for scrolling and a highlight. */
    fun focus(commentId: String) {
        if (focusRequested == commentId) return
        focusRequested = commentId
        viewModelScope.launch {
            val found = mutableListOf<CommentDto>()
            var cursor: String? = null
            var pages = 0
            while (pages < CommentFocusRules.MAX_PAGES) {
                val page = repository.list(cursor) as? ApiResult.Success ?: break
                found += page.data.items
                pages++
                if (found.any { it.id == commentId }) break
                cursor = page.data.nextCursor ?: break
            }
            var merged = found.distinctBy { it.id }
            if (merged.none { it.id == commentId }) {
                for (parent in CommentFocusRules.threadsToSearch(merged)) {
                    val replies = (repository.replies(parent.id) as? ApiResult.Success)?.data?.items.orEmpty()
                    if (replies.any { it.id == commentId }) {
                        merged = CommentFocusRules.insertReplies(merged, parent.id, replies)
                        break
                    }
                }
            }
            if (merged.isNotEmpty()) comments.update { current -> CommentFocusRules.mergeLoaded(current, merged) }
            if (merged.any { it.id == commentId }) focusedId = commentId
        }
    }

    fun consumeFocus() {
        focusedId = null
    }

    fun showInline(value: AppError?) {
        error = value
    }

    fun send() {
        val text = draft.trim()
        if (text.isEmpty() || isSending) return
        isSending = true
        error = null
        viewModelScope.launch {
            when (val result = repository.add(text)) {
                is ApiResult.Success -> {
                    draft = ""
                    comments.prepend(result.data)
                    onCountChange(1)
                }
                is ApiResult.Failure -> error = result.error
            }
            isSending = false
        }
    }

    fun toggleLike(comment: CommentDto) {
        val next = !comment.likedByMe
        val changed = comment.copy(likedByMe = next, likeCount = (comment.likeCount + if (next) 1 else -1).coerceAtLeast(0))
        toggles.toggle(
            key = comment.id, current = comment, optimistic = changed,
            apply = { value -> comments.replace(comment.id) { value } },
            request = { repository.setLiked(comment.id, next) },
            onError = { error = it }
        )
    }

    fun delete(comment: CommentDto) {
        val index = comments.items.indexOfFirst { it.id == comment.id }
        if (index < 0) return
        comments.remove(comment.id)
        onCountChange(-1)
        viewModelScope.launch {
            val result = repository.delete(comment.id)
            if (result is ApiResult.Failure) {
                comments.update { restoreAt(it, comment, index) }
                onCountChange(1)
                error = result.error
            }
        }
    }
}

@Composable
fun ContentCommentsSheet(
    targetId: String,
    isClip: Boolean,
    commentsEnabled: Boolean,
    container: AppContainer,
    onCountChange: (Int) -> Unit,
    onDismiss: () -> Unit,
    ownsContent: Boolean = false,
    focusCommentId: String? = null
) {
    val host = LocalPeopleHost.current
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val viewModel = viewModel(key = "comments-$targetId") {
        CommentsViewModel(
            CommentsRepository(targetId, isClip, container.postsApi, container.reelsApi, container.json), onCountChange
        )
    }
    LaunchedEffect(focusCommentId) { focusCommentId?.let(viewModel::focus) }
    LaunchedEffect(viewModel.comments.loadMoreError) {
        viewModel.comments.loadMoreError?.let {
            viewModel.showInline(it)
            viewModel.comments.consumeLoadMoreError()
        }
    }

    PeopleSheet(onDismiss = onDismiss, title = stringResource(R.string.comments_title)) {
        Column(Modifier.fillMaxHeight(0.72f).imePadding()) {
            HorizontalDivider(color = colors.borderSubtle)
            ZolieStateContent(
                state = viewModel.comments.state,
                onRetry = { viewModel.comments.refresh() },
                empty = emptySpec(Icons.Outlined.ChatBubbleOutline, R.string.people_no_comments_title, R.string.people_no_comments_body),
                loading = { CommentsSkeleton() },
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) { comments ->
                val listState = rememberLazyListState()
                LoadMoreEffect(listState, viewModel.comments)
                val focused = viewModel.focusedId
                LaunchedEffect(comments.firstOrNull()?.id) { if (focused == null && focusCommentId == null) listState.animateScrollToItem(0) }
                LaunchedEffect(focused, comments.size) {
                    val index = comments.indexOfFirst { it.id == focused }
                    if (focused != null && index >= 0) listState.animateScrollToItem(index)
                }
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                    items(comments, key = { it.id }) { comment ->
                        CommentRow(
                            comment = comment,
                            highlighted = comment.id == focused,
                            onHighlightShown = viewModel::consumeFocus,
                            modifier = Modifier.animateItem(),
                            onAuthor = {
                                onDismiss()
                                host.openProfile(comment.author.username)
                            },
                            onLike = {
                                if (host.isGuest) {
                                    onDismiss()
                                    host.requireAuth()
                                } else {
                                    viewModel.toggleLike(comment)
                                }
                            },
                            onDelete = { viewModel.delete(comment) },
                            canDelete = comment.isMine || ownsContent
                        )
                    }
                    item(key = "more") { LoadingMoreFooter(viewModel.comments.isLoadingMore) }
                }
            }
            viewModel.error?.let {
                Text(
                    it.resolveMessage(context),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.statusError,
                    modifier = Modifier.padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.xs)
                )
            }
            HorizontalDivider(color = colors.borderSubtle)
            when {
                !commentsEnabled -> Text(
                    stringResource(R.string.people_comments_off),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary,
                    modifier = Modifier.padding(ZolieSpacing.lg)
                )
                host.isGuest -> Text(
                    stringResource(R.string.people_comments_guest),
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textLink,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            onDismiss()
                            host.requireAuth()
                        }
                        .padding(ZolieSpacing.lg)
                )
                else -> Row(
                    modifier = Modifier.padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ZolieTextField(
                        value = viewModel.draft,
                        onValueChange = { viewModel.draft = it },
                        placeholder = stringResource(R.string.comments_hint),
                        singleLine = false,
                        maxLines = 4,
                        enabled = !viewModel.isSending,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(ZolieSpacing.xs))
                    val ready = viewModel.draft.isNotBlank() && !viewModel.isSending
                    IconButton(onClick = viewModel::send, enabled = ready) {
                        Icon(
                            Icons.AutoMirrored.Rounded.Send,
                            contentDescription = stringResource(R.string.comments_send),
                            tint = if (ready) colors.brandPrimary else colors.textTertiary
                        )
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun CommentRow(
    comment: CommentDto,
    onAuthor: () -> Unit,
    onLike: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    canDelete: Boolean = comment.isMine,
    highlighted: Boolean = false,
    onHighlightShown: () -> Unit = {}
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val flash = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(highlighted) {
        if (!highlighted) return@LaunchedEffect
        flash.snapTo(0.9f)
        kotlinx.coroutines.delay(700)
        flash.animateTo(0f, androidx.compose.animation.core.tween(900))
        onHighlightShown()
    }
    val haptic = LocalHapticFeedback.current
    var menuOpen by remember { mutableStateOf(false) }
    Box {
    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }, containerColor = colors.surfaceDefault) {
        DropdownMenuItem(
            text = { Text(stringResource(R.string.people_delete), color = colors.statusError) },
            onClick = {
                menuOpen = false
                onDelete()
            }
        )
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.brandPrimaryContainer.copy(alpha = flash.value))
            .padding(start = if (comment.parentId != null) 40.dp else 0.dp)
            .then(
                if (canDelete) {
                    Modifier.combinedClickable(onClick = {}, onLongClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        menuOpen = true
                    })
                } else {
                    Modifier
                }
            )
            .padding(start = ZolieSpacing.lg, top = ZolieSpacing.sm, bottom = ZolieSpacing.sm)
    ) {
        Box(Modifier.clickable(onClick = onAuthor)) {
            UserAvatarCircle(comment.author.avatarUrl, comment.author.displayName, size = 36.dp)
        }
        Spacer(Modifier.width(ZolieSpacing.md))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    comment.author.displayName,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary,
                    maxLines = 1,
                    modifier = Modifier.weight(1f, fill = false).clickable(onClick = onAuthor)
                )
                if (comment.author.verified) VerifiedBadge(size = 13.dp)
                Text(
                    context.relativeTime(comment.createdAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textTertiary
                )
            }
            Spacer(Modifier.height(2.dp))
            RichCaption(comment.text, color = colors.textPrimary)
            if (comment.reviewStatus == CommentReviewStatusValues.PENDING_APPROVAL) {
                Text(
                    stringResource(R.string.people_comment_pending),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textTertiary
                )
            }
        }
        if (canDelete) {
            IconButton(onClick = onDelete) {
                Icon(
                    Icons.Outlined.DeleteOutline,
                    contentDescription = stringResource(R.string.people_a11y_delete_comment),
                    tint = colors.textTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            IconButton(onClick = onLike) {
                Icon(
                    if (comment.likedByMe) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = stringResource(R.string.a11y_like),
                    tint = if (comment.likedByMe) colors.brandAccent else colors.textTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
            if (comment.likeCount > 0) {
                Text(
                    compactCount(comment.likeCount.toLong()),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textTertiary
                )
            }
        }
    }
    }
}

@Composable
private fun CommentsSkeleton() {
    Column(Modifier.padding(ZolieSpacing.lg), verticalArrangement = Arrangement.spacedBy(ZolieSpacing.lg)) {
        repeat(5) {
            Row {
                Box(Modifier.size(36.dp).skeleton(CircleShape))
                Spacer(Modifier.width(ZolieSpacing.md))
                Column {
                    Box(Modifier.width(120.dp).height(13.dp).skeleton())
                    Spacer(Modifier.height(ZolieSpacing.sm))
                    Box(Modifier.width(220.dp).height(13.dp).skeleton())
                }
            }
        }
    }
}

object CommentFocusRules {
    const val MAX_PAGES = 5
    const val MAX_THREADS = 15

    fun threadsToSearch(comments: List<CommentDto>): List<CommentDto> =
        comments.filter { it.parentId == null && it.replyCount > 0 }.take(MAX_THREADS)

    /** Puts a thread's replies right after their parent, without duplicates. */
    fun insertReplies(comments: List<CommentDto>, parentId: String, replies: List<CommentDto>): List<CommentDto> {
        val index = comments.indexOfFirst { it.id == parentId }
        if (index < 0) return comments
        val ids = comments.map { it.id }.toSet()
        val fresh = replies.filter { it.id !in ids }
        return comments.take(index + 1) + fresh + comments.drop(index + 1)
    }

    /** Keeps what is already shown and adds what the focus search loaded, in the loaded order. */
    fun mergeLoaded(current: List<CommentDto>, loaded: List<CommentDto>): List<CommentDto> {
        val loadedIds = loaded.map { it.id }.toSet()
        return loaded + current.filter { it.id !in loadedIds }
    }
}
