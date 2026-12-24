package com.zolie.app

import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.network.api.FeedApi
import com.zolie.app.core.network.api.PostsApi
import com.zolie.app.core.network.dto.CreatePostRequestDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.PostTypeValues
import com.zolie.app.feature.feed.isoUtc
import com.zolie.app.feature.home.ComposerDraft
import com.zolie.app.feature.home.ComposerPhoto
import com.zolie.app.feature.home.ComposerType
import com.zolie.app.feature.home.CreatePostViewModel
import com.zolie.app.feature.home.FeedRepository
import com.zolie.app.feature.home.PollDuration
import com.zolie.app.feature.media.PickedMedia
import com.zolie.app.feature.media.PublishKind
import com.zolie.app.feature.media.PublishStage
import com.zolie.app.feature.media.Published
import com.zolie.app.feature.media.VideoPurpose
import com.zolie.app.feature.media.isVideoRefused
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CreatePostViewModelTest : MainDispatcherTest() {
    private val api = CreateApi()
    private val uploader = FakeUploader()
    private val videos = FakeVideoUploads()

    private fun viewModel() = CreatePostViewModel(
        FeedRepository(unimplemented<FeedApi>(), NetworkClient.createJson(), api),
        uploader,
        videos,
        center,
        sync
    )

    private fun images(vararg uris: String) = uris.map { PickedMedia(it, isVideo = false) }
    private fun video(uri: String) = PickedMedia(uri, isVideo = true)

    private fun photo(mediaId: String? = null, failed: Boolean = false) = ComposerPhoto(
        key = "k$mediaId$failed",
        uri = "uri",
        mediaId = mediaId,
        error = if (failed) AppError.Unexpected("no") else null
    )

    @Test
    fun problemNamesWhatIsMissing() {
        assertEquals(R.string.feed_composer_error_text, ComposerDraft(caption = "  ").problem())
        val photos = ComposerDraft(type = ComposerType.PHOTO)
        assertEquals(R.string.feed_composer_error_photo, photos.problem())
        val uploading = photos.copy(photos = listOf(photo()))
        assertNull(uploading.problem())
        assertTrue(uploading.isUploading)
        assertFalse(photos.copy(photos = listOf(photo("m1"))).isUploading)
        assertEquals(R.string.feed_composer_error_upload_failed, photos.copy(photos = listOf(photo(failed = true))).problem())
        assertNull(photos.copy(photos = listOf(photo("m1"))).problem())

        val poll = ComposerDraft(type = ComposerType.POLL, caption = "Which?")
        assertEquals(R.string.feed_composer_error_question, poll.copy(caption = "").problem())
        assertEquals(R.string.composer_error_poll_options, poll.copy(pollOptions = listOf("A", " ")).problem())
        assertEquals(R.string.feed_composer_error_same_options, poll.copy(pollOptions = listOf("A", " a ")).problem())
        assertNull(poll.copy(pollOptions = listOf("A", "B")).problem())
    }

    @Test
    fun requestTrimsAPollAndDropsBlankOptions() {
        val request = ComposerDraft(
            type = ComposerType.POLL,
            caption = " Which? ",
            pollOptions = listOf(" A ", "", "B"),
            pollDuration = PollDuration.THREE_DAYS
        ).toRequest(nowMillis = 0L)

        assertEquals(PostTypeValues.POLL, request.type)
        assertEquals("Which?", request.caption)
        assertEquals(listOf("A", "B"), request.poll?.options)
        assertEquals(isoUtc(72 * 3_600_000L), request.poll?.endsAt)
        assertNull(request.mediaIds)
        val forever = ComposerDraft(type = ComposerType.POLL, pollDuration = PollDuration.NO_END).toRequest(0L)
        assertNull(forever.poll?.endsAt)
    }

    @Test
    fun requestPicksPhotoOrCarouselAndKeepsBackgroundForShortTextOnly() {
        val one = ComposerDraft(type = ComposerType.PHOTO, photos = listOf(photo("m1").copy(altText = " a cat ")), textBackground = "sunrise")
        val request = one.toRequest(0L)
        assertEquals(PostTypeValues.PHOTO, request.type)
        assertEquals(mapOf("m1" to "a cat"), request.altTexts)
        assertNull(request.textBackground)
        assertEquals(PostTypeValues.CAROUSEL, one.copy(photos = listOf(photo("m1"), photo("m2"))).toRequest(0L).type)

        val text = ComposerDraft(caption = "hi", textBackground = "sunrise")
        assertEquals("sunrise", text.toRequest(0L).textBackground)
        assertNull(text.copy(caption = "x".repeat(151)).toRequest(0L).textBackground)
    }

    @Test
    fun aFailedUploadCanBeRetried() = test {
        uploader.handler = { ApiResult.Failure(AppError.Unexpected("no")) }
        val vm = viewModel()
        vm.addMedia(images("one"))
        runCurrent()
        assertNotNull(vm.draft.photos.single().error)

        uploader.handler = { ApiResult.Success("m1") }
        vm.retryPhoto(vm.draft.photos.single().key)
        assertNull(vm.draft.photos.single().error)
        runCurrent()

        assertEquals("m1", vm.draft.photos.single().mediaId)
        assertNull(vm.draft.problem())
        assertEquals(listOf("one", "one"), uploader.uploaded)
    }

    @Test
    fun noMoreThanTenPhotosAreTaken() = test {
        val vm = viewModel()
        vm.addMedia((1..8).map { PickedMedia("p$it", isVideo = false) })
        vm.addMedia((9..14).map { PickedMedia("p$it", isVideo = false) })
        runCurrent()

        assertEquals((1..10).map { "p$it" }, vm.draft.photos.map { it.uri })
        assertEquals(10, uploader.uploaded.size)
    }

    @Test
    fun theIdempotencyKeyIsReusedOnlyForAnUnchangedRetry() = test {
        api.create = { throw IOException("offline") }
        val vm = viewModel()
        vm.edit { it.copy(caption = "hello") }

        repeat(2) {
            vm.publish {}
            runCurrent()
        }
        assertNotNull(vm.error)
        vm.edit { it.copy(caption = "hello again") }
        vm.publish {}
        runCurrent()

        assertEquals(api.keys[0], api.keys[1])
        assertNotEquals(api.keys[1], api.keys[2])
    }

    @Test
    fun aDraftWithAProblemIsNotSent() = test {
        val vm = viewModel()

        vm.publish {}
        runCurrent()

        assertEquals(R.string.feed_composer_error_text, vm.problem)
        assertEquals(emptyList<String>(), api.keys)
    }

    @Test
    fun oneVideoMakesAVideoPost() = test {
        val vm = viewModel()
        vm.addMedia(listOf(video("v")))
        runCurrent()
        vm.publish {}
        runCurrent()

        assertEquals(PostTypeValues.VIDEO, api.bodies.single().type)
        assertEquals(listOf("media-v"), api.bodies.single().mediaIds)
        assertEquals(listOf(VideoPurpose.POST), videos.purposes)
        assertEquals(emptyList<String>(), uploader.uploaded)
    }

    @Test
    fun aPhotoWithAVideoMakesACarousel() = test {
        val vm = viewModel()
        vm.addMedia(images("p") + video("v"))
        runCurrent()
        vm.publish {}
        runCurrent()

        assertEquals(PostTypeValues.CAROUSEL, api.bodies.single().type)
        assertEquals(listOf("media-p", "media-v"), api.bodies.single().mediaIds)
        assertEquals(listOf("p"), uploader.uploaded)
        assertEquals(listOf("v"), videos.uploaded)
    }

    @Test
    fun aRefusedVideoBlocksPublishingUntilItIsRemoved() = test {
        videos.readHandler = { testVideo(it, mimeType = "video/quicktime") }
        val vm = viewModel()
        vm.addMedia(images("p") + video("v"))
        runCurrent()
        val refused = vm.draft.photos.last()

        vm.publish {}
        runCurrent()
        assertTrue(refused.error!!.isVideoRefused)
        assertEquals(R.string.feed_composer_error_upload_failed, vm.problem)
        assertEquals(emptyList<String>(), api.keys)
        assertEquals(emptyList<String>(), videos.uploaded)

        vm.removePhoto(refused.key)
        vm.publish {}
        runCurrent()

        assertEquals(listOf("media-p"), api.bodies.single().mediaIds)
    }

    @Test
    fun aVideoCanBeRetriedAfterANetworkFailure() = test {
        videos.handler = { _, _ -> ApiResult.Failure(AppError.Network(IOException("offline"))) }
        val vm = viewModel()
        vm.addMedia(listOf(video("v")))
        runCurrent()
        assertTrue(vm.draft.photos.single().error is AppError.Network)

        videos.handler = { _, _ -> ApiResult.Success("m1") }
        vm.retryPhoto(vm.draft.photos.single().key)
        runCurrent()

        assertEquals("m1", vm.draft.photos.single().mediaId)
        assertNull(vm.draft.problem())
        assertEquals(listOf("v", "v"), videos.uploaded)
    }

    @Test
    fun removingAVideoCancelsItsUpload() = test {
        var cancelled = false
        videos.handler = { _, _ ->
            try {
                awaitCancellation()
            } finally {
                cancelled = true
            }
        }
        val vm = viewModel()
        vm.addMedia(listOf(video("v")))
        runCurrent()

        vm.removePhoto(vm.draft.photos.single().key)
        runCurrent()

        assertTrue(cancelled)
        assertTrue(vm.draft.photos.isEmpty())
    }

    private fun job() = center.jobs.value.single()

    @Test
    fun aPostWithNothingPendingIsSentAtOnceAndAnnounced() = test {
        val published = collectPublished()
        val vm = viewModel()
        vm.edit { it.copy(caption = "hello") }
        var shared = 0

        vm.publish { shared++ }
        runCurrent()

        assertEquals(1, shared)
        assertEquals(listOf(Published(PublishKind.POST, "new")), published)
        assertTrue(center.jobs.value.isEmpty())
    }

    @Test
    fun sharingWhileUploadingClosesAtOnceAndPostsWhenTheUploadFinishes() = test {
        val published = collectPublished()
        val answer = CompletableDeferred<ApiResult<String>>()
        var report: (Float) -> Unit = {}
        videos.handler = { _, onProgress ->
            report = onProgress
            answer.await()
        }
        val vm = viewModel()
        vm.addMedia(listOf(video("v")))
        runCurrent()
        var shared = 0

        vm.publish { shared++ }
        vm.publish { shared++ }

        assertEquals(1, shared)
        runCurrent()
        report(0.5f)
        runCurrent()
        assertEquals(PublishKind.POST, job().kind)
        assertEquals(PublishStage.Uploading(0.5f), job().stage)
        assertEquals(emptyList<String>(), api.keys)

        answer.complete(ApiResult.Success("m1"))
        runCurrent()

        assertEquals(listOf("m1"), api.bodies.single().mediaIds)
        assertEquals(listOf(Published(PublishKind.POST, "new")), published)
        assertTrue(center.jobs.value.isEmpty())
    }

    @Test
    fun afterAFailedUploadRetryUploadsOnlyThatItemThenPosts() = test {
        val first = CompletableDeferred<ApiResult<String>>()
        uploader.handler = { if (it == "bad") first.await() else ApiResult.Success("media-$it") }
        val vm = viewModel()
        vm.addMedia(images("good", "bad"))
        runCurrent()
        vm.publish {}
        runCurrent()

        first.complete(ApiResult.Failure(AppError.Network(IOException("offline"))))
        runCurrent()
        assertTrue((job().stage as PublishStage.Failed).error is AppError.Network)
        assertEquals(emptyList<String>(), api.keys)

        uploader.handler = { ApiResult.Success("media-$it") }
        center.retry(job().id)
        runCurrent()

        assertEquals(listOf("good", "bad", "bad"), uploader.uploaded)
        assertEquals(listOf("media-good", "media-bad"), api.bodies.single().mediaIds)
        assertTrue(center.jobs.value.isEmpty())
    }

    @Test
    fun afterAFailedPostRetryDoesNotUploadAgainAndKeepsTheKey() = test {
        api.create = {
            if (api.keys.size == 1) throw IOException("offline")
            testPost("new")
        }
        val vm = viewModel()
        vm.addMedia(images("p"))
        vm.publish {}
        runCurrent()
        assertTrue(job().stage is PublishStage.Failed)

        center.retry(job().id)
        runCurrent()

        assertEquals(listOf("p"), uploader.uploaded)
        assertEquals(api.keys[0], api.keys[1])
        assertTrue(center.jobs.value.isEmpty())
    }

    @Test
    fun dismissingCancelsTheUploadsAndNeverPosts() = test {
        var cancelled = 0
        uploader.handler = {
            try {
                awaitCancellation()
            } finally {
                cancelled++
            }
        }
        val published = collectPublished()
        val vm = viewModel()
        vm.addMedia(images("a", "b"))
        runCurrent()
        vm.publish {}
        runCurrent()

        center.dismiss(job().id)
        runCurrent()

        assertEquals(2, cancelled)
        assertTrue(center.jobs.value.isEmpty())
        assertEquals(emptyList<String>(), api.keys)
        assertTrue(published.isEmpty())
    }

    @Test
    fun leavingTheComposerCancelsItsUploads() = test {
        var cancelled = false
        videos.handler = { _, _ ->
            try {
                awaitCancellation()
            } finally {
                cancelled = true
            }
        }
        val vm = viewModel()
        vm.addMedia(listOf(video("v")))
        runCurrent()

        clearViewModel(vm)
        runCurrent()

        assertTrue(cancelled)
    }

    @Test
    fun closingAfterSharingLeavesTheUploadRunning() = test {
        val answer = CompletableDeferred<ApiResult<String>>()
        videos.handler = { _, _ -> answer.await() }
        val vm = viewModel()
        vm.addMedia(listOf(video("v")))
        runCurrent()
        vm.publish {}
        runCurrent()

        clearViewModel(vm)
        runCurrent()
        answer.complete(ApiResult.Success("m1"))
        runCurrent()

        assertEquals(listOf("m1"), api.bodies.single().mediaIds)
    }

    private class CreateApi : PostsApi by unimplemented() {
        val keys = mutableListOf<String>()
        val bodies = mutableListOf<CreatePostRequestDto>()
        var create: () -> PostDto = { testPost("new") }

        override suspend fun createPostWithKey(idempotencyKey: String, body: CreatePostRequestDto): PostDto {
            keys += idempotencyKey
            bodies += body
            return create()
        }
    }
}
