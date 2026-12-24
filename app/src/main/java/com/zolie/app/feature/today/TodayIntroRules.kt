package com.zolie.app.feature.today

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first

enum class IntroStep { MEET, TURN_ON, LOCATION, PROVINCE, NOTIFICATIONS, READY }

enum class IntroChoice { TURN_ON, NOT_NOW, DISMISSED }

object TodayIntroRules {
    /** New and existing people alike see the intro once, the first time they are on Home and signed in. */
    fun shouldShow(signedIn: Boolean, settings: TodaySettings?): Boolean =
        signedIn && settings != null && settings.enabled && !settings.introSeen

    /** Only "Not now" turns the panel off. Closing the sheet without choosing leaves it as it was: on. */
    fun apply(choice: IntroChoice, settings: TodaySettings): TodaySettings = when (choice) {
        IntroChoice.TURN_ON -> settings.copy(enabled = true, introSeen = true)
        IntroChoice.NOT_NOW -> settings.copy(enabled = false, introSeen = true)
        IntroChoice.DISMISSED -> settings.copy(introSeen = true)
    }

    /** Asks for one thing at a time. The location step is there even when already allowed, only without the dialog. */
    fun afterTurnOn(): IntroStep = IntroStep.LOCATION

    /** [found] is false when the permission was refused, location is off, or the phone is outside Cambodia. */
    fun afterLocation(found: Boolean, needsNotifications: Boolean): IntroStep =
        if (found) afterProvince(needsNotifications) else IntroStep.PROVINCE

    fun afterProvince(needsNotifications: Boolean): IntroStep =
        if (needsNotifications) IntroStep.NOTIFICATIONS else IntroStep.READY

    /** The panel stays on whatever the answer was. */
    fun afterNotifications(): IntroStep = IntroStep.READY

    fun needsNotificationPermission(sdk: Int, granted: Boolean): Boolean = sdk >= 33 && !granted
}

/**
 * Lets other first-run surfaces on Home (greeting banner, system permission dialogs) wait for the intro:
 * `TodayIntroGate.awaitClosed()`, or collect [blocking].
 */
object TodayIntroGate {
    private val _blocking = MutableStateFlow(true)

    /** True while the intro is open, or while it isn't known yet whether it will open. */
    val blocking: StateFlow<Boolean> = _blocking.asStateFlow()

    suspend fun awaitClosed() {
        blocking.first { !it }
    }

    internal fun update(blocking: Boolean) {
        _blocking.value = blocking
    }
}
