package com.zolie.app

import com.zolie.app.feature.home.HomeStylesHintRules
import com.zolie.app.feature.home.StylesHintContext
import com.zolie.app.feature.home.StylesHintState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeStylesHintRulesTest {
    private val state = StylesHintState(seen = false, introDoneSession = 1, session = 2)
    private val ready = StylesHintContext(
        signedIn = true,
        session = 2,
        todayIntroDone = true,
        todayIntroBlocking = false,
        homeUncovered = true,
        greetingShowing = false,
        scrolledItems = HomeStylesHintRules.SCROLL_ITEMS
    )

    private fun show(s: StylesHintState = state, c: StylesHintContext = ready) = HomeStylesHintRules.shouldShow(s, c)

    @Test
    fun showsWhenEverythingLines_up() = assertTrue(show())

    @Test
    fun scrollThresholdIsFour() = assertEquals(4, HomeStylesHintRules.SCROLL_ITEMS)

    @Test
    fun alreadySeenNeverShows() = assertFalse(show(s = state.copy(seen = true)))

    @Test
    fun notSignedInNeverShows() = assertFalse(show(c = ready.copy(signedIn = false)))

    @Test
    fun sessionZeroNeverShows() = assertFalse(show(s = state.copy(introDoneSession = 0), c = ready.copy(session = 0)))

    @Test
    fun noIntroSessionNeverShows() = assertFalse(show(s = state.copy(introDoneSession = null)))

    @Test
    fun sameSessionAsIntroDoesNotShow() = assertFalse(show(c = ready.copy(session = 1)))

    @Test
    fun earlierSessionDoesNotShow() = assertFalse(show(s = state.copy(introDoneSession = 5), c = ready.copy(session = 2)))

    @Test
    fun laterSessionShows() = assertTrue(show(c = ready.copy(session = 9)))

    @Test
    fun introNotDoneDoesNotShow() = assertFalse(show(c = ready.copy(todayIntroDone = false)))

    @Test
    fun introBlockingDoesNotShow() = assertFalse(show(c = ready.copy(todayIntroBlocking = true)))

    @Test
    fun homeCoveredDoesNotShow() = assertFalse(show(c = ready.copy(homeUncovered = false)))

    @Test
    fun greetingShowingDoesNotShow() = assertFalse(show(c = ready.copy(greetingShowing = true)))

    @Test
    fun notScrolledEnoughDoesNotShow() = assertFalse(show(c = ready.copy(scrolledItems = HomeStylesHintRules.SCROLL_ITEMS - 1)))

    @Test
    fun scrollingMoreStillShows() = assertTrue(show(c = ready.copy(scrolledItems = 40)))

    @Test
    fun todayIntroDoneWhenPanelOff() = assertTrue(HomeStylesHintRules.todayIntroDone(enabled = false, introSeen = false))

    @Test
    fun todayIntroDoneWhenSeen() = assertTrue(HomeStylesHintRules.todayIntroDone(enabled = true, introSeen = true))

    @Test
    fun todayIntroNotDoneWhenEnabledAndUnseen() = assertFalse(HomeStylesHintRules.todayIntroDone(enabled = true, introSeen = false))
}
