package com.zolie.app.feature.auth

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zolie.app.core.auth.AuthRepository
import com.zolie.app.core.auth.BirthDate
import com.zolie.app.core.auth.SessionManager
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.MeDto
import kotlinx.coroutines.launch

class SignUpViewModel(
    private val authRepository: AuthRepository,
    private val sessionManager: SessionManager,
    private val isCompleteProfile: Boolean
) : ViewModel() {
    var password by mutableStateOf("")
        private set
    var confirmPassword by mutableStateOf("")
        private set
    var isSubmitting by mutableStateOf(false)
        private set
    var error by mutableStateOf<AppError?>(null)
        private set
    var hasUnsyncedFirebaseAccount by mutableStateOf(isCompleteProfile || authRepository.currentAccount() != null)
        private set
    var awaitingEmailVerification by mutableStateOf(false)
        private set
    var isFinishing by mutableStateOf(false)
        private set
    var finishError by mutableStateOf<AppError?>(null)
        private set

    private var syncedMe: MeDto? = null

    fun updatePassword(value: String) {
        password = value
        error = null
    }

    fun updateConfirmPassword(value: String) {
        confirmPassword = value
        error = null
    }

    fun clearError() {
        error = null
    }

    fun abandonUnsyncedAccount() {
        if (!isCompleteProfile && (hasUnsyncedFirebaseAccount || authRepository.currentAccount() != null)) {
            authRepository.signOutFirebase()
            hasUnsyncedFirebaseAccount = false
        }
    }

    fun submit(username: String, fullName: String, email: String, birthDate: BirthDate) {
        if (isSubmitting) return
        error = null
        isSubmitting = true
        val typedPassword = password
        viewModelScope.launch {
            if (authRepository.currentAccount() == null) {
                val created = authRepository.signUpWithEmail(email, typedPassword)
                if (created is ApiResult.Failure) {
                    error = created.error
                    isSubmitting = false
                    return@launch
                }
                hasUnsyncedFirebaseAccount = true
            }
            when (val synced = authRepository.syncProfile(
                username = username,
                displayName = fullName,
                birthDate = birthDate,
                termsAccepted = true
            )) {
                is ApiResult.Success -> {
                    if (authRepository.currentAccount()?.needsEmailVerification == true) {
                        syncedMe = synced.data
                        sessionManager.markInterestsPending(synced.data.id)
                        awaitingEmailVerification = true
                    } else {
                        sessionManager.onProfileSynced(synced.data, showInterests = true)
                    }
                }
                is ApiResult.Failure -> if (!sessionManager.onEmailAlreadyRegistered(synced.error)) error = synced.error
            }
            isSubmitting = false
        }
    }

    fun finishSignUp() {
        if (isFinishing) return
        isFinishing = true
        finishError = null
        viewModelScope.launch {
            val me = syncedMe ?: when (val fetched = authRepository.fetchMe()) {
                is ApiResult.Success -> fetched.data
                is ApiResult.Failure -> {
                    finishError = fetched.error
                    isFinishing = false
                    return@launch
                }
            }
            sessionManager.onProfileSynced(me, showInterests = true)
            isFinishing = false
        }
    }
}
