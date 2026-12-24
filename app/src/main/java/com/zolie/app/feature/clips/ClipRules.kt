package com.zolie.app.feature.clips

import com.zolie.app.core.network.dto.ReelDto
import com.zolie.app.core.network.dto.ReelViewDto

const val CLIP_MAX_MS = 90_000
const val CLIP_MAX_BYTES = 100L * 1024 * 1024
const val CLIP_CAPTION_MAX = 2200
const val TRIM_MIN_MS = 1_000

const val DEFAULT_REACTION = "💜"

/** Sets or clears (null) my reaction and keeps the like count right. */
fun ReelDto.withReaction(reaction: String?): ReelDto {
    val delta = (if (reaction != null) 1 else 0) - (if (likedByMe) 1 else 0)
    return copy(
        likedByMe = reaction != null,
        myReaction = reaction,
        likeCount = (likeCount + delta).coerceAtLeast(0)
    )
}

/** How much of a clip played between two position readings, counting loops and ignoring seeks. */
fun watchedDelta(previousMs: Long, currentMs: Long, durationMs: Long, maxStepMs: Long = 1_500): Long {
    val delta = if (currentMs >= previousMs) currentMs - previousMs else (durationMs - previousMs) + currentMs
    return if (delta in 1..maxStepMs) delta else 0L
}

/** Adds up watch time per clip until it is sent. The server takes at most 50 views of at least one second each. */
class WatchBuffer {
    private val watched = LinkedHashMap<String, Long>()

    @Synchronized
    fun add(reelId: String, ms: Long) {
        if (ms > 0) watched[reelId] = (watched[reelId] ?: 0L) + ms
    }

    @Synchronized
    fun drain(): List<ReelViewDto> {
        val ready = watched.filterValues { it >= MIN_VIEW_MS }.entries.take(MAX_VIEWS).map { ReelViewDto(it.key, it.value) }
        ready.forEach { watched.remove(it.reelId) }
        return ready
    }

    fun restore(views: List<ReelViewDto>) = views.forEach { add(it.reelId, it.watchedMs) }

    companion object {
        const val MIN_VIEW_MS = 1_000L
        const val MAX_VIEWS = 50
    }
}

/** The kept part of a video and its cover frame, all on the original timeline. */
data class ClipTrim(val startMs: Int, val endMs: Int, val coverMs: Int) {
    val keptMs: Int get() = endMs - startMs
}

fun defaultTrim(durationMs: Int) = ClipTrim(0, minOf(durationMs, CLIP_MAX_MS), 0)

/** Moves both ends, keeping at least one second and at most the clip limit; the end that did not move gives way. */
fun ClipTrim.moveTo(startMs: Int, endMs: Int, durationMs: Int): ClipTrim {
    val movedStart = startMs != this.startMs
    var start = startMs.coerceIn(0, (durationMs - TRIM_MIN_MS).coerceAtLeast(0))
    var end = endMs.coerceIn(minOf(TRIM_MIN_MS, durationMs), durationMs)
    if (end - start < TRIM_MIN_MS) {
        if (movedStart) start = (end - TRIM_MIN_MS).coerceAtLeast(0) else end = minOf(start + TRIM_MIN_MS, durationMs)
    }
    if (end - start > CLIP_MAX_MS) {
        if (movedStart) end = start + CLIP_MAX_MS else start = end - CLIP_MAX_MS
    }
    return ClipTrim(start, end, coverMs.coerceIn(start, end))
}

data class TrimFields(val startMs: Int?, val endMs: Int?, val coverMs: Int?)

/** Only the values that differ from "the whole video, first frame". */
fun ClipTrim.toFields(durationMs: Int) = TrimFields(
    startMs = startMs.takeIf { it > 0 },
    endMs = endMs.takeIf { it < durationMs },
    coverMs = coverMs.takeIf { it > 0 }
)

enum class ClipFileProblem { NOT_VIDEO, TOO_LARGE, TOO_SHORT }

fun clipFileProblem(mimeType: String?, sizeBytes: Long, durationMs: Int): ClipFileProblem? = when {
    mimeType?.startsWith("video/") != true || sizeBytes <= 0 -> ClipFileProblem.NOT_VIDEO
    sizeBytes > CLIP_MAX_BYTES -> ClipFileProblem.TOO_LARGE
    durationMs < TRIM_MIN_MS -> ClipFileProblem.TOO_SHORT
    else -> null
}

/** 0:07, 1:30 */
fun clipTime(ms: Int): String = "%d:%02d".format(java.util.Locale.ROOT, ms / 60_000, ms / 1_000 % 60)
