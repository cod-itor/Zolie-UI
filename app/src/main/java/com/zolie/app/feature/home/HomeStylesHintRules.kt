package com.zolie.app.feature.home

data class StylesHintState(
    val seen: Boolean = false,
    val introDoneSession: Int? = null,
    val session: Int = 0
)

/** What Home knows right now, for deciding whether the "pick a style" hint may open. */
data class StylesHintContext(
    val signedIn: Boolean,
    val session: Int,
    val todayIntroDone: Boolean,
    val todayIntroBlocking: Boolean,
    val homeUncovered: Boolean,
    val greetingShowing: Boolean,
    val scrolledItems: Int
)

object HomeStylesHintRules {
    const val SCROLL_ITEMS = 4

    /** Today's intro counts as done once it was seen, or when the panel is off and it will never open. */
    fun todayIntroDone(enabled: Boolean, introSeen: Boolean): Boolean = introSeen || !enabled

    /**
     * Once only, on a launch after the one where the Cambodia Today intro was finished, after some scrolling,
     * and never while anything else is on top of Home.
     */
    fun shouldShow(state: StylesHintState, now: StylesHintContext): Boolean {
        if (state.seen || !now.signedIn || now.session <= 0) return false
        val introSession = state.introDoneSession ?: return false
        if (!now.todayIntroDone || now.todayIntroBlocking) return false
        if (now.session <= introSession) return false
        if (!now.homeUncovered || now.greetingShowing) return false
        return now.scrolledItems >= SCROLL_ITEMS
    }
}
