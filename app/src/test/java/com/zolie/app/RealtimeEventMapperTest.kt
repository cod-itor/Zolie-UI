package com.zolie.app

import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.realtime.PollOptionCount
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.core.realtime.RealtimeEventMapper
import com.zolie.app.core.realtime.RealtimeQueues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RealtimeEventMapperTest {
    private val mapper = RealtimeEventMapper(NetworkClient.createJson())

    private val message =
        """{"id":"m1","conversationId":"c1","senderId":"u1","sender":{"id":"u1","username":"dara","displayName":"Dara"},"type":"text","text":"hi","reactions":[],"createdAt":"2026-12-24T10:00:00Z","forwarded":false,"edited":false,"removed":false}"""

    private inline fun <reified T : RealtimeEvent> map(destination: String, body: String): T {
        val event = mapper.map(destination, body)
        assertTrue("Expected ${T::class.simpleName} but was $event", event is T)
        return event as T
    }

    private fun assertMaps(expected: RealtimeEvent, destination: String, body: String) {
        assertEquals(expected, mapper.map(destination, body))
    }

    private fun assertUnknown(destination: String, body: String) {
        assertMaps(RealtimeEvent.Unknown(destination, body), destination, body)
    }

    @Test
    fun bareMessageMapsToNewMessage() {
        val event = map<RealtimeEvent.NewMessage>(RealtimeQueues.MESSAGES, message)
        assertEquals("m1", event.message.id)
        assertEquals("c1", event.message.conversationId)
        assertEquals("hi", event.message.text)
        assertEquals("Dara", event.message.sender?.displayName)
    }

    @Test
    fun messageUpdatedMapsNestedMessage() {
        val event = map<RealtimeEvent.MessageUpdated>(
            RealtimeQueues.MESSAGES, """{"event":"message_updated","message":$message}"""
        )
        assertEquals("m1", event.message.id)
    }

    @Test
    fun messageRemovedMaps() {
        assertMaps(
            RealtimeEvent.MessageRemoved("c1", "m1", true),
            RealtimeQueues.MESSAGES,
            """{"event":"message_removed","conversationId":"c1","messageId":"m1","forEveryone":true}"""
        )
    }

    @Test
    fun ackMaps() {
        assertMaps(
            RealtimeEvent.MessageAck("cm1", "m1", "2026-12-24T10:00:00Z"),
            RealtimeQueues.ACKS,
            """{"clientMessageId":"cm1","messageId":"m1","createdAt":"2026-12-24T10:00:00Z"}"""
        )
    }

    @Test
    fun readReceiptMaps() {
        assertMaps(
            RealtimeEvent.ReadReceipt("c1", "u2", "2026-12-24T10:00:00Z"),
            RealtimeQueues.RECEIPTS,
            """{"conversationId":"c1","readerId":"u2","readUpTo":"2026-12-24T10:00:00Z","type":"read"}"""
        )
    }

    @Test
    fun deliveryReceiptMaps() {
        assertMaps(
            RealtimeEvent.DeliveryReceipt("c1", "u2", "2026-12-24T10:00:00Z"),
            RealtimeQueues.RECEIPTS,
            """{"type":"delivered","conversationId":"c1","userId":"u2","deliveredUpTo":"2026-12-24T10:00:00Z"}"""
        )
    }

    @Test
    fun reactionMapsWithAndWithoutEmoji() {
        assertMaps(
            RealtimeEvent.MessageReaction("c1", "m1", "u2", "🔥"),
            RealtimeQueues.REACTIONS,
            """{"conversationId":"c1","messageId":"m1","userId":"u2","emoji":"🔥"}"""
        )
        assertMaps(
            RealtimeEvent.MessageReaction("c1", "m1", "u2", null),
            RealtimeQueues.REACTIONS,
            """{"conversationId":"c1","messageId":"m1","userId":"u2","emoji":null}"""
        )
    }

    @Test
    fun conversationChangeMaps() {
        assertMaps(
            RealtimeEvent.ConversationChanged("c1", "members_changed"),
            RealtimeQueues.CONVERSATIONS,
            """{"conversationId":"c1","event":"members_changed"}"""
        )
    }

    @Test
    fun typingMaps() {
        assertMaps(
            RealtimeEvent.Typing("c1", "u2", true),
            RealtimeQueues.TYPING,
            """{"conversationId":"c1","userId":"u2","typing":true}"""
        )
    }

    @Test
    fun notificationMapsWithUnreadCount() {
        val event = map<RealtimeEvent.Notification>(
            RealtimeQueues.NOTIFICATIONS,
            """{"notification":{"id":"n1","type":"follow","actor":{"id":"u2","username":"sok","displayName":"Sok"},"targetType":"user","targetId":"u2","read":false,"createdAt":"2026-12-24T10:00:00Z"},"unreadCount":7}"""
        )
        assertEquals("n1", event.notification.id)
        assertEquals("follow", event.notification.type)
        assertEquals("sok", event.notification.actor?.username)
        assertEquals(7L, event.unreadCount)
    }

    @Test
    fun errorMaps() {
        assertMaps(
            RealtimeEvent.ServerError("FORBIDDEN", "Not allowed"),
            RealtimeQueues.ERRORS,
            """{"status":403,"code":"FORBIDDEN","message":"Not allowed"}"""
        )
    }

    @Test
    fun feedEventsMap() {
        assertMaps(
            RealtimeEvent.NewPost("p1", "u1", "2026-12-24T10:00:00Z"),
            RealtimeQueues.FEED,
            """{"type":"new_post","postId":"p1","authorId":"u1","createdAt":"2026-12-24T10:00:00Z"}"""
        )
        assertMaps(
            RealtimeEvent.PostRemoved("p1"),
            RealtimeQueues.FEED,
            """{"type":"post_removed","postId":"p1"}"""
        )
    }

    @Test
    fun storyEventsMap() {
        assertMaps(
            RealtimeEvent.NewStory("s1", "u1"),
            RealtimeQueues.STORIES,
            """{"type":"new_story","storyId":"s1","authorId":"u1"}"""
        )
        assertMaps(
            RealtimeEvent.StoryRemoved("s1", "u1"),
            RealtimeQueues.STORIES,
            """{"type":"story_removed","storyId":"s1","authorId":"u1"}"""
        )
    }

    @Test
    fun postStatsMap() {
        assertMaps(
            RealtimeEvent.Stats("reel", "r1", 5, 2, listOf("🔥", "💜")),
            RealtimeQueues.POSTS,
            """{"type":"stats","targetType":"reel","id":"r1","likeCount":5,"commentCount":2,"topReactions":["🔥","💜"]}"""
        )
    }

    @Test
    fun newCommentMaps() {
        assertMaps(
            RealtimeEvent.NewComment("post", "p1", "k1", "k0"),
            RealtimeQueues.POSTS,
            """{"type":"new_comment","targetType":"post","id":"p1","commentId":"k1","parentId":"k0"}"""
        )
        assertMaps(
            RealtimeEvent.NewComment("post", "p1", "k1", null),
            RealtimeQueues.POSTS,
            """{"type":"new_comment","targetType":"post","id":"p1","commentId":"k1","parentId":null}"""
        )
    }

    @Test
    fun pollMaps() {
        assertMaps(
            RealtimeEvent.PollUpdated("p1", 4, listOf(PollOptionCount("o1", 3, 75), PollOptionCount("o2", 1, 25))),
            RealtimeQueues.POSTS,
            """{"type":"poll","postId":"p1","totalVotes":4,"options":[{"id":"o1","voteCount":3,"percent":75},{"id":"o2","voteCount":1,"percent":25}]}"""
        )
    }

    @Test
    fun reelStatusMaps() {
        assertMaps(
            RealtimeEvent.ReelStatus("r1", "ready"),
            RealtimeQueues.MEDIA,
            """{"type":"reel_status","reelId":"r1","status":"ready"}"""
        )
    }

    @Test
    fun presenceMaps() {
        assertMaps(
            RealtimeEvent.Presence("u2", false, "2026-12-24T10:00:00Z"),
            RealtimeQueues.PRESENCE,
            """{"type":"presence","userId":"u2","online":false,"lastActiveAt":"2026-12-24T10:00:00Z"}"""
        )
    }

    @Test
    fun badJsonIsUnknownOnEveryQueue() {
        RealtimeQueues.ALL.forEach { queue ->
            assertUnknown(queue, "not json")
            assertUnknown(queue, "{")
            assertUnknown(queue, "[]")
            assertUnknown(queue, "{}")
        }
    }

    @Test
    fun unknownTypeOrDestinationIsUnknown() {
        assertUnknown(RealtimeQueues.MESSAGES, """{"event":"message_pinned"}""")
        assertUnknown(RealtimeQueues.FEED, """{"type":"other","postId":"p1"}""")
        assertUnknown(RealtimeQueues.STORIES, """{"type":"other","storyId":"s1"}""")
        assertUnknown(RealtimeQueues.POSTS, """{"type":"other"}""")
        assertUnknown("/user/queue/other", """{"type":"stats"}""")
    }
}
