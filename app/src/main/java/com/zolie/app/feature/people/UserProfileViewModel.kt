package com.zolie.app.feature.people

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.zolie.app.R
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.FollowStatusValues
import com.zolie.app.core.network.dto.MuteStateDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.ProfileDto
import com.zolie.app.core.network.dto.ReelDto
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.core.ui.CursorPager
import com.zolie.app.core.ui.OptimisticToggles
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.callingName
import com.zolie.app.core.ui.dataOrNull
import com.zolie.app.feature.feed.FeedChange
import com.zolie.app.feature.feed.FeedSync
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch

class UserProfileViewModel(
    private val username: String,
    private val people: PeopleRepository,
    private val content: ProfileContentRepository,
    private val follows: FollowStore,
    events: Flow<RealtimeEvent>
) : PeopleViewModel() {
    var state by mutableStateOf<UiState<ProfileDto>>(UiState.Loading)
        private set
    var isRefreshing by mutableStateOf(false)
        private set

    val posts = CursorPager<PostDto, String>(viewModelScope, { it.id }) { content.posts(profileId(), it) }
    val clips = CursorPager<ReelDto, String>(viewModelScope, { it.id }) { content.clips(profileId(), it) }

    private val toggles = OptimisticToggles<String>(viewModelScope)
    private var loadJob: Job? = null
    private val stopSync = posts.followFeedSync { state.dataOrNull()?.id }

    override fun onCleared() {
        stopSync()
        super.onCleared()
    }

    init {
        load()
        viewModelScope.launch {
            events.filterIsInstance<RealtimeEvent.Presence>().collect { event ->
                if (event.userId == state.dataOrNull()?.id) update { it.copy(isOnline = event.online) }
            }
        }
    }

    fun load() {
        loadJob?.cancel()
        if (state.dataOrNull() == null) state = UiState.Loading else isRefreshing = true
        loadJob = viewModelScope.launch {
            when (val result = people.profile(username)) {
                is ApiResult.Success -> {
                    val profile = result.data
                    follows.absorb(profile.id, profile.followStatus)
                    state = UiState.Content(profile)
                    if (profile.canView && !profile.isBlockedByMe) {
                        posts.refresh()
                        clips.refresh()
                    }
                }
                is ApiResult.Failure ->
                    if (state.dataOrNull() == null) state = UiState.Error(result.error) else showError(result.error)
            }
            isRefreshing = false
        }
    }

    /** A private account opens up as soon as the request is accepted. */
    fun onFollowStatus(status: String) {
        val profile = state.dataOrNull() ?: return
        if (status == FollowStatusValues.FOLLOWING && !profile.canView && loadJob?.isActive != true) load()
    }

    fun toggleCloseFriend() {
        val profile = state.dataOrNull() ?: return
        val next = !profile.isCloseFriend
        toggles.toggle(
            key = "close", current = profile.isCloseFriend, optimistic = next,
            apply = { value -> update { it.copy(isCloseFriend = value) } },
            request = { people.setCloseFriend(profile.id, next).alsoSuccess {
                showText(
                    if (next) R.string.people_close_added else R.string.people_close_removed, callingName(profile.displayName)
                )
            } },
            onError = ::showError
        )
    }

    fun toggleRestricted() {
        val profile = state.dataOrNull() ?: return
        val current = profile.isRestrictedByMe == true
        toggles.toggle(
            key = "restrict", current = current, optimistic = !current,
            apply = { value -> update { it.copy(isRestrictedByMe = value) } },
            request = { people.setRestricted(profile.id, !current).alsoSuccess {
                showText(
                    if (current) R.string.people_unrestricted_done else R.string.people_restricted_done,
                    callingName(profile.displayName)
                )
            } },
            onError = ::showError
        )
    }

    /** Muting nothing is the same as unmuting. */
    fun setMute(next: MuteStateDto) {
        val profile = state.dataOrNull() ?: return
        val any = next.posts || next.stories || next.notes
        toggles.toggle(
            key = "mute", current = profile.mute.takeIf { profile.isMutedByMe == true }, optimistic = next.takeIf { any },
            apply = { value -> update { it.copy(mute = value, isMutedByMe = value != null) } },
            request = {
                val result: ApiResult<*> = if (any) people.mute(profile.id, next) else people.unmute(profile.id)
                result.alsoSuccess {
                    showText(if (any) R.string.people_muted_done else R.string.people_unmuted_done, callingName(profile.displayName))
                }
            },
            onError = ::showError
        )
    }

    fun setBlocked(blocked: Boolean) {
        val profile = state.dataOrNull() ?: return
        toggles.toggle(
            key = "block", current = profile.isBlockedByMe, optimistic = blocked,
            apply = { value -> update { it.copy(isBlockedByMe = value) } },
            request = { people.setBlocked(profile.id, blocked).alsoSuccess {
                // Blocking ends the follow in both directions, so read the real state back.
                if (blocked) follows.absorb(profile.id, FollowStatusValues.NONE)
                showText(if (blocked) R.string.people_blocked_done else R.string.people_unblocked_done, callingName(profile.displayName))
                load()
            } },
            onError = ::showError
        )
    }

    private fun profileId(): String = checkNotNull(state.dataOrNull()) { "The profile is not loaded yet." }.id

    private fun update(transform: (ProfileDto) -> ProfileDto) {
        val profile = state.dataOrNull() ?: return
        state = UiState.Content(transform(profile))
    }
}

internal inline fun <T> ApiResult<T>.alsoSuccess(block: (T) -> Unit): ApiResult<T> {
    if (this is ApiResult.Success) block(data)
    return this
}

internal fun CursorPager<PostDto, String>.followFeedSync(ownerId: () -> String?): () -> Unit =
    FeedSync.shared.register { change ->
        when (change) {
            is FeedChange.Created -> if (change.post.author.id == ownerId()) prepend(change.post)
            is FeedChange.Updated -> replace(change.postId, change.transform)
            is FeedChange.Removed -> remove(change.postId)
            else -> Unit
        }
    }
