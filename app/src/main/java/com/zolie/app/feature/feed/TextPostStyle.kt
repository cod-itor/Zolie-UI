package com.zolie.app.feature.feed

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.zolie.app.R
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.dto.PostDto

/** How big a text-only post is drawn, by how much there is to read. */
enum class TextPostSize { EMOJI, HUGE, LARGE, BODY }

object TextPostRules {
    const val HUGE_MAX = 40
    const val LARGE_MAX = 140
    const val EMOJI_MAX = 6
    const val COLLAPSED_LINES = 8

    fun size(text: String): TextPostSize {
        val trimmed = text.trim()
        val emoji = emojiCount(trimmed)
        return when {
            emoji in 1..EMOJI_MAX && isEmojiOnly(trimmed) -> TextPostSize.EMOJI
            trimmed.length <= HUGE_MAX -> TextPostSize.HUGE
            trimmed.length <= LARGE_MAX -> TextPostSize.LARGE
            else -> TextPostSize.BODY
        }
    }

    /** Only emoji (with their joiners, skin tones and variation marks) and spaces. */
    fun isEmojiOnly(text: String): Boolean {
        if (text.isBlank()) return false
        var i = 0
        var sawEmoji = false
        while (i < text.length) {
            val cp = text.codePointAt(i)
            when {
                Character.isWhitespace(cp) || isEmojiJoiner(cp) -> Unit
                isEmojiBase(cp) -> sawEmoji = true
                else -> return false
            }
            i += Character.charCount(cp)
        }
        return sawEmoji
    }

    fun emojiCount(text: String): Int {
        var i = 0
        var count = 0
        var joined = false
        while (i < text.length) {
            val cp = text.codePointAt(i)
            if (cp == ZWJ) joined = true
            else if (isEmojiBase(cp) && !isSkinTone(cp) && !isRegionalSecond(text, i)) {
                if (!joined) count++
                joined = false
            }
            i += Character.charCount(cp)
        }
        return count
    }

    fun containsKhmer(text: String): Boolean = text.any { it in 'ក'..'៿' || it in '᧠'..'᧿' }

    private const val ZWJ = 0x200D

    private fun isEmojiBase(cp: Int): Boolean =
        cp in 0x1F000..0x1FAFF || cp in 0x2600..0x27BF || cp in 0x2B00..0x2BFF || cp in 0x2300..0x23FF ||
            cp in 0x2190..0x21FF || cp == 0x3030 || cp == 0x303D || cp == 0x3297 || cp == 0x3299 ||
            cp == 0x00A9 || cp == 0x00AE || cp == 0x2122

    private fun isEmojiJoiner(cp: Int): Boolean =
        cp == ZWJ || cp in 0xFE00..0xFE0F || cp == 0x20E3 || cp in 0xE0020..0xE007F

    private fun isSkinTone(cp: Int): Boolean = cp in 0x1F3FB..0x1F3FF

    /** The second half of a flag (two regional letters) is not a new emoji. */
    private fun isRegionalSecond(text: String, index: Int): Boolean {
        val cp = text.codePointAt(index)
        if (cp !in 0x1F1E6..0x1F1FF || index < 2) return false
        val previous = text.codePointBefore(index)
        if (previous !in 0x1F1E6..0x1F1FF) return false
        var regionalRun = 0
        var j = index
        while (j > 0) {
            val p = text.codePointBefore(j)
            if (p !in 0x1F1E6..0x1F1FF) break
            regionalRun++
            j -= Character.charCount(p)
        }
        return regionalRun % 2 == 1
    }
}

/** A text-only post: text and nothing else (no photo, poll, sound or coloured background). */
val PostDto.isPlainText: Boolean
    get() = media.none { !it.url.isNullOrBlank() } && poll == null && sound?.audioUrl.isNullOrBlank() &&
        !isPoster && caption.orEmpty().isNotBlank()

/** The type for a text post of [size], with a roomier line height for Khmer. */
@Composable
fun textPostStyle(size: TextPostSize, khmer: Boolean): TextStyle {
    val base = MaterialTheme.typography.bodyLarge
    val leading = if (khmer) 1.55f else 1.3f
    return when (size) {
        TextPostSize.EMOJI -> base.copy(fontSize = 46.sp, lineHeight = 56.sp)
        TextPostSize.HUGE -> base.copy(fontSize = 26.sp, lineHeight = (26 * leading).sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.01).em)
        TextPostSize.LARGE -> base.copy(fontSize = 20.sp, lineHeight = (20 * leading).sp, fontWeight = FontWeight.Medium)
        TextPostSize.BODY -> base.copy(fontSize = 16.5.sp, lineHeight = (16.5f * (leading + 0.1f)).sp)
    }
}

/** The words of a text post, sized by length, with tappable #tags, @names and links. Long posts fold after 8 lines. */
@Composable
fun TextPostText(text: String, modifier: Modifier = Modifier, expanded: Boolean = false, centered: Boolean = false, onOpen: (() -> Unit)? = null) {
    val colors = ZolieTheme.colors
    val trimmed = text.trim()
    val size = remember(trimmed) { TextPostRules.size(trimmed) }
    val khmer = remember(trimmed) { TextPostRules.containsKhmer(trimmed) }
    var open by rememberSaveable(trimmed) { mutableStateOf(expanded) }
    var overflows by remember(trimmed) { mutableStateOf(false) }
    val folds = size == TextPostSize.BODY && !open
    Column(modifier.animateContentSize()) {
        Text(
            text = linkedText(trimmed),
            style = textPostStyle(size, khmer),
            color = colors.textPrimary,
            textAlign = if (centered) TextAlign.Center else TextAlign.Start,
            maxLines = if (folds) TextPostRules.COLLAPSED_LINES else Int.MAX_VALUE,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { if (folds) overflows = it.hasVisualOverflow },
            modifier = Modifier.fillMaxWidth().then(onOpen?.let { Modifier.clickable(onClick = it) } ?: Modifier)
        )
        if (overflows && !open) {
            TextButton(onClick = { open = true }) {
                Text(stringResource(R.string.feed_see_more), color = colors.brandPrimary, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
