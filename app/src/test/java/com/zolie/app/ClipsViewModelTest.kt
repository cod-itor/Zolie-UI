package com.zolie.app

import androidx.lifecycle.viewModelScope
import com.zolie.app.core.network.api.ReelsApi
import com.zolie.app.core.network.api.SoundsApi
import com.zolie.app.core.network.dto.LikeResponseDto
import com.zolie.app.core.network.dto.ReelViewDto
import com.zolie.app.core.network.dto.ReelViewsRequestDto
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.feature.clips.ClipState
import com.zolie.app.feature.clips.ClipsRepository
import com.zolie.app.feature.clips.ClipsViewModel
import com.zolie.app.feature.clips.state
import com.zolie.app.feature.people.PeopleMessage
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class ClipsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val fake = FakeApi()
    private val events = MutableSharedFlow<RealtimeEvent>(extraBufferCapacity = 8)
    private val watched = mutableListOf<String>()
    private var viewModel: ClipsViewModel? = null

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        fake.on("feed") { testPage(testReel("a", likeCount = 10)) }
        fake.on("recordViews") { Response.success(Unit) }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** The ViewModel's flush loop never ends, so its scope is always cancelled here. */
    private fun clipsTest(block: suspend TestScope.() -> Unit) = runTest(dispatcher) {
        try {
            block()
        } finally {
            viewModel?.viewModelScope?.cancel()
        }
    }

    private fun TestScope.create(signedIn: Boolean = true, firstClipId: String? = null): ClipsViewModel {
        val repository = ClipsRepository(fake.api<ReelsApi>(), fake.api<SoundsApi>(), testJson)
        val vm = ClipsViewModel(repository, signedIn, firstClipId, events, { watched += it }, backgroundScope)
        viewModel = vm
        runCurrent()
        return vm
    }

    private fun ClipsViewModel.first() = clips.items.first()

    private fun sentViews() = fake.callsTo("recordViews").map { (it.args[0] as ReelViewsRequestDto).views }

    @Test
    fun openedClipComesFirstWithoutRepeating() = clipsTest {
        fake.on("getReel") { testReel("x") }
        fake.on("feed") { testPage(testReel("a"), testReel("x")) }

        val vm = create(firstClipId = "x")

        assertEquals(listOf("x", "a"), vm.clips.items.map { it.id })
    }

    @Test
    fun openedClipStillPlaysWhenTheFeedFails() = clipsTest {
        fake.on("getReel") { testReel("x") }
        fake.on("feed") { throw IOException("offline") }

        val vm = create(firstClipId = "x")

        assertEquals(listOf("x"), vm.clips.items.map { it.id })
    }

    @Test
    fun likeShowsAtOnceThenTakesTheServerValues() = clipsTest {
        val answer = CompletableDeferred<LikeResponseDto>()
        fake.on("likeReel") { answer.await() }
        val vm = create()

        vm.like(vm.first())

        assertTrue(vm.first().likedByMe)
        assertEquals(11, vm.first().likeCount)
        answer.complete(LikeResponseDto(liked = true, reaction = "💜", likeCount = 25))
        runCurrent()
        assertEquals(25, vm.first().likeCount)
    }

    @Test
    fun failedLikeIsRolledBackWithAMessage() = clipsTest {
        fake.on("likeReel") { throw IOException("offline") }
        val vm = create()
        val messages = messagesOf(vm)

        vm.like(vm.first())
        runCurrent()

        assertFalse(vm.first().likedByMe)
        assertEquals(10, vm.first().likeCount)
        assertTrue(messages.single() is PeopleMessage.Error)
    }

    @Test
    fun failedSaveIsRolledBack() = clipsTest {
        fake.on("saveReel") { throw testHttpError(500, "INTERNAL_ERROR", "boom") }
        val vm = create()
        val messages = messagesOf(vm)

        vm.toggleSave(vm.first())
        assertTrue(vm.first().savedByMe)
        runCurrent()

        assertFalse(vm.first().savedByMe)
        assertTrue(messages.single() is PeopleMessage.Error)
    }

    @Test
    fun guestsNeverSendViews() = clipsTest {
        val vm = create(signedIn = false)

        vm.onClipShown("a")
        vm.onWatched("a", 5_000)
        advanceTimeBy(31_000)
        vm.flushViews()
        runCurrent()

        assertTrue(sentViews().isEmpty())
        assertTrue(watched.isEmpty())
    }

    @Test
    fun viewsAreSentAfterFifteenSeconds() = clipsTest {
        val vm = create()
        vm.onWatched("a", 2_000)

        advanceTimeBy(14_000)
        runCurrent()
        assertTrue(sentViews().isEmpty())
        advanceTimeBy(1_001)
        runCurrent()

        assertEquals(listOf(listOf(ReelViewDto("a", 2_000))), sentViews())
    }

    @Test
    fun viewsAreKeptForTheNextRoundAfterANetworkFailure() = clipsTest {
        fake.on("recordViews") {
            if (sentViews().size == 1) throw IOException("offline")
            Response.success(Unit)
        }
        val vm = create()
        vm.onWatched("a", 2_000)

        advanceTimeBy(45_001)
        runCurrent()

        assertEquals(List(2) { listOf(ReelViewDto("a", 2_000)) }, sentViews())
    }

    @Test
    fun playbackErrorAsksForANewLinkOnceThenMarksTheClipFailed() = clipsTest {
        fake.on("getReel") { testReel("a", videoUrl = "https://video/fresh") }
        val vm = create()

        vm.onPlaybackError("a")
        runCurrent()
        assertEquals("https://video/fresh", vm.first().videoUrl)
        assertEquals(1, vm.linkVersions["a"])
        assertEquals(null, vm.failedClips["a"])

        vm.onPlaybackError("a")
        runCurrent()

        assertEquals(true, vm.failedClips["a"])
        assertEquals(1, fake.callsTo("getReel").size)
    }

    @Test
    fun liveStatsUpdateTheCounts() = clipsTest {
        val vm = create()

        events.emit(RealtimeEvent.Stats("post", "a", 99, 99, emptyList()))
        events.emit(RealtimeEvent.Stats("reel", "a", 42, 7, listOf("🔥")))
        runCurrent()

        assertEquals(42, vm.first().likeCount)
        assertEquals(7, vm.first().commentCount)
        assertEquals(listOf("🔥"), vm.topReactions["a"])
    }

    /** A clip that is still being prepared, then whatever getReel answers. */
    private fun processing(then: String) {
        fake.on("feed") { testPage(testReel("a", status = "processing", videoUrl = null)) }
        fake.on("getReel") { testReel("a", status = then) }
    }

    @Test
    fun aProcessingClipBecomesReadyFromTheLiveEvent() = clipsTest {
        processing(then = "ready")
        val vm = create()
        assertEquals(ClipState.PROCESSING, vm.first().state)

        events.emit(RealtimeEvent.ReelStatus("a", "ready"))
        runCurrent()

        assertEquals(ClipState.READY, vm.first().state)
        assertEquals("https://video/a", vm.first().videoUrl)
    }

    @Test
    fun aShownProcessingClipIsPolledUntilItIsReady() = clipsTest {
        processing(then = "processing")
        val vm = create()
        vm.onClipShown("a")

        advanceTimeBy(5_001)
        assertEquals(ClipState.PROCESSING, vm.first().state)
        fake.on("getReel") { testReel("a", status = "ready") }
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(ClipState.READY, vm.first().state)
        advanceTimeBy(30_000)

        assertEquals(2, fake.callsTo("getReel").size)
    }

    @Test
    fun aClipThatCouldNotBePreparedStaysFailedAndIsNotPolledAgain() = clipsTest {
        processing(then = "failed")
        val vm = create()
        vm.onClipShown("a")

        advanceTimeBy(5_001)
        assertEquals(ClipState.FAILED, vm.first().state)
        advanceTimeBy(30_000)

        assertEquals(ClipState.FAILED, vm.first().state)
        assertEquals(1, fake.callsTo("getReel").size)
    }
}
