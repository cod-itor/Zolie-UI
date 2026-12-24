package com.zolie.app

import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.api.ReelsApi
import com.zolie.app.core.network.api.SoundsApi
import com.zolie.app.core.network.dto.CreateReelRequestDto
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.feature.clips.ClipPublisher
import com.zolie.app.feature.clips.ClipsRepository
import com.zolie.app.feature.media.PublishKind
import com.zolie.app.feature.media.PublishProgress
import com.zolie.app.feature.media.VideoPurpose
import com.zolie.app.feature.media.isVideoRefused
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ClipPublisherTest : MainDispatcherTest() {
    private val fake = FakeApi()
    private val events = MutableSharedFlow<RealtimeEvent>(extraBufferCapacity = 8)
    private val uploads = FakeVideoUploads()
    private var finishing = 0
    private val progress = object : PublishProgress {
        override fun uploading(progress: Float) = Unit
        override fun finishing() {
            finishing++
        }
    }

    private val publisher by lazy {
        ClipPublisher(
            testVideo("clip"), { CreateReelRequestDto(videoMediaId = it) }, uploads,
            ClipsRepository(fake.api<ReelsApi>(), fake.api<SoundsApi>(), testJson), events
        )
    }

    private fun keys() = fake.callsTo("createReel").map { it.args[1] as String }

    @Test
    fun retryAfterALostConnectionDoesNotUploadAgainAndKeepsTheKey() = test {
        fake.on("createReel") {
            if (keys().size == 1) throw IOException("offline")
            testReel("r1", status = "ready")
        }

        val first = publisher.publish(progress)
        val second = publisher.publish(progress)

        assertTrue((first as ApiResult.Failure).error is AppError.Network)
        assertEquals(ApiResult.Success("r1"), second)
        assertEquals(listOf("clip"), uploads.uploaded)
        assertEquals(listOf(VideoPurpose.CLIP), uploads.purposes)
        assertEquals(keys()[0], keys()[1])
        assertEquals(2, finishing)
    }

    @Test
    fun aRefusedRequestIsSentAgainWithANewKey() = test {
        fake.on("createReel") {
            if (keys().size == 1) throw testHttpError(400, "VALIDATION_FAILED", "bad")
            testReel("r1", status = "ready")
        }

        publisher.publish(progress)
        publisher.publish(progress)

        assertEquals(1, uploads.uploaded.size)
        assertEquals(2, keys().distinct().size)
    }

    @Test
    fun aFailedUploadCreatesNothingAndUploadsAgain() = test {
        uploads.handler = { _, _ -> ApiResult.Failure(AppError.Network(IOException("offline"))) }
        fake.on("createReel") { testReel("r1", status = "ready") }

        publisher.publish(progress)
        assertTrue(fake.callsTo("createReel").isEmpty())
        assertEquals(0, finishing)
        uploads.handler = { _, _ -> ApiResult.Success("m2") }

        assertEquals(ApiResult.Success("r1"), publisher.publish(progress))
        assertEquals(2, uploads.uploaded.size)
    }

    @Test
    fun processingBecomesReadyFromTheLiveEvent() = test {
        fake.on("createReel") { testReel("r1", status = "processing") }
        val result = async { publisher.publish(progress) }
        runCurrent()

        events.emit(RealtimeEvent.ReelStatus("other", "ready"))
        runCurrent()
        assertFalse(result.isCompleted)
        events.emit(RealtimeEvent.ReelStatus("r1", "ready"))
        runCurrent()

        assertEquals(ApiResult.Success("r1"), result.await())
        assertEquals(0, fake.callsTo("getReel").size)
    }

    @Test
    fun processingIsPolledWhenNoEventArrives() = test {
        fake.on("createReel") { testReel("r1", status = "processing") }
        fake.on("getReel") {
            testReel("r1", status = if (fake.callsTo("getReel").size == 1) "processing" else "ready")
        }
        val result = async { publisher.publish(progress) }
        runCurrent()

        advanceTimeBy(2_001)
        assertFalse(result.isCompleted)
        advanceTimeBy(3_000)
        runCurrent()

        assertEquals(ApiResult.Success("r1"), result.await())
    }

    @Test
    fun aClipTheServerCannotPrepareIsAFailureThatCannotBeRetried() = test {
        fake.on("createReel") { testReel("r1", status = "processing") }
        val result = async { publisher.publish(progress) }
        runCurrent()

        events.emit(RealtimeEvent.ReelStatus("r1", "failed"))
        runCurrent()

        assertTrue((result.await() as ApiResult.Failure).error.isVideoRefused)
    }

    @Test
    fun aClipDeletedWhileWaitingEndsQuietly() = test {
        fake.on("createReel") { testReel("r1", status = "processing") }
        fake.on("getReel") { throw testHttpError(404, "NOT_FOUND", "gone") }
        val published = collectPublished()
        center.start(PublishKind.CLIP) { publisher.publish(this) }
        runCurrent()
        assertEquals(1, center.jobs.value.size)

        advanceTimeBy(2_001)
        runCurrent()

        assertTrue(center.jobs.value.isEmpty())
        assertTrue(published.isEmpty())
        assertEquals(1, fake.callsTo("getReel").size)
    }
}
