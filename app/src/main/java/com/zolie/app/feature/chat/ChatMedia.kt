package com.zolie.app.feature.chat

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.zolie.app.R
import com.zolie.app.core.network.ApiErrorCode
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.api.MediaApi
import com.zolie.app.core.network.dto.MessageTypeValues
import com.zolie.app.core.network.dto.UploadUrlRequestDto
import com.zolie.app.core.network.safeApiCall
import com.zolie.app.feature.feed.ImageUploader
import com.zolie.app.feature.media.DeviceVideoUploads
import com.zolie.app.feature.media.PickedVideo
import com.zolie.app.feature.media.VideoPurpose
import com.zolie.app.feature.media.VideoUploads
import com.zolie.app.feature.media.checkAndUpload
import com.zolie.app.feature.media.retryOnNetworkError
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.Response

/** A voice note or video on this phone. [waveform] holds loudness from 0 to 1, for voice notes only. */
data class LocalMedia(
    val uri: String,
    val durationMs: Int,
    val width: Int? = null,
    val height: Int? = null,
    val waveform: List<Float> = emptyList()
)

object ChatMediaRules {
    const val VOICE_MIN_MS = 700L
    const val VOICE_MAX_MS = 300_000L

    /** A little under the server's 3 minutes: a recording always ends up slightly longer than asked. */
    const val VIDEO_RECORD_MS = 179_000L

    /** 3 minutes at this rate stay under 100 MB. The server makes chat videos smaller afterwards. */
    const val VIDEO_BIT_RATE = 4_000_000
    private const val KIND_NOT_ALLOWED = "cannot be uploaded for"

    /** A server without video messages refuses the upload or the message type. That deserves a clear sentence. */
    fun explain(type: String, error: AppError): AppError {
        if (type != MessageTypeValues.VIDEO || error !is AppError.Api) return error
        val unknownType = error.status == 400 && (error.code == ApiErrorCode.VALIDATION_FAILED || error.code.startsWith(ApiErrorCode.HTTP_PREFIX))
        val refusedKind = error.code == ApiErrorCode.RULE_VIOLATION && error.userMessage.contains(KIND_NOT_ALLOWED)
        if (!unknownType && !refusedKind) return error
        return AppError.Unexpected("Video messages aren't available yet.", messageResId = R.string.chat_video_unavailable)
    }

    /** 0:07 or 12:30. */
    fun clock(ms: Long): String {
        val seconds = ms.coerceAtLeast(0) / 1_000
        return "%d:%02d".format(java.util.Locale.ROOT, seconds / 60, seconds % 60)
    }
}

fun interface ChatMediaUploader {
    /** Returns the media id. [onProgress] is 0..1 and may be called from any thread. */
    suspend fun upload(message: ChatMessage, onProgress: (Float) -> Unit): ApiResult<String>
}

/** What a chat needs to record, send and play media. One for the whole app. */
class ChatMediaServices(
    val uploader: ChatMediaUploader,
    val outbox: ChatOutbox,
    val voiceNotes: VoiceNoteStore,
    val newVoiceEngine: () -> VoiceEngine,
    val newVoiceOutput: () -> VoiceOutput,
    val readVideo: suspend (uri: String) -> PickedVideo?,
    val videoFrame: suspend (uri: String) -> Bitmap?,
    /** Deletes a recording of ours. Files from the gallery are left alone. */
    val forget: (uri: String) -> Unit
)

fun chatMediaServices(context: Context, mediaApi: MediaApi, uploadClient: OkHttpClient, json: Json): ChatMediaServices {
    val videos = DeviceVideoUploads(context, mediaApi, uploadClient, json)
    return ChatMediaServices(
        uploader = DeviceChatMediaUploader(context, mediaApi, uploadClient, json, videos),
        outbox = ChatOutbox(),
        voiceNotes = PrefsVoiceNoteStore(context),
        newVoiceEngine = { DeviceVoiceEngine(context) },
        newVoiceOutput = { ExoVoiceOutput(context) },
        readVideo = videos::read,
        videoFrame = { videos.frame(it, 0) },
        forget = { ChatFiles.forget(context, it) }
    )
}

/** Recordings wait in the cache folder until they are sent. Leftovers are removed after a day. */
object ChatFiles {
    private const val KEEP_MS = 24 * 60 * 60 * 1000L

    fun create(context: Context, extension: String): File {
        val folder = folder(context).apply { mkdirs() }
        val oldest = System.currentTimeMillis() - KEEP_MS
        folder.listFiles()?.filter { it.lastModified() < oldest }?.forEach { it.delete() }
        return File(folder, "${UUID.randomUUID()}.$extension")
    }

    fun forget(context: Context, uri: String) {
        val file = Uri.parse(uri).takeIf { it.scheme == "file" }?.path?.let(::File) ?: return
        if (file.parentFile == folder(context)) file.delete()
    }

    private fun folder(context: Context) = File(context.cacheDir, "chat-media")
}

private class DeviceChatMediaUploader(
    context: Context,
    private val mediaApi: MediaApi,
    private val client: OkHttpClient,
    private val json: Json,
    private val videos: VideoUploads
) : ChatMediaUploader {
    private val images = ImageUploader(context.contentResolver, mediaApi, client, json)

    override suspend fun upload(message: ChatMessage, onProgress: (Float) -> Unit): ApiResult<String> {
        val local = message.local
        return when {
            message.dto.type == MessageTypeValues.IMAGE ->
                images.uploadImage(message.localImageUri.orEmpty(), ChatRepository.MEDIA_PURPOSE, onProgress)
            local == null -> missing()
            message.dto.type == MessageTypeValues.VIDEO -> videos.checkAndUpload(local.uri, VideoPurpose.CHAT, onProgress)
            else -> voice(local)
        }
    }

    private suspend fun voice(note: LocalMedia): ApiResult<String> = withContext(Dispatchers.IO) {
        val file = Uri.parse(note.uri).path?.let(::File)?.takeIf { it.length() > 0 } ?: return@withContext missing()
        val request = UploadUrlRequestDto(
            kind = "audio",
            mimeType = VOICE_MIME,
            sizeBytes = file.length(),
            purpose = ChatRepository.MEDIA_PURPOSE,
            durationMs = note.durationMs.coerceIn(1, ChatMediaRules.VOICE_MAX_MS.toInt())
        )
        val target = when (val ticket = safeApiCall(json) { mediaApi.createUploadUrl(request) }) {
            is ApiResult.Success -> ticket.data
            is ApiResult.Failure -> return@withContext ticket
        }
        val sent = retryOnNetworkError { put(target.uploadUrl, file) }
        if (sent is ApiResult.Failure) return@withContext sent
        when (val done = retryOnNetworkError { safeApiCall(json) { mediaApi.completeUpload(target.mediaId) } }) {
            is ApiResult.Success -> ApiResult.Success(done.data.id)
            is ApiResult.Failure -> done
        }
    }

    private suspend fun put(url: String, file: File): ApiResult<Unit> = suspendCancellableCoroutine { continuation ->
        val call = client.newCall(Request.Builder().url(url).put(file.asRequestBody(VOICE_MIME.toMediaType())).build())
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                if (continuation.isActive) continuation.resume(ApiResult.Failure(AppError.Network(e)))
            }

            override fun onResponse(call: Call, response: Response) {
                val code = response.use { it.code }
                if (!continuation.isActive) return
                continuation.resume(
                    if (code in 200..299) ApiResult.Success(Unit)
                    else ApiResult.Failure(AppError.Unexpected("Voice upload failed ($code).", messageResId = R.string.chat_voice_upload_failed))
                )
            }
        })
    }

    private fun missing() =
        ApiResult.Failure(AppError.Unexpected("The recording is gone.", messageResId = R.string.chat_media_missing))

    private companion object {
        const val VOICE_MIME = "audio/mp4"
    }
}
