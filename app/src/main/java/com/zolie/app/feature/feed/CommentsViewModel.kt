package com.zolie.app.feature.feed

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zolie.app.R
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.CommentDto
import com.zolie.app.core.network.dto.CommentSortValues
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.core.ui.CursorPager
import com.zolie.app.core.ui.OptimisticToggles
import com.zolie.app.feature.home.FeedRepository
import com.zolie.app.feature.people.CommentFocusRules
import java.util.UUID
import kotlinx.coroutines.launch

data class ReplyThread(
    val items: List<CommentDto> = emptyList(),
    val nextCursor: String? = null,
    val loaded: Boolean = false,
    val loading: Boolean = false,
    val error: AppError? = null
)

val CommentDto.isSending: Boolean get() = id.startsWith(PENDING_PREFIX)
private const val PENDING_PREFIX = "pending-"

class CommentsViewModel(
    private val postId: String,
    private val me: MeDto?,
    private val ownsPost: Boolean,
    private val repository: FeedRepository,
    realtime: FeedRealtime = FeedRealtime.None,
    private val sync: FeedSync = FeedSync.shared
) : ViewModel() {
    var sort by mutableStateOf(CommentSortValues.NEWEST)
        private set
    val pager = CursorPager<CommentDto, String>(viewModelScope, key = CommentDto::id) { cursor ->
        repository.listCommentsPage(postId, sort, cursor)
    }
    val hiddenPager = CursorPager<CommentDto, String>(viewModelScope, key = CommentDto::id) { cursor ->
        repository.listHiddenComments(postId, cursor)
    }
    private val _threads = mutableStateMapOf<String, ReplyThread>()
    val threads: Map<String, ReplyThread> get() = _threads

    var draft by mutableStateOf("")
        private set
    var replyTo by mutableStateOf<CommentDto?>(null)
        private set
    var editing by mutableStateOf<CommentDto?>(null)
        private set
    var isSavingEdit by mutableStateOf(false)
        private set

    private val toggles = OptimisticToggles<String>(sync.scope)
    private val sentIds = mutableSetOf<String>()
    private var sending = 0
    private val heldEvents = mutableListOf<RealtimeEvent.NewComment>()

    init {
        pager.refresh()
        if (ownsPost) hiddenPager.refresh()
        viewModelScope.launch { realtime.events.collect(::onRealtime) }
    }

    var focusedId by mutableStateOf<String?>(null)
        private set
    private var focusRequested: String? = null

    /** Finds a comment from a notification, opening its thread if it is a reply, and marks it for a scroll and a highlight. */
    fun focus(commentId: String) {
        if (focusRequested == commentId) return
        focusRequested = commentId
        viewModelScope.launch {
            val found = mutableListOf<CommentDto>()
            var cursor: String? = null
            var pages = 0
            while (pages < CommentFocusRules.MAX_PAGES) {
                val page = repository.listCommentsPage(postId, sort, cursor) as? ApiResult.Success ?: break
                found += page.data.items
                pages++
                if (found.any { it.id == commentId }) break
                cursor = page.data.nextCursor ?: break
            }
            val loaded = found.distinctBy { it.id }
            if (loaded.isNotEmpty()) pager.update { current -> CommentFocusRules.mergeLoaded(current, loaded) }
            if (loaded.any { it.id == commentId }) {
                focusedId = commentId
                return@launch
            }
            for (parent in CommentFocusRules.threadsToSearch(loaded)) {
                val page = (repository.listReplies(parent.id, null) as? ApiResult.Success)?.data ?: continue
                if (page.items.any { it.id == commentId }) {
                    _threads[parent.id] = ReplyThread(items = page.items, nextCursor = page.nextCursor, loaded = true)
                    focusedId = commentId
                    return@launch
                }
            }
        }
    }

    fun consumeFocus() {
        focusedId = null
    }

    /** The top-level comment whose row holds [commentId], itself or its thread's parent. */
    fun rowFor(commentId: String): String? =
        pager.items.firstOrNull { it.id == commentId }?.id
            ?: _threads.entries.firstOrNull { (_, thread) -> thread.items.any { it.id == commentId } }?.key

    fun changeSort(next: String) {
        if (next == sort) return
        sort = next
        _threads.clear()
        pager.refresh(showLoading = true)
    }

    fun onDraftChange(value: String) {
        draft = value.take(MAX_COMMENT)
    }

    fun startReply(comment: CommentDto) {
        editing = null
        replyTo = pager.items.firstOrNull { it.id == (comment.parentId ?: comment.id) } ?: comment
        draft = if (comment.parentId != null) "@${comment.author.username} " else ""
    }

    fun startEdit(comment: CommentDto) {
        replyTo = null
        editing = comment
        draft = comment.text
    }

    fun cancelMode() {
        replyTo = null
        editing = null
        draft = ""
    }

    fun submit() {
        val text = draft.trim()
        if (text.isEmpty() || me == null) return
        val target = editing
        if (target != null) saveEdit(target, text) else send(text)
    }

    private fun saveEdit(comment: CommentDto, text: String) {
        if (isSavingEdit) return
        if (text == comment.text) {
            cancelMode()
            return
        }
        isSavingEdit = true
        sync.scope.launch {
            when (val result = repository.editComment(comment.id, text)) {
                is ApiResult.Success -> {
                    replaceComment(comment) { result.data.copy(replyCount = it.replyCount) }
                    if (editing?.id == comment.id) cancelMode()
                }
                is ApiResult.Failure -> show(FeedMessage.Error(result.error))
            }
            isSavingEdit = false
        }
    }

    private fun send(text: String) {
        val author = me ?: return
        val parent = replyTo
        val pending = CommentDto(
            id = PENDING_PREFIX + UUID.randomUUID(),
            author = UserSummaryDto(author.id, author.username, author.displayName, author.avatarUrl),
            text = text,
            parentId = parent?.id,
            isMine = true,
            isAuthor = ownsPost,
            createdAt = isoUtc(System.currentTimeMillis())
        )
        draft = ""
        replyTo = null
        sending++
        changeCount(1)
        if (parent == null) {
            pager.prepend(pending)
        } else {
            updateThread(parent.id) { it.copy(items = it.items + pending) }
            bumpReplies(parent.id, 1)
            loadReplies(parent.id)
        }
        sync.scope.launch {
            val result = repository.addReply(postId, text, parent?.id)
            sending--
            when (result) {
                is ApiResult.Success -> {
                    sentIds += result.data.id
                    swapPending(parent?.id, pending.id, result.data)
                }
                is ApiResult.Failure -> {
                    swapPending(parent?.id, pending.id, null)
                    if (parent != null) bumpReplies(parent.id, -1)
                    changeCount(-1)
                    if (draft.isBlank() && editing == null) {
                        draft = text
                        replyTo = parent
                    }
                    show(FeedMessage.Error(result.error))
                }
            }
            if (sending == 0) {
                val held = heldEvents.toList()
                heldEvents.clear()
                held.forEach(::onRealtime)
            }
        }
    }

    private fun swapPending(parentId: String?, pendingId: String, saved: CommentDto?) {
        fun swap(list: List<CommentDto>): List<CommentDto> =
            if (saved == null || list.any { it.id == saved.id }) list.filterNot { it.id == pendingId }
            else list.map { if (it.id == pendingId) saved else it }
        if (parentId == null) pager.update(::swap) else updateThread(parentId) { it.copy(items = swap(it.items)) }
    }

    fun loadReplies(commentId: String) {
        val thread = _threads[commentId] ?: ReplyThread()
        if (thread.loading || (thread.loaded && thread.nextCursor == null)) return
        _threads[commentId] = thread.copy(loading = true, error = null)
        viewModelScope.launch {
            when (val result = repository.listReplies(commentId, thread.nextCursor)) {
                is ApiResult.Success -> updateThread(commentId) { current ->
                    val (pending, known) = current.items.partition { it.isSending }
                    val mine = known.filter { it.id in sentIds }
                    val fetched = known.filterNot { it.id in sentIds } + result.data.items
                    current.copy(
                        items = (fetched + mine + pending).distinctBy { it.id },
                        nextCursor = result.data.nextCursor,
                        loaded = true,
                        loading = false
                    )
                }
                is ApiResult.Failure -> updateThread(commentId) { it.copy(loading = false, error = result.error) }
            }
        }
    }

    fun collapseReplies(commentId: String) {
        if (_threads[commentId]?.items?.any { it.isSending } != true) _threads.remove(commentId)
    }

    fun toggleLike(comment: CommentDto) {
        if (comment.isSending) return
        val liked = comment.likedByMe
        toggles.toggle(
            key = "like:${comment.id}",
            current = liked,
            optimistic = !liked,
            apply = { value -> replaceComment(comment) { it.withLike(value) } },
            request = {
                val result = repository.setCommentLiked(comment.id, !liked)
                if (result is ApiResult.Success) {
                    replaceComment(comment) { it.copy(likedByMe = result.data.liked, likeCount = result.data.likeCount) }
                }
                result
            },
            onError = { show(FeedMessage.Error(it)) }
        )
    }

    fun delete(comment: CommentDto) {
        val parentId = comment.parentId
        val removed = comment.removedByDelete
        val siblings = if (parentId == null) pager.items else _threads[parentId]?.items.orEmpty()
        val index = siblings.indexOfFirst { it.id == comment.id }
        fun restore(rest: List<CommentDto>) = rest.toMutableList().apply { add(index.coerceIn(0, size), comment) }
        toggles.toggle(
            key = "delete:${comment.id}",
            current = false,
            optimistic = true,
            apply = { gone ->
                if (parentId != null) {
                    updateThread(parentId) { thread ->
                        val rest = thread.items.filterNot { it.id == comment.id }
                        thread.copy(items = if (gone) rest else restore(rest))
                    }
                    bumpReplies(parentId, if (gone) -1 else 1)
                } else {
                    pager.update { list ->
                        val rest = list.filterNot { it.id == comment.id }
                        if (gone) rest else restore(rest)
                    }
                }
                changeCount(if (gone) -removed else removed)
            },
            request = { repository.deleteComment(comment.id) },
            onError = { show(FeedMessage.Error(it)) }
        )
    }

    fun togglePin(comment: CommentDto) {
        val before = pager.items.firstOrNull { it.isPinned }?.id
        val next = if (comment.isPinned) null else comment.id
        val index = pager.items.indexOfFirst { it.id == comment.id }
        toggles.toggle(
            key = "pin",
            current = before,
            optimistic = next,
            apply = { pinnedId ->
                pager.update { list ->
                    val marked = list.map { it.copy(isPinned = it.id == pinnedId) }
                    val placed = if (pinnedId == before && index >= 0) {
                        val (moved, rest) = marked.partition { it.id == comment.id }
                        rest.toMutableList().apply { addAll(index.coerceAtMost(size), moved) }
                    } else marked
                    placed.sortedByDescending { it.isPinned }
                }
            },
            request = {
                if (next == null) repository.unpinComment(postId) else repository.pinComment(postId, comment.id)
            },
            onError = { show(FeedMessage.Error(it)) }
        )
    }

    fun approve(comment: CommentDto) {
        if (toggles.isBusy("approve:${comment.id}")) return
        toggles.toggle(
            key = "approve:${comment.id}",
            current = Unit,
            optimistic = Unit,
            apply = {},
            request = {
                val result = repository.approveComment(comment.id)
                if (result is ApiResult.Success) {
                    hiddenPager.remove(comment.id)
                    if (comment.parentId == null) {
                        pager.prepend(result.data)
                    } else {
                        bumpReplies(comment.parentId, 1)
                        reloadThread(comment.parentId)
                    }
                    changeCount(1)
                    show(FeedMessage.Text(R.string.feed_comment_approved))
                }
                result
            },
            onError = { show(FeedMessage.Error(it)) }
        )
    }

    fun deleteHidden(comment: CommentDto) {
        toggles.toggle(
            key = "delete:${comment.id}",
            current = false,
            optimistic = true,
            apply = { gone -> if (gone) hiddenPager.remove(comment.id) else hiddenPager.prepend(comment) },
            request = { repository.deleteComment(comment.id) },
            onError = { show(FeedMessage.Error(it)) }
        )
    }

    private fun onRealtime(event: RealtimeEvent) {
        if (event !is RealtimeEvent.NewComment || event.targetType != "post" || event.id != postId) return
        if (sending > 0) {
            // It may be my own comment, whose id is not known until the server answers.
            heldEvents += event
            return
        }
        if (event.commentId in sentIds) return
        val parentId = event.parentId
        if (parentId != null) {
            if (_threads[parentId]?.items?.any { it.id == event.commentId } == true) return
            bumpReplies(parentId, 1)
            if (_threads[parentId]?.loaded == true) reloadThread(parentId)
            return
        }
        if (pager.items.any { it.id == event.commentId }) return
        viewModelScope.launch {
            when (val result = repository.listCommentsPage(postId, CommentSortValues.NEWEST, null)) {
                is ApiResult.Success -> result.data.items.firstOrNull { it.id == event.commentId }?.let { arrived ->
                    pager.update { list ->
                        if (list.any { it.id == arrived.id }) list
                        else list.filter { it.isPinned } + arrived + list.filterNot { it.isPinned }
                    }
                }
                is ApiResult.Failure -> show(FeedMessage.Error(result.error))
            }
        }
    }

    private fun reloadThread(commentId: String) {
        _threads[commentId]?.let { _threads[commentId] = it.copy(loaded = false, nextCursor = null) }
        loadReplies(commentId)
    }

    private fun replaceComment(comment: CommentDto, transform: (CommentDto) -> CommentDto) {
        val parentId = comment.parentId
        if (parentId == null) {
            pager.replace(comment.id, transform)
        } else {
            updateThread(parentId) { thread ->
                thread.copy(items = thread.items.map { if (it.id == comment.id) transform(it) else it })
            }
        }
    }

    private fun updateThread(commentId: String, transform: (ReplyThread) -> ReplyThread) {
        _threads[commentId] = transform(_threads[commentId] ?: ReplyThread())
    }

    private fun bumpReplies(commentId: String, delta: Int) {
        pager.replace(commentId) { it.copy(replyCount = (it.replyCount + delta).coerceAtLeast(0)) }
    }

    private fun changeCount(delta: Int) {
        sync.publish(FeedChange.Updated(postId) { it.copy(commentCount = (it.commentCount + delta).coerceAtLeast(0)) })
    }

    private fun show(message: FeedMessage) {
        sync.show(message)
    }
}
