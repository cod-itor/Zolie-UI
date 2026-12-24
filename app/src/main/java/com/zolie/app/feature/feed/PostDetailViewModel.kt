package com.zolie.app.feature.feed

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.dataOrNull
import com.zolie.app.feature.home.FeedRepository
import kotlinx.coroutines.launch

class PostDetailViewModel(
    private val postId: String,
    initial: PostDto?,
    private val repository: FeedRepository,
    isGuest: Boolean,
    realtime: FeedRealtime = FeedRealtime.None,
    sync: FeedSync = FeedSync.shared,
    watchSet: PostWatchSet = PostWatchSet.shared
) : ViewModel() {
    var state by mutableStateOf<UiState<PostDto>>(if (initial != null) UiState.Content(initial) else UiState.Loading)
        private set
    var removed by mutableStateOf(false)
        private set
    var likers by mutableStateOf<List<UserSummaryDto>>(emptyList())
        private set
    var moreFromAuthor by mutableStateOf<List<PostDto>>(emptyList())
        private set
    private var extrasLoaded = false

    val actions = PostActions(
        repository = repository,
        sync = sync,
        find = { id -> state.dataOrNull()?.takeIf { it.id == id } },
        onChange = ::onPostChange
    )
    private val watcher = PostWatcher(viewModelScope, realtime, watchSet)

    init {
        load()
        if (!isGuest) {
            watcher.watch(listOf(postId))
            viewModelScope.launch { realtime.events.collect(actions::onRealtime) }
        }
    }

    fun load() {
        if (state !is UiState.Content) state = UiState.Loading
        viewModelScope.launch {
            when (val result = repository.getPost(postId)) {
                is ApiResult.Success -> {
                    state = UiState.Content(result.data)
                    loadExtras(result.data)
                }
                is ApiResult.Failure ->
                    if (state is UiState.Content) actions.show(FeedMessage.Error(result.error))
                    else state = UiState.Error(result.error)
            }
        }
    }

    private fun loadExtras(post: PostDto) {
        if (extrasLoaded) return
        extrasLoaded = true
        if (post.likeCount > 0 && !post.hideLikeCount) {
            viewModelScope.launch {
                (repository.listReactions(postId, null, null) as? ApiResult.Success)?.let { result ->
                    likers = PostDetailRules.likers(result.data.items.map { it.user }, post.author.id)
                }
            }
        }
        viewModelScope.launch {
            (repository.listUserPosts(post.author.id) as? ApiResult.Success)?.let { result ->
                moreFromAuthor = PostDetailRules.moreFrom(result.data.items, postId)
            }
        }
    }

    private fun onPostChange(change: FeedChange) {
        when (change) {
            is FeedChange.Updated -> if (change.postId == postId) {
                state.dataOrNull()?.let { state = UiState.Content(change.transform(it)) }
            }
            is FeedChange.Removed -> if (change.postId == postId) removed = true
            else -> Unit
        }
    }

    override fun onCleared() {
        actions.dispose()
        watcher.clear()
    }
}

object PostDetailRules {
    const val MORE_FROM_MAX = 9
    const val FEW_COMMENTS = 5
    const val TOP_BAR_AUTHOR_AFTER_PX = 160

    /** Up to three people for "Liked by", without the post's own author. */
    fun likers(people: List<UserSummaryDto>, authorId: String): List<UserSummaryDto> =
        people.filter { it.id != authorId }.distinctBy { it.id }.take(3)

    fun moreFrom(posts: List<PostDto>, currentId: String): List<PostDto> =
        posts.filter { it.id != currentId }.take(MORE_FROM_MAX)

    /** "More from" fills the end of the screen only when the comments do not. */
    fun showsMoreFrom(commentCount: Int, posts: List<PostDto>): Boolean = posts.isNotEmpty() && commentCount < FEW_COMMENTS

    fun othersCount(likeCount: Int, shown: Int): Int = (likeCount - shown.coerceAtMost(1)).coerceAtLeast(0)
}
