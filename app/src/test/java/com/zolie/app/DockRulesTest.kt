package com.zolie.app

import com.zolie.app.feature.main.DockItem
import com.zolie.app.feature.main.DockItem.CLIPS
import com.zolie.app.feature.main.DockItem.EVENTS
import com.zolie.app.feature.main.DockItem.EXPLORE
import com.zolie.app.feature.main.DockItem.HOME
import com.zolie.app.feature.main.DockItem.ME
import com.zolie.app.feature.main.DockItem.MESSAGES
import com.zolie.app.feature.main.DockItem.NOTIFICATIONS
import com.zolie.app.feature.main.DockItem.SNEH
import com.zolie.app.feature.main.DockProblem
import com.zolie.app.feature.main.DockRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DockRulesTest {
    @Test
    fun defaultIsTodaysBar() {
        assertEquals(listOf(HOME, CLIPS, SNEH, ME), DockRules.effective(null, snehEligible = true))
    }

    @Test
    fun snehIsLeftOutForTeensAndTheSlotFreed() {
        assertEquals(listOf(HOME, CLIPS, ME), DockRules.effective(null, snehEligible = false))
        assertFalse(SNEH in DockRules.available(false))
        assertEquals(DockProblem.NOT_AVAILABLE, DockRules.toggle(listOf(HOME, CLIPS, ME), SNEH, true, false).problem)
    }

    @Test
    fun aSixthItemIsRefused() {
        val full = listOf(HOME, CLIPS, SNEH, MESSAGES, ME)
        val change = DockRules.toggle(full, EVENTS, on = true, snehEligible = true)
        assertEquals(DockProblem.FULL, change.problem)
        assertEquals(full, change.items)
    }

    @Test
    fun cannotGoBelowThree() {
        val three = listOf(HOME, CLIPS, ME)
        assertEquals(DockProblem.TOO_FEW, DockRules.toggle(three, CLIPS, on = false, snehEligible = true).problem)
    }

    @Test
    fun homeAndProfileAreLocked() {
        val bar = listOf(HOME, CLIPS, SNEH, ME)
        assertEquals(DockProblem.LOCKED, DockRules.toggle(bar, HOME, false, true).problem)
        assertEquals(DockProblem.LOCKED, DockRules.toggle(bar, ME, false, true).problem)
        assertEquals(listOf(HOME, CLIPS, SNEH, ME), DockRules.effective(listOf(CLIPS, SNEH), true))
    }

    @Test
    fun newItemsGoBeforeProfileAndLockedItemsCanMove() {
        val added = DockRules.toggle(listOf(HOME, CLIPS, ME), MESSAGES, on = true, snehEligible = true)
        assertNull(added.problem)
        assertEquals(listOf(HOME, CLIPS, MESSAGES, ME), added.items)
        assertEquals(listOf(CLIPS, HOME, MESSAGES, ME), DockRules.move(added.items, 1, 0))
        assertEquals(added.items, DockRules.move(added.items, 0, 9))
    }

    @Test
    fun savedBarIsTrimmedToTheLimits() {
        val tooMany = listOf(HOME, CLIPS, SNEH, EXPLORE, MESSAGES, NOTIFICATIONS, EVENTS, ME)
        val shown = DockRules.effective(tooMany, true)
        assertEquals(DockRules.MAX, shown.size)
        assertTrue(HOME in shown && ME in shown)
        assertEquals(3, DockRules.effective(listOf(HOME), true).size)
    }

    @Test
    fun headerShortcutsHideWhenInTheBar() {
        val bar = listOf(HOME, MESSAGES, NOTIFICATIONS, ME)
        assertFalse(DockRules.headerShows(MESSAGES, bar))
        assertFalse(DockRules.headerShows(NOTIFICATIONS, bar))
        assertTrue(DockRules.headerShows(EXPLORE, bar))
    }

    @Test
    fun savedBarRoundTrips() {
        val bar = listOf(HOME, EVENTS, CLIPS, ME)
        assertEquals(bar, DockRules.decode(DockRules.encode(bar)))
        assertEquals(listOf(HOME, ME), DockRules.decode("HOME,OLD,ME"))
        assertNull(DockRules.decode(null))
        assertNull(DockRules.decode(""))
        assertEquals(listOf<DockItem>(), emptyList<DockItem>())
    }
}
