package com.zolie.app

import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.network.api.ExploreApi
import com.zolie.app.core.network.api.HashtagsApi
import com.zolie.app.core.network.api.ReelsApi
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.HashtagDto
import com.zolie.app.core.network.dto.ReelDto
import com.zolie.app.core.network.dto.SuggestionItemDto
import com.zolie.app.core.network.dto.SuggestionsDto
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.feature.home.HomeDiscoverViewModel
import com.zolie.app.feature.home.HomeModule
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private fun user(id: String, isMe: Boolean? = null) =
    UserSummaryDto(id = id, username = "u$id", displayName = "User $id", isMe = isMe)

private class DiscoverExploreApi : ExploreApi by unimplemented() {
    var calls = 0
    var handler: suspend () -> SuggestionsDto = { SuggestionsDto() }
    override suspend fun suggestedUsers(limit: Int?): SuggestionsDto {
        calls++
        return handler()
    }
}

private class DiscoverHashtagsApi : HashtagsApi by unimplemented() {
    var handler: suspend () -> List<HashtagDto> = { emptyList() }
    override suspend fun trending(): List<HashtagDto> = handler()
}

private class DiscoverReelsApi : ReelsApi by unimplemented() {
    var handler: suspend () -> CursorPageDto<ReelDto> = { CursorPageDto() }
    override suspend fun feed(tab: String?, cursor: String?, limit: Int?): CursorPageDto<ReelDto> = handler()
}

@OptIn(ExperimentalCoroutinesApi::class)
class HomeDiscoverViewModelTest : MainDispatcherTest() {
    private val explore = DiscoverExploreApi()
    private val hashtags = DiscoverHashtagsApi()
    private val reels = DiscoverReelsApi()

    private fun vm(signedIn: Boolean = true) =
        HomeDiscoverViewModel(explore, hashtags, reels, NetworkClient.createJson(), signedIn)

    private fun reel(id: String, thumb: String? = null, video: String? = null) =
        ReelDto(id = id, author = user("a"), thumbnailUrl = thumb, videoUrl = video)

    @Test
    fun peopleLoadedOnlyWhenSignedInAndMeFiltered() = test {
        explore.handler = {
            SuggestionsDto(listOf(
                SuggestionItemDto(user("1")),
                SuggestionItemDto(user("2", isMe = true)),
                SuggestionItemDto(user("3", isMe = false))
            ))
        }
        val v = vm()
        runCurrent()
        assertEquals(listOf("1", "3"), v.people.map { it.user.id })
    }

    @Test
    fun signedOutSkipsPeopleCall() = test {
        val v = vm(signedIn = false)
        runCurrent()
        assertEquals(0, explore.calls)
        assertTrue(v.people.isEmpty())
    }

    @Test
    fun tagsDropBlankAndCapAtTen() = test {
        hashtags.handler = {
            listOf(HashtagDto(""), HashtagDto("  ")) + (1..15).map { HashtagDto("t$it", it.toLong()) }
        }
        val v = vm()
        runCurrent()
        assertEquals(10, v.tags.size)
        assertEquals("t1", v.tags.first().tag)
    }

    @Test
    fun clipsDropItemsWithoutThumbnailOrVideo() = test {
        reels.handler = {
            CursorPageDto(listOf(
                reel("none"),
                reel("blank", thumb = " ", video = ""),
                reel("thumb", thumb = "t"),
                reel("video", video = "v")
            ))
        }
        val v = vm()
        runCurrent()
        assertEquals(listOf("thumb", "video"), v.clips.map { it.id })
    }

    @Test
    fun failedCallsLeaveListsEmptyAndModulesHidden() = test {
        explore.handler = { throw IOException("down") }
        hashtags.handler = { throw IOException("down") }
        reels.handler = { throw IOException("down") }
        val v = vm()
        runCurrent()
        assertTrue(v.people.isEmpty() && v.tags.isEmpty() && v.clips.isEmpty())
        assertTrue(v.available().isEmpty())
    }

    @Test
    fun oneFailureDoesNotAffectOtherModules() = test {
        explore.handler = { throw IOException("down") }
        hashtags.handler = { listOf(HashtagDto("a")) }
        val v = vm()
        runCurrent()
        assertEquals(listOf(HomeModule.TAGS), v.available())
    }
}
