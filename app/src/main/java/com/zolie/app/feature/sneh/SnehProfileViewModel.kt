package com.zolie.app.feature.sneh

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zolie.app.R
import com.zolie.app.core.network.ApiErrorCode
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.DatingPreferencesDto
import com.zolie.app.core.network.dto.DatingPreferencesRequestDto
import com.zolie.app.core.network.dto.DatingProfileDto
import com.zolie.app.core.network.dto.DatingProfileRequestDto
import com.zolie.app.core.network.dto.DatingPromptDto
import com.zolie.app.core.network.dto.InterestDto
import com.zolie.app.core.network.dto.PromptAnswerRequestDto
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.toUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch

enum class SnehEditStep {
    ABOUT,
    PHOTOS,
    PROMPTS,
    PREFERENCES,
    LOCATION
}

data class SnehProfileSnapshot(val profile: DatingProfileDto?)

data class SnehAboutForm(
    val gender: String? = null,
    val lookingFor: String? = null,
    val bio: String = "",
    val occupation: String = "",
    val education: String = "",
    val city: String = "",
    val interestIds: List<Int> = emptyList(),
    val showAge: Boolean = true,
    val showDistance: Boolean = true,
    val showCity: Boolean = true,
    val showOccupation: Boolean = true,
    val showEducation: Boolean = true
)

data class SnehPreferencesForm(
    val genders: List<String>,
    val minAge: Int,
    val maxAge: Int,
    val maxDistanceKm: Int
)

data class SnehPromptDraft(val promptId: Int, val answer: String)

enum class SnehPhotoStatus {
    READY,
    UPLOADING,
    FAILED
}

data class SnehPhotoSlot(
    val key: String,
    val mediaId: String?,
    val image: String?,
    val status: SnehPhotoStatus
)

class SnehProfileViewModel(
    private val repository: SnehRepository,
    private val photoUploader: SnehPhotoUploader,
    private val onChanged: () -> Unit = {}
) : ViewModel() {
    var snapshot by mutableStateOf<UiState<SnehProfileSnapshot>>(UiState.Loading)
        private set
    var interests by mutableStateOf<UiState<List<InterestDto>>>(UiState.Loading)
        private set
    var prompts by mutableStateOf<UiState<List<DatingPromptDto>>>(UiState.Loading)
        private set
    var preferences by mutableStateOf<UiState<SnehPreferencesForm>>(UiState.Loading)
        private set
    var about by mutableStateOf(SnehAboutForm())
        private set
    var photos by mutableStateOf<List<SnehPhotoSlot>>(emptyList())
        private set
    var promptDrafts by mutableStateOf<List<SnehPromptDraft>>(emptyList())
        private set
    var isSaving by mutableStateOf(false)
        private set
    var isChangingStatus by mutableStateOf(false)
        private set

    val profile: DatingProfileDto? get() = (snapshot as? UiState.Content)?.data?.profile
    val canSaveAbout: Boolean get() = !isSaving && about.gender != null
    val canSavePhotos: Boolean get() = !isSaving && photos.all { it.status == SnehPhotoStatus.READY }
    val canSavePrompts: Boolean get() = !isSaving && promptDrafts.all { it.answer.isNotBlank() }
    val canSavePreferences: Boolean
        get() = !isSaving && (preferences as? UiState.Content)?.data?.genders?.isNotEmpty() == true

    private val savedChannel = Channel<SnehEditStep>(Channel.BUFFERED)
    val saved: Flow<SnehEditStep> = savedChannel.receiveAsFlow()

    private val noticeChannel = Channel<SnehNotice>(Channel.BUFFERED)
    val notices: Flow<SnehNotice> = noticeChannel.receiveAsFlow()

    private val uploads = mutableMapOf<String, Job>()
    private var nextPhotoKey = 0
    private var loadJob: Job? = null
    private var openStep: SnehEditStep? = null

    fun enter() {
        if (snapshot is UiState.Loading && loadJob?.isActive != true) load()
    }

    fun restart() {
        leaveStep()
        load()
    }

    fun load() {
        loadJob?.cancel()
        snapshot = UiState.Loading
        loadJob = viewModelScope.launch {
            snapshot = when (val result = repository.profile()) {
                is ApiResult.Success -> UiState.Content(SnehProfileSnapshot(result.data))
                is ApiResult.Failure ->
                    if (result.error.isMissingProfile()) {
                        UiState.Content(SnehProfileSnapshot(null))
                    } else {
                        UiState.Error(result.error)
                    }
            }
        }
    }

    fun leaveStep() {
        openStep = null
        cancelUploads()
    }

    fun open(step: SnehEditStep, isSetup: Boolean) {
        if (openStep == step) return
        openStep = step
        when (step) {
            SnehEditStep.ABOUT -> {
                about = profile?.toAboutForm() ?: SnehAboutForm()
                if (interests !is UiState.Content) loadInterests()
            }
            SnehEditStep.PHOTOS -> resetPhotos()
            SnehEditStep.PROMPTS -> {
                promptDrafts = profile?.promptAnswers.orEmpty().map { SnehPromptDraft(it.promptId, it.answer) }
                if (prompts !is UiState.Content) loadPrompts()
            }
            SnehEditStep.PREFERENCES -> loadPreferences(keepGenders = !isSetup)
            SnehEditStep.LOCATION -> Unit
        }
    }

    fun loadInterests() {
        interests = UiState.Loading
        viewModelScope.launch {
            interests = when (val result = repository.interests()) {
                is ApiResult.Success -> result.data.toUiState()
                is ApiResult.Failure -> UiState.Error(result.error)
            }
        }
    }

    fun loadPrompts() {
        prompts = UiState.Loading
        viewModelScope.launch {
            prompts = when (val result = repository.prompts()) {
                is ApiResult.Success -> result.data.toUiState()
                is ApiResult.Failure -> UiState.Error(result.error)
            }
        }
    }

    fun loadPreferences(keepGenders: Boolean) {
        preferences = UiState.Loading
        viewModelScope.launch {
            preferences = when (val result = repository.preferences()) {
                is ApiResult.Success -> UiState.Content(result.data.toForm(keepGenders))
                is ApiResult.Failure -> UiState.Error(result.error)
            }
        }
    }

    fun updateAbout(transform: (SnehAboutForm) -> SnehAboutForm) {
        about = transform(about)
    }

    fun toggleInterest(id: Int) {
        val picked = about.interestIds
        when {
            id in picked -> about = about.copy(interestIds = picked - id)
            picked.size < SnehLimits.INTERESTS -> about = about.copy(interestIds = picked + id)
            else -> notify(SnehNotice.Text(R.string.sneh_notice_interest_limit, listOf(SnehLimits.INTERESTS)))
        }
    }

    fun updatePreferences(transform: (SnehPreferencesForm) -> SnehPreferencesForm) {
        val current = (preferences as? UiState.Content)?.data ?: return
        preferences = UiState.Content(transform(current))
    }

    fun addPrompt(promptId: Int) {
        if (promptDrafts.size >= SnehLimits.PROMPTS || promptDrafts.any { it.promptId == promptId }) return
        promptDrafts = promptDrafts + SnehPromptDraft(promptId, "")
    }

    fun updatePrompt(promptId: Int, answer: String) {
        promptDrafts = promptDrafts.map {
            if (it.promptId == promptId) it.copy(answer = answer.take(SnehLimits.PROMPT_ANSWER)) else it
        }
    }

    fun removePrompt(promptId: Int) {
        promptDrafts = promptDrafts.filterNot { it.promptId == promptId }
    }

    fun addPhotos(uris: List<String>) {
        val room = SnehLimits.PHOTOS - photos.size
        if (uris.size > room) notify(SnehNotice.Text(R.string.sneh_notice_photo_limit, listOf(SnehLimits.PHOTOS)))
        val added = uris.take(room.coerceAtLeast(0)).map { uri ->
            SnehPhotoSlot("new-${nextPhotoKey++}", mediaId = null, image = uri, status = SnehPhotoStatus.UPLOADING)
        }
        photos = photos + added
        added.forEach(::upload)
    }

    fun retryPhoto(key: String) {
        val slot = photos.firstOrNull { it.key == key && it.status == SnehPhotoStatus.FAILED } ?: return
        val retried = slot.copy(status = SnehPhotoStatus.UPLOADING)
        replacePhoto(retried)
        upload(retried)
    }

    fun removePhoto(key: String) {
        uploads.remove(key)?.cancel()
        photos = photos.filterNot { it.key == key }
    }

    fun movePhoto(key: String, toIndex: Int) {
        val from = photos.indexOfFirst { it.key == key }
        if (from < 0 || toIndex !in photos.indices || from == toIndex) return
        photos = photos.toMutableList().apply { add(toIndex, removeAt(from)) }
    }

    fun save(step: SnehEditStep) {
        when (step) {
            SnehEditStep.ABOUT -> saveAbout()
            SnehEditStep.PHOTOS -> if (canSavePhotos) {
                submit(step) { repository.setPhotos(photos.mapNotNull { it.mediaId }) }
            }
            SnehEditStep.PROMPTS -> if (canSavePrompts) {
                submit(step) {
                    repository.setPromptAnswers(promptDrafts.map { PromptAnswerRequestDto(it.promptId, it.answer.trim()) })
                }
            }
            SnehEditStep.PREFERENCES -> savePreferences()
            SnehEditStep.LOCATION -> Unit
        }
    }

    fun onLocationSaved() {
        profile?.let { snapshot = UiState.Content(SnehProfileSnapshot(it.copy(hasLocation = true))) }
        onSaved(SnehEditStep.LOCATION)
    }

    fun setStatus(status: SnehStatus) {
        val before = profile ?: return
        if (isChangingStatus || SnehStatus.fromProfile(before.status) == status) return
        isChangingStatus = true
        snapshot = UiState.Content(SnehProfileSnapshot(before.copy(status = status.profileValue)))
        viewModelScope.launch {
            when (val result = repository.setStatus(status)) {
                is ApiResult.Success -> {
                    snapshot = UiState.Content(SnehProfileSnapshot(result.data))
                    onChanged()
                }
                is ApiResult.Failure -> {
                    snapshot = UiState.Content(SnehProfileSnapshot(before))
                    notify(SnehNotice.Failure(result.error))
                }
            }
            isChangingStatus = false
        }
    }

    private fun saveAbout() {
        val form = about
        val gender = form.gender ?: return
        if (isSaving) return
        val request = DatingProfileRequestDto(
            bio = form.bio.trim().ifEmpty { null },
            gender = gender,
            lookingFor = form.lookingFor,
            education = form.education.trim().ifEmpty { null },
            occupation = form.occupation.trim().ifEmpty { null },
            city = form.city.trim().ifEmpty { null },
            interestIds = form.interestIds,
            showAge = form.showAge,
            showCity = form.showCity,
            showEducation = form.showEducation,
            showOccupation = form.showOccupation,
            showDistance = form.showDistance
        )
        submit(SnehEditStep.ABOUT) { repository.saveProfile(request) }
    }

    private fun savePreferences() {
        if (!canSavePreferences) return
        val form = (preferences as? UiState.Content)?.data ?: return
        isSaving = true
        viewModelScope.launch {
            val request = DatingPreferencesRequestDto(form.genders, form.minAge, form.maxAge, form.maxDistanceKm)
            when (val result = repository.setPreferences(request)) {
                is ApiResult.Success -> {
                    preferences = UiState.Content(result.data.toForm(keepGenders = true))
                    onSaved(SnehEditStep.PREFERENCES)
                }
                is ApiResult.Failure -> notify(SnehNotice.Failure(result.error))
            }
            isSaving = false
        }
    }

    private fun submit(step: SnehEditStep, request: suspend () -> ApiResult<DatingProfileDto>) {
        if (isSaving) return
        isSaving = true
        viewModelScope.launch {
            when (val result = request()) {
                is ApiResult.Success -> {
                    snapshot = UiState.Content(SnehProfileSnapshot(result.data))
                    onSaved(step)
                }
                is ApiResult.Failure -> notify(SnehNotice.Failure(result.error))
            }
            isSaving = false
        }
    }

    private fun upload(slot: SnehPhotoSlot) {
        val uri = slot.image ?: return
        uploads[slot.key] = viewModelScope.launch {
            when (val result = photoUploader.upload(uri)) {
                is ApiResult.Success -> updatePhoto(slot.key) { it.copy(mediaId = result.data.id, status = SnehPhotoStatus.READY) }
                is ApiResult.Failure -> {
                    updatePhoto(slot.key) { it.copy(status = SnehPhotoStatus.FAILED) }
                    notify(SnehNotice.Failure(result.error))
                }
            }
            uploads.remove(slot.key)
        }
    }

    private fun replacePhoto(slot: SnehPhotoSlot) = updatePhoto(slot.key) { slot }

    private fun updatePhoto(key: String, transform: (SnehPhotoSlot) -> SnehPhotoSlot) {
        photos = photos.map { if (it.key == key) transform(it) else it }
    }

    private fun resetPhotos() {
        cancelUploads()
        photos = profile?.photos.orEmpty().map {
            SnehPhotoSlot(key = it.id, mediaId = it.id, image = it.url, status = SnehPhotoStatus.READY)
        }
    }

    private fun cancelUploads() {
        uploads.values.toList().forEach { it.cancel() }
        uploads.clear()
    }

    private fun onSaved(step: SnehEditStep) {
        onChanged()
        if (openStep == step) savedChannel.trySend(step)
    }

    private fun notify(notice: SnehNotice) {
        noticeChannel.trySend(notice)
    }

    private fun AppError.isMissingProfile(): Boolean =
        apiCode == SnehErrorCode.DATING_PROFILE_REQUIRED || apiCode == ApiErrorCode.NOT_FOUND
}

private fun DatingProfileDto.toAboutForm() = SnehAboutForm(
    gender = gender,
    lookingFor = lookingFor,
    bio = bio.orEmpty(),
    occupation = occupation.orEmpty(),
    education = education.orEmpty(),
    city = city.orEmpty(),
    interestIds = interests.map { it.id },
    showAge = showAge,
    showDistance = showDistance,
    showCity = showCity,
    showOccupation = showOccupation,
    showEducation = showEducation
)

private fun DatingPreferencesDto.toForm(keepGenders: Boolean) = SnehPreferencesForm(
    genders = if (keepGenders) genders else emptyList(),
    minAge = minAge,
    maxAge = maxAge,
    maxDistanceKm = maxDistanceKm
)
