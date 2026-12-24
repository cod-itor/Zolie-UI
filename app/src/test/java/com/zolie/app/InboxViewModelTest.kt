package com.zolie.app

import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.core.ui.UiState
import com.zolie.app.feature.chat.InboxFolder
import com.zolie.app.feature.chat.InboxViewModel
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InboxViewModelTest {
    private val env = ChatTestEnv()

    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        env.chat.listConversationsHandler = { folder, _, _ ->
            when (folder) {
                "requests" -> CursorPageDto(listOf(conversation("r1", isRequest = true)))
                else -> CursorPageDto(listOf(conversation("c1"), conversation("c2", lastMessageAt = "2026-12-23T10:00:00Z")))
            }
        }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.viewModel(): InboxViewModel =
        InboxViewModel(env.repository, env.realtime, "me").also { runCurrent() }

    @Test
    fun initialLoadPopulatesPagerAndRequestCount() = runTest {
        val vm = viewModel()
        assertEquals(listOf("c1", "c2"), vm.conversations.map { it.id })
        assertEquals(1, vm.requestCount)
    }

    @Test
    fun selectingRequestsReloadsWithRequestsFolder() = runTest {
        val vm = viewModel()
        vm.selectFolder(InboxFolder.REQUESTS)
        runCurrent()
        assertEquals("requests", env.chat.listFolders.last())
        assertEquals(listOf("r1"), vm.pager.items.map { it.id })
    }

    @Test
    fun togglePinIsOptimisticAndKeptOnSuccess() = runTest {
        val vm = viewModel()
        val gate = CompletableDeferred<Unit>()
        env.chat.pinHandler = { _, _ ->
            gate.await()
            retrofit2.Response.success(Unit)
        }
        vm.togglePin(vm.pager.items.first { it.id == "c2" })
        assertTrue(vm.pager.items.first { it.id == "c2" }.pinned)
        gate.complete(Unit)
        runCurrent()
        assertTrue(vm.pager.items.first { it.id == "c2" }.pinned)
        assertEquals(listOf("pin c2"), env.chat.pinCalls)
        assertNull(vm.notice)
    }

    @Test
    fun togglePinRollsBackAndNotifiesOnFailure() = runTest {
        val vm = viewModel()
        env.chat.pinHandler = { _, _ -> throw IOException("offline") }
        vm.togglePin(vm.pager.items.first { it.id == "c2" })
        assertTrue(vm.pager.items.first { it.id == "c2" }.pinned)
        runCurrent()
        assertFalse(vm.pager.items.first { it.id == "c2" }.pinned)
        assertNotNull(vm.notice)
    }

    @Test
    fun deleteRollsBackOnFailure() = runTest {
        val vm = viewModel()
        env.chat.deleteConversationHandler = { throw IOException("offline") }
        vm.delete(vm.pager.items.first { it.id == "c1" })
        assertEquals(listOf("c2"), vm.pager.items.map { it.id })
        runCurrent()
        assertEquals(setOf("c1", "c2"), vm.pager.items.map { it.id }.toSet())
        assertNotNull(vm.notice)
    }

    @Test
    fun acceptRemovesConversationAndInvokesCallback() = runTest {
        val vm = viewModel()
        var accepted: String? = null
        vm.accept(vm.pager.items.first { it.id == "c1" }) { accepted = it }
        runCurrent()
        assertEquals("c1", accepted)
        assertEquals(listOf("c2"), vm.pager.items.map { it.id })
        assertEquals(0, vm.requestCount)
    }

    @Test
    fun newMessageFromOtherUpdatesLastMessageAndBumpsUnread() = runTest {
        val vm = viewModel()
        env.realtime.emit(RealtimeEvent.NewMessage(chatMessage("m1", conversationId = "c1", senderId = "u2")))
        runCurrent()
        val c1 = vm.pager.items.first { it.id == "c1" }
        assertEquals("m1", c1.lastMessage?.id)
        assertEquals(1L, c1.unreadCount)
    }

    @Test
    fun newMessageDoesNotBumpWhenOwnOrOpen() = runTest {
        val vm = viewModel()
        env.realtime.emit(RealtimeEvent.NewMessage(chatMessage("m1", conversationId = "c1", senderId = "me")))
        runCurrent()
        assertEquals(0L, vm.pager.items.first { it.id == "c1" }.unreadCount)
        vm.openConversationId = "c2"
        env.realtime.emit(RealtimeEvent.NewMessage(chatMessage("m2", conversationId = "c2", senderId = "u2")))
        runCurrent()
        val c2 = vm.pager.items.first { it.id == "c2" }
        assertEquals("m2", c2.lastMessage?.id)
        assertEquals(0L, c2.unreadCount)
    }

    @Test
    fun newMessageForUnknownConversationFetchesAndPrepends() = runTest {
        val vm = viewModel()
        env.chat.getConversationHandler = { conversation(it, unread = 1) }
        env.realtime.emit(RealtimeEvent.NewMessage(chatMessage("m9", conversationId = "c9", senderId = "u2")))
        runCurrent()
        assertEquals(listOf("c9"), env.chat.fetchedConversations)
        assertEquals("c9", vm.pager.items.first().id)
        assertEquals(3, vm.pager.items.size)
    }

    @Test
    fun conversationChangedRemovedAndPinned() = runTest {
        val vm = viewModel()
        env.realtime.emit(RealtimeEvent.ConversationChanged("c2", "pinned"))
        runCurrent()
        assertTrue(vm.pager.items.first { it.id == "c2" }.pinned)
        assertEquals("c2", vm.conversations.first().id)
        env.realtime.emit(RealtimeEvent.ConversationChanged("c1", "removed"))
        runCurrent()
        assertEquals(listOf("c2"), vm.pager.items.map { it.id })
    }

    @Test
    fun saveNoteRejectsOverlongTextAndCallsApiOtherwise() = runTest {
        val vm = viewModel()
        var done = 0
        vm.saveNote("x".repeat(61)) { done++ }
        runCurrent()
        assertTrue(env.notes.setCalls.isEmpty())
        assertEquals(0, done)
        vm.saveNote("  hello  ") { done++ }
        runCurrent()
        assertEquals(listOf("hello"), env.notes.setCalls)
        assertEquals(1, done)
        assertEquals("hello", vm.myNote?.text)
    }

    @Test
    fun searchDebouncesAndShowsContentThenEmptyThenError() = runTest {
        val vm = viewModel()
        env.chat.listConversationsHandler = { folder, query, _ ->
            if (query == "none") CursorPageDto() else CursorPageDto(listOf(conversation("hit")))
        }
        env.chat.searchMessagesHandler = { query ->
            when (query) {
                "boom" -> throw IOException("offline")
                "hit" -> CursorPageDto(listOf(chatMessage("sm1")))
                else -> CursorPageDto()
            }
        }
        val before = env.chat.listQueries.size
        vm.onQueryChange("hit")
        assertTrue(vm.search is UiState.Loading)
        advanceTimeBy(299)
        runCurrent()
        assertEquals(before, env.chat.listQueries.size)
        advanceTimeBy(2)
        runCurrent()
        assertTrue(vm.search is UiState.Content)

        vm.onQueryChange("none")
        advanceTimeBy(301)
        runCurrent()
        assertTrue(vm.search is UiState.Empty)

        vm.onQueryChange("boom")
        advanceTimeBy(301)
        runCurrent()
        assertTrue(vm.search is UiState.Error)

        vm.onQueryChange("")
        assertNull(vm.search)
    }
}
