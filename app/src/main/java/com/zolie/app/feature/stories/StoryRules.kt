package com.zolie.app.feature.stories

import com.zolie.app.core.network.dto.StickerRequestDto
import com.zolie.app.core.network.dto.StickerTypeValues
import com.zolie.app.core.network.dto.StoryDto
import com.zolie.app.core.network.dto.StoryRingDto
import com.zolie.app.feature.feed.isoUtc
import com.zolie.app.feature.home.RelativeTimeFormatter

const val STORY_IMAGE_MS = 6_000L
const val MAX_STICKERS = 3
const val STICKER_PROMPT_MAX = 100
const val STICKER_OPTION_MAX = 40
const val STORY_TEXT_MAX = 500

val StoryDto.isVideo: Boolean get() = media?.kind == "video"

fun firstUnseenIndex(stories: List<StoryDto>): Int = stories.indexOfFirst { !it.seen }.coerceAtLeast(0)

/** Own ring first, then unseen, then seen; otherwise the server's order. */
fun sortRings(rings: List<StoryRingDto>, myId: String?): List<StoryRingDto> =
    rings.sortedBy { if (it.user.id == myId) 0 else if (it.hasUnseen) 1 else 2 }

data class StickerDraft(
    val type: String,
    val prompt: String = "",
    val options: List<String> = listOf("", ""),
    val correctOption: Int = 0,
    val url: String = "",
    val emoji: String = "😍",
    val countdownHours: Int = 6,
    val x: Float = 0.5f,
    val y: Float = 0.5f
) {
    enum class Problem { PROMPT, OPTIONS, CORRECT, URL }

    private val cleanOptions get() = options.map { it.trim() }.filter { it.isNotEmpty() }

    fun problem(): Problem? {
        val needsPrompt = type in setOf(StickerTypeValues.QUESTION, StickerTypeValues.COUNTDOWN, StickerTypeValues.QUIZ)
        val hasOptions = type == StickerTypeValues.POLL || type == StickerTypeValues.QUIZ
        return when {
            needsPrompt && prompt.isBlank() -> Problem.PROMPT
            hasOptions && cleanOptions.size < 2 -> Problem.OPTIONS
            type == StickerTypeValues.QUIZ && options.getOrNull(correctOption).isNullOrBlank() -> Problem.CORRECT
            type == StickerTypeValues.LINK && !isHttpUrl(normalizedUrl) -> Problem.URL
            else -> null
        }
    }

    val normalizedUrl: String
        get() = url.trim().let { if (it.isEmpty() || it.contains("://")) it else "https://$it" }

    fun toRequest(nowMillis: Long): StickerRequestDto {
        val hasOptions = type == StickerTypeValues.POLL || type == StickerTypeValues.QUIZ
        return StickerRequestDto(
            type = type,
            prompt = prompt.trim().take(STICKER_PROMPT_MAX).ifEmpty { null },
            emoji = emoji.takeIf { type == StickerTypeValues.EMOJI_SLIDER },
            endsAt = if (type == StickerTypeValues.COUNTDOWN) isoUtc(nowMillis + countdownHours * 3_600_000L) else null,
            x = x.coerceIn(0f, 1f),
            y = y.coerceIn(0f, 1f),
            options = if (hasOptions) cleanOptions.map { it.take(STICKER_OPTION_MAX) } else null,
            // Empty options are dropped, so the right answer is counted among the ones that stay.
            correctOption = if (type == StickerTypeValues.QUIZ) options.take(correctOption).count { it.isNotBlank() } else null,
            url = if (type == StickerTypeValues.LINK) normalizedUrl else null
        )
    }

    companion object {
        val COUNTDOWN_HOURS = listOf(1, 3, 6, 12, 23)
        val SLIDER_EMOJIS = listOf("😍", "🔥", "🌶️", "😂", "🙏", "💜")
        fun isHttpUrl(value: String): Boolean =
            Regex("^https?://[^\\s.]+\\.\\S+$", RegexOption.IGNORE_CASE).matches(value)
    }
}

data class CountdownParts(val ended: Boolean, val hours: Int, val minutes: Int, val seconds: Int)

fun countdownParts(endsAt: String?, nowMillis: Long): CountdownParts {
    val end = endsAt?.let(RelativeTimeFormatter::parseIsoMillis) ?: nowMillis
    val left = (end - nowMillis).coerceAtLeast(0L) / 1000L
    return CountdownParts(
        ended = left <= 0L,
        hours = (left / 3600L).toInt(),
        minutes = (left % 3600L / 60L).toInt(),
        seconds = (left % 60L).toInt()
    )
}
