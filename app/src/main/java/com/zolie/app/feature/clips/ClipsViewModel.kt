package com.zolie.app.feature.clips

import androidx.lifecycle.viewModelScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.zolie.app.R
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.ReelDto
import com.zolie.app.core.network.dto.ReelFeedTabValues
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.core.ui.CursorPager
import com.zolie.app.core.ui.OptimisticToggles
import com.zolie.app.feature.people.PeopleViewModel
import com.zolie.app.feature.people.alsoSuccess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch

/** Sends the last views even when the screen is already gone. */
private val viewsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

class ClipsViewModel(
    private val repository: ClipsRepository,
    private val signedIn: Boolean,
    private val firstClipId: String?,
    events: Flow<RealtimeEvent>,
    private val watchClip: (String) -> Unit = {},
    private val flushScope: CoroutineScope = viewsScope
) : PeopleViewModel() {
    var tab by mutableStateOf(ReelFeedTabValues.FOR_YOU)
        private set

    private val pagers = listOf(ReelFeedTabValues.FOR_YOU, ReelFeedTabValues.FOLLOWING).associateWith { feed ->
        CursorPager<ReelDto, String>(viewModelScope, { it.id }) { load(feed, it) }
    }
    val clips: CursorPager<ReelDto, String> get() = pagers.getValue(tab)

    /** The most used reactions, known once a live update arrives. */
    val topReactions = mutableStateMapOf<String, List<String>>()

    /** Clips whose video still fails after a fresh link was asked for. */
    val failedClips = mutableStateMapOf<String, Boolean>()

    /** Goes up with every fresh link, so playback starts again even if the link itself did not change. */
    val linkVersions = mutableStateMapOf<String, Int>()

    private val toggles = OptimisticToggles<String>(viewModelScope)
    private val buffer = WatchBuffer()
    private val relinked = mutableSetOf<String>()
    private var waiting: Job? = null

    init {
        clips.refresh()
        viewModelScope.launch {
            events.filterIsInstance<RealtimeEvent.Stats>().collect { stats ->
                if (stats.targetType != "reel") return@collect
                topReactions[stats.id] = stats.topReactions
                change(stats.id) {
                    if (toggles.isBusy("like-${it.id}")) {
                        it.copy(commentCount = stats.commentCount.toInt())
                    } else {
                        it.copy(likeCount = stats.likeCount.toInt(), commentCount = stats.commentCount.toInt())
                    }
                }
            }
        }
        viewModelScope.launch {
            events.filterIsInstance<RealtimeEvent.ReelStatus>().collect { event ->
                when {
                    pagers.values.any { pager -> pager.items.any { it.id == event.reelId } } -> relink(event.reelId)
                    // My first clip replaces "No Clips yet"; a feed being watched is left alone.
                    clips.items.isEmpty() -> clips.refresh()
                }
            }
        }
        if (signedIn) {
            viewModelScope.launch {
                while (true) {
                    delay(FLUSH_MS)
                    flushViews()
                }
            }
        }
    }

    fun selectTab(next: String) {
        if (tab == next) return
        tab = next
        // Following changes as people are followed, so it is read again each time it opens.
        if (clips.items.isEmpty() || next == ReelFeedTabValues.FOLLOWING) clips.refresh()
    }

    fun onClipShown(id: String) {
        if (signedIn) watchClip(id)
        waiting?.cancel()
        if (stateOf(id) != ClipState.PROCESSING) return
        // The live "ready" event can be missed, so the clip on screen is also asked about.
        waiting = viewModelScope.launch {
            while (stateOf(id) == ClipState.PROCESSING) {
                delay(PROCESSING_POLL_MS)
                (repository.clip(id) as? ApiResult.Success)?.let { applyFresh(it.data) }
            }
        }
    }

    private fun stateOf(id: String): ClipState? = clips.items.firstOrNull { it.id == id }?.state

    fun onWatched(id: String, ms: Long) {
        if (signedIn) buffer.add(id, ms)
    }

    fun flushViews() {
        val views = buffer.drain()
        if (views.isEmpty()) return
        flushScope.launch {
            val result = repository.recordViews(views)
            if (result is ApiResult.Failure && result.error.isRetryable()) buffer.restore(views)
        }
    }

    /** A null emoji, or the one already chosen, takes the reaction back. */
    fun react(clip: ReelDto, emoji: String?) {
        val next = emoji?.takeUnless { clip.likedByMe && clip.myReaction == it }
        toggles.toggle(
            key = "like-${clip.id}", current = clip, optimistic = clip.withReaction(next),
            apply = { value ->
                change(clip.id) {
                    it.copy(likedByMe = value.likedByMe, myReaction = value.myReaction, likeCount = value.likeCount)
                }
            },
            request = {
                repository.react(clip.id, next).alsoSuccess { res ->
                    change(clip.id) { it.copy(likedByMe = res.liked, myReaction = res.reaction, likeCount = res.likeCount) }
                }
            },
            onError = ::showError
        )
    }

    /** Double tap only ever likes. */
    fun like(clip: ReelDto) {
        if (!clip.likedByMe) react(clip, DEFAULT_REACTION)
    }

    fun toggleSave(clip: ReelDto) {
        val next = !clip.savedByMe
        toggles.toggle(
            key = "save-${clip.id}", current = clip.savedByMe, optimistic = next,
            apply = { value -> change(clip.id) { it.copy(savedByMe = value) } },
            request = {
                repository.setSaved(clip.id, next).alsoSuccess {
                    showText(if (next) R.string.post_saved_toast else R.string.post_unsaved_toast)
                }
            },
            onError = ::showError
        )
    }

    /** Counts a share. The share sheet is already open, so a failed count is only shown, never undone. */
    fun countShare(clip: ReelDto) {
        if (!signedIn) return
        viewModelScope.launch {
            when (val result = repository.share(clip.id)) {
                is ApiResult.Success -> change(clip.id) { it.copy(shareCount = result.data.shareCount) }
                is ApiResult.Failure -> showError(result.error)
            }
        }
    }

    fun changeCommentCount(id: String, delta: Int) =
        change(id) { it.copy(commentCount = (it.commentCount + delta).coerceAtLeast(0)) }

    fun delete(clip: ReelDto, onDeleted: () -> Unit) {
        viewModelScope.launch {
            when (val result = repository.delete(clip.id)) {
                is ApiResult.Success -> {
                    pagers.values.forEach { it.remove(clip.id) }
                    showText(R.string.people_clip_deleted)
                    onDeleted()
                }
                is ApiResult.Failure -> showError(result.error)
            }
        }
    }

    /** Video links expire, so the first failure asks for a fresh one; a second failure shows "try again". */
    fun onPlaybackError(id: String) {
        if (!relinked.add(id)) {
            failedClips[id] = true
            return
        }
        viewModelScope.launch { relink(id) }
    }

    fun retryPlayback(id: String) {
        failedClips.remove(id)
        viewModelScope.launch { relink(id) }
    }

    private suspend fun relink(id: String) {
        when (val result = repository.clip(id)) {
            is ApiResult.Success -> applyFresh(result.data)
            is ApiResult.Failure -> if (stateOf(id) == ClipState.READY) failedClips[id] = true
        }
    }

    private fun applyFresh(fresh: ReelDto) {
        change(fresh.id) {
            it.copy(
                status = fresh.status, videoUrl = fresh.videoUrl, thumbnailUrl = fresh.thumbnailUrl, durationMs = fresh.durationMs
            )
        }
        linkVersions[fresh.id] = (linkVersions[fresh.id] ?: 0) + 1
    }

    private suspend fun load(feed: String, cursor: String?): ApiResult<CursorPageDto<ReelDto>> {
        if (cursor != null || firstClipId == null || feed != ReelFeedTabValues.FOR_YOU) return repository.feed(feed, cursor)
        val first = when (val result = repository.clip(firstClipId)) {
            is ApiResult.Success -> result.data
            is ApiResult.Failure -> return result
        }
        // The clip that was opened still plays when the rest of the feed can't be loaded.
        return when (val rest = repository.feed(feed, null)) {
            is ApiResult.Success -> ApiResult.Success(rest.data.copy(items = listOf(first) + rest.data.items))
            is ApiResult.Failure -> ApiResult.Success(CursorPageDto(items = listOf(first), nextCursor = null))
        }
    }

    private fun change(id: String, transform: (ReelDto) -> ReelDto) = pagers.values.forEach { pager ->
        if (pager.items.any { it.id == id }) pager.replace(id, transform)
    }

    override fun onCleared() {
        flushViews()
    }

    private companion object {
        const val FLUSH_MS = 15_000L
        const val PROCESSING_POLL_MS = 5_000L
    }
}

private fun AppError.isRetryable(): Boolean =
    this is AppError.Network || (this is AppError.Api && (status == 429 || status >= 500))
