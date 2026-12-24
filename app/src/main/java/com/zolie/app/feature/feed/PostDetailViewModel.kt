package com.zolie.app.feature.feed

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.PostDto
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
                is ApiResult.Success -> state = UiState.Content(result.data)
                is ApiResult.Failure ->
                    if (state is UiState.Content) actions.show(FeedMessage.Error(result.error))
                    else state = UiState.Error(result.error)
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
