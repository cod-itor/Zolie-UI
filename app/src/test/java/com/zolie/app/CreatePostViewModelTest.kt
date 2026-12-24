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
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CreatePostViewModelTest : MainDispatcherTest() {
    private val api = CreateApi()
    private val uploader = FakeUploader()

    private fun viewModel() = CreatePostViewModel(
        FeedRepository(unimplemented<FeedApi>(), NetworkClient.createJson(), api),
        uploader,
        sync
    )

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
        assertEquals(R.string.feed_composer_error_uploading, photos.copy(photos = listOf(photo())).problem())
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
        vm.addPhotos(listOf("one"))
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
        vm.addPhotos((1..8).map { "p$it" })
        vm.addPhotos((9..14).map { "p$it" })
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

    private class CreateApi : PostsApi by unimplemented() {
        val keys = mutableListOf<String>()
        var create: () -> PostDto = { testPost("new") }

        override suspend fun createPostWithKey(idempotencyKey: String, body: CreatePostRequestDto): PostDto {
            keys += idempotencyKey
            return create()
        }
    }
}
