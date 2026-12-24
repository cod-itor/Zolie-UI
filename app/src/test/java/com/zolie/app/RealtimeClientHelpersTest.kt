package com.zolie.app

import com.zolie.app.core.realtime.RealtimeClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RealtimeClientHelpersTest {
    @Test
    fun socketUrlUsesSecureSchemeAndDropsApiPath() {
        assertEquals(
            "wss://zolie-api.ditarector.tech/ws",
            RealtimeClient.socketUrlFor("https://zolie-api.ditarector.tech/api/v1/")
        )
    }

    @Test
    fun socketUrlKeepsCustomPortAndDropsDefaultPort() {
        assertEquals("ws://10.0.2.2:8080/ws", RealtimeClient.socketUrlFor("http://10.0.2.2:8080/api/v1/"))
        assertEquals("ws://example.com/ws", RealtimeClient.socketUrlFor("http://example.com:80/api/v1/"))
        assertEquals("wss://example.com:8443/ws", RealtimeClient.socketUrlFor("https://example.com:8443/"))
    }

    @Test
    fun heartbeatIsZeroWhenServerDoesNotWantOne() {
        assertEquals(0L, RealtimeClient.negotiatedHeartbeat(null))
        assertEquals(0L, RealtimeClient.negotiatedHeartbeat("10000"))
        assertEquals(0L, RealtimeClient.negotiatedHeartbeat("10000,0"))
        assertEquals(0L, RealtimeClient.negotiatedHeartbeat("a,b"))
    }

    @Test
    fun heartbeatIsTheSlowerOfClientAndServer() {
        assertEquals(20_000L, RealtimeClient.negotiatedHeartbeat("0,10000"))
        assertEquals(20_000L, RealtimeClient.negotiatedHeartbeat("10000, 20000"))
        assertEquals(45_000L, RealtimeClient.negotiatedHeartbeat("10000,45000"))
    }

    @Test
    fun backoffStaysWithinBoundsAndNeverExceedsThirtySeconds() {
        val bounds = mapOf(
            0 to 500L..1_000L,
            1 to 1_000L..2_000L,
            2 to 2_000L..4_000L,
            3 to 4_000L..8_000L,
            4 to 8_000L..16_000L,
            5 to 15_000L..30_000L,
            6 to 15_000L..30_000L,
            100 to 15_000L..30_000L,
            Int.MAX_VALUE to 15_000L..30_000L
        )
        bounds.forEach { (attempt, range) ->
            repeat(500) {
                val delay = RealtimeClient.backoffMs(attempt)
                assertTrue("attempt $attempt gave $delay", delay in range)
            }
        }
    }
}
