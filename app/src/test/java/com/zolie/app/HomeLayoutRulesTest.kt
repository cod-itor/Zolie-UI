package com.zolie.app

import com.zolie.app.feature.home.HomeLayout
import com.zolie.app.feature.home.HomeModule
import com.zolie.app.feature.home.HomePrefs
import com.zolie.app.feature.home.HomePrefsRules
import com.zolie.app.feature.home.HomeSection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLayoutRulesTest {
    @Test
    fun defaultsAreClassicWithEverythingShown() {
        val prefs = HomePrefs()
        assertEquals(HomeLayout.CLASSIC, prefs.layout)
        HomeSection.entries.forEach { assertTrue(prefs.shows(it)) }
    }

    @Test
    fun unknownOrMissingLayoutFallsBackToClassic() {
        assertEquals(HomeLayout.CLASSIC, HomePrefsRules.layoutOf(null))
        assertEquals(HomeLayout.CLASSIC, HomePrefsRules.layoutOf("TIMELINE"))
        assertEquals(HomeLayout.FOCUS, HomePrefsRules.layoutOf("GALLERY"))
        assertEquals(HomeLayout.MOSAIC, HomePrefsRules.layoutOf("COMPACT"))
        assertEquals(HomeLayout.FOCUS, HomePrefsRules.layoutOf("FOCUS"))
    }

    @Test
    fun hiddenSectionsIgnoreUnknownNames() {
        assertEquals(setOf(HomeSection.STORIES), HomePrefsRules.hiddenOf(setOf("STORIES", "OLD_THING")))
        assertEquals(emptySet<HomeSection>(), HomePrefsRules.hiddenOf(null))
    }

    @Test
    fun turningASectionOffAndOnAgain() {
        val off = HomePrefsRules.setShown(HomePrefs(), HomeSection.GREETING, false)
        assertFalse(off.shows(HomeSection.GREETING))
        val on = HomePrefsRules.setShown(off, HomeSection.GREETING, true)
        assertTrue(on.shows(HomeSection.GREETING))
        assertEquals(off, HomePrefsRules.setShown(off, HomeSection.GREETING, false))
    }

    @Test
    fun hiddenModulesAreLeftOutInOrder() {
        val available = listOf(HomeModule.PEOPLE, HomeModule.CLIPS, HomeModule.TAGS)
        val prefs = HomePrefs(hidden = setOf(HomeSection.CLIPS))
        assertEquals(listOf(HomeModule.PEOPLE, HomeModule.TAGS), HomePrefsRules.visibleModules(available, prefs))
        val noTrending = HomePrefs(hidden = setOf(HomeSection.TRENDING, HomeSection.PEOPLE))
        assertEquals(listOf(HomeModule.CLIPS), HomePrefsRules.visibleModules(available, noTrending))
    }

    @Test
    fun mosaicGroupsAreThreesWithARemainder() {
        assertEquals(listOf(0..2, 3..5, 6..6), HomePrefsRules.mosaicGroups(7))
        assertEquals(emptyList<IntRange>(), HomePrefsRules.mosaicGroups(0))
        assertEquals(listOf(0..1), HomePrefsRules.mosaicGroups(2))
    }
}
