package com.zolie.app

import com.zolie.app.core.push.PushPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PushAvatarTest {
    @Test
    fun groupPictureWinsOverSender() {
        val payload = PushPayload(type = "new_message", senderAvatarUrl = "https://a/s.jpg", groupAvatarUrl = "https://a/g.jpg")
        assertEquals("https://a/g.jpg", payload.avatarUrl)
    }

    @Test
    fun senderPictureUsedForOneToOne() {
        assertEquals("https://a/s.jpg", PushPayload(type = "new_message", senderAvatarUrl = "https://a/s.jpg").avatarUrl)
    }

    @Test
    fun blankOrMissingFallsBackToInitials() {
        assertNull(PushPayload(type = "new_message").avatarUrl)
        assertNull(PushPayload(type = "new_message", senderAvatarUrl = "  ", groupAvatarUrl = "").avatarUrl)
        assertEquals("https://a/s.jpg", PushPayload(type = "new_message", senderAvatarUrl = "https://a/s.jpg", groupAvatarUrl = " ").avatarUrl)
    }

    @Test
    fun newFieldsAreParsedAndWrittenBack() {
        val data = mapOf(
            "type" to "message_request",
            "conversationId" to "c1",
            "senderId" to "u1",
            "senderAvatarUrl" to "https://a/s.jpg",
            "groupAvatarUrl" to "https://a/g.jpg"
        )
        val payload = PushPayload.fromData(data)!!
        assertEquals("u1", payload.senderId)
        assertEquals("https://a/s.jpg", payload.senderAvatarUrl)
        assertEquals("https://a/g.jpg", payload.groupAvatarUrl)
        assertEquals(data, payload.toData())
    }

    @Test
    fun missingNewFieldsStayNull() {
        val payload = PushPayload.fromData(mapOf("type" to "new_message", "conversationId" to "c1"))!!
        assertNull(payload.senderId)
        assertNull(payload.avatarUrl)
    }
}
