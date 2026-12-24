package com.zolie.app

import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.feature.chat.ChatBadge
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatBadgeTest {
    private val events = MutableSharedFlow<RealtimeEvent>(extraBufferCapacity = 8)
    private var count = 0L
    private var loads = 0

    private fun TestScope.badge() = ChatBadge(
        loadCount = {
            loads++
            ApiResult.Success(count)
        },
        events = events,
        myId = { "me" },
        scope = backgroundScope
    ).also { runCurrent() }

    @Test
    fun refreshSetsTheCount() = runTest {
        count = 4
        val badge = badge()
        badge.refresh()
        runCurrent()
        assertEquals(4L, badge.unreadCount.value)
    }

    @Test
    fun messageFromOtherTriggersDebouncedRefetch() = runTest {
        val badge = badge()
        count = 2
        events.tryEmit(RealtimeEvent.NewMessage(chatMessage("m1", senderId = "u2")))
        events.tryEmit(RealtimeEvent.NewMessage(chatMessage("m2", senderId = "u2")))
        runCurrent()
        advanceTimeBy(399)
        runCurrent()
        assertEquals(0, loads)
        advanceTimeBy(2)
        runCurrent()
        assertEquals(1, loads)
        assertEquals(2L, badge.unreadCount.value)
    }

    @Test
    fun ownMessageDoesNotRefetch() = runTest {
        val badge = badge()
        count = 9
        events.tryEmit(RealtimeEvent.NewMessage(chatMessage("m1", senderId = "me")))
        runCurrent()
        advanceTimeBy(1_000)
        runCurrent()
        assertEquals(0, loads)
        assertEquals(0L, badge.unreadCount.value)
    }
}
