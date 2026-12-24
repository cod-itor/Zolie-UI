package com.zolie.app

import com.zolie.app.feature.today.IntroChoice
import com.zolie.app.feature.today.IntroStep
import com.zolie.app.feature.today.TodayIntroRules
import com.zolie.app.feature.today.TodaySettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TodayIntroRulesTest {
    @Test
    fun shownOnceToSignedInPeopleAfterSettingsLoad() {
        // A new install and an existing person both start with the defaults.
        assertTrue(TodayIntroRules.shouldShow(true, TodaySettings()))
        assertTrue(TodayIntroRules.shouldShow(true, TodaySettings(provinceCode = "17")))
        assertFalse(TodayIntroRules.shouldShow(false, TodaySettings()))
        assertFalse(TodayIntroRules.shouldShow(true, null))
        IntroChoice.entries.forEach {
            assertFalse(it.name, TodayIntroRules.shouldShow(true, TodayIntroRules.apply(it, TodaySettings())))
        }
    }

    @Test
    fun choicesDecideWhetherThePanelStaysOn() {
        val on = TodaySettings()
        val off = TodaySettings(enabled = false)
        assertEquals(on.copy(introSeen = true), TodayIntroRules.apply(IntroChoice.TURN_ON, off))
        assertEquals(off.copy(introSeen = true), TodayIntroRules.apply(IntroChoice.NOT_NOW, on))
        assertEquals(on.copy(introSeen = true), TodayIntroRules.apply(IntroChoice.DISMISSED, on))
    }

    @Test
    fun stepsAfterTurningOn() {
        assertEquals(IntroStep.LOCATION, TodayIntroRules.afterTurnOn())
        assertEquals(IntroStep.NOTIFICATIONS, TodayIntroRules.afterLocation(found = true, needsNotifications = true))
        assertEquals(IntroStep.READY, TodayIntroRules.afterLocation(found = true, needsNotifications = false))
        assertEquals(IntroStep.PROVINCE, TodayIntroRules.afterLocation(found = false, needsNotifications = true))
        assertEquals(IntroStep.PROVINCE, TodayIntroRules.afterLocation(found = false, needsNotifications = false))
        assertEquals(IntroStep.NOTIFICATIONS, TodayIntroRules.afterProvince(true))
        assertEquals(IntroStep.READY, TodayIntroRules.afterProvince(false))
        assertEquals(IntroStep.READY, TodayIntroRules.afterNotifications())
    }

    @Test
    fun onlyAndroidThirteenAndUpAsksForNotifications() {
        assertFalse(TodayIntroRules.needsNotificationPermission(32, granted = false))
        assertTrue(TodayIntroRules.needsNotificationPermission(33, granted = false))
        assertFalse(TodayIntroRules.needsNotificationPermission(34, granted = true))
    }
}
