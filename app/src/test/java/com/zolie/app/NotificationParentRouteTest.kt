package com.zolie.app

import com.zolie.app.core.navigation.ZolieRoute
import com.zolie.app.core.push.notificationRoute
import com.zolie.app.core.network.dto.NotificationDto
import com.zolie.app.feature.notifications.route
import org.junit.Assert.assertEquals
import org.junit.Test

class NotificationParentRouteTest {
    private fun routeOf(
        type: String,
        targetType: String?,
        targetId: String?,
        postId: String? = null,
        reelId: String? = null,
        storyId: String? = null
    ) = notificationRoute(
        type, targetType, targetId,
        actorId = "actor", actorUsername = "actor.name",
        postId = postId, reelId = reelId, storyId = storyId
    )

    @Test
    fun commentOnAPostOpensThePostAtThatComment() {
        assertEquals(ZolieRoute.PostDetail("p1", commentId = "c1"), routeOf("comment_like", "comment", "c1", postId = "p1"))
        assertEquals(ZolieRoute.PostDetail("p1", commentId = "c1"), routeOf("mention", "comment", "c1", postId = "p1"))
    }

    @Test
    fun commentOnAClipOpensTheClipAtThatComment() {
        assertEquals(ZolieRoute.Clip("r1", commentId = "c1"), routeOf("comment_like", "comment", "c1", reelId = "r1"))
    }

    @Test
    fun postWinsWhenBothPostAndClipParentsArePresent() {
        assertEquals(ZolieRoute.PostDetail("p1", commentId = "c1"), routeOf("comment_like", "comment", "c1", postId = "p1", reelId = "r1"))
    }

    @Test
    fun storyStickerOpensTheStory() {
        assertEquals(ZolieRoute.Story("s1"), routeOf("sticker_response", "story_sticker", "st1", storyId = "s1"))
        assertEquals(ZolieRoute.Story("s1"), routeOf("countdown_ended", "story_sticker", "st1", storyId = "s1"))
    }

    @Test
    fun blankParentIdsAreIgnoredAndFallBack() {
        val actor = ZolieRoute.Profile("actor", "actor.name")
        assertEquals(actor, routeOf("comment_like", "comment", "c1", postId = " ", reelId = "", storyId = " "))
        assertEquals(actor, routeOf("sticker_response", "story_sticker", "st1", storyId = " "))
    }

    @Test
    fun withoutParentsTheOldFallbacksStillApply() {
        assertEquals(ZolieRoute.Profile("actor", "actor.name"), routeOf("comment_like", "comment", "c1"))
        assertEquals(ZolieRoute.Notifications, notificationRoute("comment_like", "comment", "c1"))
        assertEquals(ZolieRoute.Notifications, notificationRoute("countdown_ended", "story_sticker", "st1"))
    }

    @Test
    fun parentsAreIgnoredForOtherTargetTypes() {
        assertEquals(ZolieRoute.PostDetail("p9"), routeOf("post_like", "post", "p9", postId = "p1", reelId = "r1", storyId = "s1"))
        assertEquals(ZolieRoute.Clip("r9"), routeOf("reel_like", "reel", "r9", postId = "p1"))
    }

    @Test
    fun dtoRoutePassesTheParentIdsThrough() {
        fun dto(targetType: String, targetId: String, postId: String? = null, reelId: String? = null, storyId: String? = null) =
            NotificationDto(
                id = "n", type = "comment_like", actor = testUser("actor"), targetType = targetType, targetId = targetId,
                postId = postId, reelId = reelId, storyId = storyId, createdAt = "2026-12-24T00:00:00Z"
            )
        assertEquals(ZolieRoute.PostDetail("p1", commentId = "c1"), dto("comment", "c1", postId = "p1").route())
        assertEquals(ZolieRoute.Clip("r1", commentId = "c1"), dto("comment", "c1", reelId = "r1").route())
        assertEquals(ZolieRoute.Story("s1"), dto("story_sticker", "st1", storyId = "s1").route())
        assertEquals(ZolieRoute.Profile("actor", "user.actor"), dto("comment", "c1").route())
    }
}
