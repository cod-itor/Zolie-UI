package com.zolie.app.core.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.CursorPageDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class CursorPager<T, K>(
    private val scope: CoroutineScope,
    private val key: (T) -> K,
    private val load: suspend (cursor: String?) -> ApiResult<CursorPageDto<T>>
) {
    var items by mutableStateOf<List<T>>(emptyList())
        private set
    var state by mutableStateOf<UiState<List<T>>>(UiState.Loading)
        private set
    var isRefreshing by mutableStateOf(false)
        private set
    var isLoadingMore by mutableStateOf(false)
        private set
    var loadMoreError by mutableStateOf<AppError?>(null)
        private set
    var refreshFailed by mutableStateOf(false)
        private set
    val endReached: Boolean get() = nextCursor == null && loadedOnce

    private var nextCursor: String? = null
    private var loadedOnce = false
    private var refreshJob: Job? = null
    private var moreJob: Job? = null

    fun refresh(showLoading: Boolean = items.isEmpty()) {
        moreJob?.cancel()
        isLoadingMore = false
        refreshJob?.cancel()
        if (showLoading) state = UiState.Loading else isRefreshing = true
        refreshJob = scope.launch {
            when (val result = load(null)) {
                is ApiResult.Success -> {
                    refreshFailed = false
                    loadedOnce = true
                    nextCursor = result.data.nextCursor
                    publishItems(result.data.items.distinctBy(key))
                }
                is ApiResult.Failure -> {
                    refreshFailed = true
                    if (items.isEmpty()) state = UiState.Error(result.error) else loadMoreError = result.error
                }
            }
            isRefreshing = false
        }
    }

    fun loadMore() {
        val cursor = nextCursor ?: return
        if (isLoadingMore || refreshJob?.isActive == true) return
        isLoadingMore = true
        loadMoreError = null
        moreJob = scope.launch {
            when (val result = load(cursor)) {
                is ApiResult.Success -> {
                    nextCursor = result.data.nextCursor
                    publishItems((items + result.data.items).distinctBy(key))
                }
                is ApiResult.Failure -> loadMoreError = result.error
            }
            isLoadingMore = false
        }
    }

    fun update(transform: (List<T>) -> List<T>) {
        publishItems(transform(items).distinctBy(key))
    }

    fun replace(id: K, transform: (T) -> T) {
        update { list -> list.map { if (key(it) == id) transform(it) else it } }
    }

    fun remove(id: K) {
        update { list -> list.filterNot { key(it) == id } }
    }

    fun prepend(item: T) {
        update { list -> listOf(item) + list }
    }

    fun consumeLoadMoreError() {
        loadMoreError = null
    }

    private fun publishItems(list: List<T>) {
        items = list
        state = list.toUiState()
    }
}
