package com.zolie.app

import com.zolie.app.core.navigation.ZolieRoute
import com.zolie.app.core.push.PushDestination
import com.zolie.app.core.push.PushPayload
import com.zolie.app.core.push.notificationRoute
import com.zolie.app.core.push.toRoute
import com.zolie.app.feature.notifications.route
import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationRouteTest {
    private fun routeOf(type: String, targetType: String?, targetId: String?) =
        notificationRoute(type, targetType, targetId, actorId = "actor", actorUsername = "actor.name")

    @Test
    fun contentTargetsOpenTheContent() {
        assertEquals(ZolieRoute.PostDetail("p1"), routeOf("post_like", "post", "p1"))
        assertEquals(ZolieRoute.PostDetail("p1"), routeOf("comment", "post", "p1"))
        assertEquals(ZolieRoute.PostDetail("p1"), routeOf("mention", "post", "p1"))
        assertEquals(ZolieRoute.Clip("r1"), routeOf("reel_like", "reel", "r1"))
        assertEquals(ZolieRoute.Clip("r1"), routeOf("comment", "reel", "r1"))
        assertEquals(ZolieRoute.Story("s1"), routeOf("story_reply", "story", "s1"))
        assertEquals(ZolieRoute.Story("s1"), routeOf("mention", "story", "s1"))
        assertEquals(ZolieRoute.Event("e1"), routeOf("event_reminder", "event", "e1"))
    }

    @Test
    fun peopleTargetsOpenTheProfile() {
        val actor = ZolieRoute.Profile("actor", "actor.name")
        listOf("follow", "follow_request", "follow_accepted").forEach { type ->
            assertEquals(actor, routeOf(type, "user", "actor"))
        }
        assertEquals(ZolieRoute.Profile("me", null), routeOf("account_verified", "user", "me"))
    }

    @Test
    fun datingNeverOpensThePublicProfile() {
        assertEquals(ZolieRoute.Sneh, routeOf("dating_intro", "user", "actor"))
        assertEquals(ZolieRoute.Sneh, routeOf("match", "match", "m1"))
        assertEquals(ZolieRoute.Sneh, routeOf("match", null, null))
        assertEquals(ZolieRoute.Conversation("c1"), routeOf("match", "conversation", "c1"))
    }

    @Test
    fun messagesOpenTheConversationOrInbox() {
        assertEquals(ZolieRoute.Conversation("c1"), routeOf("message", "conversation", "c1"))
        assertEquals(ZolieRoute.Inbox, routeOf("message", "conversation", " "))
        assertEquals(ZolieRoute.Inbox, routeOf("message", null, null))
    }

    @Test
    fun idsThatAreNotPostsOrStoriesAreNeverPassedAsOne() {
        val actor = ZolieRoute.Profile("actor", "actor.name")
        assertEquals(actor, routeOf("comment_like", "comment", "c1"))
        assertEquals(actor, routeOf("mention", "comment", "c1"))
        assertEquals(actor, routeOf("sticker_response", "story_sticker", "st1"))
        assertEquals(ZolieRoute.Notifications, notificationRoute("comment_like", "comment", "c1"))
        assertEquals(ZolieRoute.Notifications, notificationRoute("countdown_ended", "story_sticker", "st1"))
    }

    @Test
    fun noticesAndUnknownTypesStayInNotifications() {
        assertEquals(ZolieRoute.Notifications, notificationRoute("moderation_notice", null, null))
        assertEquals(ZolieRoute.Notifications, notificationRoute("login_alert", "login", "l1"))
        assertEquals(ZolieRoute.Notifications, notificationRoute("report_resolved", "report", "r1"))
        assertEquals(ZolieRoute.Notifications, notificationRoute("data_export_ready", "data_export", "d1"))
        assertEquals(ZolieRoute.Notifications, notificationRoute("brand_new", "planet", "x"))
        assertEquals(ZolieRoute.Notifications, notificationRoute("post_like", "post", null))
        assertEquals(ZolieRoute.Notifications, notificationRoute(null, null, null))
    }

    @Test
    fun screenAndPushAgree() {
        val item = notification("n1", type = "comment", targetType = "post", targetId = "p1")
        val push = PushPayload("comment", notificationId = "n1", targetType = "post", targetId = "p1")
        assertEquals(item.route(), PushDestination.from(push).toRoute())
    }

    @Test
    fun pushDestinationsBecomeRoutes() {
        fun route(payload: PushPayload) = PushDestination.from(payload).toRoute()
        assertEquals(ZolieRoute.Conversation("c1"), route(PushPayload("new_message", conversationId = "c1")))
        assertEquals(ZolieRoute.Inbox, route(PushPayload("new_message")))
        assertEquals(ZolieRoute.Clip("r1"), route(PushPayload("reel_ready", reelId = "r1")))
        assertEquals(ZolieRoute.Profile("u1"), route(PushPayload("follow", targetType = "user", targetId = "u1")))
        assertEquals(ZolieRoute.Sneh, route(PushPayload("dating_intro", targetType = "user", targetId = "u1")))
        assertEquals(ZolieRoute.Notifications, route(PushPayload("moderation_notice", notificationId = "n1")))
    }
}
