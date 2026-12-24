package com.zolie.app

import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.network.api.StoriesApi
import com.zolie.app.core.network.dto.CreateStoryRequestDto
import com.zolie.app.core.network.dto.StickerTypeValues
import com.zolie.app.feature.media.PickedMedia
import com.zolie.app.feature.media.PublishKind
import com.zolie.app.feature.media.PublishStage
import com.zolie.app.feature.media.Published
import com.zolie.app.feature.media.VideoPurpose
import com.zolie.app.feature.stories.CreateStoryViewModel
import com.zolie.app.feature.stories.StickerDraft
import com.zolie.app.feature.stories.StoriesRepository
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CreateStoryViewModelTest : MainDispatcherTest() {
    private val uploader = FakeUploader()
    private val videos = FakeVideoUploads()
    private val api = FakeApi()

    private fun posted() = api.callsTo("createStory").map { it.args[0] as CreateStoryRequestDto }
    private fun job() = center.jobs.value.single()
    private fun answerCreate() = api.on("createStory") { testStory("s1") }

    /** A story whose video stays uploading until [answer] is completed. */
    private fun TestScope.uploading(answer: CompletableDeferred<ApiResult<String>>): CreateStoryViewModel {
        videos.handler = { _, _ -> answer.await() }
        val vm = viewModel()
        vm.pickMedia(PickedMedia("v", isVideo = true))
        runCurrent()
        return vm
    }

    private fun viewModel() = CreateStoryViewModel(
        StoriesRepository(api.api<StoriesApi>(), NetworkClient.createJson()),
        uploader,
        videos,
        center,
        sync
    )

    @Test
    fun aStoryHoldsOneStickerOfEachKindAndThreeAtMost() {
        val vm = viewModel()
        vm.saveSticker(StickerDraft(StickerTypeValues.QUESTION, prompt = "first"))
        vm.saveSticker(StickerDraft(StickerTypeValues.QUESTION, prompt = "second"))
        vm.saveSticker(StickerDraft(StickerTypeValues.POLL))
        vm.saveSticker(StickerDraft(StickerTypeValues.LINK))
        vm.saveSticker(StickerDraft(StickerTypeValues.QUIZ))

        assertEquals(
            listOf(StickerTypeValues.QUESTION, StickerTypeValues.POLL, StickerTypeValues.LINK),
            vm.stickers.map { it.type }
        )
        assertEquals("second", vm.stickers.first().prompt)
    }

    @Test
    fun anUnfinishedStickerBlocksSharing() {
        val vm = viewModel()
        vm.changeText("hello")
        assertTrue(vm.canShare)

        vm.saveSticker(StickerDraft(StickerTypeValues.QUESTION))
        assertFalse(vm.canShare)

        vm.removeSticker(StickerTypeValues.QUESTION)
        assertTrue(vm.canShare)
    }

    @Test
    fun aVideoGoesToTheVideoUploaderForAStory() = test {
        val vm = viewModel()

        vm.pickMedia(PickedMedia("v", isVideo = true))
        runCurrent()

        assertEquals(listOf("v"), videos.uploaded)
        assertEquals(listOf(VideoPurpose.STORY), videos.purposes)
        assertEquals(emptyList<String>(), uploader.uploaded)
        assertEquals("media-v", vm.photo?.mediaId)
    }

    @Test
    fun aPhotoGoesToTheImageUploader() = test {
        val vm = viewModel()

        vm.pickMedia(PickedMedia("p", isVideo = false))
        runCurrent()

        assertEquals(listOf("p"), uploader.uploaded)
        assertEquals(emptyList<String>(), videos.uploaded)
        assertEquals("media-p", vm.photo?.mediaId)
    }

    @Test
    fun aStoryWithNothingPendingIsSentAtOnceAndAnnounced() = test {
        answerCreate()
        val published = collectPublished()
        val vm = viewModel()
        vm.changeText("hello")
        var shared = 0

        vm.share { shared++ }
        runCurrent()

        assertEquals(1, shared)
        assertEquals("hello", posted().single().text)
        assertEquals(listOf(Published(PublishKind.STORY, "s1")), published)
        assertTrue(center.jobs.value.isEmpty())
    }

    @Test
    fun sharingWhileUploadingClosesAtOnceAndPostsWhenTheUploadFinishes() = test {
        answerCreate()
        val published = collectPublished()
        val answer = CompletableDeferred<ApiResult<String>>()
        val vm = uploading(answer)
        var shared = 0

        assertTrue(vm.canShare)
        vm.share { shared++ }
        vm.share { shared++ }

        assertEquals(1, shared)
        runCurrent()
        assertEquals(PublishKind.STORY, job().kind)
        assertTrue(posted().isEmpty())

        answer.complete(ApiResult.Success("m1"))
        runCurrent()

        assertEquals("m1", posted().single().mediaId)
        assertEquals(listOf(Published(PublishKind.STORY, "s1")), published)
        assertTrue(center.jobs.value.isEmpty())
    }

    @Test
    fun afterAFailedUploadRetryUploadsAgainThenPosts() = test {
        answerCreate()
        val answer = CompletableDeferred<ApiResult<String>>()
        val vm = uploading(answer)
        vm.share {}
        runCurrent()

        answer.complete(ApiResult.Failure(AppError.Network(IOException("offline"))))
        runCurrent()
        assertTrue(job().stage is PublishStage.Failed)
        assertTrue(posted().isEmpty())

        videos.handler = { _, _ -> ApiResult.Success("m2") }
        center.retry(job().id)
        runCurrent()

        assertEquals(listOf("v", "v"), videos.uploaded)
        assertEquals("m2", posted().single().mediaId)
        assertTrue(center.jobs.value.isEmpty())
    }

    @Test
    fun dismissingCancelsTheUploadAndNeverPosts() = test {
        var cancelled = false
        videos.handler = { _, _ ->
            try {
                awaitCancellation()
            } finally {
                cancelled = true
            }
        }
        val vm = viewModel()
        vm.pickMedia(PickedMedia("v", isVideo = true))
        runCurrent()
        vm.share {}
        runCurrent()

        center.dismiss(job().id)
        runCurrent()

        assertTrue(cancelled)
        assertTrue(center.jobs.value.isEmpty())
        assertTrue(posted().isEmpty())
    }

    @Test
    fun leavingTheScreenCancelsTheUpload() = test {
        var cancelled = false
        videos.handler = { _, _ ->
            try {
                awaitCancellation()
            } finally {
                cancelled = true
            }
        }
        val vm = viewModel()
        vm.pickMedia(PickedMedia("v", isVideo = true))
        runCurrent()

        clearViewModel(vm)
        runCurrent()

        assertTrue(cancelled)
    }

    @Test
    fun closingAfterSharingLeavesTheUploadRunning() = test {
        answerCreate()
        val answer = CompletableDeferred<ApiResult<String>>()
        val vm = uploading(answer)
        vm.share {}
        runCurrent()

        clearViewModel(vm)
        runCurrent()
        answer.complete(ApiResult.Success("m1"))
        runCurrent()

        assertEquals("m1", posted().single().mediaId)
    }
}
