package com.zolie.app

import androidx.compose.ui.geometry.Offset
import com.zolie.app.feature.feed.ZoomRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZoomRulesTest {
    @Test fun clampScaleBounds() {
        assertEquals(1f, ZoomRules.clampScale(0.3f), 0f)
        assertEquals(4f, ZoomRules.clampScale(9f), 0f)
        assertEquals(2f, ZoomRules.clampScale(2f), 0f)
    }

    @Test fun toggledZoomsInAndOut() {
        assertEquals(2.5f, ZoomRules.toggled(1f), 0f)
        assertEquals(1f, ZoomRules.toggled(2f), 0f)
        assertEquals(1f, ZoomRules.toggled(1.06f), 0f)
    }

    @Test fun clampPanZeroAtScaleOne() {
        val o = ZoomRules.clampPan(Offset(50f, -80f), 1f, 100f, 200f)
        // compare components: Offset equality is bitwise, so -0f != 0f
        assertEquals(0f, o.x, 0f)
        assertEquals(0f, o.y, 0f)
    }

    @Test fun clampPanLimitsAtScaleTwo() {
        assertEquals(Offset(50f, -100f), ZoomRules.clampPan(Offset(500f, -900f), 2f, 100f, 200f))
        assertEquals(Offset(10f, 20f), ZoomRules.clampPan(Offset(10f, 20f), 2f, 100f, 200f))
    }

    @Test fun shouldDismissPastThresholdEitherDirection() {
        assertTrue(ZoomRules.shouldDismiss(181f, 1000f))
        assertTrue(ZoomRules.shouldDismiss(-181f, 1000f))
        assertFalse(ZoomRules.shouldDismiss(179f, 1000f))
        assertFalse(ZoomRules.shouldDismiss(-100f, 1000f))
    }

    @Test fun shouldDismissFalseAtZeroHeight() {
        assertFalse(ZoomRules.shouldDismiss(500f, 0f))
    }
}
