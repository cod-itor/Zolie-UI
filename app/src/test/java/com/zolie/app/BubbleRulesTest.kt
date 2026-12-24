package com.zolie.app

import com.zolie.app.core.designsystem.components.BadgeRules
import com.zolie.app.core.push.PushKind
import com.zolie.app.feature.bubbles.BUBBLE_ACCENTS
import com.zolie.app.feature.bubbles.BubbleRules
import com.zolie.app.feature.bubbles.BubbleScope
import com.zolie.app.feature.bubbles.BubbleSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BubbleRulesTest {
    private val on = BubbleSettings(enabled = true)

    @Test fun supportedFromSdk30() {
        assertFalse(BubbleRules.supported(29))
        assertTrue(BubbleRules.supported(30))
    }
    @Test fun disabledOrBlankDenied() {
        assertFalse(BubbleRules.allowsChat(BubbleSettings(enabled = false), "c"))
        assertFalse(BubbleRules.allowsChat(on, " "))
        assertFalse(BubbleRules.allowsChat(on, null))
    }
    @Test fun allScopeAllows() = assertTrue(BubbleRules.allowsChat(on, "c"))
    @Test fun chosenScopeOnlyChosen() {
        val s = on.copy(scope = BubbleScope.CHOSEN, chosen = setOf("a"))
        assertTrue(BubbleRules.allowsChat(s, "a"))
        assertFalse(BubbleRules.allowsChat(s, "b"))
    }
    @Test fun shouldBubbleOnlyMessages() {
        assertTrue(BubbleRules.shouldBubble(on, PushKind.MESSAGE, "c", 30))
        assertFalse(BubbleRules.shouldBubble(on, PushKind.MESSAGE_REQUEST, "c", 30))
        assertFalse(BubbleRules.shouldBubble(on, PushKind.ACTIVITY, "c", 30))
    }
    @Test fun shouldBubbleNeedsSdk30() = assertFalse(BubbleRules.shouldBubble(on, PushKind.MESSAGE, "c", 29))
    @Test fun toggleChat() {
        val added = BubbleRules.toggleChat(on, "a", true)
        assertEquals(setOf("a"), added.chosen)
        assertEquals(emptySet<String>(), BubbleRules.toggleChat(added, "a", false).chosen)
    }
    @Test fun initialsCases() {
        assertEquals("SL", BubbleRules.initials("Sreypich Lim"))
        assertEquals("D", BubbleRules.initials("dita"))
        assertEquals("Z", BubbleRules.initials(""))
        assertEquals("SL", BubbleRules.initials("  sreypich    lim  "))
    }
    @Test fun accentClamps() {
        assertEquals(BUBBLE_ACCENTS.first(), BubbleSettings(accent = -3).accentColor)
        assertEquals(BUBBLE_ACCENTS.last(), BubbleSettings(accent = 99).accentColor)
    }
    @Test fun badgeLabels() {
        assertNull(BadgeRules.label(0))
        assertNull(BadgeRules.label(-4))
        assertEquals("1", BadgeRules.label(1))
        assertEquals("9", BadgeRules.label(9))
        assertEquals("9+", BadgeRules.label(10))
    }
}
