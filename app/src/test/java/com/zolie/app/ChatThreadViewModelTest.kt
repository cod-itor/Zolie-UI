package com.zolie.app

import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.MessageDto
import com.zolie.app.core.network.dto.MessageReactionDto
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.feature.chat.ChatMessage
import com.zolie.app.feature.chat.ChatRules
import com.zolie.app.feature.chat.ChatThreadViewModel
import com.zolie.app.feature.chat.SendState
import com.zolie.app.feature.chat.ThreadItem
import com.zolie.app.feature.chat.Tick
import java.io.IOException
import java.time.Instant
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
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class ChatThreadViewModelTest {
    private val env = ChatTestEnv()
    private val minute = 60_000L
    private var now = Instant.parse("2026-12-24T12:00:00Z").toEpochMilli()
    private var idCounter = 0
    private var stored: List<MessageDto> = emptyList()

    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        env.chat.getConversationHandler = { conversation(it) }
        env.chat.listMessagesHandler = { _, _ -> CursorPageDto(stored) }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun iso(offset: Long) = ChatRules.formatIso(now + offset)

    private fun TestScope.viewModel(): ChatThreadViewModel =
        ChatThreadViewModel(
            conversationId = "c1",
            repository = env.repository,
            realtime = env.realtime,
            myId = "me",
            clock = { now },
            newClientId = { "cid${++idCounter}" }
        ).also { runCurrent() }

    private fun ChatThreadViewModel.item(id: String): ChatMessage = messages.items.first { it.id == id }

    private fun ChatThreadViewModel.type(text: String) {
        onComposerChange(text)
    }

    @Test
    fun sendAddsOptimisticBubbleThenReplacesWithServerMessage() = runTest {
        val vm = viewModel()
        val gate = CompletableDeferred<Unit>()
        env.chat.sendHandler = { conversationId, body ->
            gate.await()
            chatMessage("srv-1", conversationId = conversationId, senderId = "me", text = body.text, clientMessageId = body.clientMessageId, createdAt = iso(0))
        }
        vm.type("hello")
        vm.send()
        val pending = vm.messages.items.single()
        assertEquals("local:cid1", pending.id)
        assertEquals(SendState.SENDING, pending.sendState)
        assertEquals("", vm.composer)
        gate.complete(Unit)
        runCurrent()
        val sent = vm.messages.items.single()
        assertEquals("srv-1", sent.id)
        assertEquals(SendState.SENT, sent.sendState)
        assertEquals("cid1", env.chat.sentBodies.single().clientMessageId)
    }

    @Test
    fun failedSendIsMarkedFailedAndRetrySucceeds() = runTest {
        val vm = viewModel()
        env.chat.sendHandler = { _, _ -> throw IOException("offline") }
        vm.type("hello")
        vm.send()
        runCurrent()
        val failed = vm.messages.items.single()
        assertEquals(SendState.FAILED, failed.sendState)

        env.chat.sendHandler = { conversationId, body ->
            chatMessage("srv-1", conversationId = conversationId, senderId = "me", text = body.text, clientMessageId = body.clientMessageId, createdAt = iso(0))
        }
        vm.retry(failed)
        assertEquals(SendState.SENDING, vm.messages.items.single().sendState)
        runCurrent()
        assertEquals(1, vm.messages.items.size)
        assertEquals("srv-1", vm.messages.items.single().id)
        assertEquals(2, env.chat.sentBodies.size)
        assertEquals("cid1", env.chat.sentBodies.last().clientMessageId)
    }

    @Test
    fun realtimeEchoBeforeRestResponseDoesNotDuplicate() = runTest {
        val vm = viewModel()
        val gate = CompletableDeferred<Unit>()
        val server = chatMessage("srv-1", senderId = "me", text = "hello", clientMessageId = "cid1", createdAt = iso(0))
        env.chat.sendHandler = { _, _ ->
            gate.await()
            server
        }
        vm.type("hello")
        vm.send()
        runCurrent()
        env.realtime.emit(RealtimeEvent.NewMessage(server))
        runCurrent()
        assertEquals(listOf("srv-1"), vm.messages.items.map { it.id })
        gate.complete(Unit)
        runCurrent()
        assertEquals(listOf("srv-1"), vm.messages.items.map { it.id })
        assertEquals(SendState.SENT, vm.messages.items.single().sendState)
    }

    @Test
    fun incomingMessageMarksDeliveredAndReadWhenVisibleAtBottom() = runTest {
        val vm = viewModel()
        env.realtime.emit(RealtimeEvent.NewMessage(chatMessage("m9", senderId = "u2", createdAt = iso(0))))
        runCurrent()
        assertEquals(listOf("c1" to "m9"), env.realtime.deliveredCalls)
        assertEquals(listOf("c1" to "m9"), env.realtime.readCalls)
        assertEquals(0, vm.newMessagesWhileAway)
        assertTrue(env.chat.readBodies.isEmpty())
    }

    @Test
    fun incomingMessageFallsBackToRestMarkReadWhenRealtimeRefuses() = runTest {
        viewModel()
        env.realtime.readResult = false
        env.realtime.emit(RealtimeEvent.NewMessage(chatMessage("m9", senderId = "u2", createdAt = iso(0))))
        runCurrent()
        assertEquals(listOf("m9"), env.chat.readBodies.map { it.lastReadMessageId })
    }

    @Test
    fun incomingWhileAwayCountsAndResetsAtBottom() = runTest {
        val vm = viewModel()
        vm.setAtBottom(false)
        env.realtime.emit(RealtimeEvent.NewMessage(chatMessage("m1", senderId = "u2", createdAt = iso(0))))
        env.realtime.emit(RealtimeEvent.NewMessage(chatMessage("m2", senderId = "u2", createdAt = iso(1000))))
        runCurrent()
        assertEquals(2, vm.newMessagesWhileAway)
        assertTrue(env.realtime.readCalls.isEmpty())
        assertEquals(2, env.realtime.deliveredCalls.size)
        vm.setAtBottom(true)
        assertEquals(0, vm.newMessagesWhileAway)
    }

    @Test
    fun reactAddsThenSameEmojiRemoves() = runTest {
        stored = listOf(chatMessage("m1", senderId = "u2", createdAt = iso(-minute)))
        val vm = viewModel()
        env.chat.reactHandler = { id, body -> chatMessage(id, senderId = "u2", createdAt = iso(-minute)).copy(reactions = listOf(MessageReactionDto("me", body.reaction))) }
        env.chat.removeReactionHandler = { id -> chatMessage(id, senderId = "u2", createdAt = iso(-minute)) }
        vm.react(vm.item("m1"), "🔥")
        assertEquals(listOf("🔥"), vm.item("m1").dto.reactions.map { it.emoji })
        runCurrent()
        assertEquals(listOf("m1" to "🔥"), env.chat.reactCalls)
        vm.react(vm.item("m1"), "🔥")
        assertTrue(vm.item("m1").dto.reactions.isEmpty())
        runCurrent()
        assertEquals(listOf("m1"), env.chat.removeReactionCalls)
        assertTrue(vm.item("m1").dto.reactions.isEmpty())
    }

    @Test
    fun reactRollsBackOnFailure() = runTest {
        stored = listOf(chatMessage("m1", senderId = "u2", createdAt = iso(-minute)))
        val vm = viewModel()
        env.chat.reactHandler = { _, _ -> throw IOException("offline") }
        vm.react(vm.item("m1"), "🔥")
        assertEquals(1, vm.item("m1").dto.reactions.size)
        runCurrent()
        assertTrue(vm.item("m1").dto.reactions.isEmpty())
        assertNotNull(vm.notice)
    }

    @Test
    fun startEditOnlyWithinWindow() = runTest {
        stored = listOf(
            chatMessage("fresh", senderId = "me", createdAt = iso(-5 * minute), text = "fresh text"),
            chatMessage("stale", senderId = "me", createdAt = iso(-16 * minute), text = "stale text")
        )
        val vm = viewModel()
        vm.startEdit(vm.item("stale"))
        assertNull(vm.editing)
        vm.startEdit(vm.item("fresh"))
        assertEquals("fresh", vm.editing?.id)
        assertEquals("fresh text", vm.composer)
    }

    @Test
    fun sendWhileEditingCallsEditMessage() = runTest {
        stored = listOf(chatMessage("fresh", senderId = "me", createdAt = iso(-minute), text = "old"))
        val vm = viewModel()
        vm.startEdit(vm.item("fresh"))
        vm.type("new text")
        vm.send()
        runCurrent()
        assertEquals(listOf("fresh" to "new text"), env.chat.editCalls)
        assertTrue(env.chat.sentBodies.isEmpty())
        assertNull(vm.editing)
        assertEquals("new text", vm.item("fresh").dto.text)
    }

    @Test
    fun unsendRemovesOptimisticallyAndRollsBackOnFailure() = runTest {
        stored = listOf(chatMessage("m1", senderId = "me", createdAt = iso(-minute), text = "secret"))
        val vm = viewModel()
        env.chat.deleteMessageHandler = { _, _ -> throw IOException("offline") }
        vm.unsend(vm.item("m1"))
        assertTrue(vm.item("m1").dto.removed)
        assertNull(vm.item("m1").dto.text)
        runCurrent()
        assertFalse(vm.item("m1").dto.removed)
        assertEquals("secret", vm.item("m1").dto.text)
        assertNotNull(vm.notice)
        assertEquals(listOf("m1" to "everyone"), env.chat.deleteCalls)
    }

    @Test
    fun deleteForMeRemovesTheMessage() = runTest {
        stored = listOf(chatMessage("m1", senderId = "u2"), chatMessage("m2", senderId = "u2", createdAt = iso(-minute)))
        val vm = viewModel()
        vm.deleteForMe(vm.item("m1"))
        assertEquals(listOf("m2"), vm.messages.items.map { it.id })
        runCurrent()
        assertEquals(listOf("m1" to "me"), env.chat.deleteCalls)
        assertEquals(listOf("m2"), vm.messages.items.map { it.id })
    }

    @Test
    fun messageRemovedMarksOrDropsDependingOnScope() = runTest {
        stored = listOf(chatMessage("m1", senderId = "u2"), chatMessage("m2", senderId = "u2", createdAt = iso(-minute)))
        val vm = viewModel()
        env.realtime.emit(RealtimeEvent.MessageRemoved("c1", "m1", forEveryone = true))
        env.realtime.emit(RealtimeEvent.MessageRemoved("c1", "m2", forEveryone = false))
        runCurrent()
        assertEquals(listOf("m1"), vm.messages.items.map { it.id })
        assertTrue(vm.item("m1").dto.removed)
        assertNull(vm.item("m1").dto.text)
    }

    @Test
    fun readReceiptTurnsNewestOwnTickToSeen() = runTest {
        val created = iso(-minute)
        stored = listOf(chatMessage("m1", senderId = "me", createdAt = created))
        val vm = viewModel()
        fun tick() = vm.threadItems().filterIsInstance<ThreadItem.Bubble>().single().tick
        assertEquals(Tick.SENT, tick())
        env.realtime.emit(RealtimeEvent.ReadReceipt("c1", "u2", iso(0)))
        runCurrent()
        assertEquals(Tick.SEEN, tick())
    }

    @Test
    fun deliveryReceiptTurnsTickToDelivered() = runTest {
        stored = listOf(chatMessage("m1", senderId = "me", createdAt = iso(-minute)))
        val vm = viewModel()
        env.realtime.emit(RealtimeEvent.DeliveryReceipt("c1", "u2", iso(0)))
        runCurrent()
        assertEquals(Tick.DELIVERED, vm.threadItems().filterIsInstance<ThreadItem.Bubble>().single().tick)
    }

    @Test
    fun typingEventAddsUserThenClearsAfterFiveSeconds() = runTest {
        val vm = viewModel()
        env.realtime.emit(RealtimeEvent.Typing("c1", "u2", true))
        runCurrent()
        assertEquals(setOf("u2"), vm.typingUserIds)
        advanceTimeBy(4_999)
        runCurrent()
        assertEquals(setOf("u2"), vm.typingUserIds)
        advanceTimeBy(2)
        runCurrent()
        assertTrue(vm.typingUserIds.isEmpty())
    }

    @Test
    fun ownTypingEventIsIgnored() = runTest {
        val vm = viewModel()
        env.realtime.emit(RealtimeEvent.Typing("c1", "me", true))
        runCurrent()
        assertTrue(vm.typingUserIds.isEmpty())
    }

    @Test
    fun composerThrottlesTypingAndSendsFalseWhenCleared() = runTest {
        val vm = viewModel()
        vm.onComposerChange("a")
        vm.onComposerChange("ab")
        assertEquals(listOf("c1" to true), env.realtime.typingCalls)
        now += 3_000
        vm.onComposerChange("abc")
        assertEquals(listOf("c1" to true, "c1" to true), env.realtime.typingCalls)
        vm.onComposerChange("")
        assertEquals("c1" to false, env.realtime.typingCalls.last())
        assertEquals(3, env.realtime.typingCalls.size)
    }

    @Test
    fun forwardCapsAtFiveConversations() = runTest {
        stored = listOf(chatMessage("m1", senderId = "u2"))
        val vm = viewModel()
        var done = false
        vm.forward(vm.item("m1"), (1..7).map { "t$it" }) { done = true }
        runCurrent()
        assertEquals(5, env.chat.forwardCalls.single().second.size)
        assertEquals(listOf("t1", "t2", "t3", "t4", "t5"), env.chat.forwardCalls.single().second)
        assertTrue(done)
    }

    @Test
    fun conversationRemovedClosesThread() = runTest {
        val vm = viewModel()
        assertFalse(vm.closed)
        env.realtime.emit(RealtimeEvent.ConversationChanged("c1", "removed"))
        runCurrent()
        assertTrue(vm.closed)
    }
}
