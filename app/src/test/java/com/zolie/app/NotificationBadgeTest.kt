package com.zolie.app

import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.realtime.RealtimeConnectionState
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.feature.notifications.NotificationBadge
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NotificationBadgeTest {
    private val api = FakeNotificationsApi()
    private val events = MutableSharedFlow<RealtimeEvent>(extraBufferCapacity = 8)
    private val connection = MutableStateFlow(RealtimeConnectionState.DISCONNECTED)
    private val readChanges = MutableSharedFlow<Unit>(extraBufferCapacity = 8)

    private fun TestScope.badge() = NotificationBadge(
        api = api,
        json = NetworkClient.createJson(),
        scope = backgroundScope,
        events = events,
        connection = connection,
        readChanges = readChanges
    ).also { runCurrent() }

    private fun live(count: Long) = RealtimeEvent.Notification(notification("live-$count"), count)

    @Test
    fun refreshLoadsTheServerCount() = runTest {
        api.unreadCountHandler = { 7L }
        val badge = badge()
        assertEquals(0L, badge.unreadCount.value)
        badge.refresh()
        runCurrent()
        assertEquals(7L, badge.unreadCount.value)
    }

    @Test
    fun realtimeCountWins() = runTest {
        val badge = badge()
        events.tryEmit(live(3))
        events.tryEmit(RealtimeEvent.PostRemoved("p1"))
        runCurrent()
        assertEquals(3L, badge.unreadCount.value)
        assertEquals(0, api.unreadCountCalls)
    }

    @Test
    fun connectingAndReadingReloadTheCount() = runTest {
        api.unreadCountHandler = { 4L }
        val badge = badge()
        connection.value = RealtimeConnectionState.CONNECTED
        runCurrent()
        assertEquals(4L, badge.unreadCount.value)
        api.unreadCountHandler = { 1L }
        readChanges.tryEmit(Unit)
        runCurrent()
        assertEquals(1L, badge.unreadCount.value)
    }

    @Test
    fun staleResponseIsReloadedWhenALiveEventArrives() = runTest {
        val gate = CompletableDeferred<Long>()
        api.unreadCountHandler = { if (api.unreadCountCalls == 1) gate.await() else 5L }
        val badge = badge()
        badge.refresh()
        runCurrent()
        events.tryEmit(live(5))
        runCurrent()
        assertEquals(5L, badge.unreadCount.value)
        gate.complete(4L)
        runCurrent()
        assertEquals(5L, badge.unreadCount.value)
        assertEquals(2, api.unreadCountCalls)
    }

    @Test
    fun failedRefreshKeepsTheCountAndExposesTheError() = runTest {
        val badge = badge()
        events.tryEmit(live(2))
        runCurrent()
        api.unreadCountHandler = { throw IOException("offline") }
        badge.refresh()
        runCurrent()
        assertEquals(2L, badge.unreadCount.value)
        assertNotNull(badge.error.value)
        api.unreadCountHandler = { 2L }
        badge.refresh()
        runCurrent()
        assertNull(badge.error.value)
    }

    @Test
    fun markAllSeenClearsAtOnceAndTellsTheServer() = runTest {
        val badge = badge()
        events.tryEmit(live(9))
        runCurrent()
        badge.markAllSeen()
        assertEquals(0L, badge.unreadCount.value)
        runCurrent()
        assertEquals(listOf<String?>(null), api.readRequests)
        assertEquals(0L, badge.unreadCount.value)
    }

    @Test
    fun failedMarkAllSeenRestoresTheCount() = runTest {
        api.markReadHandler = { testErrorResponse(500, "INTERNAL_ERROR", "boom") }
        val badge = badge()
        events.tryEmit(live(9))
        runCurrent()
        badge.markAllSeen()
        runCurrent()
        assertEquals(9L, badge.unreadCount.value)
        assertNotNull(badge.error.value)
    }

    @Test
    fun clearDropsTheCountAndCancelsLoading() = runTest {
        val gate = CompletableDeferred<Long>()
        api.unreadCountHandler = { gate.await() }
        val badge = badge()
        events.tryEmit(live(6))
        runCurrent()
        badge.refresh()
        runCurrent()
        badge.clear()
        gate.complete(6L)
        runCurrent()
        assertEquals(0L, badge.unreadCount.value)
        api.unreadCountHandler = { 1L }
        badge.refresh()
        runCurrent()
        assertEquals(1L, badge.unreadCount.value)
    }
}
