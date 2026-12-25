package com.zolie.app

import com.zolie.app.core.designsystem.components.SpringSet
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpringSetTest {
    private val frame = 1f / 60f

    private fun spring() = SpringSet(1, stiffness = 650f, dampingRatio = 0.72f)

    private fun settle(set: SpringSet) {
        var frames = 0
        while (set.step(frame)) assertTrue("never came to rest", ++frames < 600)
    }

    @Test
    fun reachesItsTargetAndThenRests() {
        val set = spring()
        set.aim(0, 3f)
        assertTrue(set.step(frame))
        settle(set)
        assertEquals(3f, set[0], 0f)
        assertFalse(set.step(frame))
        assertEquals(3f, set[0], 0f)
    }

    @Test
    fun aimingSomewhereElseMidwayDoesNotJump() {
        val set = spring()
        set.aim(0, 3f)
        repeat(5) { set.step(frame) }
        val before = set[0]
        set.aim(0, 0f)
        assertEquals(before, set[0], 0f)
        set.step(frame)
        // One frame of a spring this soft covers well under a quarter of the way.
        assertTrue(abs(set[0] - before) < 0.75f)
        settle(set)
        assertEquals(0f, set[0], 0f)
    }

    @Test
    fun aOneSecondFrameStaysFiniteAndShortOfOrNearTheTarget() {
        val set = spring()
        set.aim(0, 3f)
        set.step(1f)
        assertTrue(set[0].isFinite())
        assertTrue(set[0] > 0f && set[0] < 3.6f)
        settle(set)
        assertEquals(3f, set[0], 0f)
    }
}
