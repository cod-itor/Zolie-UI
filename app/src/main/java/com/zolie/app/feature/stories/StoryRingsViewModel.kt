package com.zolie.app.feature.stories

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.StoryRingDto
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.dataOrNull
import com.zolie.app.core.ui.toUiState
import com.zolie.app.feature.feed.FeedChange
import com.zolie.app.feature.feed.FeedMessage
import com.zolie.app.feature.feed.FeedRealtime
import com.zolie.app.feature.feed.FeedSync
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class StoryRingsViewModel(
    private val repository: StoriesRepository,
    private val myId: String?,
    realtime: FeedRealtime = FeedRealtime.None,
    private val sync: FeedSync = FeedSync.shared
) : ViewModel() {
    var state by mutableStateOf<UiState<List<StoryRingDto>>>(UiState.Loading)
        private set
    private var job: Job? = null
    private val unregister = sync.register { change ->
        when (change) {
            is FeedChange.StoriesChanged -> load()
            is FeedChange.StorySeen -> state.dataOrNull()?.let { rings ->
                state = UiState.Content(
                    rings.map { if (it.user.id == change.userId) it.copy(hasUnseen = change.hasUnseen) else it }
                )
            }
            else -> Unit
        }
    }

    init {
        load()
        viewModelScope.launch {
            realtime.events.collect { event ->
                if (event is RealtimeEvent.NewStory || event is RealtimeEvent.StoryRemoved) load()
            }
        }
    }

    fun load() {
        job?.cancel()
        job = viewModelScope.launch {
            when (val result = repository.rings()) {
                is ApiResult.Success -> state = sortRings(result.data, myId).toUiState()
                is ApiResult.Failure ->
                    if (state is UiState.Content || state is UiState.Empty) sync.show(FeedMessage.Error(result.error))
                    else state = UiState.Error(result.error)
            }
        }
    }

    override fun onCleared() = unregister()
}
