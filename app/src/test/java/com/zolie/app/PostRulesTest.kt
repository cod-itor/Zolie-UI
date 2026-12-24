package com.zolie.app

import com.zolie.app.core.network.dto.LikeResponseDto
import com.zolie.app.core.network.dto.PollDto
import com.zolie.app.core.network.dto.PollOptionDto
import com.zolie.app.core.realtime.PollOptionCount
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.feature.feed.TimeLeft
import com.zolie.app.feature.feed.canVote
import com.zolie.app.feature.feed.isoUtc
import com.zolie.app.feature.feed.removedByDelete
import com.zolie.app.feature.feed.showsResults
import com.zolie.app.feature.feed.timeLeft
import com.zolie.app.feature.feed.withLikeResponse
import com.zolie.app.feature.feed.withLiveResults
import com.zolie.app.feature.feed.withLiveStats
import com.zolie.app.feature.feed.withReaction
import com.zolie.app.feature.feed.withVote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PostRulesTest {
    private val poll = PollDto(
        options = listOf(PollOptionDto("x", "X", voteCount = 1, percent = 100), PollOptionDto("y", "Y")),
        totalVotes = 1,
        resultsHidden = true
    )

    @Test
    fun reactionCountMovesOnlyWhenAddingOrRemoving() {
        val liked = testPost("a").withReaction("🔥")
        assertEquals(1, liked.likeCount)
        assertTrue(liked.likedByMe)

        val switched = liked.withReaction("😂")
        assertEquals(1, switched.likeCount)
        assertEquals(listOf("😂", "🔥"), switched.topReactions)

        val removed = switched.withReaction(null)
        assertEquals(0, removed.likeCount)
        assertFalse(removed.likedByMe)
        assertTrue(removed.topReactions.isEmpty())
    }

    @Test
    fun likeResponseReplacesMyStateAndCount() {
        val post = testPost("a").withLikeResponse(LikeResponseDto(liked = true, reaction = "🔥", likeCount = 7))

        assertEquals(Triple(true, "🔥", 7), Triple(post.likedByMe, post.myReaction, post.likeCount))
    }

    @Test
    fun voteCountsMeOnceAndRevealsResults() {
        val voted = poll.withVote("y")

        assertEquals(2, voted.totalVotes)
        assertEquals(listOf(50, 50), voted.options.map { it.percent })
        assertTrue(voted.showsResults)
        assertFalse(voted.canVote("x"))
        assertEquals(voted, voted.withVote("x"))
    }

    @Test
    fun multipleChoiceAddsChoicesWithoutCountingTheVoterTwice() {
        val voted = poll.copy(allowMultiple = true).withVote("x").withVote("y")

        assertEquals(2, voted.totalVotes)
        assertEquals(listOf("x", "y"), voted.votedOptionIds)
        assertFalse(voted.canVote("x"))
    }

    @Test
    fun endedPollCannotBeVotedAndShowsResults() {
        val ended = poll.copy(ended = true)

        assertFalse(ended.canVote("x"))
        assertTrue(ended.showsResults)
    }

    @Test
    fun liveResultsStayHiddenUntilIMaySeeThem() {
        val event = RealtimeEvent.PollUpdated("p", 5, listOf(PollOptionCount("x", 2, 40), PollOptionCount("y", 3, 60)))

        val hidden = poll.withLiveResults(event)
        assertEquals(5, hidden.totalVotes)
        assertEquals(poll.options, hidden.options)

        val shown = poll.copy(resultsHidden = false).withLiveResults(event)
        assertEquals(listOf(40, 60), shown.options.map { it.percent })
        assertEquals(listOf(2, 3), shown.options.map { it.voteCount })
    }

    @Test
    fun liveStatsKeepAHiddenLikeCountFromOthers() {
        val event = RealtimeEvent.Stats("post", "a", likeCount = 10, commentCount = 4, topReactions = listOf("🔥"))
        val hidden = testPost("a").copy(hideLikeCount = true)

        val other = hidden.withLiveStats(event, reactionInFlight = false)
        assertEquals(0, other.likeCount)
        assertEquals(4, other.commentCount)

        assertEquals(10, hidden.copy(isMine = true).withLiveStats(event, false).likeCount)
        assertEquals(0, testPost("a").withLiveStats(event, reactionInFlight = true).likeCount)
    }

    @Test
    fun timeLeftUsesTheLargestUsefulUnit() {
        val now = 1_800_000_000_000L
        fun left(millis: Long) = PollDto(endsAt = isoUtc(now + millis)).timeLeft(now)

        assertEquals(TimeLeft.Days(3), left(72 * 3_600_000L))
        assertEquals(TimeLeft.Hours(47), left(47 * 3_600_000L + 60_000L))
        assertEquals(TimeLeft.Minutes(30), left(30 * 60_000L))
        assertEquals(TimeLeft.Minutes(1), left(5_000L))
        assertEquals(TimeLeft.Ended, left(0L))
        assertNull(PollDto().timeLeft(now))
    }

    @Test
    fun deletingATopLevelCommentAlsoCountsItsReplies() {
        assertEquals(4, testComment("c").copy(replyCount = 3).removedByDelete)
        assertEquals(1, testComment("r", parentId = "c").copy(replyCount = 3).removedByDelete)
    }
}
