package com.zolie.app.feature.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.HomeFeedTabValues
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.core.ui.CursorPager
import com.zolie.app.feature.feed.FeedMessage
import com.zolie.app.feature.feed.FeedRealtime
import com.zolie.app.feature.feed.PostActions
import com.zolie.app.feature.feed.FeedChange
import com.zolie.app.feature.feed.FeedSync
import com.zolie.app.feature.feed.PostWatchSet
import com.zolie.app.feature.feed.PostWatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class HomeTab(val apiValue: String) {
    FOR_YOU(HomeFeedTabValues.FOR_YOU),
    FOLLOWING(HomeFeedTabValues.FOLLOWING),
    NEARBY(HomeFeedTabValues.NEARBY)
}

class HomeViewModel(
    private val repository: FeedRepository,
    private val isGuest: Boolean,
    private val myId: String? = null,
    private val realtime: FeedRealtime = FeedRealtime.None,
    sync: FeedSync = FeedSync.shared,
    watchSet: PostWatchSet = PostWatchSet.shared
) : ViewModel() {
    var tab by mutableStateOf(HomeTab.FOR_YOU)
        private set

    private val pagers: Map<HomeTab, CursorPager<PostDto, String>> = HomeTab.entries.associateWith { feedTab ->
        CursorPager(viewModelScope, key = PostDto::id) { cursor ->
            if (isGuest) repository.loadFeed(isGuest = true, cursor = cursor)
            else repository.loadTab(feedTab.apiValue, cursor)
        }
    }
    private val startedTabs = mutableSetOf<HomeTab>()
    val pager: CursorPager<PostDto, String> get() = pagers.getValue(tab)

    /** New posts waiting behind the pill, newest first. */
    var newPostIds by mutableStateOf<List<String>>(emptyList())
        private set
    var isLoadingNewPosts by mutableStateOf(false)
        private set

    val actions = PostActions(
        repository = repository,
        sync = sync,
        find = { id -> pager.items.firstOrNull { it.id == id } ?: pagers.values.firstNotNullOfOrNull { p -> p.items.firstOrNull { it.id == id } } },
        onChange = ::onPostChange
    )
    private val watcher = PostWatcher(viewModelScope, realtime, watchSet)
    private val seenPosts = mutableSetOf<String>()
    private var visibleIds: List<String> = emptyList()
    private var viewsJob: Job? = null

    init {
        startTab(tab)
        if (!isGuest) viewModelScope.launch { realtime.events.collect(::onRealtime) }
    }

    fun selectTab(next: HomeTab) {
        if (next == tab) return
        tab = next
        startTab(next)
    }

    private fun startTab(next: HomeTab) {
        if (startedTabs.add(next)) pagers.getValue(next).refresh()
    }

    fun refresh() {
        newPostIds = emptyList()
        pager.refresh()
    }

    fun showNewPosts() {
        if (isLoadingNewPosts || newPostIds.isEmpty()) return
        val ids = newPostIds
        if (ids.size > MAX_DIRECT_NEW_POSTS) {
            refresh()
            return
        }
        val target = pager
        isLoadingNewPosts = true
        viewModelScope.launch {
            val results = ids.map { async { repository.getPost(it) } }.awaitAll()
            isLoadingNewPosts = false
            val posts = results.mapNotNull { (it as? ApiResult.Success)?.data }
            val failures = results.filterIsInstance<ApiResult.Failure>().map { it.error }
            val retryable = failures.filterNot { it.isGone }
            if (posts.isNotEmpty()) target.update { list -> posts + list.filterNot { old -> posts.any { it.id == old.id } } }
            if (retryable.isEmpty()) {
                newPostIds = newPostIds - ids.toSet()
            } else {
                newPostIds = newPostIds - posts.map { it.id }.toSet()
                actions.show(FeedMessage.Error(retryable.first()))
            }
        }
    }

    /** Called with the posts on screen: keeps live counts coming and records views after a short dwell. */
    fun onVisiblePosts(ids: List<String>) {
        if (isGuest || ids == visibleIds) return
        visibleIds = ids
        watcher.watch(ids)
        viewsJob?.cancel()
        val fresh = ids.filter { id -> id !in seenPosts && pager.items.any { it.id == id && !it.isMine } }
        if (fresh.isEmpty()) return
        viewsJob = viewModelScope.launch {
            delay(VIEW_DWELL_MS)
            seenPosts += fresh
            // A view that could not be recorded is sent again the next time the post is on screen.
            if (repository.recordViews(fresh) is ApiResult.Failure) seenPosts -= fresh.toSet()
        }
    }

    private fun onRealtime(event: RealtimeEvent) {
        if (event is RealtimeEvent.NewPost) {
            val shown = pagers.values.any { p -> p.items.any { it.id == event.postId } }
            if (event.authorId != myId && !shown && event.postId !in newPostIds) {
                newPostIds = listOf(event.postId) + newPostIds
            }
        } else {
            actions.onRealtime(event)
        }
    }

    private fun onPostChange(change: FeedChange) {
        when (change) {
            is FeedChange.Created -> listOf(HomeTab.FOR_YOU, HomeTab.FOLLOWING).forEach { feedTab ->
                if (feedTab in startedTabs) pagers.getValue(feedTab).prepend(change.post)
            }
            is FeedChange.Updated -> pagers.values.forEach { p ->
                if (p.items.any { it.id == change.postId }) p.replace(change.postId, change.transform)
            }
            is FeedChange.Removed -> {
                newPostIds = newPostIds - change.postId
                pagers.values.forEach { p -> if (p.items.any { it.id == change.postId }) p.remove(change.postId) }
            }
            else -> Unit
        }
    }

    override fun onCleared() {
        actions.dispose()
        watcher.clear()
    }

    private val AppError.isGone: Boolean get() = this is AppError.Api && (status == 404 || status == 403)

    private companion object {
        const val MAX_DIRECT_NEW_POSTS = 10
        const val VIEW_DWELL_MS = 1_000L
    }
}
