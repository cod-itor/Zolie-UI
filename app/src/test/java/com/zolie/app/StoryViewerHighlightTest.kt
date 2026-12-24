package com.zolie.app

import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.network.api.StoriesApi
import com.zolie.app.core.network.dto.HighlightDto
import com.zolie.app.core.network.dto.HighlightRequestDto
import com.zolie.app.core.network.dto.StoryDto
import com.zolie.app.core.ui.UiState
import com.zolie.app.feature.feed.FeedChange
import com.zolie.app.feature.feed.FeedMessage
import com.zolie.app.feature.stories.StoriesRepository
import com.zolie.app.feature.stories.StoryGroup
import com.zolie.app.feature.stories.StoryViewerViewModel
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

private class HighlightActionsApi : StoriesApi by unimplemented() {
    val added = mutableListOf<Pair<String, String>>()
    val removed = mutableListOf<Pair<String, String>>()
    val updates = mutableListOf<Pair<String, HighlightRequestDto>>()
    val created = mutableListOf<HighlightRequestDto>()
    var gate: CompletableDeferred<Unit>? = null
    var failAdd: (String) -> Boolean = { false }
    var failRemove = false
    var failUpdate = false
    var failCreate = false

    override suspend fun addHighlightStory(id: String, storyId: String): Response<Unit> {
        gate?.await()
        added += id to storyId
        if (failAdd(storyId)) throw IOException("offline")
        return Response.success(Unit)
    }

    override suspend fun removeHighlightStory(id: String, storyId: String): Response<Unit> {
        gate?.await()
        removed += id to storyId
        if (failRemove) throw IOException("offline")
        return Response.success(Unit)
    }

    override suspend fun updateHighlight(id: String, body: HighlightRequestDto): HighlightDto {
        gate?.await()
        updates += id to body
        if (failUpdate) throw IOException("offline")
        return HighlightDto(id = id)
    }

    override suspend fun createHighlight(body: HighlightRequestDto): HighlightDto {
        gate?.await()
        created += body
        if (failCreate) throw IOException("offline")
        return HighlightDto(id = "new")
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class StoryViewerHighlightTest : MainDispatcherTest() {
    private val api = HighlightActionsApi()
    private var loads = 0
    private val changes = mutableListOf<FeedChange>()

    private fun highlightGroup(vararg ids: String, highlightId: String? = "h1") =
        StoryGroup(key = "h", tracksSeen = false, highlightId = highlightId) {
            loads++
            ApiResult.Success(ids.map { testStory(it) })
        }

    private fun viewer(group: StoryGroup): StoryViewerViewModel {
        sync.register { changes += it }
        return StoryViewerViewModel(
            groups = listOf(group),
            startGroup = 0,
            repository = StoriesRepository(api, NetworkClient.createJson()),
            realtime = FakeFeedRealtime(),
            sync = sync
        )
    }

    private fun StoryViewerViewModel.ids() = (state as UiState.Content<List<StoryDto>>).data.map { it.id }

    @Test
    fun removingDropsTheStoryPublishesAndConfirms() = test {
        val messages = collectMessages()
        val vm = viewer(highlightGroup("a", "b", "c"))
        runCurrent()

        vm.removeFromHighlight("a")
        runCurrent()

        assertEquals(listOf("h1" to "a"), api.removed)
        assertEquals(listOf("b", "c"), vm.ids())
        assertEquals(listOf<FeedChange>(FeedChange.StoriesChanged), changes)
        assertEquals(listOf<FeedMessage>(FeedMessage.Text(R.string.highlight_removed)), messages)
        assertFalse(vm.highlightBusy)
    }

    @Test
    fun removingTheOnlyStoryFinishesTheViewer() = test {
        val vm = viewer(highlightGroup("a"))
        runCurrent()

        vm.removeFromHighlight("a")
        runCurrent()

        assertTrue(vm.state is UiState.Empty)
        assertTrue(vm.finished)
    }

    @Test
    fun removalFailureKeepsStateAndShowsError() = test {
        api.failRemove = true
        val messages = collectMessages()
        val vm = viewer(highlightGroup("a", "b"))
        runCurrent()

        vm.removeFromHighlight("a")
        runCurrent()

        assertEquals(listOf("a", "b"), vm.ids())
        assertTrue(changes.isEmpty())
        assertTrue(messages.single() is FeedMessage.Error)
        assertFalse(vm.highlightBusy)
    }

    @Test
    fun actionsDoNothingWithoutAHighlightId() = test {
        val vm = viewer(highlightGroup("a", "b", highlightId = null))
        runCurrent()

        vm.removeFromHighlight("a")
        vm.makeCover("a")
        vm.addStoriesToCurrent(listOf("x"))
        runCurrent()

        assertTrue(api.removed.isEmpty() && api.updates.isEmpty() && api.added.isEmpty())
        assertEquals(listOf("a", "b"), vm.ids())
        assertTrue(changes.isEmpty())
        assertFalse(vm.highlightBusy)
    }

    @Test
    fun makeCoverSetsTheCoverStoryAndKeepsTheStories() = test {
        val messages = collectMessages()
        val vm = viewer(highlightGroup("a", "b"))
        runCurrent()

        vm.makeCover("b")
        runCurrent()

        assertEquals(listOf("h1" to HighlightRequestDto(coverStoryId = "b")), api.updates)
        assertEquals(listOf("a", "b"), vm.ids())
        assertEquals(listOf<FeedChange>(FeedChange.StoriesChanged), changes)
        assertEquals(listOf<FeedMessage>(FeedMessage.Text(R.string.highlight_cover_changed)), messages)
    }

    @Test
    fun makeCoverFailureShowsErrorOnly() = test {
        api.failUpdate = true
        val messages = collectMessages()
        val vm = viewer(highlightGroup("a"))
        runCurrent()

        vm.makeCover("a")
        runCurrent()

        assertTrue(changes.isEmpty())
        assertTrue(messages.single() is FeedMessage.Error)
    }

    @Test
    fun aSecondTapWhileBusyIsIgnored() = test {
        api.gate = CompletableDeferred()
        val vm = viewer(highlightGroup("a", "b", "c"))
        runCurrent()

        vm.removeFromHighlight("a")
        runCurrent()
        assertTrue(vm.highlightBusy)
        vm.removeFromHighlight("b")
        vm.makeCover("c")
        api.gate!!.complete(Unit)
        runCurrent()

        assertEquals(listOf("h1" to "a"), api.removed)
        assertTrue(api.updates.isEmpty())
        assertFalse(vm.highlightBusy)
    }

    @Test
    fun busyIsReleasedAfterAFailureSoTheNextTapWorks() = test {
        api.failRemove = true
        val vm = viewer(highlightGroup("a", "b"))
        runCurrent()
        vm.removeFromHighlight("a")
        runCurrent()

        api.failRemove = false
        vm.removeFromHighlight("a")
        runCurrent()

        assertEquals(listOf("b"), vm.ids())
    }

    @Test
    fun addStoriesToCurrentAddsEachThenReloadsTheGroup() = test {
        val vm = viewer(highlightGroup("a"))
        runCurrent()
        assertEquals(1, loads)

        vm.addStoriesToCurrent(listOf("x", "y"))
        runCurrent()

        assertEquals(listOf("h1" to "x", "h1" to "y"), api.added)
        assertEquals(2, loads)
        assertEquals(listOf<FeedChange>(FeedChange.StoriesChanged), changes)
    }

    @Test
    fun addStoriesStopsAtTheFirstFailureWithoutReloading() = test {
        api.failAdd = { it == "y" }
        val messages = collectMessages()
        val vm = viewer(highlightGroup("a"))
        runCurrent()

        vm.addStoriesToCurrent(listOf("x", "y", "z"))
        runCurrent()

        assertEquals(listOf("h1" to "x", "h1" to "y"), api.added)
        assertEquals(1, loads)
        assertTrue(changes.isEmpty())
        assertTrue(messages.single() is FeedMessage.Error)
    }

    @Test
    fun addToHighlightUsesTheGivenHighlightAndCallsBack() = test {
        val vm = viewer(highlightGroup("a", highlightId = null))
        runCurrent()
        var done = 0

        vm.addToHighlight("other", "a") { done++ }
        runCurrent()

        assertEquals(listOf("other" to "a"), api.added)
        assertEquals(1, done)
        assertEquals(listOf<FeedChange>(FeedChange.StoriesChanged), changes)
    }

    @Test
    fun addToHighlightFailureDoesNotCallBack() = test {
        api.failAdd = { true }
        var done = 0
        val vm = viewer(highlightGroup("a"))
        runCurrent()

        vm.addToHighlight("other", "a") { done++ }
        runCurrent()

        assertEquals(0, done)
        assertTrue(changes.isEmpty())
    }

    @Test
    fun createHighlightWithSendsTrimmedTitleAndCoverAndCallsBack() = test {
        val vm = viewer(highlightGroup("a", highlightId = null))
        runCurrent()
        var done = 0

        vm.createHighlightWith("  Trip  ", "a") { done++ }
        runCurrent()

        assertEquals(listOf(HighlightRequestDto(title = "Trip", coverStoryId = "a", storyIds = listOf("a"))), api.created)
        assertEquals(1, done)
        assertEquals(listOf<FeedChange>(FeedChange.StoriesChanged), changes)
    }

    @Test
    fun createHighlightFailureShowsErrorAndSkipsCallback() = test {
        api.failCreate = true
        val messages = collectMessages()
        var done = 0
        val vm = viewer(highlightGroup("a"))
        runCurrent()

        vm.createHighlightWith("Trip", "a") { done++ }
        runCurrent()

        assertEquals(0, done)
        assertTrue(messages.single() is FeedMessage.Error)
        assertFalse(vm.highlightBusy)
    }
}
