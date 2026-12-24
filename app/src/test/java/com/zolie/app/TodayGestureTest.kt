package com.zolie.app

import com.zolie.app.feature.today.DragClaim
import com.zolie.app.feature.today.HomeTapFilter
import com.zolie.app.feature.today.TodayGesture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TodayGestureTest {
    private val slop = 10f

    private fun claim(dx: Float, dy: Float, opening: Boolean = true) = TodayGesture.claim(dx, dy, slop, opening)

    @Test
    fun screenEdgesAreLeftToTheSystem() {
        assertFalse(TodayGesture.canStart(0f, 1000f, 40f))
        assertFalse(TodayGesture.canStart(40f, 1000f, 40f))
        assertFalse(TodayGesture.canStart(960f, 1000f, 40f))
        assertFalse(TodayGesture.canStart(999f, 1000f, 40f))
        assertTrue(TodayGesture.canStart(41f, 1000f, 40f))
        assertTrue(TodayGesture.canStart(959f, 1000f, 40f))
    }

    @Test
    fun claimWaitsUntilTheDragIsClear() {
        assertEquals(DragClaim.WAIT, claim(5f, 3f))
        assertEquals(DragClaim.CLAIM, claim(20f, 3f))
    }

    @Test
    fun claimLeavesVerticalAndDiagonalDragsToTheFeed() {
        assertEquals(DragClaim.REJECT, claim(2f, 30f))
        assertEquals(DragClaim.REJECT, claim(30f, 30f))
        assertEquals(DragClaim.REJECT, claim(30f, -25f))
    }

    @Test
    fun claimFollowsOnlyTheUsefulDirection() {
        assertEquals(DragClaim.REJECT, claim(-20f, 0f, opening = true))
        assertEquals(DragClaim.CLAIM, claim(-20f, 0f, opening = false))
        assertEquals(DragClaim.REJECT, claim(20f, 0f, opening = false))
    }

    @Test
    fun resistanceGrowsButSlowsDown() {
        val width = 1000f
        val steps = (0..5).map { TodayGesture.resisted(it * 200f, width) }
        val gains = steps.zipWithNext { a, b -> b - a }
        assertEquals(0f, steps.first(), 0f)
        assertTrue(gains.all { it > 0f })
        assertTrue(gains.zipWithNext().all { (a, b) -> b < a })
        assertTrue(TodayGesture.resisted(100_000f, width) <= 0.9f)
        assertEquals(0f, TodayGesture.resisted(-50f, width), 0f)
        assertEquals(0f, TodayGesture.resisted(50f, 0f), 0f)
    }

    @Test
    fun linearModeFollowsTheFingerAndStaysInRange() {
        assertEquals(0.5f, TodayGesture.openProgress(500f, 1000f, 0f, linear = true), 0.0001f)
        assertEquals(1f, TodayGesture.openProgress(5000f, 1000f, 0f, linear = true), 0f)
        assertEquals(0f, TodayGesture.openProgress(-500f, 1000f, 0.2f, linear = true), 0f)
        assertTrue(TodayGesture.openProgress(500f, 1000f, 0f, linear = false) != 0.5f)
        assertEquals(1f, TodayGesture.homeScale(1f, linear = true), 0f)
        assertEquals(1000f, TodayGesture.homeShift(1f, 1000f, linear = true), 0f)
        assertEquals(0f, TodayGesture.panelParallax(0.5f, 1000f, linear = true), 0f)
    }

    @Test
    fun opensFromTheCommitPoint() {
        assertFalse(TodayGesture.opensOnRelease(0.41f, 0f))
        assertTrue(TodayGesture.opensOnRelease(0.42f, 0f))
    }

    @Test
    fun aFlickOpensEarlyButNotFromNothing() {
        assertTrue(TodayGesture.opensOnRelease(0.1f, 900f))
        assertFalse(TodayGesture.opensOnRelease(0.02f, 2000f))
    }

    @Test
    fun flickingBackCancelsEvenPastTheThreshold() {
        assertFalse(TodayGesture.opensOnRelease(0.8f, -500f))
    }

    @Test
    fun closesByDistanceOrByFlick() {
        assertEquals(0.7f, TodayGesture.closeProgress(-300f, 1000f), 0.0001f)
        assertEquals(1f, TodayGesture.closeProgress(300f, 1000f), 0f)
        assertFalse(TodayGesture.closesOnRelease(0.8f, 0f))
        assertTrue(TodayGesture.closesOnRelease(0.7f, 0f))
        assertTrue(TodayGesture.closesOnRelease(0.99f, -600f))
        assertFalse(TodayGesture.closesOnRelease(0.3f, 600f))
    }

    @Test
    fun homeTapsWhileThePanelIsOpenAreSwallowed() {
        val filter = HomeTapFilter(3)
        assertEquals(3, filter.keyFor(3, panelOpen = false))
        assertEquals(3, filter.keyFor(4, panelOpen = true))
        assertEquals(3, filter.keyFor(4, panelOpen = false))
        assertEquals(4, filter.keyFor(5, panelOpen = false))
    }
}
