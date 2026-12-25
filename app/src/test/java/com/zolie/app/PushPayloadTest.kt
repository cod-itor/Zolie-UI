package com.zolie.app

import com.zolie.app.core.push.PushDestination
import com.zolie.app.core.push.PushKind
import com.zolie.app.core.push.PushPayload
import com.zolie.app.core.push.PushRouter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PushPayloadTest {
    @Test
    fun missingOrBlankTypeReturnsNull() {
        assertNull(PushPayload.fromData(emptyMap()))
        assertNull(PushPayload.fromData(mapOf("type" to "   ")))
        assertNull(PushPayload.fromData(mapOf("title" to "Hi")))
    }

    @Test
    fun typeIsLowercasedAndBlankValuesBecomeNull() {
        val payload = PushPayload.fromData(
            mapOf("type" to "NEW_MESSAGE", "title" to "  ", "body" to " Hello ", "conversationId" to "")
        )!!
        assertEquals("new_message", payload.type)
        assertNull(payload.title)
        assertEquals("Hello", payload.body)
        assertNull(payload.conversationId)
    }

    @Test
    fun allKeysAreMapped() {
        val payload = PushPayload.fromData(
            mapOf(
                "type" to "post_like",
                "title" to "t",
                "body" to "b",
                "conversationId" to "c1",
                "messageId" to "m1",
                "notificationId" to "n1",
                "targetType" to "post",
                "targetId" to "p1",
                "reelId" to "r1"
            )
        )
        assertEquals(
            PushPayload("post_like", "t", "b", "c1", "m1", "n1", "post", "p1", "r1"),
            payload
        )
    }

    @Test
    fun toDataRoundTrips() {
        val original = PushPayload("new_message", "t", "b", "c1", "m1", "n1", "post", "p1", "r1")
        assertEquals(original, PushPayload.fromData(original.toData()))
    }

    @Test
    fun toDataOmitsNullFields() {
        assertEquals(mapOf("type" to "follow"), PushPayload("follow").toData())
    }

    @Test
    fun kindMapsTypes() {
        assertEquals(PushKind.MESSAGE, PushPayload("new_message").kind)
        assertEquals(PushKind.REEL, PushPayload("reel_ready").kind)
        assertEquals(PushKind.REEL, PushPayload("upload_failed").kind)
        listOf("post_like", "comment", "follow", "match", "anything").forEach {
            assertEquals(PushKind.ACTIVITY, PushPayload(it).kind)
        }
    }

    @Test
    fun messageDestinationUsesConversationOrHome() {
        assertEquals(
            PushDestination.Conversation("c1"),
            PushDestination.from(PushPayload("new_message", conversationId = "c1"))
        )
        assertEquals(PushDestination.Inbox, PushDestination.from(PushPayload("new_message")))
    }

    @Test
    fun reelDestinationUsesReelOrHome() {
        assertEquals(PushDestination.Reel("r1"), PushDestination.from(PushPayload("reel_ready", reelId = "r1")))
        assertEquals(PushDestination.Home, PushDestination.from(PushPayload("upload_failed")))
    }

    @Test
    fun activityDestinationCarriesTargets() {
        assertEquals(
            PushDestination.Activity("n1", "post", "p1", "post_like"),
            PushDestination.from(PushPayload("post_like", notificationId = "n1", targetType = "post", targetId = "p1"))
        )
        assertEquals(
            PushDestination.Activity(null, null, null, "follow"),
            PushDestination.from(PushPayload("follow"))
        )
    }

    @Test
    fun routerOpensAndConsumes() {
        val router = PushRouter()
        assertNull(router.pending.value)
        router.open(PushPayload("new_message", conversationId = "c1"))
        assertEquals(PushDestination.Conversation("c1"), router.pending.value?.destination)
        router.open(PushPayload("reel_ready", reelId = "r1"))
        assertEquals(PushDestination.Reel("r1"), router.pending.value?.destination)
        router.consume(router.pending.value!!.id)
        assertNull(router.pending.value)
    }

    @org.junit.Test
    fun noPhoneNotificationWhileTheAppIsOnScreen() {
        org.junit.Assert.assertFalse(com.zolie.app.core.push.PushPayload.showWhileImportance(100))
        org.junit.Assert.assertTrue(com.zolie.app.core.push.PushPayload.showWhileImportance(125))
        org.junit.Assert.assertTrue(com.zolie.app.core.push.PushPayload.showWhileImportance(200))
        org.junit.Assert.assertTrue(com.zolie.app.core.push.PushPayload.showWhileImportance(400))
    }
}
