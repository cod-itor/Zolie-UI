package com.zolie.app

import com.zolie.app.core.network.api.ExploreApi
import com.zolie.app.core.network.api.HashtagsApi
import com.zolie.app.core.network.api.ProfilesApi
import com.zolie.app.core.network.api.ReportsApi
import com.zolie.app.core.network.api.SearchApi
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.ExploreItemDto
import com.zolie.app.core.network.dto.HashtagFollowDto
import com.zolie.app.core.network.dto.InterestChipDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.feature.explore.ExploreRepository
import com.zolie.app.feature.explore.HashtagViewModel
import com.zolie.app.feature.explore.RecentSearches
import com.zolie.app.feature.explore.SearchResults
import com.zolie.app.feature.explore.SearchTab
import com.zolie.app.feature.explore.SearchViewModel
import com.zolie.app.feature.explore.addRecent
import com.zolie.app.feature.people.FollowStore
import com.zolie.app.feature.people.PeopleMessage
import com.zolie.app.feature.people.PeopleRepository
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExploreViewModelsTest {
    private val dispatcher = StandardTestDispatcher()
    private val fake = FakeApi()
    private val repository = ExploreRepository(
        fake.api<ExploreApi>(), fake.api<SearchApi>(), fake.api<HashtagsApi>(), testJson
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        fake.on("explore") { testPage<ExploreItemDto>() }
        fake.on("listInterestChips") { emptyList<InterestChipDto>() }
        fake.on("searchUsersPage") { testPage(testUser(it[0] as String)) }
        fake.on("searchPostsPage") { testPage<PostDto>() }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.search(): SearchViewModel {
        val people = PeopleRepository(fake.api<ProfilesApi>(), fake.api<ExploreApi>(), fake.api<ReportsApi>(), testJson)
        val recents = object : RecentSearches {
            override fun load() = emptyList<String>()
            override fun save(items: List<String>) = Unit
        }
        return SearchViewModel(repository, FollowStore(backgroundScope, people), recents).also { runCurrent() }
    }

    private fun TestScope.settle() {
        advanceTimeBy(301)
        runCurrent()
    }

    private fun SearchViewModel.people() = (results as SearchResults.People).pager.items.map { it.id }

    private fun queries(method: String) = fake.callsTo(method).map { it.args[0] }

    @Test
    fun recentSearchesAreNewestFirstWithoutRepeats() {
        assertEquals(listOf("Angkor", "food"), addRecent(listOf("food", "angkor"), "  Angkor "))
        assertEquals(listOf("food"), addRecent(listOf("food"), "a"))
        assertEquals(10, addRecent((1..10).map { "query$it" }, "new").size)
    }

    @Test
    fun typingSendsOneRequestAfterAPause() = runTest(dispatcher) {
        val vm = search()

        for (text in listOf("a", "an", "ang")) {
            vm.onQueryChange(text)
            advanceTimeBy(100)
        }
        settle()

        assertEquals(listOf("ang"), queries("searchUsersPage"))
        assertEquals(listOf("ang"), vm.people())
    }

    @Test
    fun changingTabSearchesAgain() = runTest(dispatcher) {
        val vm = search()
        vm.onQueryChange("angkor")
        settle()

        vm.selectTab(SearchTab.POSTS)
        runCurrent()

        assertEquals(listOf("angkor"), queries("searchPostsPage"))
        assertTrue(vm.results is SearchResults.Posts)
    }

    @Test
    fun aSlowOldAnswerNeverReplacesANewerOne() = runTest(dispatcher) {
        val slow = CompletableDeferred<CursorPageDto<UserSummaryDto>>()
        fake.on("searchUsersPage") { if (it[0] == "old") slow.await() else testPage(testUser(it[0] as String)) }
        val vm = search()
        vm.onQueryChange("old")
        settle()

        vm.onQueryChange("new")
        settle()
        slow.complete(testPage(testUser("old")))
        runCurrent()

        assertEquals(listOf("new"), vm.people())
    }

    @Test
    fun clearingTheQueryClearsTheResults() = runTest(dispatcher) {
        val vm = search()
        vm.onQueryChange("angkor")
        settle()

        vm.onQueryChange("")
        runCurrent()

        assertNull(vm.results)
    }

    @Test
    fun failedHashtagFollowIsRolledBack() = runTest(dispatcher) {
        fake.on("listPosts") { testPage<PostDto>() }
        fake.on("listReels") { testPage<Any>() }
        fake.on("listFollowed") { emptyList<HashtagFollowDto>() }
        fake.on("follow") { throw IOException("offline") }
        val vm = HashtagViewModel("food", signedIn = true, repository = repository)
        val messages = messagesOf(vm)
        runCurrent()

        vm.toggleFollow()
        assertEquals(true, vm.isFollowed)
        runCurrent()

        assertEquals(false, vm.isFollowed)
        assertTrue(messages.single() is PeopleMessage.Error)
    }
}
