package com.zolie.app

import com.zolie.app.core.network.dto.ReelViewDto
import com.zolie.app.feature.clips.ClipTrim
import com.zolie.app.feature.clips.TrimFields
import com.zolie.app.feature.clips.WatchBuffer
import com.zolie.app.feature.clips.clipTime
import com.zolie.app.feature.clips.defaultTrim
import com.zolie.app.feature.clips.moveTo
import com.zolie.app.feature.clips.toFields
import com.zolie.app.feature.clips.watchedDelta
import com.zolie.app.feature.clips.withReaction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipRulesTest {
    @Test
    fun reactionKeepsTheLikeCountRight() {
        val liked = testReel("a", likeCount = 3).withReaction("💜")
        assertEquals(4, liked.likeCount)
        assertEquals(4, liked.withReaction("🔥").likeCount)
        assertEquals(3, liked.withReaction(null).likeCount)
        assertEquals(0, testReel("b").copy(likedByMe = true).withReaction(null).likeCount)
    }

    @Test
    fun watchedTimeCountsLoopsAndIgnoresSeeks() {
        assertEquals(500L, watchedDelta(1_000, 1_500, 10_000))
        assertEquals(800L, watchedDelta(9_500, 300, 10_000))
        assertEquals(0L, watchedDelta(1_000, 6_000, 10_000))
        assertEquals(0L, watchedDelta(8_000, 1_000, 10_000))
    }

    @Test
    fun watchBufferHoldsViewsShorterThanASecond() {
        val buffer = WatchBuffer()
        buffer.add("a", 999)
        assertEquals(emptyList<ReelViewDto>(), buffer.drain())
        buffer.add("a", 1)
        assertEquals(listOf(ReelViewDto("a", 1_000)), buffer.drain())
        assertEquals(emptyList<ReelViewDto>(), buffer.drain())
    }

    @Test
    fun watchBufferSendsAtMostFiftyAndRestoresUnsentViews() {
        val buffer = WatchBuffer()
        repeat(60) { buffer.add("clip$it", 2_000) }
        val first = buffer.drain()
        assertEquals(50, first.size)
        assertEquals(10, buffer.drain().size)
        buffer.restore(first)
        assertEquals(first, buffer.drain())
    }

    @Test
    fun trimKeepsAtLeastOneSecond() {
        val whole = ClipTrim(0, 10_000, 0)
        assertEquals(ClipTrim(9_000, 10_000, 9_000), whole.moveTo(9_800, 10_000, 10_000))
        assertEquals(ClipTrim(2_000, 3_000, 2_000), ClipTrim(2_000, 8_000, 2_000).moveTo(2_000, 2_200, 10_000))
        assertEquals(ClipTrim(4_000, 5_000, 4_000), ClipTrim(0, 5_000, 0).moveTo(4_800, 5_000, 10_000))
    }

    @Test
    fun trimKeepsAtMostNinetySecondsAndTheCoverInside() {
        assertEquals(ClipTrim(60_000, 150_000, 60_000), ClipTrim(0, 90_000, 0).moveTo(0, 150_000, 200_000))
        assertEquals(ClipTrim(10_000, 100_000, 100_000), ClipTrim(60_000, 150_000, 120_000).moveTo(10_000, 150_000, 200_000))
    }

    @Test
    fun onlyChangedTrimValuesAreSent() {
        assertEquals(TrimFields(null, null, null), ClipTrim(0, 10_000, 0).toFields(10_000))
        assertEquals(TrimFields(1_000, 9_000, 2_000), ClipTrim(1_000, 9_000, 2_000).toFields(10_000))
    }

    @Test
    fun aLongVideoStartsTrimmedToNinetySeconds() {
        assertEquals(ClipTrim(0, 90_000, 0), defaultTrim(120_000))
        assertEquals(ClipTrim(0, 90_000, 0), defaultTrim(600_000))
        assertEquals(ClipTrim(0, 30_000, 0), defaultTrim(30_000))
    }

    @Test
    fun movingALongVideoNeverLeavesTheLimits() {
        for (duration in listOf(90_001, 91_000, 120_000, 600_000)) {
            val points = listOf(
                -5_000, 0, 1, 999, 1_000, 29_999, 89_000, 90_000, 90_001,
                duration - 90_001, duration - 1_000, duration - 999, duration - 1, duration, duration + 5_000
            )
            val trims = listOf(defaultTrim(duration), ClipTrim(duration - 50_000, duration, duration - 20_000))
            for (from in trims) for (start in points) for (end in points) {
                val moved = from.moveTo(start, end, duration)
                val label = "$from moveTo($start, $end, $duration) = $moved"
                assertTrue(label, moved.keptMs in 1_000..90_000)
                assertTrue(label, moved.startMs >= 0 && moved.endMs <= duration)
                assertTrue(label, moved.coverMs in moved.startMs..moved.endMs)
            }
        }
    }

    @Test
    fun clipTimeShowsMinutesAndSeconds() {
        assertEquals("0:07", clipTime(7_900))
        assertEquals("1:30", clipTime(90_000))
    }
}
