package com.zolie.app.feature.stories

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zolie.app.R
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.CreateStoryRequestDto
import com.zolie.app.core.network.dto.StoryAudienceValues
import com.zolie.app.feature.feed.FeedChange
import com.zolie.app.feature.feed.FeedMessage
import com.zolie.app.feature.feed.FeedSync
import com.zolie.app.feature.feed.MediaUploader
import com.zolie.app.feature.feed.UploadPurpose
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

data class StoryPhoto(val uri: String, val mediaId: String? = null, val error: AppError? = null)

class CreateStoryViewModel(
    private val repository: StoriesRepository,
    private val uploader: MediaUploader,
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
    private var idempotencyKey = newKey()

    val isDirty: Boolean get() = photo != null || text.isNotBlank() || stickers.isNotEmpty()
    val canShare: Boolean
        get() = !isPosting && stickers.none { it.problem() != null } &&
            (photo?.let { it.mediaId != null } ?: text.isNotBlank())

    private fun changed() {
        error = null
        idempotencyKey = newKey()
    }

    fun changeText(value: String) { text = value.take(STORY_TEXT_MAX); changed() }
    fun changeBackground(value: String) { background = value; changed() }
    fun changeAudience(value: String) { audience = value; changed() }

    fun pickPhoto(uri: String) {
        photo = StoryPhoto(uri)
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
        uploadJob = viewModelScope.launch {
            val result = uploader.uploadImage(picked.uri, UploadPurpose.STORY) { value ->
                viewModelScope.launch { if (photo?.uri == picked.uri) uploadProgress = maxOf(uploadProgress, value) }
            }
            photo = when (result) {
                is ApiResult.Success -> picked.copy(mediaId = result.data, error = null)
                is ApiResult.Failure -> picked.copy(mediaId = null, error = result.error)
            }
        }
    }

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

    fun share(onShared: () -> Unit) {
        if (!canShare) return
        isPosting = true
        error = null
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val request = CreateStoryRequestDto(
                mediaId = photo?.mediaId,
                text = text.trim().takeIf { photo == null },
                textBackground = background.takeIf { photo == null },
                audience = audience,
                stickers = stickers.map { it.toRequest(now) }.ifEmpty { null }
            )
            when (val result = repository.create(request, idempotencyKey)) {
                is ApiResult.Success -> {
                    sync.publish(FeedChange.StoriesChanged)
                    sync.show(
                        FeedMessage.Text(
                            if (audience == StoryAudienceValues.CLOSE_FRIENDS) R.string.feed_story_shared_close_friends
                            else R.string.feed_story_shared
                        )
                    )
                    onShared()
                }
                is ApiResult.Failure -> error = result.error
            }
            isPosting = false
        }
    }

    private companion object {
        val DEFAULT_Y = listOf(0.3f, 0.6f, 0.82f)
        fun newKey() = UUID.randomUUID().toString()
    }
}
