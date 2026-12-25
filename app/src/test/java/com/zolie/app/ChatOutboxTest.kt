package com.zolie.app

import com.zolie.app.core.network.ApiErrorCode
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.MessageDto
import com.zolie.app.core.network.dto.MessageTypeValues
import com.zolie.app.core.network.dto.SendMessageRequestDto
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.feature.chat.ChatMessage
import com.zolie.app.feature.chat.ChatThreadViewModel
import com.zolie.app.feature.chat.LocalMedia
import com.zolie.app.feature.chat.SendState
import com.zolie.app.feature.media.VideoProblem
import com.zolie.app.feature.media.VideoRefused
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ChatOutboxTest {
    private val env = ChatTestEnv()
    private var idCounter = 0
    private var stored: List<MessageDto> = emptyList()
    private val offline = AppError.Network(IOException("offline"))

    @Before
    fun setUp() {
        Dispatchers.setMain(StandardTestDispatcher())
        env.chat.listMessagesHandler = { _, _ -> CursorPageDto(stored) }
        env.chat.sendHandler = { _, body -> server(body) }
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun server(body: SendMessageRequestDto) = chatMessage(
        "srv-${body.clientMessageId}", senderId = "me", type = body.type, text = body.text, clientMessageId = body.clientMessageId
    )

    private fun TestScope.viewModel() = ChatThreadViewModel(
        conversationId = "c1",
        repository = env.repository,
        realtime = env.realtime,
        myId = "me",
        newClientId = { "cid${++idCounter}" }
    ).also { runCurrent() }

    private val ChatThreadViewModel.only: ChatMessage get() = messages.items.single()
    private val outbox get() = env.media.outbox

    private fun voice(clientId: String = "v1", conversationId: String = "c1") = ChatMessage(
        chatMessage("local:$clientId", conversationId, "me", type = MessageTypeValues.VOICE, text = null, clientMessageId = clientId),
        SendState.SENDING,
        local = LocalMedia("file:///voice.m4a", 2_000, waveform = listOf(0.2f, 0.8f))
    )

    private fun holdUploads(): CompletableDeferred<ApiResult<String>> {
        val gate = CompletableDeferred<ApiResult<String>>()
        env.uploadHandler = { _, _ -> gate.await() }
        return gate
    }

    @Test
    fun aPhotoIsSentWithItsMediaIdAndReply() = runTest {
        stored = listOf(chatMessage("m1"))
        val vm = viewModel()
        vm.startReply(vm.only)

        vm.sendPhoto("content://photo")
        assertNull(vm.replyTo)
        assertEquals(SendState.SENDING, vm.messages.items.first().sendState)
        runCurrent()

        assertEquals(SendMessageRequestDto("cid1", "image", mediaId = "media-1", replyToMessageId = "m1"), env.chat.sentBodies.single())
        val sent = vm.messages.items.first()
        assertEquals("srv-cid1", sent.id)
        assertEquals(SendState.SENT, sent.sendState)
        assertEquals("content://photo", sent.localImageUri)
        assertEquals(2, vm.messages.items.size)
        assertTrue(outbox.entries.value.isEmpty())
        assertTrue(outbox.progress.value.isEmpty())
    }

    @Test
    fun aVideoKeepsItsSizeAndIsSentAsVideo() = runTest {
        val vm = viewModel()

        vm.sendVideo("content://video", testVideo(durationMs = 5_000).copy(width = 720, height = 1280))
        assertEquals(LocalMedia("content://video", 5_000, 720, 1280), vm.only.local)
        runCurrent()

        assertEquals(SendMessageRequestDto("cid1", "video", mediaId = "media-1"), env.chat.sentBodies.single())
        assertEquals("srv-cid1", vm.only.id)
        assertEquals("content://video", vm.only.local?.uri)
    }

    @Test
    fun aVoiceNoteIsSentAsVoiceAndItsWaveformKeptUnderTheServerId() = runTest {
        val vm = viewModel()

        outbox.send(voice().let { it.copy(dto = it.dto.copy(replyTo = com.zolie.app.core.network.dto.ReplyPreviewDto("m9"))) }, env.repository::deliverMedia)
        runCurrent()

        assertEquals(SendMessageRequestDto("v1", "voice", mediaId = "media-1", replyToMessageId = "m9"), env.chat.sentBodies.single())
        assertEquals(listOf(0.2f, 0.8f), env.voiceNotes.waveforms["srv-v1"])
        assertEquals("srv-v1", vm.only.id)
    }

    @Test
    fun uploadProgressIsReportedAndKeptWithinRange() = runTest {
        val gate = CompletableDeferred<Unit>()
        lateinit var report: (Float) -> Unit
        env.uploadHandler = { _, onProgress ->
            report = onProgress
            gate.await()
            ApiResult.Success("media-1")
        }
        val vm = viewModel()
        vm.sendPhoto("p")
        assertEquals(0f, vm.uploadProgress.value["cid1"])
        runCurrent()

        report(0.4f)
        assertEquals(0.4f, vm.uploadProgress.value["cid1"])
        report(1.7f)
        assertEquals(1f, vm.uploadProgress.value["cid1"])

        gate.complete(Unit)
        runCurrent()
        report(0.5f)
        assertTrue(vm.uploadProgress.value.isEmpty())
    }

    @Test
    fun aFailedUploadShowsItsErrorAndCanBeRetried() = runTest {
        env.uploadHandler = { _, _ -> ApiResult.Failure(offline) }
        val vm = viewModel()
        vm.sendPhoto("p")
        runCurrent()

        assertEquals(SendState.FAILED, vm.only.sendState)
        assertEquals(offline, vm.only.error)
        assertTrue(vm.uploadProgress.value.isEmpty())
        assertTrue(env.chat.sentBodies.isEmpty())

        env.uploadHandler = { _, _ -> ApiResult.Success("media-2") }
        vm.retry(vm.only)
        runCurrent()

        assertEquals(2, env.uploads.size)
        assertEquals("media-2", env.chat.sentBodies.single().mediaId)
        assertEquals("cid1", env.chat.sentBodies.single().clientMessageId)
        assertEquals(SendState.SENT, vm.only.sendState)
    }

    @Test
    fun aFailedSendIsRetriedWithoutUploadingAgain() = runTest {
        var attempts = 0
        env.chat.sendHandler = { _, body -> if (++attempts == 1) throw IOException("offline") else server(body) }
        val vm = viewModel()
        vm.sendPhoto("p")
        runCurrent()

        assertEquals(SendState.FAILED, vm.only.sendState)
        assertEquals("media-1", vm.only.uploadedMediaId)

        vm.retry(vm.only)
        assertEquals(1f, vm.uploadProgress.value["cid1"])
        runCurrent()

        assertEquals(1, env.uploads.size)
        assertEquals(listOf("cid1", "cid1"), env.chat.sentBodies.map { it.clientMessageId })
        assertEquals(listOf("media-1", "media-1"), env.chat.sentBodies.map { it.mediaId })
        assertEquals("srv-cid1", vm.only.id)
    }

    @Test
    fun aRefusedVideoIsNotRetried() = runTest {
        env.uploadHandler = { _, _ -> ApiResult.Failure(VideoRefused(VideoProblem.TOO_LARGE).toError()) }
        val vm = viewModel()
        vm.sendVideo("v", testVideo())
        runCurrent()

        vm.retry(vm.only)
        runCurrent()

        assertEquals(1, env.uploads.size)
        assertEquals(SendState.FAILED, vm.only.sendState)
    }

    @Test
    fun aServerWithoutVideoMessagesIsExplainedOnTheBubble() = runTest {
        env.uploadHandler = { _, _ -> ApiResult.Failure(AppError.Api(400, ApiErrorCode.VALIDATION_FAILED, "bad kind")) }
        val vm = viewModel()
        vm.sendVideo("v", testVideo())
        runCurrent()

        assertEquals(R.string.chat_video_unavailable, vm.only.error?.messageResId)
    }

    @Test
    fun cancellingAnUploadRemovesTheBubbleAndSendsNothing() = runTest {
        val gate = holdUploads()
        val vm = viewModel()
        vm.sendVideo("file:///clip.mp4", testVideo())
        runCurrent()

        vm.cancelUpload(vm.only)
        gate.complete(ApiResult.Success("media-1"))
        runCurrent()

        assertTrue(vm.messages.items.isEmpty())
        assertTrue(outbox.entries.value.isEmpty())
        assertTrue(outbox.progress.value.isEmpty())
        assertTrue(env.chat.sentBodies.isEmpty())
        assertEquals(listOf("file:///clip.mp4"), env.forgotten)
    }

    @Test
    fun deletingAPendingUploadForMeCancelsIt() = runTest {
        holdUploads()
        val vm = viewModel()
        vm.sendPhoto("p")
        runCurrent()

        vm.deleteForMe(vm.only)
        runCurrent()

        assertTrue(vm.messages.items.isEmpty())
        assertTrue(env.chat.deleteCalls.isEmpty())
    }

    @Test
    fun onceUploadedTheMessageCannotBeCancelled() = runTest {
        val gate = CompletableDeferred<Unit>()
        env.chat.sendHandler = { _, body ->
            gate.await()
            server(body)
        }
        val vm = viewModel()
        vm.sendPhoto("p")
        runCurrent()

        vm.cancelUpload(vm.only)
        vm.discard(vm.only)

        assertEquals(SendState.SENDING, vm.only.sendState)
        gate.complete(Unit)
        runCurrent()
        assertEquals("srv-cid1", vm.only.id)
        assertTrue(env.forgotten.isEmpty())
    }

    @Test
    fun discardingAFailedMessageForgetsIt() = runTest {
        env.uploadHandler = { _, _ -> ApiResult.Failure(offline) }
        val vm = viewModel()
        vm.sendVideo("file:///clip.mp4", testVideo())
        runCurrent()

        vm.discard(vm.only)
        runCurrent()

        assertTrue(vm.messages.items.isEmpty())
        assertTrue(outbox.entries.value.isEmpty())
        assertEquals(listOf("file:///clip.mp4"), env.forgotten)
    }

    @Test
    fun clearStopsEverything() = runTest {
        val gate = holdUploads()
        outbox.send(voice("a"), env.repository::deliverMedia)
        outbox.send(voice("b", "c2"), env.repository::deliverMedia)
        runCurrent()

        outbox.clear()
        gate.complete(ApiResult.Success("media-1"))
        runCurrent()

        assertTrue(outbox.entries.value.isEmpty())
        assertTrue(outbox.progress.value.isEmpty())
        assertTrue(env.chat.sentBodies.isEmpty())
    }

    @Test
    fun theSameMessageIsOnlyDeliveredOnce() = runTest {
        holdUploads()
        outbox.send(voice(), env.repository::deliverMedia)
        outbox.send(voice(), env.repository::deliverMedia)
        outbox.retry("v1")
        runCurrent()

        assertEquals(1, outbox.entries.value.size)
        assertEquals(1, env.uploads.size)
    }

    @Test
    fun anUploadGoesOnAfterTheChatIsClosedAndShowsInTheNextOne() = runTest {
        val gate = holdUploads()
        val first = viewModel()
        first.sendPhoto("p")
        runCurrent()
        clearViewModel(first)

        val second = viewModel()

        assertEquals("local:cid1", second.only.id)
        assertEquals(SendState.SENDING, second.only.sendState)
        gate.complete(ApiResult.Success("media-1"))
        runCurrent()
        assertEquals(1, env.chat.sentBodies.size)
        assertEquals("srv-cid1", second.only.id)
    }

    @Test
    fun anotherChatsUploadIsNotShown() = runTest {
        holdUploads()
        outbox.send(voice("a", "c2"), env.repository::deliverMedia)

        val vm = viewModel()

        assertTrue(vm.messages.items.isEmpty())
    }

    @Test
    fun aRealtimeEchoIsNeverTurnedBackIntoAPendingBubble() = runTest {
        val gate = CompletableDeferred<Unit>()
        env.chat.sendHandler = { _, body ->
            gate.await()
            server(body)
        }
        val vm = viewModel()
        vm.sendPhoto("p")
        runCurrent()
        env.realtime.emit(RealtimeEvent.NewMessage(server(env.chat.sentBodies.single())))
        runCurrent()
        assertEquals(SendState.SENT, vm.only.sendState)

        // Another upload changes the outbox while the first one is still listed there.
        holdUploads()
        outbox.send(voice("other"), env.repository::deliverMedia)
        runCurrent()

        val first = vm.messages.items.single { it.dto.clientMessageId == "cid1" }
        assertEquals(SendState.SENT, first.sendState)
        assertEquals("p", first.localImageUri)
        gate.complete(Unit)
        runCurrent()
        assertEquals(2, vm.messages.items.size)
        assertEquals("srv-cid1", vm.messages.items.single { it.dto.clientMessageId == "cid1" }.id)
    }
}
