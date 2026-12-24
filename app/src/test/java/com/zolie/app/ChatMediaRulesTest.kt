package com.zolie.app

import com.zolie.app.core.network.ApiErrorCode
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.network.dto.MessageDto
import com.zolie.app.core.network.dto.MessageTypeValues
import com.zolie.app.feature.chat.ChatMediaRules
import com.zolie.app.feature.chat.ChatMessage
import com.zolie.app.feature.chat.ChatRules
import com.zolie.app.feature.chat.LocalMedia
import com.zolie.app.feature.chat.SendState
import com.zolie.app.feature.media.VideoProblem
import com.zolie.app.feature.media.VideoRefused
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatMediaRulesTest {
    private fun api(status: Int, code: String, message: String = "no") = AppError.Api(status, code, message)

    @Test
    fun aServerWithoutVideoMessagesIsExplained() {
        listOf(
            api(400, ApiErrorCode.VALIDATION_FAILED),
            api(400, "${ApiErrorCode.HTTP_PREFIX}400"),
            api(422, ApiErrorCode.RULE_VIOLATION, "A video cannot be uploaded for chat")
        ).forEach {
            val explained = ChatMediaRules.explain(MessageTypeValues.VIDEO, it)
            assertEquals("$it", R.string.chat_video_unavailable, explained.messageResId)
        }
    }

    @Test
    fun otherErrorsAreLeftAlone() {
        val refused = api(400, ApiErrorCode.VALIDATION_FAILED)
        listOf(MessageTypeValues.VOICE, MessageTypeValues.IMAGE, MessageTypeValues.TEXT).forEach {
            assertSame(refused, ChatMediaRules.explain(it, refused))
        }
        listOf(
            api(500, "${ApiErrorCode.HTTP_PREFIX}500"),
            api(403, ApiErrorCode.FORBIDDEN),
            api(400, ApiErrorCode.NOT_FOUND),
            api(422, ApiErrorCode.RULE_VIOLATION, "You can't message this person"),
            AppError.Network(IOException("offline"))
        ).forEach { assertSame(it, ChatMediaRules.explain(MessageTypeValues.VIDEO, it)) }
    }

    @Test
    fun clockShowsMinutesAndSeconds() {
        assertEquals("0:00", ChatMediaRules.clock(-5))
        assertEquals("0:00", ChatMediaRules.clock(999))
        assertEquals("0:07", ChatMediaRules.clock(7_000))
        assertEquals("1:00", ChatMediaRules.clock(60_000))
        assertEquals("12:30", ChatMediaRules.clock(750_999))
    }

    private fun message(
        id: String,
        state: SendState = SendState.SENT,
        type: String = MessageTypeValues.VOICE,
        clientId: String? = id,
        error: AppError? = null,
        uploaded: String? = null
    ) = ChatMessage(chatMessage(id, type = type, clientMessageId = clientId), state, error = error, uploadedMediaId = uploaded)

    @Test
    fun aRefusedVideoCannotBeRetried() {
        assertTrue(ChatRules.canRetry(message("a", SendState.FAILED)))
        assertTrue(ChatRules.canRetry(message("a", SendState.FAILED, error = AppError.Network(IOException()))))
        assertFalse(ChatRules.canRetry(message("a", SendState.FAILED, error = VideoRefused(VideoProblem.CHAT_HDR).toError())))
        assertFalse(ChatRules.canRetry(message("a", SendState.SENDING)))
        assertFalse(ChatRules.canRetry(message("a")))
    }

    @Test
    fun onlyAnUnfinishedMediaUploadCanBeCancelled() {
        listOf(MessageTypeValues.IMAGE, MessageTypeValues.VOICE, MessageTypeValues.VIDEO).forEach {
            assertTrue(ChatRules.canCancelUpload(message("a", SendState.SENDING, type = it)))
        }
        assertFalse(ChatRules.canCancelUpload(message("a", SendState.SENDING, type = MessageTypeValues.TEXT)))
        assertFalse(ChatRules.canCancelUpload(message("a", SendState.SENDING, uploaded = "m")))
        assertFalse(ChatRules.canCancelUpload(message("a", SendState.FAILED)))
        assertFalse(ChatRules.canCancelUpload(message("a")))
    }

    @Test
    fun upsertKeepsTheFileOnThisPhoneWhenTheServerCopyArrives() {
        val local = LocalMedia("file:///r.m4a", 2_000)
        val pending = message("local:x", SendState.SENDING, clientId = "x").copy(local = local, localImageUri = "img")

        val merged = ChatRules.upsert(listOf(pending), message("srv", clientId = "x")).single()

        assertEquals("srv", merged.id)
        assertEquals(SendState.SENT, merged.sendState)
        assertEquals(local, merged.local)
        assertEquals("img", merged.localImageUri)
    }

    @Test
    fun mergePendingAddsOnceAndNeverUndoesASentMessage() {
        val sent = message("srv", clientId = "x")
        val pending = message("local:x", SendState.SENDING, clientId = "x")
        val other = message("local:y", SendState.FAILED, clientId = "y")

        val merged = ChatRules.mergePending(listOf(sent), listOf(pending, other))
        assertEquals(listOf("local:y", "srv"), merged.map { it.id })
        assertEquals(merged, ChatRules.mergePending(merged, listOf(pending, other)))

        val failed = pending.copy(sendState = SendState.FAILED)
        assertEquals(listOf(failed), ChatRules.mergePending(listOf(pending), listOf(failed)))
    }

    @Test
    fun aVideoMessageFromTheServerDecodes() {
        val json = """
            {"id":"m1","conversationId":"c1","type":"video","createdAt":"2026-12-24T10:00:00Z",
             "media":{"id":"v1","kind":"video","url":"https://v/1.mp4","posterUrl":"https://v/1.jpg",
                      "durationMs":12000,"width":720,"height":1280}}
        """

        val dto = NetworkClient.createJson().decodeFromString(MessageDto.serializer(), json)

        assertEquals(MessageTypeValues.VIDEO, dto.type)
        val media = dto.media!!
        assertEquals("https://v/1.jpg", media.posterUrl)
        assertEquals(12_000, media.durationMs)
        assertEquals(720, media.width)
        assertEquals(1280, media.height)
    }
}
