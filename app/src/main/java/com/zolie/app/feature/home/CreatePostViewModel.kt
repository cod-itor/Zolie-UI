package com.zolie.app.feature.home

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zolie.app.R
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.CreatePostRequestDto
import com.zolie.app.core.network.dto.PlaceDto
import com.zolie.app.core.network.dto.PollRequestDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.PostTypeValues
import com.zolie.app.core.network.dto.VisibilityValues
import com.zolie.app.feature.feed.FeedChange
import com.zolie.app.feature.feed.FeedSync
import com.zolie.app.feature.feed.MAX_ALT_TEXT
import com.zolie.app.feature.feed.MAX_CAPTION
import com.zolie.app.feature.feed.MediaUploader
import com.zolie.app.feature.feed.POSTER_MAX
import com.zolie.app.feature.feed.UploadPurpose
import com.zolie.app.feature.feed.isoUtc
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
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

enum class ComposerType { TEXT, PHOTO, POLL }

enum class PollDuration(val hours: Int) { ONE_DAY(24), THREE_DAYS(72), ONE_WEEK(168), NO_END(0) }

/** A photo or video in the post. */
data class ComposerPhoto(
    val key: String,
    val uri: String,
    val isVideo: Boolean = false,
    val progress: Float = 0f,
    val mediaId: String? = null,
    val error: AppError? = null,
    val altText: String = ""
)

data class ComposerDraft(
    val type: ComposerType = ComposerType.TEXT,
    val caption: String = "",
    val photos: List<ComposerPhoto> = emptyList(),
    val pollOptions: List<String> = listOf("", ""),
    val pollDuration: PollDuration = PollDuration.ONE_DAY,
    val pollAllowMultiple: Boolean = false,
    val pollShowResults: Boolean = false,
    val textBackground: String? = null,
    val visibility: String = VisibilityValues.PUBLIC,
    val commentsEnabled: Boolean = true,
    val place: PlaceDto? = null
) {
    val isDirty: Boolean get() = caption.isNotBlank() || photos.isNotEmpty() || pollOptions.any { it.isNotBlank() }
    val canUseBackground: Boolean get() = type == ComposerType.TEXT && caption.trim().length <= POSTER_MAX

    val isUploading: Boolean get() = type == ComposerType.PHOTO && photos.any { it.mediaId == null }

    /** The first problem with the draft, or null when it can be posted. Uploads may still be running. */
    fun problem(): Int? {
        val text = caption.trim()
        return when (type) {
            ComposerType.TEXT -> if (text.isEmpty()) R.string.feed_composer_error_text else null
            ComposerType.PHOTO -> when {
                photos.isEmpty() -> R.string.feed_composer_error_photo
                photos.any { it.error != null } -> R.string.feed_composer_error_upload_failed
                else -> null
            }
            ComposerType.POLL -> {
                val options = pollOptions.map { it.trim() }.filter { it.isNotEmpty() }
                when {
                    text.isEmpty() -> R.string.feed_composer_error_question
                    options.size < 2 -> R.string.composer_error_poll_options
                    options.distinctBy { it.lowercase() }.size != options.size -> R.string.feed_composer_error_same_options
                    else -> null
                }
            }
        }
    }

    fun toRequest(nowMillis: Long): CreatePostRequestDto {
        val text = caption.trim()
        return CreatePostRequestDto(
            type = when (type) {
                ComposerType.TEXT -> PostTypeValues.TEXT
                ComposerType.PHOTO -> when {
                    photos.size > 1 -> PostTypeValues.CAROUSEL
                    photos.any { it.isVideo } -> PostTypeValues.VIDEO
                    else -> PostTypeValues.PHOTO
                }
                ComposerType.POLL -> PostTypeValues.POLL
            },
            caption = text.ifEmpty { null },
            mediaIds = if (type == ComposerType.PHOTO) photos.mapNotNull { it.mediaId } else null,
            poll = if (type == ComposerType.POLL) {
                PollRequestDto(
                    options = pollOptions.map { it.trim() }.filter { it.isNotEmpty() },
                    allowMultiple = pollAllowMultiple,
                    showResultsBeforeVoting = pollShowResults,
                    endsAt = pollDuration.hours.takeIf { it > 0 }?.let { isoUtc(nowMillis + it * 3_600_000L) }
                )
            } else null,
            visibility = visibility,
            placeId = place?.id,
            textBackground = textBackground.takeIf { canUseBackground },
            textStyle = "bold".takeIf { canUseBackground && textBackground != null },
            commentsEnabled = commentsEnabled,
            altTexts = if (type == ComposerType.PHOTO) {
                photos.filter { it.mediaId != null && it.altText.isNotBlank() }
                    .associate { it.mediaId!! to it.altText.trim() }
                    .ifEmpty { null }
            } else null
        )
    }
}

class CreatePostViewModel(
    private val repository: FeedRepository,
    private val uploader: MediaUploader,
    private val videos: VideoUploads,
    private val center: UploadCenter,
    private val sync: FeedSync = FeedSync.shared
) : ViewModel() {
    var draft by mutableStateOf(ComposerDraft())
        private set
    var problem by mutableStateOf<Int?>(null)
        private set
    var error by mutableStateOf<AppError?>(null)
        private set
    var isPublishing by mutableStateOf(false)
        private set

    private val uploads = mutableMapOf<String, Job>()
    private val uploadSlots = Semaphore(PARALLEL_UPLOADS)
    private var idempotencyKey = UUID.randomUUID().toString()
    private var handedOver = false
    private var onUploadProgress: (Float) -> Unit = {}

    fun edit(transform: (ComposerDraft) -> ComposerDraft) {
        if (isPublishing) return
        val next = transform(draft)
        draft = next.copy(caption = next.caption.take(MAX_CAPTION))
        problem = null
        error = null
        // A changed draft is a new post; only an unchanged retry may reuse the key.
        idempotencyKey = UUID.randomUUID().toString()
    }

    fun addMedia(picks: List<PickedMedia>) {
        if (isPublishing) return
        val room = MAX_PHOTOS - draft.photos.size
        val fresh = picks.filter { pick -> draft.photos.none { it.uri == pick.uri } }.take(room)
            .map { ComposerPhoto(key = UUID.randomUUID().toString(), uri = it.uri, isVideo = it.isVideo) }
        if (fresh.isEmpty()) return
        edit { it.copy(type = ComposerType.PHOTO, photos = it.photos + fresh) }
        fresh.forEach(::upload)
    }

    fun retryPhoto(key: String) {
        val photo = draft.photos.firstOrNull { it.key == key && it.error != null } ?: return
        problem = null
        updatePhoto(key) { it.copy(error = null, progress = 0f) }
        upload(photo)
    }

    fun removePhoto(key: String) {
        uploads.remove(key)?.cancel()
        edit { d -> d.copy(photos = d.photos.filterNot { it.key == key }) }
    }

    fun setAltText(key: String, text: String) = edit { d ->
        d.copy(photos = d.photos.map { if (it.key == key) it.copy(altText = text.take(MAX_ALT_TEXT)) else it })
    }

    suspend fun videoFrame(uri: String): Bitmap? = videos.frame(uri, 0)

    private fun upload(photo: ComposerPhoto) {
        uploads[photo.key] = center.scope.launch {
            val result = uploadSlots.withPermit {
                val onProgress = { progress: Float ->
                    center.scope.launch { updatePhoto(photo.key) { it.copy(progress = maxOf(it.progress, progress)) } }
                    Unit
                }
                if (photo.isVideo) {
                    videos.checkAndUpload(photo.uri, VideoPurpose.POST, onProgress)
                } else {
                    uploader.uploadImage(photo.uri, UploadPurpose.POST, onProgress)
                }
            }
            updatePhoto(photo.key) {
                when (result) {
                    is ApiResult.Success -> it.copy(mediaId = result.data, progress = 1f, error = null)
                    is ApiResult.Failure -> it.copy(error = result.error)
                }
            }
        }
    }

    private fun updatePhoto(key: String, transform: (ComposerPhoto) -> ComposerPhoto) {
        draft = draft.copy(photos = draft.photos.map { if (it.key == key) transform(it) else it })
        onUploadProgress(draft.photos.map { it.progress }.average().toFloat())
    }

    /** [onShared] closes the composer. Photos and videos still uploading go on in the background. */
    fun publish(onShared: () -> Unit) {
        if (isPublishing) return
        problem = draft.problem()
        if (problem != null) return
        error = null
        isPublishing = true
        if (draft.isUploading) {
            handedOver = true
            center.start(PublishKind.POST) { finishUploadsAndPost(this) }
            onShared()
            return
        }
        viewModelScope.launch {
            when (val result = repository.createPost(draft.toRequest(System.currentTimeMillis()), idempotencyKey)) {
                is ApiResult.Success -> {
                    sync.publish(FeedChange.Created(result.data))
                    center.announce(Published(PublishKind.POST, result.data.id))
                    onShared()
                }
                is ApiResult.Failure -> error = result.error
            }
            isPublishing = false
        }
    }

    private suspend fun finishUploadsAndPost(progress: PublishProgress): ApiResult<String> {
        onUploadProgress = progress::uploading
        draft.photos.filter { it.error != null }.forEach { retryPhoto(it.key) }
        try {
            uploads.values.toList().joinAll()
        } catch (e: CancellationException) {
            cancelUploads()
            throw e
        }
        draft.photos.firstNotNullOfOrNull { it.error }?.let { return ApiResult.Failure(it) }
        progress.finishing()
        return when (val result = repository.createPost(draft.toRequest(System.currentTimeMillis()), idempotencyKey)) {
            is ApiResult.Success -> {
                sync.publish(FeedChange.Created(result.data))
                ApiResult.Success(result.data.id)
            }
            is ApiResult.Failure -> result
        }
    }

    private fun cancelUploads() = uploads.values.forEach { it.cancel() }

    override fun onCleared() {
        if (!handedOver) cancelUploads()
    }

    companion object {
        const val MAX_PHOTOS = 10
        const val MAX_POLL_OPTIONS = 4
        const val MAX_POLL_OPTION = 80
        private const val PARALLEL_UPLOADS = 3
    }
}
