package com.zolie.app

import com.zolie.app.core.realtime.RealtimeWatchRegistry
import org.junit.Assert.assertEquals
import org.junit.Test

class RealtimeWatchRegistryTest {
    private val sent = mutableListOf<Pair<List<String>, List<String>>>()
    private val registry = RealtimeWatchRegistry { posts, reels ->
        sent += posts to reels
        true
    }

    @Test
    fun ownersAreMergedSoOneScreenDoesNotOverwriteAnother() {
        registry.set("feed", posts = listOf("p1", "p2"))
        registry.set("clips", reels = listOf("r1"))

        assertEquals(listOf("p1", "p2") to listOf("r1"), sent.last())
    }

    @Test
    fun clearingAnOwnerKeepsTheOthers() {
        registry.set("feed", posts = listOf("p1"))
        registry.set("clips", reels = listOf("r1"))
        registry.clear("feed")

        assertEquals(emptyList<String>() to listOf("r1"), sent.last())
    }

    @Test
    fun unchangedSetIsNotResent() {
        registry.set("feed", posts = listOf("p1"))
        registry.set("feed", posts = listOf("p1"))

        assertEquals(1, sent.size)
    }

    @Test
    fun resendSendsTheCurrentUnionAndSkipsWhenEmpty() {
        registry.resend()
        assertEquals(0, sent.size)
        registry.set("detail", posts = listOf("p9"))
        registry.resend()
        assertEquals(listOf("p9") to emptyList<String>(), sent.last())
    }
}
