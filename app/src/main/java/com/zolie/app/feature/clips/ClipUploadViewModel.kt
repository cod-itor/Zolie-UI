package com.zolie.app.feature.clips

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.zolie.app.R
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.CreateReelRequestDto
import com.zolie.app.core.network.dto.SoundDto
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.feature.people.PeopleViewModel
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

sealed interface ClipUploadStep {
    data object Pick : ClipUploadStep
    data object Edit : ClipUploadStep
    data object Uploading : ClipUploadStep
    data class Processing(val clipId: String) : ClipUploadStep
    data class Ready(val clipId: String) : ClipUploadStep
    data object Failed : ClipUploadStep
}

class ClipUploadViewModel(
    private val soundId: String?,
    private val uploads: ClipUploads,
    private val repository: ClipsRepository,
    private val events: Flow<RealtimeEvent>
) : PeopleViewModel() {
    var step by mutableStateOf<ClipUploadStep>(ClipUploadStep.Pick)
        private set
    var clip by mutableStateOf<PickedClip?>(null)
        private set
    var trim by mutableStateOf(ClipTrim(0, 0, 0))
        private set
    var cover by mutableStateOf<Bitmap?>(null)
        private set
    var caption by mutableStateOf("")
        private set
    var visibility by mutableStateOf("public")
    var progress by mutableFloatStateOf(0f)
        private set
    var isReading by mutableStateOf(false)
        private set
    var problem by mutableStateOf<ClipFileProblem?>(null)
        private set
    var error by mutableStateOf<AppError?>(null)
        private set
    var sound by mutableStateOf<SoundDto?>(null)
        private set

    private var coverJob: Job? = null
    private var publishJob: Job? = null

    // Kept across retries so a repeated "Share" never uploads or creates the clip twice.
    private var uploadedMediaId: String? = null
    private var idempotencyKey = UUID.randomUUID().toString()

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

    fun pick(uri: Uri) {
        isReading = true
        problem = null
        error = null
        viewModelScope.launch {
            val picked = uploads.read(uri)
            problem = if (picked == null) {
                ClipFileProblem.NOT_VIDEO
            } else {
                clipFileProblem(picked.mimeType, picked.sizeBytes, picked.durationMs)
            }
            if (picked != null && problem == null) {
                clip = picked
                trim = defaultTrim(picked.durationMs)
                uploadedMediaId = null
                idempotencyKey = UUID.randomUUID().toString()
                step = ClipUploadStep.Edit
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

    fun publish() {
        val picked = clip ?: return
        if (step != ClipUploadStep.Edit) return
        error = null
        progress = 0f
        step = ClipUploadStep.Uploading
        publishJob = viewModelScope.launch {
            val mediaId = uploadedMediaId ?: when (val sent = uploads.upload(picked) { progress = it }) {
                is ApiResult.Success -> sent.data.id.also { uploadedMediaId = it }
                is ApiResult.Failure -> return@launch backToEdit(sent.error)
            }
            progress = 1f
            val fields = trim.toFields(picked.durationMs)
            val request = CreateReelRequestDto(
                videoMediaId = mediaId, caption = caption.trim().ifEmpty { null }, visibility = visibility, soundId = soundId,
                trimStartMs = fields.startMs, trimEndMs = fields.endMs, coverTimeMs = fields.coverMs
            )
            when (val created = repository.create(request, idempotencyKey)) {
                is ApiResult.Success -> {
                    step = ClipUploadStep.Processing(created.data.id)
                    step = finish(created.data.id, created.data.status)
                }
                is ApiResult.Failure -> {
                    // A refused request may be corrected and sent again, which needs a new key.
                    if (created.error is AppError.Api) idempotencyKey = UUID.randomUUID().toString()
                    backToEdit(created.error)
                }
            }
        }
    }

    fun cancelUpload() {
        if (step != ClipUploadStep.Uploading) return
        publishJob?.cancel()
        step = ClipUploadStep.Edit
    }

    fun startOver() {
        clip = null
        cover = null
        step = ClipUploadStep.Pick
    }

    private fun backToEdit(cause: AppError) {
        error = cause
        step = ClipUploadStep.Edit
    }

    /** Waits for the live "ready" event and also asks every few seconds, in case the event is missed. */
    private suspend fun finish(id: String, initial: String?): ClipUploadStep {
        var status = initial
        var wait = 2_000L
        while (status != "ready" && status != "failed") {
            val live = withTimeoutOrNull(wait) {
                events.filterIsInstance<RealtimeEvent.ReelStatus>()
                    .first { it.reelId == id && (it.status == "ready" || it.status == "failed") }.status
            }
            status = live ?: (repository.clip(id) as? ApiResult.Success)?.data?.status ?: status
            wait = (wait + 1_000L).coerceAtMost(6_000L)
        }
        return if (status == "ready") ClipUploadStep.Ready(id) else ClipUploadStep.Failed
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
