package com.zolie.app

import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.network.api.StoriesApi
import com.zolie.app.core.network.dto.StickerDto
import com.zolie.app.core.network.dto.StickerOptionDto
import com.zolie.app.core.network.dto.StickerTypeValues
import com.zolie.app.core.network.dto.StickerVoteRequestDto
import com.zolie.app.core.network.dto.StoryDto
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.feature.stories.StoriesRepository
import com.zolie.app.feature.stories.StoryGroup
import com.zolie.app.feature.stories.StoryViewerViewModel
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class StoryViewerViewModelTest : MainDispatcherTest() {
    private val api = ViewerApi()
    private val realtime = FakeFeedRealtime()

    private fun group(key: String, vararg stories: StoryDto, tracksSeen: Boolean = true) =
        StoryGroup(key = key, userId = key, tracksSeen = tracksSeen) { ApiResult.Success(stories.toList()) }

    private fun viewer(vararg groups: StoryGroup, startStoryId: String? = null) = StoryViewerViewModel(
        groups = groups.toList(),
        startGroup = 0,
        startStoryId = startStoryId,
        repository = StoriesRepository(api, NetworkClient.createJson()),
        realtime = realtime,
        sync = sync
    )

    @Test
    fun startsAtTheFirstUnseenStoryAndMarksItOnce() = test {
        val vm = viewer(group("g", testStory("a", seen = true), testStory("b"), testStory("c")))
        runCurrent()
        assertEquals("b", vm.story?.id)

        vm.next()
        vm.previous()
        vm.next()
        runCurrent()

        assertEquals(listOf("b", "c"), api.seen)
    }

    @Test
    fun nextAndPreviousCrossPeopleAndFinishAtTheEnd() = test {
        val vm = viewer(group("g1", testStory("a"), testStory("b")), group("g2", testStory("c")))
        runCurrent()

        vm.next()
        vm.next()
        runCurrent()
        assertEquals("c", vm.story?.id)

        vm.previous()
        assertEquals("b", vm.story?.id)
        vm.next()
        assertFalse(vm.finished)
        vm.next()
        assertTrue(vm.finished)
    }

    @Test
    fun myOwnStoriesAreNeverMarkedSeen() = test {
        val vm = viewer(group("g", testStory("a", isMine = true), testStory("b", isMine = true)))
        runCurrent()
        vm.next()
        runCurrent()

        assertEquals(emptyList<String>(), api.seen)
    }

    @Test
    fun highlightsStartAtTheBeginningAndAreNeverMarkedSeen() = test {
        val vm = viewer(group("h", testStory("a", seen = true), testStory("b"), tracksSeen = false))
        runCurrent()
        assertEquals("a", vm.story?.id)
        vm.next()
        runCurrent()

        assertEquals(emptyList<String>(), api.seen)
    }

    @Test
    fun goingBackFromADeepLinkMarksTheEarlierStorySeen() = test {
        val vm = viewer(group("g", testStory("a"), testStory("b")), startStoryId = "b")
        runCurrent()

        vm.previous()
        runCurrent()

        assertEquals(listOf("b", "a"), api.seen)
    }

    @Test
    fun removingAnEarlierStoryKeepsTheCurrentOneOnScreen() = test {
        val vm = viewer(group("g", testStory("a"), testStory("b"), testStory("c")))
        runCurrent()
        vm.next()
        vm.next()

        realtime.emit(RealtimeEvent.StoryRemoved("a", "g"))
        runCurrent()

        assertFalse(vm.finished)
        assertEquals("c", vm.story?.id)
    }

    @Test
    fun removingTheCurrentStoryShowsTheNextOne() = test {
        val vm = viewer(group("g", testStory("a"), testStory("b")))
        runCurrent()

        realtime.emit(RealtimeEvent.StoryRemoved("a", "g"))
        runCurrent()

        assertEquals("b", vm.story?.id)
        assertEquals(listOf("a", "b"), api.seen)
    }

    @Test
    fun aFailedPollVoteIsRolledBack() = test {
        val sticker = StickerDto(
            id = "s",
            type = StickerTypeValues.POLL,
            options = listOf(StickerOptionDto(0, "A"), StickerOptionDto(1, "B"))
        )
        api.vote = { throw IOException("offline") }
        val vm = viewer(group("g", testStory("a").copy(stickers = listOf(sticker))))
        runCurrent()

        vm.vote(sticker, 1)
        assertEquals(1, vm.story?.stickers?.single()?.myOption)
        runCurrent()

        assertEquals(sticker, vm.story?.stickers?.single())
    }

    @Test
    fun anAlreadyAnsweredStickerStaysAnswered() = test {
        val sticker = StickerDto(id = "s", type = StickerTypeValues.POLL)
        api.vote = { throw testHttpError(409, "ALREADY_ANSWERED", "done") }
        val vm = viewer(group("g", testStory("a").copy(stickers = listOf(sticker))))
        runCurrent()

        vm.vote(sticker, 0)
        runCurrent()

        assertTrue(vm.story!!.stickers.single().answered)
    }

    private class ViewerApi : StoriesApi by unimplemented() {
        val seen = mutableListOf<String>()
        var vote: () -> StickerDto = { StickerDto("s", StickerTypeValues.POLL) }

        override suspend fun markSeen(id: String): Response<Unit> {
            seen += id
            return Response.success(Unit)
        }
        override suspend fun voteSticker(id: String, stickerId: String, body: StickerVoteRequestDto) = vote()
    }
}
