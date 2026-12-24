package com.zolie.app

import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.network.api.FeedApi
import com.zolie.app.core.network.api.PostsApi
import com.zolie.app.core.network.dto.CommentDto
import com.zolie.app.core.network.dto.CreateCommentRequestDto
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.PinCommentRequestDto
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.feature.feed.CommentsViewModel
import com.zolie.app.feature.feed.FeedChange
import com.zolie.app.feature.feed.FeedMessage
import com.zolie.app.feature.feed.isSending
import com.zolie.app.feature.home.FeedRepository
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class CommentsViewModelTest : MainDispatcherTest() {
    private val api = CommentsApi()
    private val realtime = FakeFeedRealtime()
    private var post = testPost("p").copy(commentCount = 5)

    private fun viewModel(ownsPost: Boolean = false): CommentsViewModel {
        sync.register { if (it is FeedChange.Updated) post = it.transform(post) }
        return CommentsViewModel(
            postId = "p",
            me = testMe(),
            ownsPost = ownsPost,
            repository = FeedRepository(unimplemented<FeedApi>(), NetworkClient.createJson(), api),
            realtime = realtime,
            sync = sync
        )
    }

    private val CommentsViewModel.ids get() = pager.items.map { it.id }
    private fun CommentsViewModel.replyIds(parent: String) = threads[parent]?.items?.map { it.id }

    @Test
    fun aCommentAppearsBeforeTheServerAnswers() = test {
        val gate = CompletableDeferred<CommentDto>()
        api.add = { gate.await() }
        val vm = viewModel()
        runCurrent()

        vm.onDraftChange("  hello  ")
        vm.submit()
        runCurrent()

        assertTrue(vm.pager.items.first().isSending)
        assertEquals("hello", vm.pager.items.first().text)
        assertEquals("", vm.draft)
        assertEquals(6, post.commentCount)

        gate.complete(testComment("saved"))
        runCurrent()
        assertEquals(listOf("saved", "c1", "c2", "c3"), vm.ids)
        assertEquals(6, post.commentCount)
    }

    @Test
    fun aFailedCommentRestoresTheDraftAndCount() = test {
        api.add = { throw IOException("offline") }
        val messages = collectMessages()
        val vm = viewModel()
        runCurrent()

        vm.onDraftChange("hello")
        vm.submit()
        runCurrent()

        assertEquals(listOf("c1", "c2", "c3"), vm.ids)
        assertEquals("hello", vm.draft)
        assertEquals(5, post.commentCount)
        assertTrue(messages.single() is FeedMessage.Error)
    }

    @Test
    fun replyingToAReplyGoesToTheTopLevelThread() = test {
        api.replies = listOf(testComment("r1", "c2"))
        api.add = { testComment("saved", it.parentId) }
        val vm = viewModel()
        runCurrent()

        vm.startReply(api.replies.single())
        assertEquals("c2", vm.replyTo?.id)
        assertEquals("@user.u1 ", vm.draft)
        vm.onDraftChange("@user.u1 yes")
        vm.submit()
        runCurrent()

        assertEquals("c2", api.added.single().parentId)
        assertEquals(listOf("r1", "saved"), vm.replyIds("c2"))
        assertEquals(1, vm.pager.items.first { it.id == "c2" }.replyCount)
        assertEquals(listOf("c1", "c2", "c3"), vm.ids)
    }

    @Test
    fun aFailedDeleteRestoresTheCommentInPlace() = test {
        api.comments = listOf(testComment("c1"), testComment("c2").copy(replyCount = 2), testComment("c3"))
        api.delete = { throw IOException("offline") }
        val vm = viewModel()
        runCurrent()

        vm.delete(vm.pager.items[1])
        assertEquals(listOf("c1", "c3"), vm.ids)
        assertEquals(2, post.commentCount)
        runCurrent()

        assertEquals(listOf("c1", "c2", "c3"), vm.ids)
        assertEquals(5, post.commentCount)
    }

    @Test
    fun aFailedDeleteRestoresAReplyInPlace() = test {
        api.replies = listOf(testComment("r1", "c1"), testComment("r2", "c1"), testComment("r3", "c1"))
        api.delete = { throw IOException("offline") }
        val vm = viewModel()
        runCurrent()
        vm.loadReplies("c1")
        runCurrent()

        vm.delete(api.replies[0])
        runCurrent()

        assertEquals(listOf("r1", "r2", "r3"), vm.replyIds("c1"))
    }

    @Test
    fun pinningMovesTheCommentToTheTopAndAFailureUnpinsIt() = test {
        val gate = CompletableDeferred<CommentDto>()
        api.pin = { gate.await() }
        val vm = viewModel(ownsPost = true)
        runCurrent()

        vm.togglePin(vm.pager.items[2])
        runCurrent()
        assertEquals("c3", vm.ids.first())
        assertTrue(vm.pager.items.first().isPinned)

        gate.completeExceptionally(IOException("offline"))
        runCurrent()
        assertTrue(vm.pager.items.none { it.isPinned })
    }

    @Test
    fun approvingMovesAHiddenCommentIntoTheList() = test {
        api.hidden = listOf(testComment("h1"))
        val vm = viewModel(ownsPost = true)
        runCurrent()

        vm.approve(vm.hiddenPager.items.single())
        runCurrent()

        assertTrue(vm.hiddenPager.items.isEmpty())
        assertEquals("h1", vm.ids.first())
        assertEquals(6, post.commentCount)
    }

    @Test
    fun someoneElsesLiveCommentIsAdded() = test {
        val vm = viewModel()
        runCurrent()
        api.comments = listOf(testComment("live")) + api.comments

        realtime.emit(RealtimeEvent.NewComment("post", "p", "live", null))
        runCurrent()

        assertEquals(listOf("live", "c1", "c2", "c3"), vm.ids)
    }

    @Test
    fun myOwnCommentEchoedByRealtimeIsNotAddedTwice() = test {
        val gate = CompletableDeferred<CommentDto>()
        api.add = { gate.await() }
        val vm = viewModel()
        runCurrent()
        vm.onDraftChange("hello")
        vm.submit()
        runCurrent()

        api.comments = listOf(testComment("saved")) + api.comments
        realtime.emit(RealtimeEvent.NewComment("post", "p", "saved", null))
        runCurrent()
        gate.complete(testComment("saved"))
        runCurrent()
        realtime.emit(RealtimeEvent.NewComment("post", "p", "saved", null))
        runCurrent()

        assertEquals(listOf("saved", "c1", "c2", "c3"), vm.ids)
        assertEquals(1, api.listCalls)
    }

    private class CommentsApi : PostsApi by unimplemented() {
        var comments = listOf(testComment("c1"), testComment("c2"), testComment("c3"))
        var hidden = emptyList<CommentDto>()
        var replies = emptyList<CommentDto>()
        var listCalls = 0
        val added = mutableListOf<CreateCommentRequestDto>()
        var add: suspend (CreateCommentRequestDto) -> CommentDto = { testComment("saved", it.parentId) }
        var delete: () -> Unit = {}
        var pin: suspend () -> CommentDto = { testComment("c1") }

        override suspend fun listCommentsPage(id: String, sort: String?, cursor: String?, limit: Int?): CursorPageDto<CommentDto> {
            listCalls++
            return CursorPageDto(comments)
        }
        override suspend fun listHiddenComments(id: String, cursor: String?, limit: Int?) = CursorPageDto(hidden)
        override suspend fun listReplies(id: String, cursor: String?, limit: Int?) =
            CursorPageDto(replies.filter { it.parentId == id })
        override suspend fun addComment(postId: String, body: CreateCommentRequestDto): CommentDto {
            added += body
            return add(body)
        }
        override suspend fun deleteComment(id: String): Response<Unit> {
            delete()
            return Response.success(Unit)
        }
        override suspend fun pinComment(id: String, body: PinCommentRequestDto) = pin()
        override suspend fun approveComment(id: String) = testComment(id)
    }
}
