package com.zolie.app

import coil.size.Dimension
import coil.size.Size
import com.zolie.app.core.image.BoxBlur
import com.zolie.app.core.media.videoCacheBytes
import com.zolie.app.core.perf.DeviceClass
import com.zolie.app.core.perf.LiteImageSizes
import com.zolie.app.core.perf.LiteMode
import com.zolie.app.core.perf.LiteSetting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LiteModeTest {
    @Test
    fun weakWhenLowRamFewCoresOrSmallHeap() {
        assertTrue(DeviceClass.isWeak(lowRam = true, memoryClassMb = 512, totalRamMb = 8_000))
        assertTrue(DeviceClass.isWeak(lowRam = false, memoryClassMb = 192, totalRamMb = 8_000))
        assertTrue(DeviceClass.isWeak(lowRam = false, memoryClassMb = 256, totalRamMb = 2_850))
        assertFalse(DeviceClass.isWeak(lowRam = false, memoryClassMb = 256, totalRamMb = 3_700))
        assertFalse(DeviceClass.isWeak(lowRam = false, memoryClassMb = 512, totalRamMb = 0))
    }

    @Test
    fun settingOverridesTheDevice() {
        assertTrue(LiteMode.resolve(LiteSetting.AUTO, weakDevice = true))
        assertFalse(LiteMode.resolve(LiteSetting.AUTO, weakDevice = false))
        assertTrue(LiteMode.resolve(LiteSetting.ON, weakDevice = false))
        assertFalse(LiteMode.resolve(LiteSetting.OFF, weakDevice = true))
    }

    @Test
    fun unknownSavedValueMeansAuto() {
        assertEquals(LiteSetting.AUTO, LiteSetting.fromKey(null))
        assertEquals(LiteSetting.AUTO, LiteSetting.fromKey("weird"))
        assertEquals(LiteSetting.OFF, LiteSetting.fromKey("off"))
    }

    @Test
    fun capsLargeAndUnboundedImageSizes() {
        assertEquals(Size(720, 720), LiteImageSizes.cap(Size.ORIGINAL))
        assertEquals(Size(720, 360), LiteImageSizes.cap(Size(1440, 720)))
        assertEquals(Size(300, 200), LiteImageSizes.cap(Size(300, 200)))
        val wideOnly = LiteImageSizes.cap(Size(Dimension.Pixels(2160), Dimension.Undefined))
        assertEquals(Dimension.Pixels(720), wideOnly.width)
        assertEquals(Dimension.Undefined, wideOnly.height)
    }

    @Test
    fun liteModeKeepsASmallerVideoCache() {
        val gb = 1024L * 1024 * 1024
        assertEquals(100L * 1024 * 1024, videoCacheBytes(10 * gb, lite = true))
        assertEquals(400L * 1024 * 1024, videoCacheBytes(10 * gb, lite = false))
    }

    @Test
    fun boxBlurAveragesNeighboursAndKeepsFlatAreas() {
        val white = 0xFFFFFFFF.toInt()
        val black = 0xFF000000.toInt()
        val flat = IntArray(9) { white }
        val out = IntArray(9)
        BoxBlur.horizontal(flat, out, 3, 3, 1)
        assertTrue(out.all { it == white })

        val row = intArrayOf(black, white, black)
        val blurred = IntArray(3)
        BoxBlur.horizontal(row, blurred, 3, 1, 1)
        assertEquals(0x55, blurred[1] and 0xFF)
    }
}
