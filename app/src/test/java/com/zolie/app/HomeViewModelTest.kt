package com.zolie.app

import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.network.api.FeedApi
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.feature.home.FeedRepository
import com.zolie.app.feature.home.HomeViewModel
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun initialLoadPopulatesPostsAndCursor() = runTest(dispatcher) {
        val api = ScriptedFeedApi().apply { enqueueNow(page(listOf("a", "b"), "c1")) }
        val vm = HomeViewModel(FeedRepository(api, NetworkClient.createJson()), isGuest = false)
        assertTrue(vm.isInitialLoading)

        runCurrent()

        assertEquals(listOf("a", "b"), vm.posts.map { it.id })
        assertEquals("c1", vm.nextCursor)
        assertFalse(vm.isInitialLoading)
        assertNull(vm.error)
        assertEquals(listOf("home"), api.calls)
    }

    @Test
    fun guestUsesPublicFeed() = runTest(dispatcher) {
        val api = ScriptedFeedApi().apply { enqueueNow(page(listOf("a"), null)) }
        HomeViewModel(FeedRepository(api, NetworkClient.createJson()), isGuest = true)

        runCurrent()

        assertEquals(listOf("public"), api.calls)
    }

    @Test
    fun initialLoadDeduplicatesPostsById() = runTest(dispatcher) {
        val api = ScriptedFeedApi().apply { enqueueNow(page(listOf("a", "b", "a", "b", "c"), null)) }
        val vm = HomeViewModel(FeedRepository(api, NetworkClient.createJson()), isGuest = false)

        runCurrent()

        assertEquals(listOf("a", "b", "c"), vm.posts.map { it.id })
    }

    @Test
    fun loadMoreAppendsAndDeduplicatesAcrossPages() = runTest(dispatcher) {
        val api = ScriptedFeedApi().apply {
            enqueueNow(page(listOf("a", "b"), "c1"))
            enqueueNow(page(listOf("b", "c"), "c2"))
        }
        val vm = HomeViewModel(FeedRepository(api, NetworkClient.createJson()), isGuest = false)
        runCurrent()

        vm.loadMore()
        assertTrue(vm.isLoadingMore)
        runCurrent()

        assertEquals(listOf("a", "b", "c"), vm.posts.map { it.id })
        assertEquals("c2", vm.nextCursor)
        assertFalse(vm.isLoadingMore)
        assertEquals("c1", api.cursors.last())
    }

    @Test
    fun loadMoreDoesNothingWithoutCursorOrWhileAlreadyLoading() = runTest(dispatcher) {
        val api = ScriptedFeedApi().apply { enqueueNow(page(listOf("a"), null)) }
        val vm = HomeViewModel(FeedRepository(api, NetworkClient.createJson()), isGuest = false)
        runCurrent()
        vm.loadMore()
        runCurrent()
        assertEquals(1, api.calls.size)

        val api2 = ScriptedFeedApi().apply {
            enqueueNow(page(listOf("a"), "c1"))
            enqueueGate()
        }
        val vm2 = HomeViewModel(FeedRepository(api2, NetworkClient.createJson()), isGuest = false)
        runCurrent()
        vm2.loadMore()
        runCurrent()
        vm2.loadMore()
        runCurrent()
        assertEquals(2, api2.calls.size)
    }

    @Test
    fun refreshCancelsInFlightLoadMoreAndIgnoresItsResult() = runTest(dispatcher) {
        val api = ScriptedFeedApi()
        api.enqueueNow(page(listOf("a", "b"), "c1"))
        val loadMoreGate = api.enqueueGate()
        api.enqueueNow(page(listOf("x", "y"), "c9"))
        val vm = HomeViewModel(FeedRepository(api, NetworkClient.createJson()), isGuest = false)
        runCurrent()

        vm.loadMore()
        runCurrent()
        assertTrue(vm.isLoadingMore)

        vm.load(refresh = true)
        assertFalse(vm.isLoadingMore)
        assertTrue(vm.isRefreshing)
        runCurrent()
        loadMoreGate.complete(page(listOf("late"), "late-cursor"))
        runCurrent()

        assertEquals(listOf("x", "y"), vm.posts.map { it.id })
        assertEquals("c9", vm.nextCursor)
        assertFalse(vm.isRefreshing)
        assertFalse(vm.isLoadingMore)
        assertNull(vm.loadMoreError)
    }

    @Test
    fun loadMoreIsBlockedWhileRefreshing() = runTest(dispatcher) {
        val api = ScriptedFeedApi()
        api.enqueueNow(page(listOf("a"), "c1"))
        val refreshGate = api.enqueueGate()
        val vm = HomeViewModel(FeedRepository(api, NetworkClient.createJson()), isGuest = false)
        runCurrent()

        vm.load(refresh = true)
        runCurrent()
        vm.loadMore()
        runCurrent()

        assertFalse(vm.isLoadingMore)
        assertEquals(2, api.calls.size)
        refreshGate.complete(page(listOf("a", "b"), null))
        runCurrent()
        assertEquals(listOf("a", "b"), vm.posts.map { it.id })
    }

    @Test
    fun failedLoadKeepsPostsAndExposesError() = runTest(dispatcher) {
        val api = ScriptedFeedApi()
        api.enqueueNow(page(listOf("a"), "c1"))
        api.enqueueFailure(IOException("offline"))
        val vm = HomeViewModel(FeedRepository(api, NetworkClient.createJson()), isGuest = false)
        runCurrent()

        vm.load(refresh = true)
        runCurrent()

        assertNotNull(vm.error)
        assertEquals(listOf("a"), vm.posts.map { it.id })
        assertFalse(vm.isRefreshing)
        assertFalse(vm.isInitialLoading)
    }

    @Test
    fun failedLoadMoreExposesAndClearsLoadMoreError() = runTest(dispatcher) {
        val api = ScriptedFeedApi()
        api.enqueueNow(page(listOf("a"), "c1"))
        api.enqueueFailure(IOException("offline"))
        val vm = HomeViewModel(FeedRepository(api, NetworkClient.createJson()), isGuest = false)
        runCurrent()

        vm.loadMore()
        runCurrent()

        assertNotNull(vm.loadMoreError)
        assertFalse(vm.isLoadingMore)
        assertEquals("c1", vm.nextCursor)
        vm.consumeLoadMoreError()
        assertNull(vm.loadMoreError)
    }

    @Test
    fun newRefreshSupersedesAnEarlierInFlightLoad() = runTest(dispatcher) {
        val api = ScriptedFeedApi()
        val first = api.enqueueGate()
        api.enqueueNow(page(listOf("fresh"), null))
        val vm = HomeViewModel(FeedRepository(api, NetworkClient.createJson()), isGuest = false)
        runCurrent()

        vm.load(refresh = true)
        runCurrent()
        first.complete(page(listOf("stale"), "stale-cursor"))
        runCurrent()

        assertEquals(listOf("fresh"), vm.posts.map { it.id })
        assertNull(vm.nextCursor)
    }

    private fun page(ids: List<String>, next: String?) = CursorPageDto(items = ids.map(::post), nextCursor = next)

    private fun post(id: String) = PostDto(
        id = id,
        type = "text",
        caption = "Post $id",
        visibility = "public",
        author = UserSummaryDto(id = "u1", username = "sreypich.k", displayName = "Sreypich"),
        createdAt = "2026-12-01T00:00:00Z"
    )
}

private class ScriptedFeedApi : FeedApi {
    private val script = ArrayDeque<suspend () -> CursorPageDto<PostDto>>()
    val calls = mutableListOf<String>()
    val cursors = mutableListOf<String?>()

    fun enqueueNow(page: CursorPageDto<PostDto>) {
        script.addLast { page }
    }

    fun enqueueGate(): CompletableDeferred<CursorPageDto<PostDto>> {
        val gate = CompletableDeferred<CursorPageDto<PostDto>>()
        script.addLast { gate.await() }
        return gate
    }

    fun enqueueFailure(error: Throwable) {
        script.addLast { throw error }
    }

    override suspend fun home(cursor: String?, limit: Int?): CursorPageDto<PostDto> {
        calls += "home"
        cursors += cursor
        return script.removeFirst().invoke()
    }

    override suspend fun homeTab(tab: String, cursor: String?, limit: Int?): CursorPageDto<PostDto> {
        calls += tab
        cursors += cursor
        return script.removeFirst().invoke()
    }

    override suspend fun publicFeed(cursor: String?, limit: Int?): CursorPageDto<PostDto> {
        calls += "public"
        cursors += cursor
        return script.removeFirst().invoke()
    }
}
