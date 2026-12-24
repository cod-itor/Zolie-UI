package com.zolie.app

import com.zolie.app.feature.home.HomeModule
import com.zolie.app.feature.home.HomeModuleRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeModuleRulesTest {
    private val all = listOf(HomeModule.PEOPLE, HomeModule.CLIPS, HomeModule.TAGS)

    @Test
    fun availableOrdersPeopleClipsTags() {
        assertEquals(all, HomeModuleRules.available(people = true, tags = true, clips = true))
    }

    @Test
    fun availableSkipsMissing() {
        assertEquals(listOf(HomeModule.CLIPS), HomeModuleRules.available(people = false, tags = false, clips = true))
        assertEquals(listOf(HomeModule.PEOPLE, HomeModule.TAGS), HomeModuleRules.available(true, true, false))
        assertTrue(HomeModuleRules.available(false, false, false).isEmpty())
    }

    @Test
    fun placementUsesSlots1_4_7() {
        assertEquals(
            mapOf(1 to listOf(HomeModule.PEOPLE), 4 to listOf(HomeModule.CLIPS), 7 to listOf(HomeModule.TAGS)),
            HomeModuleRules.placement(10, all)
        )
    }

    @Test
    fun placementClampsToLastPostWhenFeedIsShort() {
        assertEquals(mapOf(1 to all), HomeModuleRules.placement(2, all))
    }

    @Test
    fun placementPartiallyClamps() {
        assertEquals(
            mapOf(1 to listOf(HomeModule.PEOPLE), 3 to listOf(HomeModule.CLIPS, HomeModule.TAGS)),
            HomeModuleRules.placement(4, all)
        )
    }

    @Test
    fun placementWithNoPostsUsesKeyMinusOne() {
        assertEquals(mapOf(-1 to all), HomeModuleRules.placement(0, all))
    }

    @Test
    fun placementWithNoModulesIsEmpty() {
        assertTrue(HomeModuleRules.placement(5, emptyList()).isEmpty())
    }
}
