package com.zolie.app

import com.zolie.app.core.ui.PullPhase
import com.zolie.app.core.ui.PullRefreshMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PullRefreshMathTest {
    private val m = PullRefreshMath(triggerPx = 72f, restPx = 64f, maxPx = 200f)

    @Test fun offsetIsZeroForZeroOrNegativeDrag() {
        assertEquals(0f, m.offsetFor(0f), 0f)
        assertEquals(0f, m.offsetFor(-30f), 0f)
    }

    @Test fun offsetIsMonotonicallyIncreasing() {
        var prev = 0f
        for (d in 1..2000 step 7) {
            val o = m.offsetFor(d.toFloat())
            assertTrue("drag $d", o > prev)
            prev = o
        }
    }

    @Test fun offsetStaysBelowMaxForRealisticDrags() {
        for (d in listOf(1f, 100f, 500f, 1000f, 2000f)) assertTrue(m.offsetFor(d) < 200f)
    }

    @Test fun offsetNeverExceedsMaxEvenForHugeDrags() {
        assertTrue(m.offsetFor(1_000_000f) <= 200f)
    }

    @Test fun offsetIsNearLinearForSmallDrags() {
        assertEquals(10f, m.offsetFor(10f), 0.5f)
    }

    @Test fun dragForRoundTripsOffsetFor() {
        for (x in listOf(5f, 40f, 100f, 250f, 500f)) {
            assertEquals(x, m.dragFor(m.offsetFor(x)), x * 0.01f)
        }
    }

    @Test fun dragForZeroOrNegativeIsZero() {
        assertEquals(0f, m.dragFor(0f), 0f)
        assertEquals(0f, m.dragFor(-5f), 0f)
    }

    @Test fun progressClampsAndHitsOneAtTrigger() {
        assertEquals(0f, m.progress(-10f), 0f)
        assertEquals(0.5f, m.progress(36f), 1e-6f)
        assertEquals(1f, m.progress(72f), 0f)
        assertEquals(1f, m.progress(500f), 0f)
    }

    @Test fun phaseWhileDraggingBoundaries() {
        assertEquals(PullPhase.IDLE, m.phaseWhileDragging(0f))
        assertEquals(PullPhase.IDLE, m.phaseWhileDragging(-1f))
        assertEquals(PullPhase.PULLING, m.phaseWhileDragging(0.01f))
        assertEquals(PullPhase.PULLING, m.phaseWhileDragging(71.99f))
        assertEquals(PullPhase.ARMED, m.phaseWhileDragging(72f))
        assertEquals(PullPhase.ARMED, m.phaseWhileDragging(150f))
    }

    @Test fun shouldRefreshOnReleaseRules() {
        assertTrue(m.shouldRefreshOnRelease(72f, refreshing = false))
        assertFalse(m.shouldRefreshOnRelease(71f, refreshing = false))
        assertFalse(m.shouldRefreshOnRelease(150f, refreshing = true))
    }

    @Test fun settleTargetIsRestOrZero() {
        assertEquals(64f, m.settleTarget(refreshing = true, willRefresh = false), 0f)
        assertEquals(64f, m.settleTarget(refreshing = false, willRefresh = true), 0f)
        assertEquals(0f, m.settleTarget(refreshing = false, willRefresh = false), 0f)
    }
}
