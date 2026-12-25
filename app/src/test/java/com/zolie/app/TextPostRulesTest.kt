package com.zolie.app

import com.zolie.app.feature.feed.TextPostRules
import com.zolie.app.feature.feed.TextPostSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextPostRulesTest {
    @Test
    fun shortTextIsHuge() {
        assertEquals(TextPostSize.HUGE, TextPostRules.size("yoooooo"))
        assertEquals(TextPostSize.HUGE, TextPostRules.size("a".repeat(40)))
    }

    @Test
    fun mediumTextIsLargeAndLongTextIsBody() {
        assertEquals(TextPostSize.LARGE, TextPostRules.size("a".repeat(41)))
        assertEquals(TextPostSize.LARGE, TextPostRules.size("a".repeat(140)))
        assertEquals(TextPostSize.BODY, TextPostRules.size("a".repeat(141)))
    }

    @Test
    fun emojiOnlyIsBig() {
        assertEquals(TextPostSize.EMOJI, TextPostRules.size("🔥"))
        assertEquals(TextPostSize.EMOJI, TextPostRules.size(" 😂😂 💜 "))
        assertEquals(TextPostSize.EMOJI, TextPostRules.size("👍🏽"))
        assertEquals(TextPostSize.EMOJI, TextPostRules.size("👨‍👩‍👧"))
        assertEquals(TextPostSize.EMOJI, TextPostRules.size("🇰🇭"))
    }

    @Test
    fun manyEmojiOrMixedTextIsNotBigEmoji() {
        assertEquals(TextPostSize.HUGE, TextPostRules.size("😂😂😂😂😂😂😂"))
        assertEquals(TextPostSize.HUGE, TextPostRules.size("haha 😂"))
        assertFalse(TextPostRules.isEmojiOnly("hi"))
        assertFalse(TextPostRules.isEmojiOnly("   "))
    }

    @Test
    fun emojiCountTreatsJoinedAndFlagsAsOne() {
        assertEquals(1, TextPostRules.emojiCount("👨‍👩‍👧"))
        assertEquals(1, TextPostRules.emojiCount("🇰🇭"))
        assertEquals(2, TextPostRules.emojiCount("🇰🇭🇹🇭"))
        assertEquals(1, TextPostRules.emojiCount("👍🏽"))
    }

    @Test
    fun khmerIsDetected() {
        assertTrue(TextPostRules.containsKhmer("សួស្តី"))
        assertFalse(TextPostRules.containsKhmer("hello"))
    }
}
