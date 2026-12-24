package com.zolie.app.feature.stories

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.CreateStoryRequestDto
import com.zolie.app.core.network.dto.StoryAudienceValues
import com.zolie.app.feature.feed.FeedChange
import com.zolie.app.feature.feed.FeedSync
import com.zolie.app.feature.feed.MediaUploader
import com.zolie.app.feature.feed.UploadPurpose
import com.zolie.app.feature.media.PickedMedia
import com.zolie.app.feature.media.PublishKind
import com.zolie.app.feature.media.PublishProgress
import com.zolie.app.feature.media.Published
import com.zolie.app.feature.media.UploadCenter
import com.zolie.app.feature.media.VideoPurpose
import com.zolie.app.feature.media.VideoUploads
import com.zolie.app.feature.media.checkAndUpload
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** The photo or video of a new story. */
data class StoryPhoto(val uri: String, val isVideo: Boolean = false, val mediaId: String? = null, val error: AppError? = null)

class CreateStoryViewModel(
    private val repository: StoriesRepository,
    private val uploader: MediaUploader,
    private val videos: VideoUploads,
    private val center: UploadCenter,
    private val sync: FeedSync = FeedSync.shared
) : ViewModel() {
    var photo by mutableStateOf<StoryPhoto?>(null)
        private set
    var uploadProgress by mutableFloatStateOf(0f)
        private set
    var text by mutableStateOf("")
        private set
    var background by mutableStateOf("sunrise")
        private set
    var audience by mutableStateOf(StoryAudienceValues.EVERYONE)
        private set
    var stickers by mutableStateOf<List<StickerDraft>>(emptyList())
        private set
    var isPosting by mutableStateOf(false)
        private set
    var error by mutableStateOf<AppError?>(null)
        private set
    private var uploadJob: Job? = null
    private var handedOver = false
    private var onUploadProgress: (Float) -> Unit = {}
    private var idempotencyKey = newKey()

    val isDirty: Boolean get() = photo != null || text.isNotBlank() || stickers.isNotEmpty()
    val canShare: Boolean
        get() = !isPosting && stickers.none { it.problem() != null } &&
            (photo?.let { it.error == null } ?: text.isNotBlank())

    private fun changed() {
        error = null
        idempotencyKey = newKey()
    }

    fun changeText(value: String) { text = value.take(STORY_TEXT_MAX); changed() }
    fun changeBackground(value: String) { background = value; changed() }
    fun changeAudience(value: String) { audience = value; changed() }

    fun pickMedia(picked: PickedMedia) {
        photo = StoryPhoto(picked.uri, picked.isVideo)
        changed()
        upload()
    }

    fun clearPhoto() {
        uploadJob?.cancel()
        photo = null
        changed()
    }

    fun upload() {
        val picked = photo ?: return
        uploadJob?.cancel()
        uploadProgress = 0f
        photo = picked.copy(mediaId = null, error = null)
        uploadJob = center.scope.launch {
            val onProgress = { value: Float ->
                center.scope.launch {
                    if (photo?.uri == picked.uri) {
                        uploadProgress = maxOf(uploadProgress, value)
                        onUploadProgress(uploadProgress)
                    }
                }
                Unit
            }
            val result = if (picked.isVideo) {
                videos.checkAndUpload(picked.uri, VideoPurpose.STORY, onProgress)
            } else {
                uploader.uploadImage(picked.uri, UploadPurpose.STORY, onProgress)
            }
            photo = when (result) {
                is ApiResult.Success -> picked.copy(mediaId = result.data, error = null)
                is ApiResult.Failure -> picked.copy(mediaId = null, error = result.error)
            }
        }
    }

    suspend fun videoFrame(uri: String): Bitmap? = videos.frame(uri, 0)

    /** One sticker of each kind, three at most. */
    fun saveSticker(sticker: StickerDraft) {
        val index = stickers.indexOfFirst { it.type == sticker.type }
        stickers = when {
            index >= 0 -> stickers.toMutableList().also { it[index] = sticker }
            stickers.size >= MAX_STICKERS -> return
            else -> stickers + sticker.copy(y = DEFAULT_Y[stickers.size % DEFAULT_Y.size])
        }
        changed()
    }

    fun moveSticker(type: String, dx: Float, dy: Float) {
        stickers = stickers.map {
            if (it.type == type) it.copy(x = (it.x + dx).coerceIn(0f, 1f), y = (it.y + dy).coerceIn(0f, 1f)) else it
        }
        changed()
    }

    fun removeSticker(type: String) {
        stickers = stickers.filterNot { it.type == type }
        changed()
    }

    /** [onShared] closes the screen. A photo or video still uploading goes on in the background. */
    fun share(onShared: () -> Unit) {
        if (!canShare) return
        isPosting = true
        error = null
        if (photo != null && photo?.mediaId == null) {
            handedOver = true
            center.start(PublishKind.STORY) { finishUploadAndPost(this) }
            onShared()
            return
        }
        viewModelScope.launch {
            when (val result = create()) {
                is ApiResult.Success -> {
                    center.announce(Published(PublishKind.STORY, result.data))
                    onShared()
                }
                is ApiResult.Failure -> error = result.error
            }
            isPosting = false
        }
    }

    private suspend fun finishUploadAndPost(progress: PublishProgress): ApiResult<String> {
        onUploadProgress = progress::uploading
        if (photo?.error != null) upload()
        try {
            uploadJob?.join()
        } catch (e: CancellationException) {
            uploadJob?.cancel()
            throw e
        }
        photo?.error?.let { return ApiResult.Failure(it) }
        progress.finishing()
        return create()
    }

    private suspend fun create(): ApiResult<String> {
        val now = System.currentTimeMillis()
        val request = CreateStoryRequestDto(
            mediaId = photo?.mediaId,
            text = text.trim().takeIf { photo == null },
            textBackground = background.takeIf { photo == null },
            audience = audience,
            stickers = stickers.map { it.toRequest(now) }.ifEmpty { null }
        )
        return when (val result = repository.create(request, idempotencyKey)) {
            is ApiResult.Success -> {
                sync.publish(FeedChange.StoriesChanged)
                ApiResult.Success(result.data.id)
            }
            is ApiResult.Failure -> result
        }
    }

    override fun onCleared() {
        if (!handedOver) uploadJob?.cancel()
    }

    private companion object {
        val DEFAULT_Y = listOf(0.3f, 0.6f, 0.82f)
        fun newKey() = UUID.randomUUID().toString()
    }
}
