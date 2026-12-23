package com.zolie.app.feature.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.PostDto
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class HomeViewModel(
    private val feedRepository: FeedRepository,
    private val isGuest: Boolean
) : ViewModel() {
    var posts by mutableStateOf<List<PostDto>>(emptyList())
        private set
    var nextCursor by mutableStateOf<String?>(null)
        private set
    var isInitialLoading by mutableStateOf(true)
        private set
    var isRefreshing by mutableStateOf(false)
        private set
    var isLoadingMore by mutableStateOf(false)
        private set
    var error by mutableStateOf<AppError?>(null)
        private set
    var loadMoreError by mutableStateOf<AppError?>(null)
        private set

    private var loadJob: Job? = null
    private var loadMoreJob: Job? = null

    init {
        load(refresh = false)
    }

    fun load(refresh: Boolean) {
        loadMoreJob?.cancel()
        loadMoreJob = null
        isLoadingMore = false
        loadJob?.cancel()
        if (refresh) isRefreshing = true else isInitialLoading = true
        error = null
        loadJob = viewModelScope.launch {
            when (val result = feedRepository.loadFeed(isGuest = isGuest)) {
                is ApiResult.Success -> {
                    posts = result.data.items.distinctBy { it.id }
                    nextCursor = result.data.nextCursor
                }
                is ApiResult.Failure -> error = result.error
            }
            isInitialLoading = false
            isRefreshing = false
        }
    }

    fun loadMore() {
        val cursor = nextCursor ?: return
        if (isLoadingMore || isRefreshing || loadJob?.isActive == true) return
        isLoadingMore = true
        loadMoreJob = viewModelScope.launch {
            when (val result = feedRepository.loadFeed(isGuest = isGuest, cursor = cursor)) {
                is ApiResult.Success -> {
                    posts = (posts + result.data.items).distinctBy { it.id }
                    nextCursor = result.data.nextCursor
                }
                is ApiResult.Failure -> loadMoreError = result.error
            }
            isLoadingMore = false
        }
    }

    fun consumeLoadMoreError() {
        loadMoreError = null
    }

    fun prependPost(post: PostDto) {
        if (posts.none { it.id == post.id }) {
            posts = listOf(post) + posts
        }
    }

    fun updatePost(postId: String, transform: (PostDto) -> PostDto) {
        posts = posts.map { if (it.id == postId) transform(it) else it }
    }

    fun removePost(postId: String) {
        posts = posts.filterNot { it.id == postId }
    }
}