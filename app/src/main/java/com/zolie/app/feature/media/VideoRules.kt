package com.zolie.app.feature.media

import androidx.annotation.StringRes
import com.zolie.app.R

const val VIDEO_MAX_BYTES = 100L * 1024 * 1024
const val CLIP_SOURCE_MAX_MS = 600_000
const val CLIP_MIN_MS = 1_000
const val CHAT_VIDEO_MAX_MS = 180_000
private val VIDEO_MIME_TYPES = setOf("video/mp4", "video/webm")

/** The still frame to show before a video plays: the photo itself, or a video's poster. */
val com.zolie.app.core.network.dto.MediaItemDto.previewUrl: String?
    get() = if (kind == "video") posterUrl?.takeIf { it.isNotBlank() } else url

/** 0:07, 1:30, or null when the length is unknown. */
fun videoLength(ms: Int?): String? =
    ms?.takeIf { it > 0 }?.let { "%d:%02d".format(java.util.Locale.ROOT, it / 60_000, it / 1_000 % 60) }

/** What a video is for. The server applies different limits to each. */
enum class VideoPurpose(val value: String) { CLIP("reel"), POST("post"), STORY("story"), CHAT("chat") }

/** A video picked from the phone. [width] and [height] are as seen on screen, after rotation. */
data class PickedVideo(
    val uri: String,
    val mimeType: String?,
    val sizeBytes: Long,
    val durationMs: Int,
    val width: Int? = null,
    val height: Int? = null,
    /** HDR or any other 10-bit video. */
    val isHdr: Boolean = false
)

/** Why a picked video can't be used. It is found before anything is uploaded. */
enum class VideoProblem(@param:StringRes val messageResId: Int) {
    NOT_VIDEO(R.string.video_error_not_video),
    FORMAT(R.string.video_error_format),
    TOO_LARGE(R.string.video_error_too_large),
    TOO_LONG(R.string.video_error_too_long),
    TOO_SHORT(R.string.video_error_too_short),
    UNREADABLE(R.string.video_error_unreadable),
    HDR(R.string.video_error_hdr),
    CHAT_TOO_LONG(R.string.chat_video_too_long),
    CHAT_HDR(R.string.chat_video_hdr),

    /** Found by the server, after the upload. */
    PROCESSING(R.string.people_clip_process_failed_body)
}

/** The server's own limits, checked first so nobody waits for an upload that would be refused. */
fun PickedVideo.problemFor(purpose: VideoPurpose): VideoProblem? {
    val type = mimeType?.lowercase()
    val isClip = purpose == VideoPurpose.CLIP
    return when {
        type != null && !type.startsWith("video/") -> VideoProblem.NOT_VIDEO
        type == null -> VideoProblem.UNREADABLE
        type !in VIDEO_MIME_TYPES -> VideoProblem.FORMAT
        sizeBytes > VIDEO_MAX_BYTES -> VideoProblem.TOO_LARGE
        sizeBytes <= 0 || durationMs <= 0 -> VideoProblem.UNREADABLE
        isClip && durationMs > CLIP_SOURCE_MAX_MS -> VideoProblem.TOO_LONG
        isClip && durationMs < CLIP_MIN_MS -> VideoProblem.TOO_SHORT
        purpose == VideoPurpose.CHAT && durationMs > CHAT_VIDEO_MAX_MS -> VideoProblem.CHAT_TOO_LONG
        purpose == VideoPurpose.CHAT && isHdr -> VideoProblem.CHAT_HDR
        // Clips are converted by the server. Posts and stories are not, and many phones can't play HDR.
        isHdr && !isClip -> VideoProblem.HDR
        else -> null
    }
}

/** 0..1 as a whole percent; 100 only when really finished. */
fun percent(progress: Float): Int = (progress.coerceIn(0f, 1f) * 100).toInt()
