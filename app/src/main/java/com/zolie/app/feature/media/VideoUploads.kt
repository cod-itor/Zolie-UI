package com.zolie.app.feature.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaCodecInfo.CodecProfileLevel
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.zolie.app.R
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.api.MediaApi
import com.zolie.app.core.network.dto.UploadUrlRequestDto
import com.zolie.app.core.network.safeApiCall
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okio.BufferedSink
import okio.source

interface VideoUploads {
    /** Null when the file can't be opened at all. */
    suspend fun read(uri: String): PickedVideo?
    suspend fun frame(uri: String, atMs: Int): Bitmap?

    /** Returns the media id. [onProgress] is 0..1 and may be called from any thread. */
    suspend fun upload(video: PickedVideo, purpose: VideoPurpose, onProgress: (Float) -> Unit): ApiResult<String>
}

/** Reads and checks [uri], then uploads it. Nothing is sent when the video breaks a limit. */
suspend fun VideoUploads.checkAndUpload(
    uri: String,
    purpose: VideoPurpose,
    onProgress: (Float) -> Unit
): ApiResult<String> {
    val video = read(uri)
    val problem = if (video == null) VideoProblem.UNREADABLE else video.problemFor(purpose)
    if (video == null || problem != null) return ApiResult.Failure(VideoRefused(problem ?: VideoProblem.UNREADABLE).toError())
    return upload(video, purpose, onProgress)
}

/** Marks an error that trying again can't fix. */
class VideoRefused(val problem: VideoProblem) : Exception(problem.name) {
    fun toError(): AppError = AppError.Unexpected("The video can't be used: $problem", this, problem.messageResId)
}

val AppError.isVideoRefused: Boolean get() = this is AppError.Unexpected && cause is VideoRefused

/** Tries again when the connection drops; every other failure is final. */
suspend fun <T> retryOnNetworkError(waitsMs: List<Long> = listOf(1_000L, 4_000L), block: suspend () -> ApiResult<T>): ApiResult<T> {
    for (wait in waitsMs) {
        val result = block()
        if (result !is ApiResult.Failure || result.error !is AppError.Network) return result
        delay(wait)
    }
    return block()
}

class DeviceVideoUploads(
    private val context: Context,
    private val mediaApi: MediaApi,
    uploadClient: OkHttpClient,
    private val json: Json
) : VideoUploads {
    // A 100 MB video on slow mobile data takes minutes, so only a stalled connection may end the call.
    private val client = uploadClient.newBuilder()
        .callTimeout(0, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()
    private val resolver get() = context.contentResolver

    override suspend fun read(uri: String): PickedVideo? = withContext(Dispatchers.IO) {
        val source = Uri.parse(uri)
        val size = attempt("read the size") { sizeOf(source) } ?: return@withContext null
        val named = attempt("read the type") { resolver.getType(source) }
        val details = attempt("read the video") {
            withRetriever(source) { retriever ->
                fun number(key: Int) = retriever.extractMetadata(key)?.toIntOrNull()
                val width = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                val height = number(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                val sideways = (number(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION) ?: 0) % 180 != 0
                PickedVideo(
                    uri = uri,
                    mimeType = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE),
                    sizeBytes = size,
                    // A file without a picture track has no size on screen and can't be a video.
                    durationMs = if (width == null) 0 else number(MediaMetadataRetriever.METADATA_KEY_DURATION) ?: 0,
                    width = if (sideways) height else width,
                    height = if (sideways) width else height,
                    isHdr = attempt("read the colours") { isHdr(source) } == true
                )
            }
        }
        // Even a file the phone can't decode is returned, so its format or size can be named as the reason.
        val type = named?.takeIf { it.contains('/') && !it.endsWith("/*") && it != "application/octet-stream" } ?: details?.mimeType
        (details ?: PickedVideo(uri, type, size, durationMs = 0)).copy(mimeType = type)
    }

    override suspend fun frame(uri: String, atMs: Int): Bitmap? = withContext(Dispatchers.IO) {
        attempt("read a frame") {
            withRetriever(Uri.parse(uri)) { retriever ->
                retriever.getFrameAtTime(atMs * 1_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { frame ->
                    val scale = FRAME_SIDE / maxOf(frame.width, frame.height)
                    if (scale >= 1f) {
                        frame
                    } else {
                        val width = (frame.width * scale).toInt().coerceAtLeast(1)
                        val height = (frame.height * scale).toInt().coerceAtLeast(1)
                        Bitmap.createScaledBitmap(frame, width, height, true)
                    }
                }
            }
        }
    }

    override suspend fun upload(video: PickedVideo, purpose: VideoPurpose, onProgress: (Float) -> Unit): ApiResult<String> =
        UploadService.keepRunning(context) { report ->
            val mime = (video.mimeType ?: "video/mp4").lowercase()
            val request = UploadUrlRequestDto(
                kind = "video", mimeType = mime, sizeBytes = video.sizeBytes, purpose = purpose.value,
                durationMs = video.durationMs, width = video.width, height = video.height
            )
            val target = when (val ticket = safeApiCall(json) { mediaApi.createUploadUrl(request) }) {
                is ApiResult.Success -> ticket.data
                is ApiResult.Failure -> return@keepRunning ticket
            }
            val sent = retryOnNetworkError {
                put(target.uploadUrl, video, mime) {
                    onProgress(it)
                    report(it)
                }
            }
            if (sent is ApiResult.Failure) return@keepRunning sent
            when (val done = retryOnNetworkError { safeApiCall(json) { mediaApi.completeUpload(target.mediaId) } }) {
                is ApiResult.Success -> ApiResult.Success(done.data.id)
                is ApiResult.Failure -> done
            }
        }

    private suspend fun put(url: String, video: PickedVideo, mime: String, onProgress: (Float) -> Unit): ApiResult<Unit> =
        suspendCancellableCoroutine { continuation ->
            val call = client.newCall(Request.Builder().url(url).put(VideoBody(video, mime, onProgress)).build())
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    val error = if (e is VideoUnreadableException) {
                        VideoRefused(VideoProblem.UNREADABLE).toError()
                    } else {
                        AppError.Network(e, messageResId = R.string.video_upload_network)
                    }
                    if (continuation.isActive) continuation.resume(ApiResult.Failure(error))
                }

                override fun onResponse(call: Call, response: Response) {
                    val result = response.use {
                        if (it.isSuccessful) {
                            ApiResult.Success(Unit)
                        } else {
                            ApiResult.Failure(
                                AppError.Unexpected("Video upload failed (${it.code}).", messageResId = R.string.video_upload_failed)
                            )
                        }
                    }
                    if (continuation.isActive) continuation.resume(result)
                }
            })
        }

    private class VideoUnreadableException(cause: Throwable?) : IOException("The video can't be opened.", cause)

    /** Streams the file, so a 100 MB video never sits in memory. */
    private inner class VideoBody(
        private val video: PickedVideo,
        private val mime: String,
        private val onProgress: (Float) -> Unit
    ) : RequestBody() {
        override fun contentType() = mime.toMediaTypeOrNull()
        override fun contentLength() = video.sizeBytes
        override fun writeTo(sink: BufferedSink) {
            val input = try {
                resolver.openInputStream(Uri.parse(video.uri))
            } catch (e: Exception) {
                throw VideoUnreadableException(e)
            } ?: throw VideoUnreadableException(null)
            input.source().use { source ->
                var sent = 0L
                var shown = -1
                while (true) {
                    val read = source.read(sink.buffer, CHUNK)
                    if (read == -1L) break
                    sent += read
                    sink.emitCompleteSegments()
                    val progress = sent / video.sizeBytes.toFloat()
                    if (percent(progress) != shown) {
                        shown = percent(progress)
                        onProgress(progress.coerceIn(0f, 1f))
                    }
                }
            }
        }
    }

    /** Some apps don't say how big a file is; then it is counted, but only up to just past the limit. */
    private fun sizeOf(uri: Uri): Long {
        val described = resolver.openAssetFileDescriptor(uri, "r")?.use { file ->
            file.length.takeIf { it > 0 } ?: file.parcelFileDescriptor.statSize
        } ?: 0L
        if (described > 0) return described
        val listed = resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use {
            if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else 0L
        } ?: 0L
        if (listed > 0) return listed
        return resolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(CHUNK.toInt())
            var total = 0L
            while (total <= VIDEO_MAX_BYTES) {
                val read = input.read(buffer)
                if (read == -1) break
                total += read
            }
            total
        } ?: 0L
    }

    private fun isHdr(uri: Uri): Boolean {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, uri, null)
            (0 until extractor.trackCount).map(extractor::getTrackFormat)
                .filter { it.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true }
                .any { format ->
                    val transfer = format.number(MediaFormat.KEY_COLOR_TRANSFER)
                    val profile = format.number(MediaFormat.KEY_PROFILE)
                    val mime = format.getString(MediaFormat.KEY_MIME)
                    transfer in HDR_TRANSFERS || mime == MediaFormat.MIMETYPE_VIDEO_DOLBY_VISION ||
                        profile in TEN_BIT_PROFILES[mime].orEmpty()
                }
        } finally {
            extractor.release()
        }
    }

    private fun MediaFormat.number(key: String): Int? = if (containsKey(key)) getInteger(key) else null

    private fun <T> withRetriever(uri: Uri, block: (MediaMetadataRetriever) -> T): T {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            block(retriever)
        } finally {
            retriever.release()
        }
    }

    private fun <T> attempt(what: String, block: () -> T?): T? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Log.w(TAG, "Could not $what", e)
        null
    }

    private companion object {
        const val TAG = "VideoUploads"
        const val CHUNK = 64L * 1024
        const val FRAME_SIDE = 720f
        val HDR_TRANSFERS = setOf(MediaFormat.COLOR_TRANSFER_ST2084, MediaFormat.COLOR_TRANSFER_HLG)
        val TEN_BIT_PROFILES = mapOf(
            MediaFormat.MIMETYPE_VIDEO_HEVC to setOf(
                CodecProfileLevel.HEVCProfileMain10, CodecProfileLevel.HEVCProfileMain10HDR10, CodecProfileLevel.HEVCProfileMain10HDR10Plus
            ),
            MediaFormat.MIMETYPE_VIDEO_AVC to setOf(CodecProfileLevel.AVCProfileHigh10)
        )
    }
}

fun AppContainer.videoUploads(context: Context): VideoUploads =
    DeviceVideoUploads(context.applicationContext, mediaApi, uploadClient, json)
