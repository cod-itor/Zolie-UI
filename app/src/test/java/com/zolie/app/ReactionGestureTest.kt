package com.zolie.app

import com.zolie.app.core.designsystem.components.ReactionGesture
import com.zolie.app.core.designsystem.components.ReactionRelease
import com.zolie.app.core.designsystem.components.ReactionTrayLayout
import com.zolie.app.core.designsystem.components.ReactionTrayLayout.Companion.NONE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReactionGestureTest {
    // The tray runs from x = 10 to 300 and y = 100 to 150. At rest emoji i covers 15 + 40i up to 55 + 40i.
    private val tray = ReactionTrayLayout(
        left = 10f, top = 100f, height = 50f, slot = 40f, padding = 5f, count = 7,
        overlayTop = 0f, overlayWidth = 400f, overlayHeight = 250f, targetX = 40f, targetY = 200f
    )
    private val slop = 20f
    private val y = 125f

    private fun restCenter(index: Int) = 35f + 40f * index

    private fun at(x: Float, hovered: Int = NONE, atY: Float = y) = tray.indexAt(x, atY, hovered, slop)

    private fun place(anchorLeft: Float, anchorTop: Float, screenWidth: Float = 1000f) = ReactionTrayLayout.place(
        anchorLeft = anchorLeft, anchorTop = anchorTop, anchorWidth = 100f, anchorHeight = 40f,
        screenWidth = screenWidth, topInset = 50f, count = 7, maxSlot = 48f, height = 56f,
        padding = 4f, margin = 8f, gap = 8f, headroom = 72f, targetInset = 20f
    )

    private fun gesture() = ReactionGesture(touchSlop = 10f, hoverSlop = slop)

    /** A long press on the button, below the tray. */
    private fun held() = gesture().apply { longPress(tray, 40f, 200f) }

    @Test
    fun atRestEveryEmojiOwnsItsOwnSlot() {
        for (i in 0 until 7) {
            assertEquals(i, at(15f + 40f * i + 1f))
            assertEquals(i, at(restCenter(i)))
            assertEquals(i, at(55f + 40f * i - 1f))
        }
    }

    @Test
    fun theHoveredEmojiKeepsTheFingerUpToItsEnlargedEdge() {
        // Enlarged, emoji 0 is 1.7 slots = 68 wide, so it reaches x = 83 instead of 55.
        assertEquals(1, at(70f))
        assertEquals(0, at(70f, hovered = 0))
        assertEquals(0, at(82f, hovered = 0))
        assertEquals(1, at(84f, hovered = 0))
    }

    @Test
    fun sweepingAcrossAndBackVisitsEveryEmojiInOrderWithoutFlicker() {
        val rightwards = (15..295).map { it.toFloat() }
        for ((path, expected) in listOf(rightwards to (0..6).toList(), rightwards.reversed() to (6 downTo 0).toList())) {
            var hovered = NONE
            val visited = mutableListOf<Int>()
            for (x in path) {
                hovered = at(x, hovered)
                assertEquals("flicker at x=$x", hovered, at(x, hovered))
                if (visited.lastOrNull() != hovered) visited += hovered
            }
            assertEquals(expected, visited)
        }
    }

    @Test
    fun theEndsStillCountWithinTheSlop() {
        assertEquals(0, at(10f - 19f))
        assertEquals(6, at(300f + 19f))
        assertEquals(3, at(restCenter(3), atY = 100f - 19f))
        assertEquals(3, at(restCenter(3), atY = 150f + 19f))
    }

    @Test
    fun beyondTheSlopIsNothing() {
        assertEquals(NONE, at(restCenter(3), atY = 100f - 21f))
        assertEquals(NONE, at(restCenter(3), atY = 150f + 21f))
        assertEquals(NONE, at(10f - 21f))
        assertEquals(NONE, at(300f + 21f))
    }

    @Test
    fun hoveringDoesNotChangeTheTraysWidth() {
        for (hovered in 0 until 7) {
            val widths = (0 until 7).map { tray.slot * tray.scaleOf(it, hovered) }
            assertEquals(7 * 40f, widths.sum(), 0.01f)
            assertEquals(15f, tray.centerOf(0, hovered) - widths.first() / 2, 0.01f)
            assertEquals(295f, tray.centerOf(6, hovered) + widths.last() / 2, 0.01f)
            assertTrue(widths[hovered] > 40f)
        }
    }

    @Test
    fun theTraySitsAboveTheButtonCentredOnIt() {
        val layout = place(anchorLeft = 300f, anchorTop = 1000f)
        assertEquals(48f, layout.slot, 0.01f)
        assertEquals(350f, layout.left + layout.width / 2, 0.01f)
        assertEquals(1000f - 8f - 56f, layout.overlayTop + layout.top, 0.01f)
        assertEquals(320f, layout.targetX, 0.01f)
        assertEquals(1020f, layout.overlayTop + layout.targetY, 0.01f)
    }

    @Test
    fun theTrayGoesBelowWhenThereIsNoRoomAbove() {
        val layout = place(anchorLeft = 300f, anchorTop = 60f)
        assertEquals(60f + 40f + 8f, layout.overlayTop + layout.top, 0.01f)
        assertTrue(layout.top + layout.height <= layout.overlayHeight)
    }

    @Test
    fun theTrayStaysOnScreenAtBothEdges() {
        assertEquals(8f, place(anchorLeft = 0f, anchorTop = 1000f).left, 0.01f)
        val right = place(anchorLeft = 900f, anchorTop = 1000f)
        assertEquals(992f, right.left + right.width, 0.01f)
    }

    @Test
    fun slotsShrinkToFitANarrowScreen() {
        val layout = place(anchorLeft = 100f, anchorTop = 1000f, screenWidth = 300f)
        assertTrue(layout.slot < 48f)
        assertEquals(8f, layout.left, 0.01f)
        assertEquals(292f, layout.left + layout.width, 0.01f)
    }

    @Test
    fun aShortPressIsATap() {
        assertEquals(ReactionRelease.Tap, gesture().release())
    }

    @Test
    fun aLongPressLiftedInPlaceKeepsTheTrayOpenEvenWithJitter() {
        assertEquals(ReactionRelease.KeepOpen, held().release())

        val jittery = held()
        assertFalse(jittery.moveTo(46f, 205f))
        assertFalse(jittery.moveTo(34f, 194f))
        assertEquals(NONE, jittery.hovered)
        assertEquals(ReactionRelease.KeepOpen, jittery.release())
    }

    @Test
    fun draggingOntoAnEmojiAndLettingGoSelectsIt() {
        val gesture = held()
        assertTrue(gesture.moveTo(restCenter(3), y))
        assertEquals(3, gesture.hovered)
        assertEquals(ReactionRelease.Select(3), gesture.release())
    }

    @Test
    fun draggingAndLettingGoOutsideCancels() {
        val gesture = held()
        gesture.moveTo(restCenter(3), y)
        assertTrue(gesture.moveTo(restCenter(3), 20f))
        assertEquals(NONE, gesture.hovered)
        assertEquals(ReactionRelease.Cancel, gesture.release())

        val neverReached = held()
        neverReached.moveTo(200f, 240f)
        assertEquals(ReactionRelease.Cancel, neverReached.release())
    }

    @Test
    fun pressingAnOpenTraySelectsWhatIsTouchedOrCancels() {
        val on = gesture().apply { pressTray(tray, restCenter(5), y) }
        assertEquals(5, on.hovered)
        assertEquals(ReactionRelease.Select(5), on.release())

        val off = gesture().apply { pressTray(tray, restCenter(5), 20f) }
        assertEquals(ReactionRelease.Cancel, off.release())
    }
}
