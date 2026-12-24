package com.zolie.app.feature.feed

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import com.zolie.app.R
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.api.MediaApi
import com.zolie.app.core.network.dto.UploadUrlRequestDto
import com.zolie.app.core.network.safeApiCall
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okio.BufferedSink

object UploadPurpose {
    const val POST = "post"
    const val STORY = "story"
    const val EVENT = "event"
}

interface MediaUploader {
    /** Returns the ready media id. [onProgress] is 0..1 and may be called from any thread. */
    suspend fun uploadImage(uri: String, purpose: String, onProgress: (Float) -> Unit): ApiResult<String>
}

class ImageUploader(
    private val contentResolver: ContentResolver,
    private val mediaApi: MediaApi,
    private val uploadClient: OkHttpClient,
    private val json: Json
) : MediaUploader {
    override suspend fun uploadImage(uri: String, purpose: String, onProgress: (Float) -> Unit): ApiResult<String> =
        withContext(Dispatchers.IO) {
            val image = prepare(Uri.parse(uri), if (purpose == UploadPurpose.STORY) STORY_SIDE else POST_SIDE)
                ?: return@withContext ApiResult.Failure(
                    AppError.Unexpected("Could not read the selected image.", messageResId = R.string.error_photo_unreadable)
                )
            onProgress(PREPARED)
            val upload = when (
                val result = safeApiCall(json) {
                    mediaApi.createUploadUrl(
                        UploadUrlRequestDto(
                            kind = "image",
                            mimeType = MIME_JPEG,
                            sizeBytes = image.bytes.size.toLong(),
                            purpose = purpose,
                            width = image.width,
                            height = image.height
                        )
                    )
                }
            ) {
                is ApiResult.Success -> result.data
                is ApiResult.Failure -> return@withContext result
            }
            if (!upload.uploadUrl.startsWith(FAKE_STORAGE_PREFIX)) {
                val put = put(upload.uploadUrl, image.bytes) { onProgress(PREPARED + it * (SENT - PREPARED)) }
                if (put is ApiResult.Failure) return@withContext put
            }
            when (val done = safeApiCall(json) { mediaApi.completeUpload(upload.mediaId) }) {
                is ApiResult.Success -> {
                    onProgress(1f)
                    ApiResult.Success(done.data.id)
                }
                is ApiResult.Failure -> done
            }
        }

    private suspend fun put(url: String, bytes: ByteArray, onProgress: (Float) -> Unit): ApiResult<Unit> =
        suspendCancellableCoroutine { continuation ->
            val call = uploadClient.newCall(Request.Builder().url(url).put(ProgressBody(bytes, onProgress)).build())
            continuation.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    if (continuation.isActive) {
                        continuation.resume(
                            ApiResult.Failure(AppError.Network(e, messageResId = R.string.error_photo_upload_network))
                        )
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    val ok = response.use { it.isSuccessful }
                    if (!continuation.isActive) return
                    continuation.resume(
                        if (ok) ApiResult.Success(Unit)
                        else ApiResult.Failure(
                            AppError.Unexpected("Photo upload failed.", messageResId = R.string.error_photo_upload_failed)
                        )
                    )
                }
            })
        }

    private class ProgressBody(private val bytes: ByteArray, private val onProgress: (Float) -> Unit) : RequestBody() {
        override fun contentType(): MediaType = MIME_JPEG.toMediaType()
        override fun contentLength(): Long = bytes.size.toLong()
        override fun writeTo(sink: BufferedSink) {
            var offset = 0
            while (offset < bytes.size) {
                val count = minOf(CHUNK, bytes.size - offset)
                sink.write(bytes, offset, count)
                sink.flush()
                offset += count
                onProgress(offset.toFloat() / bytes.size)
            }
        }
    }

    private class Prepared(val bytes: ByteArray, val width: Int, val height: Int)

    private fun prepare(uri: Uri, maxSide: Int): Prepared? = try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val decoded = contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        }
        if (decoded == null) {
            null
        } else {
            val matrix = orientationMatrix(uri)
            val scale = maxSide.toFloat() / maxOf(decoded.width, decoded.height)
            if (scale < 1f) matrix.postScale(scale, scale)
            val final = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
            val out = ByteArrayOutputStream()
            final.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            val prepared = Prepared(out.toByteArray(), final.width, final.height)
            if (final !== decoded) final.recycle()
            decoded.recycle()
            prepared
        }
    } catch (e: Exception) {
        Log.w("ImageUploader", "Could not prepare the image", e)
        null
    } catch (e: OutOfMemoryError) {
        Log.w("ImageUploader", "Image is too large to prepare", e)
        null
    }

    private fun orientationMatrix(uri: Uri): Matrix {
        // Images without EXIF data (PNG, WebP) can make ExifInterface throw; they are already upright.
        val orientation = try {
            contentResolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        } catch (_: IOException) {
            null
        }
        return Matrix().apply {
            when (orientation) {
                ExifInterface.ORIENTATION_ROTATE_90 -> postRotate(90f)
                ExifInterface.ORIENTATION_ROTATE_180 -> postRotate(180f)
                ExifInterface.ORIENTATION_ROTATE_270 -> postRotate(270f)
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> postScale(-1f, 1f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> postScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> { postRotate(90f); postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_TRANSVERSE -> { postRotate(270f); postScale(-1f, 1f) }
            }
        }
    }

    private companion object {
        const val MIME_JPEG = "image/jpeg"
        const val JPEG_QUALITY = 85
        const val POST_SIDE = 1600
        const val STORY_SIDE = 1920
        const val PREPARED = 0.1f
        const val SENT = 0.95f
        const val CHUNK = 32 * 1024
        const val FAKE_STORAGE_PREFIX = "https://fake-storage.zolie.local/"
    }
}
