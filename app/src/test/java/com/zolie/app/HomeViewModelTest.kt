package com.zolie.app

import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.network.api.FeedApi
import com.zolie.app.core.network.api.PostsApi
import com.zolie.app.core.network.dto.CreatePostRequestDto
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.LikeResponseDto
import com.zolie.app.core.network.dto.PollDto
import com.zolie.app.core.network.dto.PollOptionDto
import com.zolie.app.core.network.dto.PollVoteRequestDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.ReactionRequestDto
import com.zolie.app.core.network.dto.SaveResponseDto
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.feature.feed.DEFAULT_REACTION
import com.zolie.app.feature.feed.FeedChange
import com.zolie.app.feature.feed.FeedMessage
import com.zolie.app.feature.feed.PostWatchSet
import com.zolie.app.feature.home.FeedRepository
import com.zolie.app.feature.home.HomeTab
import com.zolie.app.feature.home.HomeViewModel
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModelTest : MainDispatcherTest() {
    private val realtime = FakeFeedRealtime()
    private val feedApi = TabFeedApi()
    private val postsApi = HomePostsApi()

    private fun viewModel(isGuest: Boolean = false) = HomeViewModel(
        repository = FeedRepository(feedApi, NetworkClient.createJson(), postsApi),
        isGuest = isGuest,
        myId = "me",
        realtime = realtime,
        sync = sync,
        watchSet = PostWatchSet()
    )

    private val HomeViewModel.ids get() = pager.items.map { it.id }
    private val HomeViewModel.first get() = pager.items.first()

    @Test
    fun guestReadsThePublicFeed() = test {
        val vm = viewModel(isGuest = true)
        runCurrent()

        assertEquals(listOf("public"), feedApi.calls)
        assertEquals(listOf("a", "b"), vm.ids)
    }

    @Test
    fun eachTabLoadsOnlyTheFirstTimeItIsOpened() = test {
        val vm = viewModel()
        runCurrent()
        vm.selectTab(HomeTab.FOLLOWING)
        runCurrent()
        vm.selectTab(HomeTab.FOR_YOU)
        vm.selectTab(HomeTab.FOLLOWING)
        runCurrent()

        assertEquals(listOf("for_you", "following"), feedApi.calls)
    }

    @Test
    fun reactionShowsAtOnceAndTakesTheServerCount() = test {
        postsApi.like = { LikeResponseDto(liked = true, reaction = DEFAULT_REACTION, likeCount = 9) }
        val vm = viewModel()
        runCurrent()

        vm.actions.react("a")
        assertEquals(1, vm.first.likeCount)
        assertEquals(DEFAULT_REACTION, vm.first.myReaction)
        runCurrent()

        assertEquals(9, vm.first.likeCount)
    }

    @Test
    fun failedReactionIsRolledBack() = test {
        postsApi.like = { throw IOException("offline") }
        val messages = collectMessages()
        val vm = viewModel()
        runCurrent()

        vm.actions.react("a")
        runCurrent()

        assertEquals(0, vm.first.likeCount)
        assertFalse(vm.first.likedByMe)
        assertEquals(null, vm.first.myReaction)
        assertEquals(emptyList<String>(), vm.first.topReactions)
        assertTrue(messages.single() is FeedMessage.Error)
    }

    @Test
    fun failedReactionDoesNotLeaveItsEmojiInTheTopReactions() = test {
        feedApi.posts = listOf(testPost("a").copy(likeCount = 2, topReactions = listOf("🔥")))
        postsApi.like = { throw IOException("offline") }
        val vm = viewModel()
        runCurrent()

        vm.actions.react("a", "😂")
        runCurrent()

        assertEquals(2, vm.first.likeCount)
        assertEquals(listOf("🔥"), vm.first.topReactions)
    }

    @Test
    fun failedSaveIsRolledBack() = test {
        postsApi.save = { throw IOException("offline") }
        val vm = viewModel()
        runCurrent()

        vm.actions.toggleSave("a")
        assertTrue(vm.first.savedByMe)
        runCurrent()

        assertFalse(vm.first.savedByMe)
    }

    @Test
    fun failedPollVoteIsRolledBack() = test {
        val poll = PollDto(options = listOf(PollOptionDto("x", "X"), PollOptionDto("y", "Y")))
        feedApi.posts = listOf(testPost("a").copy(poll = poll))
        postsApi.vote = { throw IOException("offline") }
        val vm = viewModel()
        runCurrent()

        vm.actions.vote("a", "x")
        assertEquals(listOf("x"), vm.first.poll?.votedOptionIds)
        runCurrent()

        assertEquals(poll, vm.first.poll)
    }

    @Test
    fun failedHideBringsThePostBack() = test {
        postsApi.hide = { throw IOException("offline") }
        val vm = viewModel()
        runCurrent()

        vm.actions.setHidden("a", true)
        assertEquals(setOf("a"), vm.actions.hiddenIds)
        runCurrent()

        assertTrue(vm.actions.hiddenIds.isEmpty())
    }

    @Test
    fun newPostPillIgnoresMyOwnAndAlreadyShownPosts() = test {
        val vm = viewModel()
        runCurrent()

        realtime.emit(RealtimeEvent.NewPost("mine", "me", null))
        realtime.emit(RealtimeEvent.NewPost("a", "other", null))
        realtime.emit(RealtimeEvent.NewPost("n1", "other", null))
        realtime.emit(RealtimeEvent.NewPost("n2", "other", null))
        realtime.emit(RealtimeEvent.NewPost("n1", "other", null))
        runCurrent()

        assertEquals(listOf("n2", "n1"), vm.newPostIds)
    }

    @Test
    fun showNewPostsFetchesAndPrependsThem() = test {
        val vm = viewModel()
        runCurrent()
        realtime.emit(RealtimeEvent.NewPost("n1", "other", null))
        realtime.emit(RealtimeEvent.NewPost("n2", "other", null))
        runCurrent()

        vm.showNewPosts()
        runCurrent()

        assertEquals(listOf("n2", "n1", "a", "b"), vm.ids)
        assertTrue(vm.newPostIds.isEmpty())
        assertFalse(vm.isLoadingNewPosts)
    }

    @Test
    fun aDeletedNewPostIsDroppedFromThePill() = test {
        postsApi.get = { if (it == "gone") throw testHttpError(404, "NOT_FOUND", "gone") else testPost(it) }
        val messages = collectMessages()
        val vm = viewModel()
        runCurrent()
        realtime.emit(RealtimeEvent.NewPost("gone", "other", null))
        realtime.emit(RealtimeEvent.NewPost("n1", "other", null))
        runCurrent()

        vm.showNewPosts()
        runCurrent()

        assertEquals(listOf("n1", "a", "b"), vm.ids)
        assertTrue(vm.newPostIds.isEmpty())
        assertTrue(messages.isEmpty())
    }

    @Test
    fun aNewPostThatFailedToLoadStaysInThePill() = test {
        postsApi.get = { if (it == "n2") throw IOException("offline") else testPost(it) }
        val messages = collectMessages()
        val vm = viewModel()
        runCurrent()
        realtime.emit(RealtimeEvent.NewPost("n1", "other", null))
        realtime.emit(RealtimeEvent.NewPost("n2", "other", null))
        runCurrent()

        vm.showNewPosts()
        runCurrent()

        assertEquals(listOf("n1", "a", "b"), vm.ids)
        assertEquals(listOf("n2"), vm.newPostIds)
        assertTrue(messages.single() is FeedMessage.Error)
    }

    @Test
    fun postRemovedEventRemovesThePost() = test {
        val vm = viewModel()
        runCurrent()

        realtime.emit(RealtimeEvent.PostRemoved("a"))
        runCurrent()

        assertEquals(listOf("b"), vm.ids)
    }

    @Test
    fun changesFromOtherScreensReachTheFeed() = test {
        val vm = viewModel()
        runCurrent()

        sync.publish(FeedChange.Created(testPost("new", isMine = true)))
        assertEquals(listOf("new", "a", "b"), vm.ids)

        sync.publish(FeedChange.Updated("a") { it.copy(commentCount = 4) })
        assertEquals(4, vm.pager.items.first { it.id == "a" }.commentCount)

        sync.publish(FeedChange.Removed("b"))
        assertEquals(listOf("new", "a"), vm.ids)
    }

    private class TabFeedApi : FeedApi by unimplemented() {
        val calls = mutableListOf<String>()
        var posts = listOf(testPost("a"), testPost("b"))

        override suspend fun homeTab(tab: String, cursor: String?, limit: Int?): CursorPageDto<PostDto> {
            calls += tab
            return CursorPageDto(posts)
        }

        override suspend fun publicFeed(cursor: String?, limit: Int?): CursorPageDto<PostDto> {
            calls += "public"
            return CursorPageDto(posts)
        }
    }

    private class HomePostsApi : PostsApi by unimplemented() {
        var like: () -> LikeResponseDto = { LikeResponseDto(liked = true) }
        var save: () -> SaveResponseDto = { SaveResponseDto(true) }
        var vote: () -> PollDto = { PollDto() }
        var hide: () -> Unit = {}
        var get: (String) -> PostDto = { testPost(it) }

        override suspend fun likePost(postId: String, body: ReactionRequestDto) = like()
        override suspend fun savePost(postId: String) = save()
        override suspend fun votePoll(postId: String, body: PollVoteRequestDto) = vote()
        override suspend fun hidePost(id: String): Response<Unit> {
            hide()
            return Response.success(Unit)
        }
        override suspend fun getPost(id: String) = get(id)
    }
}
