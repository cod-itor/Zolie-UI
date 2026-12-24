package com.zolie.app

import com.zolie.app.feature.main.DockItem
import com.zolie.app.feature.main.MainTab
import com.zolie.app.feature.main.TabSwipeRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TabSwipeRulesTest {
    @Test
    fun pagesFollowTheBarAndSkipOverlayItems() {
        val bar = listOf(DockItem.HOME, DockItem.MESSAGES, DockItem.CLIPS, DockItem.EXPLORE, DockItem.ME)
        assertEquals(listOf(MainTab.HOME, MainTab.CLIPS, MainTab.ME), TabSwipeRules.pages(bar))
        assertEquals(listOf(MainTab.CLIPS, MainTab.HOME, MainTab.ME), TabSwipeRules.pages(listOf(DockItem.CLIPS, DockItem.HOME, DockItem.ME)))
    }

    @Test
    fun neighboursAndEnds() {
        val pages = listOf(MainTab.HOME, MainTab.CLIPS, MainTab.SNEH, MainTab.ME)
        assertEquals(MainTab.CLIPS, TabSwipeRules.neighbor(pages, MainTab.HOME, 1))
        assertEquals(MainTab.SNEH, TabSwipeRules.neighbor(pages, MainTab.ME, -1))
        assertNull(TabSwipeRules.neighbor(pages, MainTab.ME, 1))
        assertNull(TabSwipeRules.neighbor(pages, MainTab.HOME, -1))
        assertNull(TabSwipeRules.neighbor(listOf(MainTab.HOME, MainTab.ME), MainTab.SNEH, 1))
    }

    @Test
    fun swipeRightOnHomeIsCambodiaToday() {
        assertTrue(TabSwipeRules.todayOwns(MainTab.HOME, 30f))
        assertFalse(TabSwipeRules.todayOwns(MainTab.HOME, -30f))
        assertFalse(TabSwipeRules.todayOwns(MainTab.CLIPS, 30f))
    }

    @Test
    fun onlyClearlySidewaysDragsAreTaken() {
        assertTrue(TabSwipeRules.claims(-30f, 5f, 16f))
        assertFalse(TabSwipeRules.claims(-30f, 25f, 16f))
        assertFalse(TabSwipeRules.claims(-10f, 0f, 16f))
    }

    @Test
    fun systemBackEdgesAreLeftAlone() {
        assertTrue(TabSwipeRules.inSystemEdge(10f, 1000f, 60f))
        assertTrue(TabSwipeRules.inSystemEdge(980f, 1000f, 60f))
        assertFalse(TabSwipeRules.inSystemEdge(500f, 1000f, 60f))
    }

    @Test
    fun commitsByDistanceOrFlick() {
        assertTrue(TabSwipeRules.commits(-300f, 1000f, 0f, 2000f))
        assertFalse(TabSwipeRules.commits(-100f, 1000f, -500f, 2000f))
        assertTrue(TabSwipeRules.commits(-100f, 1000f, -2500f, 2000f))
        assertFalse(TabSwipeRules.commits(-100f, 1000f, 2500f, 2000f))
        assertFalse(TabSwipeRules.commits(0f, 1000f, 0f, 2000f))
        assertEquals(1, TabSwipeRules.directionOf(-5f))
        assertEquals(-1, TabSwipeRules.directionOf(5f))
    }
}
