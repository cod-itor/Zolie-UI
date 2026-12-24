package com.zolie.app.feature.feed

import com.zolie.app.core.network.dto.CommentDto
import com.zolie.app.core.network.dto.LikeResponseDto
import com.zolie.app.core.network.dto.PollDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.PostTypeValues
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.feature.home.RelativeTimeFormatter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.roundToInt

const val DEFAULT_REACTION = "💜"
const val MAX_CAPTION = 2200
const val MAX_ALT_TEXT = 300
const val MAX_COMMENT = 1000
const val POSTER_MAX = 150

/** `next = null` removes the reaction; switching emoji keeps the count. */
fun PostDto.withReaction(next: String?): PostDto {
    val had = likedByMe || myReaction != null
    val delta = if (next != null && !had) 1 else if (next == null && had) -1 else 0
    val count = (likeCount + delta).coerceAtLeast(0)
    return copy(
        likedByMe = next != null,
        myReaction = next,
        likeCount = count,
        topReactions = when {
            next != null && next !in topReactions -> (listOf(next) + topReactions).take(3)
            next == null && count == 0 -> emptyList()
            else -> topReactions
        }
    )
}

fun PostDto.withLikeResponse(response: LikeResponseDto): PostDto =
    copy(likedByMe = response.liked, myReaction = response.reaction, likeCount = response.likeCount)

fun PostDto.withLiveStats(event: RealtimeEvent.Stats, reactionInFlight: Boolean): PostDto {
    val keepLikes = reactionInFlight || (hideLikeCount && !isMine)
    return copy(
        likeCount = if (keepLikes) likeCount else event.likeCount.toInt(),
        topReactions = if (keepLikes) topReactions else event.topReactions,
        commentCount = event.commentCount.toInt()
    )
}

val PostDto.isPoster: Boolean
    get() = type == PostTypeValues.TEXT && !textBackground.isNullOrBlank() && caption.orEmpty().trim().length <= POSTER_MAX

fun PollDto.canVote(optionId: String): Boolean =
    !ended && optionId !in votedOptionIds && (allowMultiple || votedOptionIds.isEmpty())

val PollDto.showsResults: Boolean get() = votedOptionIds.isNotEmpty() || ended || !resultsHidden

fun PollDto.withVote(optionId: String): PollDto {
    if (!canVote(optionId)) return this
    val total = totalVotes + if (votedOptionIds.isEmpty()) 1 else 0
    return copy(
        totalVotes = total,
        votedOptionIds = votedOptionIds + optionId,
        resultsHidden = false,
        options = options.map {
            val votes = if (it.id == optionId) it.voteCount + 1 else it.voteCount
            it.copy(voteCount = votes, percent = percentOf(votes, total))
        }
    )
}

/** Results the viewer may not see yet stay hidden; only the number of voters moves. */
fun PollDto.withLiveResults(event: RealtimeEvent.PollUpdated): PollDto {
    if (!showsResults) return copy(totalVotes = event.totalVotes.toInt())
    return copy(
        totalVotes = event.totalVotes.toInt(),
        options = options.map { option ->
            event.options.firstOrNull { it.id == option.id }
                ?.let { option.copy(voteCount = it.voteCount.toInt(), percent = it.percent) }
                ?: option
        }
    )
}

fun percentOf(votes: Int, total: Int): Int =
    if (total <= 0) 0 else (votes * 100f / total).roundToInt().coerceIn(0, 100)

sealed interface TimeLeft {
    data object Ended : TimeLeft
    data class Days(val value: Int) : TimeLeft
    data class Hours(val value: Int) : TimeLeft
    data class Minutes(val value: Int) : TimeLeft
}

fun PollDto.timeLeft(nowMillis: Long): TimeLeft? {
    if (ended) return TimeLeft.Ended
    val end = endsAt?.let(RelativeTimeFormatter::parseIsoMillis) ?: return null
    val left = end - nowMillis
    val hours = (left / 3_600_000L).toInt()
    return when {
        left <= 0 -> TimeLeft.Ended
        hours >= 48 -> TimeLeft.Days(hours / 24)
        hours >= 1 -> TimeLeft.Hours(hours)
        else -> TimeLeft.Minutes((left / 60_000L).toInt().coerceAtLeast(1))
    }
}

fun CommentDto.withLike(liked: Boolean): CommentDto =
    if (likedByMe == liked) this
    else copy(likedByMe = liked, likeCount = (likeCount + if (liked) 1 else -1).coerceAtLeast(0))

/** Deleting a top-level comment also removes its replies. */
val CommentDto.removedByDelete: Int get() = 1 + if (parentId == null) replyCount else 0

fun isoUtc(millis: Long): String =
    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US)
        .apply { timeZone = TimeZone.getTimeZone("UTC") }
        .format(Date(millis))
