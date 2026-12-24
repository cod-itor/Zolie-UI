package com.zolie.app

import com.zolie.app.core.network.NetworkChangeTracker
import com.zolie.app.core.network.dto.CommentDto
import com.zolie.app.core.network.dto.MediaItemDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.feature.clips.ClipsViewRules
import com.zolie.app.feature.feed.PostDetailRules
import com.zolie.app.feature.media.previewUrl
import com.zolie.app.feature.media.videoLength
import com.zolie.app.feature.people.CommentFocusRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SmallFixesRulesTest {
    private val user = UserSummaryDto("u1", "ditor", "Dita Rector")

    private fun comment(id: String, parentId: String? = null, replies: Int = 0) =
        CommentDto(id = id, author = user, text = id, parentId = parentId, replyCount = replies, createdAt = "2026-12-24T00:00:00Z")

    private fun post(id: String) = PostDto(id = id, type = "text", visibility = "public", author = user, createdAt = "2026-12-24T00:00:00Z")

    @Test
    fun firstNetworkIsNotAChange() {
        val tracker = NetworkChangeTracker()
        assertFalse(tracker.onAvailable("wifi"))
        assertTrue(tracker.isOnline)
    }

    @Test
    fun switchingNetworksIsAChange() {
        val tracker = NetworkChangeTracker()
        tracker.onAvailable("wifi")
        assertFalse(tracker.onCapabilities("wifi"))
        assertTrue(tracker.onAvailable("mobile"))
    }

    @Test
    fun losingTheCurrentNetworkGoesOfflineAndComingBackIsAChange() {
        val tracker = NetworkChangeTracker()
        tracker.onAvailable("wifi")
        assertFalse(tracker.onLost("mobile"))
        assertTrue(tracker.onLost("wifi"))
        assertFalse(tracker.isOnline)
        assertTrue(tracker.onAvailable("wifi"))
    }

    @Test
    fun focusSearchesOnlyTopLevelThreadsWithReplies() {
        val list = listOf(comment("a", replies = 2), comment("b"), comment("c", parentId = "a", replies = 1))
        assertEquals(listOf("a"), CommentFocusRules.threadsToSearch(list).map { it.id })
    }

    @Test
    fun repliesGoRightAfterTheirParentWithoutDuplicates() {
        val list = listOf(comment("a"), comment("b"))
        val result = CommentFocusRules.insertReplies(list, "a", listOf(comment("r1", "a"), comment("b")))
        assertEquals(listOf("a", "r1", "b"), result.map { it.id })
    }

    @Test
    fun mergeKeepsShownCommentsAfterTheLoadedOnes() {
        val result = CommentFocusRules.mergeLoaded(listOf(comment("new"), comment("a")), listOf(comment("a"), comment("b")))
        assertEquals(listOf("a", "b", "new"), result.map { it.id })
    }

    @Test
    fun clipOpenedFromElsewhereStartsFullScreen() {
        assertTrue(ClipsViewRules.startsImmersive(openedDirectly = true, remembered = false))
        assertTrue(ClipsViewRules.startsImmersive(openedDirectly = false, remembered = true))
        assertFalse(ClipsViewRules.startsImmersive(openedDirectly = false, remembered = false))
    }

    @Test
    fun dockHidesOnlyOnTheVisibleClipsTabInFullScreen() {
        assertTrue(ClipsViewRules.hidesDock(onClipsTab = true, immersive = true, covered = false))
        assertFalse(ClipsViewRules.hidesDock(onClipsTab = true, immersive = true, covered = true))
        assertFalse(ClipsViewRules.hidesDock(onClipsTab = false, immersive = true, covered = false))
        assertFalse(ClipsViewRules.hidesDock(onClipsTab = true, immersive = false, covered = false))
    }

    @Test
    fun videoPreviewUsesThePosterAndPhotosUseThemselves() {
        assertEquals("p.jpg", MediaItemDto("1", "video", url = "v.mp4", posterUrl = "p.jpg").previewUrl)
        assertNull(MediaItemDto("1", "video", url = "v.mp4", posterUrl = " ").previewUrl)
        assertEquals("i.jpg", MediaItemDto("1", "image", url = "i.jpg").previewUrl)
    }

    @Test
    fun videoLengthIsMinutesAndSeconds() {
        assertEquals("0:07", videoLength(7_400))
        assertEquals("1:30", videoLength(90_000))
        assertNull(videoLength(null))
        assertNull(videoLength(0))
    }

    @Test
    fun likersSkipTheAuthorAndKeepThree() {
        val people = listOf(user, UserSummaryDto("a", "a", "A"), UserSummaryDto("b", "b", "B"), UserSummaryDto("a", "a", "A"),
            UserSummaryDto("c", "c", "C"), UserSummaryDto("d", "d", "D"))
        assertEquals(listOf("a", "b", "c"), PostDetailRules.likers(people, "u1").map { it.id })
    }

    @Test
    fun moreFromLeavesOutThisPostAndShowsOnlyWithFewComments() {
        val posts = PostDetailRules.moreFrom((1..12).map { post("p$it") }, "p1")
        assertEquals(PostDetailRules.MORE_FROM_MAX, posts.size)
        assertFalse(posts.any { it.id == "p1" })
        assertTrue(PostDetailRules.showsMoreFrom(0, posts))
        assertFalse(PostDetailRules.showsMoreFrom(PostDetailRules.FEW_COMMENTS, posts))
        assertFalse(PostDetailRules.showsMoreFrom(0, emptyList()))
    }

    @Test
    fun othersCountLeavesOutTheNamedPerson() {
        assertEquals(1, PostDetailRules.othersCount(2, 2))
        assertEquals(0, PostDetailRules.othersCount(1, 1))
    }
}
