package com.zolie.app.feature.places

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.api.PlacesApi
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.PlaceDetailDto
import com.zolie.app.core.network.dto.PlaceDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.SaveResponseDto
import com.zolie.app.core.network.safeApiCall
import com.zolie.app.core.ui.CursorPager
import com.zolie.app.core.ui.OptimisticToggles
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.dataOrNull
import com.zolie.app.feature.feed.FeedChange
import com.zolie.app.feature.feed.FeedMessage
import com.zolie.app.feature.feed.FeedSync
import com.zolie.app.feature.feed.PostActions
import com.zolie.app.feature.home.FeedRepository
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json

class PlacesRepository(private val api: PlacesApi, private val json: Json) {
    suspend fun get(id: String): ApiResult<PlaceDetailDto> = safeApiCall(json) { api.getPlace(id) }

    suspend fun posts(id: String, cursor: String?): ApiResult<CursorPageDto<PostDto>> =
        safeApiCall(json) { api.listPosts(id, cursor, 20) }

    suspend fun setSaved(id: String, saved: Boolean): ApiResult<SaveResponseDto> =
        safeApiCall(json) { if (saved) api.savePlace(id) else api.unsavePlace(id) }

    /** A blank query lists popular places. */
    suspend fun search(query: String): ApiResult<List<PlaceDto>> =
        safeApiCall(json) { if (query.isBlank()) api.listPopular() else api.search(query.trim()) }
}

fun PlaceDetailDto.withSaved(saved: Boolean): PlaceDetailDto =
    if (savedByMe == saved) this
    else copy(savedByMe = saved, saveCount = (saveCount + if (saved) 1 else -1).coerceAtLeast(0))

class PlaceViewModel(
    private val placeId: String,
    private val repository: PlacesRepository,
    feedRepository: FeedRepository,
    private val sync: FeedSync = FeedSync.shared
) : ViewModel() {
    var state by mutableStateOf<UiState<PlaceDetailDto>>(UiState.Loading)
        private set
    val pager = CursorPager<PostDto, String>(viewModelScope, key = PostDto::id) { cursor -> repository.posts(placeId, cursor) }
    val actions = PostActions(
        repository = feedRepository,
        sync = sync,
        find = { id -> pager.items.firstOrNull { it.id == id } },
        onChange = { change ->
            when (change) {
                is FeedChange.Updated -> if (pager.items.any { it.id == change.postId }) pager.replace(change.postId, change.transform)
                is FeedChange.Removed -> if (pager.items.any { it.id == change.postId }) pager.remove(change.postId)
                else -> Unit
            }
        }
    )
    private val toggles = OptimisticToggles<String>(sync.scope)

    init {
        load()
        pager.refresh()
    }

    fun load() {
        if (state !is UiState.Content) state = UiState.Loading
        viewModelScope.launch {
            when (val result = repository.get(placeId)) {
                is ApiResult.Success -> state = UiState.Content(result.data)
                is ApiResult.Failure ->
                    if (state is UiState.Content) sync.show(FeedMessage.Error(result.error))
                    else state = UiState.Error(result.error)
            }
        }
    }

    fun toggleSave() {
        val saved = state.dataOrNull()?.savedByMe ?: return
        toggles.toggle(
            key = "save",
            current = saved,
            optimistic = !saved,
            apply = { value -> state.dataOrNull()?.let { state = UiState.Content(it.withSaved(value)) } },
            request = { repository.setSaved(placeId, !saved) },
            onError = { sync.show(FeedMessage.Error(it)) }
        )
    }

    override fun onCleared() = actions.dispose()
}
