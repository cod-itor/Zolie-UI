package com.zolie.app

import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.network.api.EventsApi
import com.zolie.app.core.network.dto.RsvpRequestDto
import com.zolie.app.core.network.dto.RsvpStatusValues.GOING
import com.zolie.app.core.ui.dataOrNull
import com.zolie.app.feature.events.EventDetailViewModel
import com.zolie.app.feature.events.EventsRepository
import com.zolie.app.feature.feed.FeedMessage
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class EventViewModelsTest : MainDispatcherTest() {
    @Test
    fun aFailedRsvpIsRolledBack() = test {
        val gate = CompletableDeferred<Unit>()
        val api = object : EventsApi by unimplemented() {
            override suspend fun getEvent(id: String) = testEvent(id, going = 3)
            override suspend fun rsvp(id: String, body: RsvpRequestDto) = gate.await().let { testEvent(id) }
        }
        val messages = collectMessages()
        val vm = EventDetailViewModel("e1", EventsRepository(api, NetworkClient.createJson()), sync)
        runCurrent()

        vm.rsvp(GOING)
        runCurrent()
        assertEquals(GOING, vm.state.dataOrNull()?.myRsvp)
        assertEquals(4, vm.state.dataOrNull()?.goingCount)

        gate.completeExceptionally(IOException("offline"))
        runCurrent()

        assertNull(vm.state.dataOrNull()?.myRsvp)
        assertEquals(3, vm.state.dataOrNull()?.goingCount)
        assertTrue(messages.single() is FeedMessage.Error)
    }
}
