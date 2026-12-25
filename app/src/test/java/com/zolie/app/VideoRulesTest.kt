package com.zolie.app

import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.feature.clips.ClipState
import com.zolie.app.feature.media.VideoProblem
import com.zolie.app.feature.media.VideoPurpose
import com.zolie.app.feature.media.checkAndUpload
import com.zolie.app.feature.media.isVideoRefused
import com.zolie.app.feature.media.percent
import com.zolie.app.feature.media.problemFor
import com.zolie.app.feature.media.retryOnNetworkError
import com.zolie.app.feature.people.toTile
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val MAX_BYTES = 100L * 1024 * 1024

@OptIn(ExperimentalCoroutinesApi::class)
class VideoRulesTest {
    private fun assertProblem(
        expected: VideoProblem?,
        mimeType: String? = "video/mp4",
        sizeBytes: Long = 1_000,
        durationMs: Int = 10_000,
        isHdr: Boolean = false,
        purposes: List<VideoPurpose> = VideoPurpose.entries
    ) {
        val video = testVideo(mimeType = mimeType, sizeBytes = sizeBytes, durationMs = durationMs, isHdr = isHdr)
        purposes.forEach { assertEquals("$it $video", expected, video.problemFor(it)) }
    }

    @Test
    fun aVideoMayBeExactlyOneHundredMegabytes() {
        assertProblem(null, sizeBytes = MAX_BYTES)
        assertProblem(VideoProblem.TOO_LARGE, sizeBytes = MAX_BYTES + 1)
    }

    @Test
    fun onlyAClipHasLengthLimits() {
        val clip = listOf(VideoPurpose.CLIP)
        assertProblem(null, durationMs = 600_000, purposes = clip)
        assertProblem(VideoProblem.TOO_LONG, durationMs = 600_001, purposes = clip)
        assertProblem(VideoProblem.TOO_SHORT, durationMs = 999, purposes = clip)
        assertProblem(null, durationMs = 1_000, purposes = clip)

        val others = listOf(VideoPurpose.POST, VideoPurpose.STORY)
        assertProblem(null, durationMs = 500, purposes = others)
        assertProblem(null, durationMs = 660_000, purposes = others)
    }

    @Test
    fun onlyMp4AndWebmAreAccepted() {
        listOf("video/mp4", "VIDEO/MP4", "Video/Mp4", "video/webm", "video/WEBM").forEach { assertProblem(null, mimeType = it) }
        listOf("video/quicktime", "video/x-matroska", "video/avi", "video/x-msvideo", "video/3gpp")
            .forEach { assertProblem(VideoProblem.FORMAT, mimeType = it) }
        assertProblem(VideoProblem.NOT_VIDEO, mimeType = "image/png")
    }

    @Test
    fun aVideoThatCannotBeReadIsNamedAfterItsFormatAndSize() {
        assertProblem(VideoProblem.UNREADABLE, mimeType = null)
        assertProblem(VideoProblem.UNREADABLE, sizeBytes = 0)
        assertProblem(VideoProblem.UNREADABLE, durationMs = 0)
        assertProblem(VideoProblem.FORMAT, mimeType = "video/quicktime", durationMs = 0)
        assertProblem(VideoProblem.TOO_LARGE, sizeBytes = MAX_BYTES + 1, durationMs = 0)
    }

    @Test
    fun hdrIsRefusedExceptForAClipWhichTheServerConverts() {
        assertProblem(null, isHdr = true, purposes = listOf(VideoPurpose.CLIP))
        assertProblem(VideoProblem.HDR, isHdr = true, purposes = listOf(VideoPurpose.POST, VideoPurpose.STORY))
    }

    @Test
    fun percentIsOnlyAHundredWhenFinished() {
        assertEquals(0, percent(0f))
        assertEquals(99, percent(0.999f))
        assertEquals(100, percent(1f))
        assertEquals(0, percent(-0.5f))
        assertEquals(100, percent(1.5f))
    }

    private val offline = ApiResult.Failure(AppError.Network(IOException("offline")))

    @Test
    fun aDroppedConnectionIsTriedThreeTimesWithAWaitBetween() = runTest {
        val times = mutableListOf<Long>()

        val result = retryOnNetworkError<String> {
            times += currentTime
            offline
        }

        assertEquals(offline, result)
        assertEquals(listOf(0L, 1_000L, 5_000L), times)
    }

    @Test
    fun retryingStopsAtTheFirstSuccess() = runTest {
        var calls = 0

        val result = retryOnNetworkError { if (++calls == 1) offline else ApiResult.Success("ok") }

        assertEquals(ApiResult.Success("ok"), result)
        assertEquals(2, calls)
        assertEquals(1_000L, currentTime)
    }

    @Test
    fun otherFailuresAreNotRetried() = runTest {
        val refused = ApiResult.Failure(AppError.Unexpected("no"))
        var calls = 0

        val result = retryOnNetworkError<String> {
            calls++
            refused
        }

        assertEquals(refused, result)
        assertEquals(1, calls)
        assertEquals(0L, currentTime)
    }

    @Test
    fun aRefusedOrUnreadableVideoIsNeverUploaded() = runTest {
        val uploads = FakeVideoUploads()
        val cases = listOf(
            null to VideoProblem.UNREADABLE,
            testVideo(mimeType = "image/png") to VideoProblem.NOT_VIDEO,
            testVideo(sizeBytes = MAX_BYTES + 1) to VideoProblem.TOO_LARGE,
            testVideo(isHdr = true) to VideoProblem.HDR
        )
        for ((video, problem) in cases) {
            uploads.readHandler = { video }

            val result = uploads.checkAndUpload("v", VideoPurpose.POST) {}

            val error = (result as ApiResult.Failure).error
            assertTrue(error.isVideoRefused)
            assertEquals(problem.messageResId, error.messageResId)
        }
        assertTrue(uploads.uploaded.isEmpty())
    }

    @Test
    fun aGoodVideoIsUploadedForItsPurpose() = runTest {
        val uploads = FakeVideoUploads()

        val result = uploads.checkAndUpload("v", VideoPurpose.STORY) {}

        assertEquals(ApiResult.Success("media-v"), result)
        assertEquals(listOf(VideoPurpose.STORY), uploads.purposes)
        assertFalse(AppError.Unexpected("other").isVideoRefused)
    }

    @Test
    fun aClipTileShowsViewsOnlyWhenReady() {
        fun tile(status: String?) = testReel("a", status = status).copy(viewCount = 12).toTile()

        assertEquals(ClipState.READY, tile("ready").clipState)
        assertEquals(12L, tile("ready").views)
        assertEquals(12L, tile(null).views)
        assertEquals(ClipState.PROCESSING, tile("processing").clipState)
        assertNull(tile("processing").views)
        assertEquals(ClipState.FAILED, tile("failed").clipState)
        assertNull(tile("failed").views)
    }

    @Test
    fun aChatVideoMayBeExactlyThreeMinutesAndOneHundredMegabytes() {
        val chat = listOf(VideoPurpose.CHAT)
        assertProblem(null, sizeBytes = MAX_BYTES, durationMs = 180_000, purposes = chat)
        assertProblem(VideoProblem.TOO_LARGE, sizeBytes = MAX_BYTES + 1, purposes = chat)
        assertProblem(VideoProblem.CHAT_TOO_LONG, durationMs = 180_001, purposes = chat)
        assertProblem(null, durationMs = 500, purposes = chat)
    }

    @Test
    fun aChatVideoInHdrOrAnotherFormatIsRefused() {
        val chat = listOf(VideoPurpose.CHAT)
        assertProblem(VideoProblem.CHAT_HDR, isHdr = true, purposes = chat)
        assertProblem(VideoProblem.FORMAT, mimeType = "video/quicktime", purposes = chat)
        assertEquals("chat", VideoPurpose.CHAT.value)
    }
}
