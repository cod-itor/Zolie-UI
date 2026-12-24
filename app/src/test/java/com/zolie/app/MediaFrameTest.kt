package com.zolie.app

import com.zolie.app.core.ui.MediaFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaFrameTest {
    private fun bars(vararg runs: Pair<Boolean, Int>): BooleanArray =
        runs.flatMap { (bar, n) -> List(n) { bar } }.toBooleanArray()

    @Test fun rawRatioNullForMissingOrNonPositiveSizes() {
        assertNull(MediaFrame.rawRatio(null, 100))
        assertNull(MediaFrame.rawRatio(100, null))
        assertNull(MediaFrame.rawRatio(0, 100))
        assertNull(MediaFrame.rawRatio(100, 0))
        assertEquals(2f, MediaFrame.rawRatio(200, 100)!!, 1e-6f)
    }

    @Test fun frameRatioClampsAndFallsBack() {
        assertEquals(1f, MediaFrame.frameRatio(null), 0f)
        assertEquals(0.8f, MediaFrame.frameRatio(0.3f), 0f)
        assertEquals(1.91f, MediaFrame.frameRatio(3f), 0f)
        assertEquals(1.2f, MediaFrame.frameRatio(1.2f), 0f)
    }

    @Test fun needsLetterboxOnlyOutsideRange() {
        assertFalse(MediaFrame.needsLetterbox(null))
        assertFalse(MediaFrame.needsLetterbox(0.8f))
        assertFalse(MediaFrame.needsLetterbox(1.91f))
        assertTrue(MediaFrame.needsLetterbox(0.79f))
        assertTrue(MediaFrame.needsLetterbox(1.92f))
    }

    @Test fun contentBandNullForAllContentOrAllBar() {
        assertNull(MediaFrame.contentBand(BooleanArray(100)))
        assertNull(MediaFrame.contentBand(BooleanArray(100) { true }))
        assertNull(MediaFrame.contentBand(BooleanArray(0)))
    }

    @Test fun contentBandNullWhenBarsOnlyOnOneSide() {
        assertNull(MediaFrame.contentBand(bars(true to 50, false to 50)))
        assertNull(MediaFrame.contentBand(bars(false to 50, true to 50)))
    }

    @Test fun contentBandNullForTinyBand() {
        assertNull(MediaFrame.contentBand(bars(true to 495, false to 10, true to 495)))
    }

    @Test fun contentBandNullWhenBarsAreTooFewLines() {
        assertNull(MediaFrame.contentBand(bars(true to 5, false to 90, true to 5)))
    }

    @Test fun contentBandFindsSimpleBand() {
        assertEquals(25 until 75, MediaFrame.contentBand(bars(true to 25, false to 50, true to 25)))
    }

    @Test fun contentBandPicksLongestRunInPhoneScreenshot() {
        val b = bars(true to 20, false to 3, true to 300, false to 290, true to 400, false to 30, true to 37)
        assertEquals(323 until 613, MediaFrame.contentBand(b))
    }

    @Test fun isDarkThresholds() {
        assertTrue(MediaFrame.isDark(0xFF000000.toInt()))
        assertTrue(MediaFrame.isDark(0xFF1B1B1B.toInt()))   // luma 27
        assertFalse(MediaFrame.isDark(0xFF1C1C1C.toInt()))  // luma 28
        assertFalse(MediaFrame.isDark(0xFF808080.toInt()))
        assertFalse(MediaFrame.isDark(0xFFFFFFFF.toInt()))
    }

    @Test fun isBarLineNinetySevenPercentBoundary() {
        fun line(dark: Int) = IntArray(100) { if (it < dark) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
        assertTrue(MediaFrame.isBarLine(line(100)))
        assertTrue(MediaFrame.isBarLine(line(97)))
        assertFalse(MediaFrame.isBarLine(line(96)))
        assertFalse(MediaFrame.isBarLine(IntArray(0)))
    }
}
