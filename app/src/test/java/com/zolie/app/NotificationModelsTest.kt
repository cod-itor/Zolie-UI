package com.zolie.app

import com.zolie.app.feature.notifications.NotificationSection
import com.zolie.app.feature.notifications.NotificationWho
import com.zolie.app.feature.notifications.mergeLiveNotification
import com.zolie.app.feature.notifications.notificationSection
import com.zolie.app.feature.notifications.notificationSentence
import com.zolie.app.feature.notifications.notificationWho
import com.zolie.app.feature.home.RelativeTimeFormatter
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Test

class NotificationModelsTest {
    private val dara = notificationUser("dara", "Dara")
    private val bopha = notificationUser("bopha", "Bopha")
    private val sokha = notificationUser("sokha", "Sokha")
    private val vanna = notificationUser("vanna", "Vanna")

    @Test
    fun whoNamesPeopleAndCountsTheRest() {
        assertEquals(NotificationWho.One("Dara"), notificationWho(notification("n", actors = listOf(dara))))
        assertEquals(NotificationWho.Two("Dara", "Bopha"), notificationWho(notification("n", actors = listOf(dara, bopha))))
        assertEquals(
            NotificationWho.Many("Dara", 2),
            notificationWho(notification("n", actors = listOf(dara, bopha, sokha)))
        )
        assertEquals(
            NotificationWho.Many("Dara", 11),
            notificationWho(notification("n", actors = listOf(dara, bopha, sokha), actorCount = 12))
        )
        assertEquals(NotificationWho.Someone, notificationWho(notification("n", actors = emptyList())))
    }

    @Test
    fun ungroupedShapeUsesTheSingleActor() {
        val single = notification("n", actors = listOf(dara)).copy(actors = emptyList(), actorCount = null)
        assertEquals(NotificationWho.One("Dara"), notificationWho(single))
        val unnamed = single.copy(actor = dara.copy(displayName = " "))
        assertEquals(NotificationWho.One("dara.name"), notificationWho(unnamed))
    }

    @Test
    fun everyServerTypeHasItsOwnSentence() {
        val types = listOf(
            "follow", "follow_request", "follow_accepted", "post_like", "reel_like", "comment", "comment_like",
            "mention", "match", "dating_intro", "message", "story_reply", "sticker_response", "countdown_ended",
            "event_reminder", "report_resolved", "moderation_notice", "login_alert", "data_export_ready",
            "account_verified", "account_restored"
        )
        val sentences = types.map { notificationSentence(it, null).textRes }
        assertEquals(types.size, sentences.toSet().size)
        sentences.forEach { assertNotEquals(R.string.notif_generic, it) }
        assertEquals(R.string.notif_generic, notificationSentence("brand_new", null).textRes)
        assertEquals(R.string.notif_comment_reel, notificationSentence("comment", "reel").textRes)
        assertEquals(R.string.notif_mention_comment, notificationSentence("mention", "comment").textRes)
    }

    @Test
    fun sectionsFollowTheLocalDay() {
        val zone = TimeZone.getTimeZone("Asia/Phnom_Penh")
        val now = millis("2026-12-24T03:00:00Z")
        fun section(iso: String) = notificationSection(millis(iso), now, zone)
        assertEquals(NotificationSection.TODAY, section("2026-12-24T02:00:00Z"))
        assertEquals(NotificationSection.TODAY, section("2026-12-23T17:00:00Z"))
        assertEquals(NotificationSection.THIS_WEEK, section("2026-12-23T16:59:59Z"))
        assertEquals(NotificationSection.THIS_WEEK, section("2026-12-17T17:00:00Z"))
        assertEquals(NotificationSection.EARLIER, section("2026-12-17T16:59:59Z"))
        assertEquals(NotificationSection.EARLIER, notificationSection(null, now, zone))
    }

    @Test
    fun liveItemIsPrependedOnce() {
        val items = listOf(notification("a", type = "follow", targetType = "user"))
        val live = notification("b", type = "follow", actors = listOf(bopha), targetType = "user").copy(actors = emptyList(), actorCount = null)
        val merged = mergeLiveNotification(items, live)
        assertEquals(listOf("b", "a"), merged.map { it.id })
        assertEquals(listOf(bopha), merged.first().actors)
        assertSame(merged, mergeLiveNotification(merged, live))
    }

    @Test
    fun liveLikeJoinsItsGroup() {
        val group = notification(
            "g", actors = listOf(dara, bopha, sokha), actorCount = 5, targetId = "p1", read = true,
            createdAt = "2026-12-24T09:00:00Z"
        )
        val other = notification("x", targetId = "p2")
        val live = notification("l", actors = listOf(vanna), targetId = "p1", createdAt = "2026-12-24T10:30:00.123456Z")
        val merged = mergeLiveNotification(listOf(other, group), live)
        assertEquals(listOf("l", "x"), merged.map { it.id })
        assertEquals(listOf(vanna, dara, bopha), merged.first().actors)
        assertEquals(6L, merged.first().actorCount)
        assertEquals(false, merged.first().read)
    }

    @Test
    fun knownPersonDoesNotRaiseTheCount() {
        val group = notification("g", actors = listOf(dara, bopha), targetId = "p1", createdAt = "2026-12-24T09:00:00Z")
        val live = notification("l", actors = listOf(bopha), targetId = "p1")
        val merged = mergeLiveNotification(listOf(group), live)
        assertEquals(listOf(bopha, dara), merged.single().actors)
        assertEquals(2L, merged.single().actorCount)
    }

    @Test
    fun groupsStayApartAcrossTypeDayAndUngroupedTypes() {
        val old = notification("old", targetId = "p1", createdAt = "2026-12-22T10:00:00Z")
        val live = notification("l", targetId = "p1")
        assertEquals(2, mergeLiveNotification(listOf(old), live).size)
        val comment = notification("c", type = "comment", targetId = "p1", createdAt = "2026-12-24T09:00:00Z")
        assertEquals(2, mergeLiveNotification(listOf(comment), live).size)
        val mention = notification("m", type = "mention", targetId = "p1", createdAt = "2026-12-24T09:00:00Z")
        assertEquals(2, mergeLiveNotification(listOf(mention), live.copy(type = "mention")).size)
    }

    @Test
    fun liveItemAlreadyCountedByANewerGroupIsIgnored() {
        val group = notification("g", actors = listOf(dara, bopha), targetId = "p1", createdAt = "2026-12-24T11:00:00Z")
        val items = listOf(group)
        assertSame(items, mergeLiveNotification(items, notification("l", actors = listOf(bopha), targetId = "p1")))
    }

    private fun millis(iso: String): Long = RelativeTimeFormatter.parseIsoMillis(iso)!!
}
