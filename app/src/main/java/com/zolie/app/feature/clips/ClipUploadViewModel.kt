package com.zolie.app.feature.clips

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.zolie.app.R
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.CreateReelRequestDto
import com.zolie.app.core.network.dto.SoundDto
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.feature.media.PickedVideo
import com.zolie.app.feature.media.PublishKind
import com.zolie.app.feature.media.UploadCenter
import com.zolie.app.feature.media.VideoProblem
import com.zolie.app.feature.media.VideoPurpose
import com.zolie.app.feature.media.VideoUploads
import com.zolie.app.feature.media.problemFor
import com.zolie.app.feature.people.PeopleViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** Pick a video, trim it and choose its cover, then write about it and share. */
enum class ClipUploadStep { PICK, TRIM, DETAILS }

class ClipUploadViewModel(
    private val soundId: String?,
    private val uploads: VideoUploads,
    private val repository: ClipsRepository,
    private val events: Flow<RealtimeEvent>,
    private val center: UploadCenter
) : PeopleViewModel() {
    var step by mutableStateOf(ClipUploadStep.PICK)
        private set
    var clip by mutableStateOf<PickedVideo?>(null)
        private set
    var trim by mutableStateOf(ClipTrim(0, 0, 0))
        private set
    var cover by mutableStateOf<Bitmap?>(null)
        private set
    var caption by mutableStateOf("")
        private set
    var visibility by mutableStateOf("public")
    var isReading by mutableStateOf(false)
        private set
    var problem by mutableStateOf<VideoProblem?>(null)
        private set
    var sound by mutableStateOf<SoundDto?>(null)
        private set

    private var coverJob: Job? = null
    private var isShared = false

    init {
        if (soundId != null) {
            viewModelScope.launch {
                when (val result = repository.sound(soundId)) {
                    is ApiResult.Success -> sound = result.data
                    is ApiResult.Failure -> showError(result.error)
                }
            }
        }
    }

    fun pick(uri: String) {
        isReading = true
        problem = null
        viewModelScope.launch {
            val picked = uploads.read(uri)
            problem = if (picked == null) VideoProblem.UNREADABLE else picked.problemFor(VideoPurpose.CLIP)
            if (picked != null && problem == null) {
                clip = picked
                cover = null
                trim = defaultTrim(picked.durationMs)
                step = ClipUploadStep.TRIM
                loadCover()
            }
            isReading = false
        }
    }

    fun onCaptionChange(text: String) {
        caption = text.take(CLIP_CAPTION_MAX)
    }

    fun onTrimChange(startMs: Int, endMs: Int) {
        val picked = clip ?: return
        val before = trim.coverMs
        trim = trim.moveTo(startMs, endMs, picked.durationMs)
        if (trim.coverMs != before) loadCover()
    }

    fun onCoverChange(ms: Int) {
        trim = trim.copy(coverMs = ms.coerceIn(trim.startMs, trim.endMs))
        loadCover()
    }

    fun next() {
        if (step == ClipUploadStep.TRIM) step = ClipUploadStep.DETAILS
    }

    fun backToTrim() {
        if (step == ClipUploadStep.DETAILS) step = ClipUploadStep.TRIM
    }

    /** Hands the clip over; the upload goes on after this screen closes. */
    fun share(onShared: () -> Unit) {
        val picked = clip ?: return
        if (step != ClipUploadStep.DETAILS || isShared) return
        isShared = true
        val fields = trim.toFields(picked.durationMs)
        val text = caption.trim().ifEmpty { null }
        val audience = visibility
        val publisher = ClipPublisher(
            video = picked,
            request = { mediaId ->
                CreateReelRequestDto(
                    videoMediaId = mediaId, caption = text, visibility = audience, soundId = soundId,
                    trimStartMs = fields.startMs, trimEndMs = fields.endMs, coverTimeMs = fields.coverMs
                )
            },
            uploads = uploads, repository = repository, events = events
        )
        center.start(PublishKind.CLIP) { publisher.publish(this) }
        onShared()
    }

    private fun loadCover() {
        val picked = clip ?: return
        coverJob?.cancel()
        coverJob = viewModelScope.launch {
            delay(120)
            val frame = uploads.frame(picked.uri, trim.coverMs)
            if (frame != null) cover = frame else showText(R.string.people_cover_unreadable)
        }
    }
}
