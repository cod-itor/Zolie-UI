package com.zolie.app.feature.profile

import android.content.ContentResolver
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zolie.app.core.auth.SessionManager
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.dto.PlaceDto
import com.zolie.app.core.network.dto.UpdateProfileRequestDto
import com.zolie.app.core.network.dto.UpdateSettingsRequestDto
import kotlinx.coroutines.launch

data class EditProfileForm(
    val username: String,
    val displayName: String,
    val khmerName: String,
    val bio: String,
    val websiteUrl: String,
    val city: String,
    val isPrivate: Boolean,
    val favoritePlaceIds: List<String>,
    val avatarUri: Uri?,
    val coverUri: Uri?
)

class EditProfileViewModel(
    private val profileRepository: ProfileRepository,
    private val sessionManager: SessionManager
) : ViewModel() {
    var availablePlaces by mutableStateOf<List<PlaceDto>>(emptyList())
        private set
    var placesLoadFailed by mutableStateOf(false)
        private set
    var isSaving by mutableStateOf(false)
        private set
    var error by mutableStateOf<AppError?>(null)
        private set
    var saved by mutableStateOf(false)
        private set

    private var uploadedAvatar: Pair<Uri, String>? = null
    private var uploadedCover: Pair<Uri, String>? = null

    init {
        loadPlaces()
    }

    fun loadPlaces() {
        placesLoadFailed = false
        viewModelScope.launch {
            when (val result = profileRepository.listPopularPlaces()) {
                is ApiResult.Success -> availablePlaces = result.data
                is ApiResult.Failure -> placesLoadFailed = true
            }
        }
    }

    fun clearError() {
        error = null
    }

    fun save(contentResolver: ContentResolver, me: MeDto, form: EditProfileForm) {
        if (isSaving) return
        error = null
        isSaving = true
        viewModelScope.launch {
            val avatarMediaId = form.avatarUri?.let { uri ->
                uploadedAvatar?.takeIf { it.first == uri }?.second
                    ?: when (val upload = profileRepository.uploadProfileImage(contentResolver, uri, "avatar")) {
                        is ApiResult.Success -> upload.data.id.also { uploadedAvatar = uri to it }
                        is ApiResult.Failure -> {
                            error = upload.error
                            isSaving = false
                            return@launch
                        }
                    }
            }
            val coverMediaId = form.coverUri?.let { uri ->
                uploadedCover?.takeIf { it.first == uri }?.second
                    ?: when (val upload = profileRepository.uploadProfileImage(contentResolver, uri, "cover")) {
                        is ApiResult.Success -> upload.data.id.also { uploadedCover = uri to it }
                        is ApiResult.Failure -> {
                            error = upload.error
                            isSaving = false
                            return@launch
                        }
                    }
            }
            val request = UpdateProfileRequestDto(
                username = form.username.takeIf { it != me.username },
                displayName = form.displayName.trim(),
                khmerName = form.khmerName.trim(),
                bio = form.bio.trim(),
                websiteUrl = form.websiteUrl.trim(),
                city = form.city.trim(),
                avatarMediaId = avatarMediaId,
                coverMediaId = coverMediaId,
                favoritePlaceIds = form.favoritePlaceIds.takeIf { availablePlaces.isNotEmpty() }
            )
            when (val updated = profileRepository.updateProfile(request)) {
                is ApiResult.Success -> {
                    uploadedAvatar = null
                    uploadedCover = null
                    var latestMe = updated.data
                    if (form.isPrivate != me.settings.isPrivate) {
                        when (val settings = profileRepository.updateSettings(UpdateSettingsRequestDto(isPrivate = form.isPrivate))) {
                            is ApiResult.Success -> latestMe = latestMe.copy(settings = settings.data)
                            is ApiResult.Failure -> error = settings.error
                        }
                    }
                    sessionManager.updateCachedMe(latestMe)
                    if (error == null) saved = true
                }
                is ApiResult.Failure -> error = updated.error
            }
            isSaving = false
        }
    }
}
