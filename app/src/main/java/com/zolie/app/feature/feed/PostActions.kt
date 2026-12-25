package com.zolie.app.feature.feed

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.zolie.app.R
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.CommentPreviewDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.UpdatePostRequestDto
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.core.ui.OptimisticToggles
import com.zolie.app.feature.home.FeedRepository
import kotlinx.coroutines.launch

/** Everything a person can do to a post, shared by Home, post detail and place pages. */
class PostActions(
    private val repository: FeedRepository,
    private val sync: FeedSync,
    private val find: (String) -> PostDto?,
    private val onChange: (FeedChange) -> Unit
) {
    private val toggles = OptimisticToggles<String>(sync.scope)

    var hiddenIds by mutableStateOf<Set<String>>(emptySet())
        private set

    private val unregister = sync.register { change ->
        if (change is FeedChange.Hidden) {
            hiddenIds = if (change.hidden) hiddenIds + change.postId else hiddenIds - change.postId
        }
        onChange(change)
    }

    fun dispose() = unregister()

    fun show(message: FeedMessage) {
        sync.show(message)
    }

    private fun update(id: String, transform: (PostDto) -> PostDto) = sync.publish(FeedChange.Updated(id, transform))

    /** `emoji = null` is the quick tap: like, or take the current reaction back. */
    fun react(postId: String, emoji: String? = null) {
        val post = find(postId) ?: return
        val current = post.myReaction ?: if (post.likedByMe) DEFAULT_REACTION else null
        val next = when {
            emoji == null -> if (current == null) DEFAULT_REACTION else null
            emoji == current -> null
            else -> emoji
        }
        val topBefore = post.topReactions
        toggles.toggle(
            key = reactKey(postId),
            current = current,
            optimistic = next,
            apply = { reaction ->
                update(postId) {
                    val changed = it.withReaction(reaction)
                    if (reaction == current) changed.copy(topReactions = topBefore) else changed
                }
            },
            request = {
                val result = if (next == null) repository.unlikePost(postId) else repository.reactToPost(postId, next)
                if (result is ApiResult.Success) update(postId) { it.withLikeResponse(result.data) }
                result
            },
            onError = { show(FeedMessage.Error(it)) }
        )
    }

    fun toggleSave(postId: String) {
        val post = find(postId) ?: return
        val saved = post.savedByMe
        toggles.toggle(
            key = "save:$postId",
            current = saved,
            optimistic = !saved,
            apply = { value -> update(postId) { it.copy(savedByMe = value) } },
            request = {
                val result = repository.toggleSave(postId, currentlySaved = saved)
                if (result is ApiResult.Success) {
                    update(postId) { it.copy(savedByMe = result.data.saved) }
                    show(FeedMessage.Text(if (result.data.saved) R.string.post_saved_toast else R.string.post_unsaved_toast))
                }
                result
            },
            onError = { show(FeedMessage.Error(it)) }
        )
    }

    fun setHidden(postId: String, hidden: Boolean) {
        toggles.toggle(
            key = "hide:$postId",
            current = !hidden,
            optimistic = hidden,
            apply = { sync.publish(FeedChange.Hidden(postId, it)) },
            request = { repository.setHidden(postId, hidden) },
            onError = { show(FeedMessage.Error(it)) }
        )
    }

    fun recordShare(postId: String) {
        val post = find(postId) ?: return
        val count = post.shareCount
        toggles.toggle(
            key = "share:$postId",
            current = count,
            optimistic = count + 1,
            apply = { value -> update(postId) { it.copy(shareCount = value) } },
            request = {
                val result = repository.sharePost(postId)
                if (result is ApiResult.Success) update(postId) { it.copy(shareCount = result.data.shareCount) }
                result
            },
            onError = { show(FeedMessage.Error(it)) }
        )
    }

    fun vote(postId: String, optionId: String) {
        val poll = find(postId)?.poll ?: return
        if (!poll.canVote(optionId)) return
        toggles.toggle(
            key = "vote:$postId",
            current = poll,
            optimistic = poll.withVote(optionId),
            apply = { value -> update(postId) { it.copy(poll = value) } },
            request = {
                val result = repository.votePoll(postId, optionId)
                if (result is ApiResult.Success) update(postId) { it.copy(poll = result.data) }
                result
            },
            onError = { error ->
                if (error.hasCode("POLL_ENDED")) update(postId) { it.copy(poll = it.poll?.copy(ended = true)) }
                show(FeedMessage.Error(error))
            }
        )
    }

    fun togglePin(postId: String) {
        val pinned = find(postId)?.isPinned ?: return
        toggles.toggle(
            key = "pin:$postId",
            current = pinned,
            optimistic = !pinned,
            apply = { value -> update(postId) { it.copy(isPinned = value) } },
            request = {
                val result = repository.updatePost(postId, UpdatePostRequestDto(pinned = !pinned))
                if (result is ApiResult.Success) {
                    show(FeedMessage.Text(if (pinned) R.string.feed_unpinned_toast else R.string.feed_pinned_toast))
                }
                result
            },
            onError = { show(FeedMessage.Error(it)) }
        )
    }

    fun edit(postId: String, request: UpdatePostRequestDto, onResult: (Boolean) -> Unit) {
        sync.scope.launch {
            when (val result = repository.updatePost(postId, request)) {
                is ApiResult.Success -> {
                    update(postId) { result.data }
                    show(FeedMessage.Text(R.string.feed_post_updated))
                    onResult(true)
                }
                is ApiResult.Failure -> {
                    show(FeedMessage.Error(result.error))
                    onResult(false)
                }
            }
        }
    }

    fun delete(postId: String) {
        if (toggles.isBusy("delete:$postId")) return
        toggles.toggle(
            key = "delete:$postId",
            current = Unit,
            optimistic = Unit,
            apply = {},
            request = {
                val result = repository.deletePost(postId)
                if (result is ApiResult.Success) {
                    sync.publish(FeedChange.Removed(postId))
                    show(FeedMessage.Text(R.string.post_deleted_toast))
                }
                result
            },
            onError = { show(FeedMessage.Error(it)) }
        )
    }

    /** A one-tap comment such as an emoji from the quick reply bar. One at a time per post. */
    fun quickComment(postId: String, text: String) {
        val key = "comment:$postId"
        if (!quickComments.add(key)) return
        sync.scope.launch {
            when (val result = repository.addReply(postId, text, null)) {
                is ApiResult.Success -> {
                    val comment = result.data
                    update(postId) {
                        it.copy(
                            commentCount = it.commentCount + 1,
                            topComment = it.topComment ?: CommentPreviewDto(comment.id, comment.author, comment.text, comment.likeCount, comment.createdAt)
                        )
                    }
                    show(FeedMessage.Text(R.string.home_style_comment_sent))
                }
                is ApiResult.Failure -> show(FeedMessage.Error(result.error))
            }
            quickComments.remove(key)
        }
    }

    private val quickComments = mutableSetOf<String>()

    fun changeCommentCount(postId: String, delta: Int) {
        update(postId) { it.copy(commentCount = (it.commentCount + delta).coerceAtLeast(0)) }
    }

    fun onRealtime(event: RealtimeEvent) {
        when (event) {
            is RealtimeEvent.Stats -> if (event.targetType == "post") {
                val reacting = toggles.isBusy(reactKey(event.id))
                onChange(FeedChange.Updated(event.id) { it.withLiveStats(event, reacting) })
            }
            is RealtimeEvent.PollUpdated -> if (!toggles.isBusy("vote:${event.postId}")) {
                onChange(FeedChange.Updated(event.postId) { it.copy(poll = it.poll?.withLiveResults(event)) })
            }
            is RealtimeEvent.PostRemoved -> onChange(FeedChange.Removed(event.postId))
            else -> Unit
        }
    }

    private fun reactKey(postId: String) = "react:$postId"
}
