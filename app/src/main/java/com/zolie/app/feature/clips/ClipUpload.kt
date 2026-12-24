package com.zolie.app.feature.clips

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import com.zolie.app.R
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.api.MediaApi
import com.zolie.app.core.network.dto.MediaResponseDto
import com.zolie.app.core.network.dto.UploadUrlRequestDto
import com.zolie.app.core.network.safeApiCall
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okio.BufferedSink
import okio.source
import kotlin.coroutines.resume

/** A video picked from the phone. */
data class PickedClip(
    val uri: Uri,
    val mimeType: String?,
    val sizeBytes: Long,
    val durationMs: Int,
    val width: Int?,
    val height: Int?
)

interface ClipUploads {
    suspend fun read(uri: Uri): PickedClip?
    suspend fun frame(uri: Uri, atMs: Int): Bitmap?
    suspend fun upload(clip: PickedClip, onProgress: (Float) -> Unit): ApiResult<MediaResponseDto>
}

class ClipUploader(
    private val context: Context,
    private val mediaApi: MediaApi,
    private val uploadClient: OkHttpClient,
    private val json: Json
) : ClipUploads {

    override suspend fun read(uri: Uri): PickedClip? = withContext(Dispatchers.IO) {
        try {
            val size = context.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
            withRetriever(uri) { retriever ->
                fun number(key: Int) = retriever.extractMetadata(key)?.toIntOrNull()
                val width = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                val height = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                val sideways = (number(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) ?: 0) % 180 != 0
                PickedClip(
                    uri = uri,
                    mimeType = context.contentResolver.getType(uri),
                    sizeBytes = size,
                    durationMs = number(MediaMetadataRetriever.METADATA_KEY_DURATION) ?: 0,
                    width = if (sideways) height else width,
                    height = if (sideways) width else height
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not read the picked video", e)
            null
        }
    }

    override suspend fun frame(uri: Uri, atMs: Int): Bitmap? = withContext(Dispatchers.IO) {
        try {
            withRetriever(uri) { retriever ->
                retriever.getFrameAtTime(atMs * 1_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { frame ->
                    val scale = 720f / maxOf(frame.width, frame.height)
                    if (scale >= 1f) {
                        frame
                    } else {
                        Bitmap.createScaledBitmap(frame, (frame.width * scale).toInt(), (frame.height * scale).toInt(), true)
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Could not read a video frame", e)
            null
        }
    }

    override suspend fun upload(clip: PickedClip, onProgress: (Float) -> Unit): ApiResult<MediaResponseDto> {
        val mime = clip.mimeType ?: "video/mp4"
        val ticket = safeApiCall(json) {
            mediaApi.createUploadUrl(
                UploadUrlRequestDto(
                    kind = "video", mimeType = mime, sizeBytes = clip.sizeBytes, purpose = "reel",
                    durationMs = clip.durationMs, width = clip.width, height = clip.height
                )
            )
        }
        if (ticket is ApiResult.Failure) return ticket
        val target = (ticket as ApiResult.Success).data
        val sent = put(target.uploadUrl, clip, mime, onProgress)
        if (sent is ApiResult.Failure) return sent
        return safeApiCall(json) { mediaApi.completeUpload(target.mediaId) }
    }

    private suspend fun put(url: String, clip: PickedClip, mime: String, onProgress: (Float) -> Unit): ApiResult<Unit> =
        suspendCancellableCoroutine { continuation ->
            val request = Request.Builder().url(url).put(VideoBody(clip, mime.toMediaTypeOrNull(), onProgress)).build()
            // Large videos on slow mobile data need far longer than the default write limits.
            val call = uploadClient.newBuilder().callTimeout(0, java.util.concurrent.TimeUnit.SECONDS).build().newCall(request)
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) {
                        continuation.resume(ApiResult.Failure(AppError.Network(e, messageResId = R.string.people_upload_network)))
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = response.use {
                        if (it.isSuccessful) {
                            ApiResult.Success(Unit)
                        } else {
                            ApiResult.Failure(
                                AppError.Unexpected("Video upload failed (${it.code}).", messageResId = R.string.people_upload_failed)
                            )
                        }
                    }
                    if (continuation.isActive) continuation.resume(result)
                }
            })
        }

    /** Streams the file, so a 100 MB video never sits in memory. */
    private inner class VideoBody(
        private val clip: PickedClip,
        private val type: MediaType?,
        private val onProgress: (Float) -> Unit
    ) : RequestBody() {
        override fun contentType() = type
        override fun contentLength() = clip.sizeBytes
        override fun writeTo(sink: BufferedSink) {
            val input = context.contentResolver.openInputStream(clip.uri) ?: throw IOException("The video can't be opened.")
            input.source().use { source ->
                var sent = 0L
                while (true) {
                    val read = source.read(sink.buffer, CHUNK)
                    if (read == -1L) break
                    sent += read
                    sink.emitCompleteSegments()
                    onProgress((sent / clip.sizeBytes.toFloat()).coerceIn(0f, 1f))
                }
            }
        }
    }

    private fun <T> withRetriever(uri: Uri, block: (MediaMetadataRetriever) -> T): T {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            block(retriever)
        } finally {
            retriever.release()
        }
    }

    private companion object {
        const val TAG = "ClipUploader"
        const val CHUNK = 64L * 1024
    }
}

fun AppContainer.clipUploader(context: Context): ClipUploads =
    ClipUploader(context.applicationContext, mediaApi, uploadClient, json)
