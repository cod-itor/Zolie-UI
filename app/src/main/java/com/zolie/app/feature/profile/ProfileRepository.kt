package com.zolie.app.feature.profile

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
import com.zolie.app.core.network.api.AccountApi
import com.zolie.app.core.network.api.MediaApi
import com.zolie.app.core.network.api.PlacesApi
import com.zolie.app.core.network.dto.DeviceDto
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.dto.MediaResponseDto
import com.zolie.app.core.network.dto.PlaceDto
import com.zolie.app.core.network.dto.SettingsDto
import com.zolie.app.core.network.dto.UpdateProfileRequestDto
import com.zolie.app.core.network.dto.UpdateSettingsRequestDto
import com.zolie.app.core.network.dto.UploadUrlRequestDto
import com.zolie.app.core.network.safeApiCall
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

class ProfileRepository(
    private val accountApi: AccountApi,
    private val mediaApi: MediaApi,
    private val placesApi: PlacesApi,
    private val uploadClient: OkHttpClient,
    private val json: Json
) {
    suspend fun updateProfile(request: UpdateProfileRequestDto): ApiResult<MeDto> =
        safeApiCall(json) { accountApi.updateProfile(request) }

    suspend fun updateSettings(request: UpdateSettingsRequestDto): ApiResult<SettingsDto> =
        safeApiCall(json) { accountApi.updateSettings(request) }

    suspend fun listDevices(): ApiResult<List<DeviceDto>> =
        safeApiCall(json) { accountApi.listDevices() }

    suspend fun listPopularPlaces(): ApiResult<List<PlaceDto>> =
        safeApiCall(json) { placesApi.listPopular() }

    suspend fun uploadProfileImage(
        contentResolver: ContentResolver,
        uri: Uri,
        purpose: String
    ): ApiResult<MediaResponseDto> = withContext(Dispatchers.IO) {
        val maxSide = if (purpose == "cover") 1600 else 1080
        val prepared = compressImageToJpeg(contentResolver, uri, maxSide)
            ?: return@withContext ApiResult.Failure(
                AppError.Unexpected(
                    userMessage = "Could not read the selected image.",
                    messageResId = R.string.error_photo_unreadable
                )
            )

        // Step 1: Request presigned R2 upload URL
        val presign = safeApiCall(json) {
            mediaApi.createUploadUrl(
                UploadUrlRequestDto(
                    kind = "image",
                    mimeType = MIME_JPEG,
                    sizeBytes = prepared.bytes.size.toLong(),
                    purpose = purpose,
                    width = prepared.width,
                    height = prepared.height
                )
            )
        }
        if (presign is ApiResult.Failure) return@withContext presign
        val upload = (presign as ApiResult.Success).data

        // Step 2: Upload bytes directly to Cloudflare R2 (skip when backend is in fake-storage mode)
        if (!upload.uploadUrl.startsWith(FAKE_STORAGE_PREFIX)) {
            val putResult = putBytesToStorage(upload.uploadUrl, prepared.bytes)
            if (putResult is ApiResult.Failure) return@withContext putResult
        }

        // Step 3: Confirm upload so Zolie-Api verifies size/type and marks asset READY
        safeApiCall(json) { mediaApi.completeUpload(upload.mediaId) }
    }

    private fun putBytesToStorage(uploadUrl: String, bytes: ByteArray): ApiResult<Unit> {
        return try {
            val body = bytes.toRequestBody(MIME_JPEG.toMediaType())
            val request = Request.Builder()
                .url(uploadUrl)
                .put(body)
                .build()
            uploadClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    ApiResult.Success(Unit)
                } else {
                    ApiResult.Failure(
                        AppError.Unexpected(
                            userMessage = "Photo upload failed (HTTP ${response.code}).",
                            messageResId = R.string.error_photo_upload_failed
                        )
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            ApiResult.Failure(
                AppError.Network(
                    cause = e,
                    userMessage = "Network error while uploading photo.",
                    messageResId = R.string.error_photo_upload_network
                )
            )
        } catch (e: Exception) {
            ApiResult.Failure(
                AppError.Unexpected(
                    userMessage = e.message ?: "Photo upload failed.",
                    cause = e,
                    messageResId = R.string.error_photo_upload_failed
                )
            )
        }
    }

    private fun compressImageToJpeg(
        contentResolver: ContentResolver,
        uri: Uri,
        maxSide: Int
    ): PreparedImage? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            var sampleSize = 1
            while ((bounds.outWidth / sampleSize) > maxSide * 2 || (bounds.outHeight / sampleSize) > maxSide * 2) {
                sampleSize *= 2
            }

            val orientation = readExifOrientation(contentResolver, uri)
            val decoded = contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sampleSize })
            } ?: return null

            val oriented = applyExifOrientation(decoded, orientation)
            if (oriented !== decoded) decoded.recycle()

            val scaled = scaleDownIfNeeded(oriented, maxSide)
            val output = ByteArrayOutputStream()
            scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, output)
            val bytes = output.toByteArray()
            val width = scaled.width
            val height = scaled.height
            if (scaled !== oriented) scaled.recycle()
            oriented.recycle()

            if (bytes.isEmpty() || bytes.size > MAX_IMAGE_BYTES) return null
            PreparedImage(bytes = bytes, width = width, height = height)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to decode or compress profile image", e)
            null
        }
    }

    private fun readExifOrientation(contentResolver: ContentResolver, uri: Uri): Int {
        return try {
            contentResolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxSide: Int): Bitmap {
        val longest = maxOf(bitmap.width, bitmap.height)
        if (longest <= maxSide) return bitmap
        val ratio = maxSide.toFloat() / longest.toFloat()
        val targetW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    private data class PreparedImage(
        val bytes: ByteArray,
        val width: Int,
        val height: Int
    )

    private companion object {
        const val TAG = "ProfileRepository"
        const val MIME_JPEG = "image/jpeg"
        const val JPEG_QUALITY = 82
        const val MAX_IMAGE_BYTES = 10 * 1024 * 1024
        const val FAKE_STORAGE_PREFIX = "https://fake-storage.zolie.local/"
    }
}