package com.zolie.app

import com.zolie.app.core.network.dto.MessageTypeValues
import com.zolie.app.core.network.dto.ReadStateDto
import com.zolie.app.feature.chat.ChatMessage
import com.zolie.app.feature.chat.ChatRules
import com.zolie.app.feature.chat.SendState
import com.zolie.app.feature.chat.ThreadItem
import com.zolie.app.feature.chat.Tick
import java.time.Instant
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatRulesTest {
    private val now = Instant.parse("2026-12-24T12:00:00Z").toEpochMilli()
    private val utc = TimeZone.getTimeZone("UTC")
    private val minute = 60_000L

    private fun at(millis: Long) = ChatRules.formatIso(millis)

    private fun own(
        id: String = "m",
        ageMs: Long = 0,
        type: String = MessageTypeValues.TEXT,
        removed: Boolean = false,
        state: SendState = SendState.SENT,
        sender: String? = "me"
    ) = ChatMessage(chatMessage(id, senderId = sender, createdAt = at(now - ageMs), type = type, removed = removed), state)

    @Test
    fun parseMillisHandlesFractionsAndOffsets() {
        val base = Instant.parse("2026-12-24T10:00:00Z").toEpochMilli()
        assertEquals(base, ChatRules.parseMillis("2026-12-24T10:00:00Z"))
        assertEquals(base + 123, ChatRules.parseMillis("2026-12-24T10:00:00.123Z"))
        assertEquals(base + 123, ChatRules.parseMillis("2026-12-24T10:00:00.123456Z"))
        assertEquals(base + 500, ChatRules.parseMillis("2026-12-24T10:00:00.5Z"))
        assertEquals(base, ChatRules.parseMillis("2026-12-24T10:00:00+00:00"))
        assertEquals(base + 120, ChatRules.parseMillis("2026-12-24T10:00:00.120000+00:00"))
    }

    @Test
    fun parseMillisRejectsGarbage() {
        assertNull(ChatRules.parseMillis("garbage"))
        assertNull(ChatRules.parseMillis(""))
        assertNull(ChatRules.parseMillis(null))
        assertNull(ChatRules.parseMillis("2026-13-45T10:00:00Z"))
    }

    @Test
    fun canEditOnlyOwnRecentText() {
        assertTrue(ChatRules.canEdit(own(ageMs = 14 * minute), "me", now))
        assertTrue(ChatRules.canEdit(own(ageMs = 15 * minute), "me", now))
        assertFalse(ChatRules.canEdit(own(ageMs = 16 * minute), "me", now))
        assertFalse(ChatRules.canEdit(own(sender = "u2"), "me", now))
        assertFalse(ChatRules.canEdit(own(type = MessageTypeValues.IMAGE), "me", now))
        assertFalse(ChatRules.canEdit(own(removed = true), "me", now))
        assertFalse(ChatRules.canEdit(own(state = SendState.SENDING), "me", now))
        assertFalse(ChatRules.canEdit(own(), null, now))
    }

    @Test
    fun canUnsendUsesOneHourWindowAndAllowedTypes() {
        assertTrue(ChatRules.canUnsend(own(ageMs = 59 * minute), "me", now))
        assertFalse(ChatRules.canUnsend(own(ageMs = 61 * minute), "me", now))
        assertTrue(ChatRules.canUnsend(own(type = MessageTypeValues.IMAGE), "me", now))
        assertTrue(ChatRules.canUnsend(own(type = MessageTypeValues.VOICE), "me", now))
        assertFalse(ChatRules.canUnsend(own(type = MessageTypeValues.SHARED_POST), "me", now))
        assertFalse(ChatRules.canUnsend(own(type = MessageTypeValues.SYSTEM), "me", now))
        assertFalse(ChatRules.canUnsend(own(sender = "u2"), "me", now))
        assertFalse(ChatRules.canUnsend(own(removed = true), "me", now))
    }

    @Test
    fun tickReflectsSendStateThenReceipts() {
        assertEquals(Tick.SENDING, ChatRules.tickFor(own(state = SendState.SENDING), "me", emptyList()))
        assertEquals(Tick.FAILED, ChatRules.tickFor(own(state = SendState.FAILED), "me", emptyList()))
        assertNull(ChatRules.tickFor(own(sender = "u2"), "me", emptyList()))
        val message = own(ageMs = 10_000)
        val created = ChatRules.parseMillis(message.dto.createdAt)!!
        assertEquals(Tick.SENT, ChatRules.tickFor(message, "me", emptyList()))
        assertEquals(Tick.SENT, ChatRules.tickFor(message, "me", listOf(ReadStateDto("u2"))))
        assertEquals(
            Tick.DELIVERED,
            ChatRules.tickFor(message, "me", listOf(ReadStateDto("u2", lastReadAt = at(created - 1), deliveredAt = at(created))))
        )
        assertEquals(
            Tick.SEEN,
            ChatRules.tickFor(message, "me", listOf(ReadStateDto("u2", lastReadAt = at(created), deliveredAt = at(created))))
        )
        assertEquals(Tick.SENT, ChatRules.tickFor(message, "me", listOf(ReadStateDto("me", lastReadAt = at(created + 1)))))
    }

    @Test
    fun receiptsOnlyMoveForward() {
        val first = ChatRules.applyReadReceipt(emptyList(), "u2", "2026-12-24T10:00:00Z")
        assertEquals("2026-12-24T10:00:00Z", first.single().lastReadAt)
        assertEquals("2026-12-24T10:00:00Z", first.single().deliveredAt)
        val stale = ChatRules.applyReadReceipt(first, "u2", "2026-12-24T09:00:00Z")
        assertEquals("2026-12-24T10:00:00Z", stale.single().lastReadAt)
        val newer = ChatRules.applyReadReceipt(first, "u2", "2026-12-24T11:00:00Z")
        assertEquals("2026-12-24T11:00:00Z", newer.single().lastReadAt)
        assertEquals(first, ChatRules.applyReadReceipt(first, "u2", null))

        val delivered = ChatRules.applyDeliveryReceipt(newer, "u2", "2026-12-24T10:30:00Z")
        assertEquals("2026-12-24T11:00:00Z", delivered.single().deliveredAt)
        val other = ChatRules.applyDeliveryReceipt(delivered, "u3", "2026-12-24T10:30:00Z")
        assertEquals(2, other.size)
    }

    @Test
    fun threadItemsAddDayHeadersDividerAndGroups() {
        fun msg(id: String, sender: String, time: String) = ChatMessage(chatMessage(id, senderId = sender, createdAt = time))
        val newestFirst = listOf(
            msg("e", "me", "2026-12-24T09:10:00Z"),
            msg("d", "me", "2026-12-24T09:00:00Z"),
            msg("c", "u2", "2026-12-23T10:03:00Z"),
            msg("b", "me", "2026-12-23T10:02:00Z"),
            msg("a", "me", "2026-12-23T10:00:00Z")
        )
        val items = ChatRules.buildThreadItems(newestFirst, "me", emptyList(), firstUnreadId = "c", zone = utc)
        val day1 = Instant.parse("2026-12-23T00:00:00Z").toEpochMilli()
        val day2 = Instant.parse("2026-12-24T00:00:00Z").toEpochMilli()
        assertEquals(
            listOf("m:e", "m:d", "day:$day2", "m:c", "unread", "m:b", "m:a", "day:$day1"),
            items.map { if (it is ThreadItem.Bubble) "m:${it.message.id}" else it.key }
        )
        val bubbles = items.filterIsInstance<ThreadItem.Bubble>().associateBy { it.message.id }
        assertTrue(bubbles.getValue("e").firstInGroup && bubbles.getValue("e").lastInGroup)
        assertTrue(bubbles.getValue("d").firstInGroup && bubbles.getValue("d").lastInGroup)
        assertFalse(bubbles.getValue("b").firstInGroup)
        assertTrue(bubbles.getValue("b").lastInGroup)
        assertTrue(bubbles.getValue("a").firstInGroup)
        assertFalse(bubbles.getValue("a").lastInGroup)
        assertEquals(Tick.SENT, bubbles.getValue("e").tick)
        assertNull(bubbles.getValue("d").tick)
        assertNull(bubbles.getValue("b").tick)
        assertNull(bubbles.getValue("c").tick)
    }

    @Test
    fun threadItemsGroupWithinFiveMinutesOnly() {
        fun msg(id: String, time: String) = ChatMessage(chatMessage(id, senderId = "u2", createdAt = time))
        val items = ChatRules.buildThreadItems(
            listOf(msg("c", "2026-12-24T10:11:00Z"), msg("b", "2026-12-24T10:05:00Z"), msg("a", "2026-12-24T10:00:00Z")),
            "me",
            emptyList(),
            null,
            utc
        )
        val bubbles = items.filterIsInstance<ThreadItem.Bubble>().associateBy { it.message.id }
        assertTrue(bubbles.getValue("c").firstInGroup)
        assertFalse(bubbles.getValue("b").firstInGroup)
        assertTrue(bubbles.getValue("b").lastInGroup)
        assertFalse(bubbles.getValue("a").lastInGroup)
    }

    @Test
    fun tickShownOnlyOnNewestSentOwnMessageAndLocalOnes() {
        val local = ChatMessage(chatMessage("local:x", senderId = "me", createdAt = at(now), clientMessageId = "x"), SendState.SENDING)
        val newestSent = ChatMessage(chatMessage("s2", senderId = "me", createdAt = at(now - minute)))
        val olderSent = ChatMessage(chatMessage("s1", senderId = "me", createdAt = at(now - 2 * minute)))
        val bubbles = ChatRules.buildThreadItems(listOf(local, newestSent, olderSent), "me", emptyList(), null, utc)
            .filterIsInstance<ThreadItem.Bubble>().associateBy { it.message.id }
        assertEquals(Tick.SENDING, bubbles.getValue("local:x").tick)
        assertEquals(Tick.SENT, bubbles.getValue("s2").tick)
        assertNull(bubbles.getValue("s1").tick)
    }

    @Test
    fun upsertDedupesById() {
        val a = ChatMessage(chatMessage("m1", createdAt = "2026-12-24T10:00:00Z", text = "old"))
        val updated = ChatMessage(chatMessage("m1", createdAt = "2026-12-24T10:00:00Z", text = "new"))
        val result = ChatRules.upsert(listOf(a), updated)
        assertEquals(1, result.size)
        assertEquals("new", result.single().dto.text)
    }

    @Test
    fun upsertReplacesOptimisticWithServerEchoAndKeepsLocalImage() {
        val local = ChatMessage(
            chatMessage("local:c1", senderId = "me", clientMessageId = "c1", type = MessageTypeValues.IMAGE),
            SendState.SENDING,
            localImageUri = "content://photo"
        )
        val echo = ChatMessage(chatMessage("srv-1", senderId = "me", clientMessageId = "c1", type = MessageTypeValues.IMAGE))
        val result = ChatRules.upsert(listOf(local), echo)
        assertEquals(1, result.size)
        assertEquals("srv-1", result.single().id)
        assertFalse(result.single().isLocal)
        assertEquals("content://photo", result.single().localImageUri)
    }

    @Test
    fun sortInboxPinnedFirstThenNewest() {
        val list = listOf(
            conversation("old", lastMessageAt = "2026-12-20T10:00:00Z"),
            conversation("new", lastMessageAt = "2026-12-24T10:00:00Z"),
            conversation("pinnedOld", pinned = true, lastMessageAt = "2026-12-01T10:00:00Z")
        )
        assertEquals(listOf("pinnedOld", "new", "old"), ChatRules.sortInbox(list).map { it.id })
    }

    @org.junit.Test
    fun leavingAChatClearsItsRowAsWellAsTheOneOpened() {
        assertEquals(listOf("b", "a"), ChatRules.rowsToClear(previous = "a", current = "b"))
        assertEquals(listOf("a"), ChatRules.rowsToClear(previous = "a", current = null))
        assertEquals(listOf("a"), ChatRules.rowsToClear(previous = null, current = "a"))
        assertEquals(listOf("a"), ChatRules.rowsToClear(previous = "a", current = "a"))
        assertEquals(emptyList<String>(), ChatRules.rowsToClear(previous = null, current = null))
    }
}
