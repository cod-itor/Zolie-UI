package com.zolie.app

import com.zolie.app.core.network.dto.MessageTypeValues
import com.zolie.app.feature.feed.ShareRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShareRulesTest {
    @Test fun toggleAddsNewTarget() {
        assertEquals(listOf("a"), ShareRules.toggle(emptyList(), "a"))
        assertEquals(listOf("a", "b"), ShareRules.toggle(listOf("a"), "b"))
    }

    @Test fun toggleRemovesExistingTarget() {
        assertEquals(listOf("b"), ShareRules.toggle(listOf("a", "b"), "a"))
    }

    @Test fun toggleRefusesSixthTarget() {
        val five = listOf("1", "2", "3", "4", "5")
        assertEquals(5, ShareRules.MAX_TARGETS)
        assertEquals(five, ShareRules.toggle(five, "6"))
    }

    @Test fun toggleStillRemovesWhenFull() {
        val five = listOf("1", "2", "3", "4", "5")
        assertEquals(listOf("1", "2", "4", "5"), ShareRules.toggle(five, "3"))
    }

    @Test fun requestBuildsSharedPostMessage() {
        val r = ShareRules.request("post-1", "client-1")
        assertEquals("shared_post", r.type)
        assertEquals(MessageTypeValues.SHARED_POST, r.type)
        assertEquals("post-1", r.sharedPostId)
        assertEquals("client-1", r.clientMessageId)
        assertNull(r.text)
        assertNull(r.mediaId)
    }
}
