package com.zolie.app

import com.zolie.app.feature.feed.PostWatchSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PostWatchSetTest {
    private val set = PostWatchSet()

    @Test
    fun unionCoversEveryScreenWithoutDuplicates() {
        set.set("home", listOf("a", "b"))
        set.set("detail", listOf("b", "c"))

        assertEquals(listOf("b", "c", "a"), set.union())
    }

    @Test
    fun unionIsCappedAtFiftyWithTheNewestScreenFirst() {
        set.set("home", (1..50).map { "h$it" })
        set.set("detail", listOf("d"))

        assertEquals(50, set.union().size)
        assertEquals("d", set.union().first())
    }

    @Test
    fun clearingAScreenRemovesOnlyItsPostsAndReportsChanges() {
        assertTrue(set.set("home", listOf("a")))
        assertFalse(set.set("home", listOf("a")))
        assertTrue(set.set("detail", listOf("b")))

        assertTrue(set.set("detail", emptyList()))
        assertEquals(listOf("a"), set.union())
        assertFalse(set.set("unknown", emptyList()))
    }
}
