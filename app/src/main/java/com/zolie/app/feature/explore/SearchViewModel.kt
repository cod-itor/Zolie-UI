package com.zolie.app.feature.explore

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.ExploreItemDto
import com.zolie.app.core.network.dto.HashtagDto
import com.zolie.app.core.network.dto.InterestChipDto
import com.zolie.app.core.network.dto.PlaceDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.ReelDto
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.core.ui.CursorPager
import com.zolie.app.feature.people.FollowStore
import com.zolie.app.feature.people.MediaTile
import com.zolie.app.feature.people.PeopleViewModel
import com.zolie.app.feature.people.toTile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.job

enum class SearchTab { PEOPLE, POSTS, CLIPS, TAGS, PLACES }

/** The results of one search on one tab. */
sealed interface SearchResults {
    val pager: CursorPager<*, *>

    class People(override val pager: CursorPager<UserSummaryDto, String>) : SearchResults
    class Posts(override val pager: CursorPager<PostDto, String>) : SearchResults
    class Clips(override val pager: CursorPager<ReelDto, String>) : SearchResults
    class Tags(override val pager: CursorPager<HashtagDto, String>) : SearchResults
    class Places(override val pager: CursorPager<PlaceDto, String>) : SearchResults
}

fun ExploreItemDto.toTile(): MediaTile? = post?.toTile() ?: reel?.toTile()

class SearchViewModel(
    private val repository: ExploreRepository,
    private val follows: FollowStore,
    private val recentStore: RecentSearches
) : PeopleViewModel() {
    var query by mutableStateOf("")
        private set
    var tab by mutableStateOf(SearchTab.PEOPLE)
        private set
    var results by mutableStateOf<SearchResults?>(null)
        private set
    var recent by mutableStateOf(recentStore.load())
        private set

    var chips by mutableStateOf<List<InterestChipDto>>(emptyList())
        private set
    var interest by mutableStateOf<Int?>(null)
        private set
    var explore by mutableStateOf(explorePager(null))
        private set

    private var searchJob: Job? = null
    private var resultsScope: CoroutineScope? = null

    init {
        explore.refresh()
        loadChips()
    }

    fun refreshExplore() {
        explore.refresh()
        if (chips.isEmpty()) loadChips()
    }

    private fun loadChips() {
        viewModelScope.launch {
            when (val result = repository.chips()) {
                is ApiResult.Success -> chips = result.data.sortedByDescending { it.isMine }
                is ApiResult.Failure -> showError(result.error)
            }
        }
    }

    fun selectInterest(id: Int?) {
        interest = if (interest == id) null else id
        explore = explorePager(interest).also { it.refresh() }
    }

    private fun explorePager(interestId: Int?) =
        CursorPager<ExploreItemDto, String>(viewModelScope, { it.toTile()?.key ?: it.type }) { repository.explore(interestId, it) }

    fun onQueryChange(text: String) {
        query = text
        search(DEBOUNCE_MS)
    }

    fun selectTab(next: SearchTab) {
        if (next == tab) return
        tab = next
        search(0L)
    }

    /** Called when a search is really used: submitted, or one of its results opened. */
    fun remember() {
        recent = addRecent(recent, query).also(recentStore::save)
    }

    fun useRecent(text: String) {
        query = text
        remember()
        search(0L)
    }

    fun removeRecent(text: String) {
        recent = (recent - text).also(recentStore::save)
    }

    fun clearRecent() {
        recent = emptyList<String>().also(recentStore::save)
    }

    private fun search(delayMs: Long) {
        searchJob?.cancel()
        val text = query.trim().removePrefix("@").let { if (tab == SearchTab.TAGS) it.removePrefix("#") else it }
        if (text.isEmpty()) {
            resultsScope?.cancel()
            results = null
            return
        }
        searchJob = viewModelScope.launch {
            delay(delayMs)
            // A new pager for each search, so an old slow answer can never replace a newer one.
            resultsScope?.cancel()
            val scope = viewModelScope + SupervisorJob(viewModelScope.coroutineContext.job)
            resultsScope = scope
            results = when (tab) {
                SearchTab.PEOPLE -> SearchResults.People(
                    CursorPager(scope, { it.id }) { cursor ->
                        repository.users(text, cursor).also { if (it is ApiResult.Success) follows.absorb(it.data.items) }
                    }
                )
                SearchTab.POSTS -> SearchResults.Posts(CursorPager(scope, { it.id }) { repository.posts(text, it) })
                SearchTab.CLIPS -> SearchResults.Clips(CursorPager(scope, { it.id }) { repository.clips(text, it) })
                SearchTab.TAGS -> SearchResults.Tags(CursorPager(scope, { it.tag }) { repository.tags(text, it) })
                SearchTab.PLACES -> SearchResults.Places(CursorPager(scope, { it.id }) { repository.places(text) })
            }.also { it.pager.refresh() }
        }
    }

    private companion object {
        const val DEBOUNCE_MS = 300L
    }
}
