package com.zolie.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import com.zolie.app.feature.main.DockAutoHide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DockAutoHideTest {
    private fun dock() = DockAutoHide(thresholdPx = 8f)

    @Test
    fun startsVisible() {
        assertFalse(dock().hidden)
    }

    @Test
    fun smallDeltasUnderThresholdDoNotHide() {
        val d = dock()
        d.onScrollDelta(-3f)
        d.onScrollDelta(-4f)
        assertFalse(d.hidden)
    }

    @Test
    fun cumulativeDownScrollPastThresholdHides() {
        val d = dock()
        d.onScrollDelta(-5f)
        assertFalse(d.hidden)
        d.onScrollDelta(-5f)
        assertTrue(d.hidden)
    }

    @Test
    fun directionChangeResetsAccumulator() {
        val d = dock()
        d.onScrollDelta(-5f)
        d.onScrollDelta(3f)
        d.onScrollDelta(-5f)
        assertFalse(d.hidden)
    }

    @Test
    fun upScrollPastThresholdShowsAgain() {
        val d = dock()
        d.onScrollDelta(-10f)
        assertTrue(d.hidden)
        d.onScrollDelta(5f)
        assertTrue(d.hidden)
        d.onScrollDelta(5f)
        assertFalse(d.hidden)
    }

    @Test
    fun zeroDeltaIsIgnored() {
        val d = dock()
        d.onScrollDelta(-5f)
        d.onScrollDelta(0f)
        d.onScrollDelta(-5f)
        assertTrue(d.hidden)
    }

    @Test
    fun onPreScrollFeedsDeltaAndConsumesNothing() {
        val d = dock()
        val consumed = d.onPreScroll(Offset(0f, -20f), NestedScrollSource.UserInput)
        assertEquals(Offset.Zero, consumed)
        assertTrue(d.hidden)
    }

    @Test
    fun overscrollAtTopShowsViaOnPostScroll() {
        val d = dock()
        d.onScrollDelta(-20f)
        assertTrue(d.hidden)
        val out = d.onPostScroll(Offset.Zero, Offset(0f, 12f), NestedScrollSource.UserInput)
        assertEquals(Offset.Zero, out)
        assertFalse(d.hidden)
    }

    @Test
    fun postScrollWithoutPositiveAvailableDoesNotShow() {
        val d = dock()
        d.onScrollDelta(-20f)
        d.onPostScroll(Offset.Zero, Offset(0f, -12f), NestedScrollSource.UserInput)
        assertTrue(d.hidden)
    }

    @Test
    fun disabledForcesVisibleAndIgnoresDeltas() {
        val d = dock()
        d.onScrollDelta(-20f)
        assertTrue(d.hidden)
        d.enabled = false
        assertFalse(d.hidden)
        d.onScrollDelta(-50f)
        assertFalse(d.hidden)
    }

    @Test
    fun showResetsAccumulator() {
        val d = dock()
        d.onScrollDelta(-6f)
        d.show()
        d.onScrollDelta(-6f)
        assertFalse(d.hidden)
    }
}
