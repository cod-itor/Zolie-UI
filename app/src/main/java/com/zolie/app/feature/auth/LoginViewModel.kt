package com.zolie.app.feature.auth

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zolie.app.core.auth.AccountLinkRules
import com.zolie.app.core.auth.AuthRepository
import com.zolie.app.core.auth.SessionManager
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import kotlinx.coroutines.launch

class LoginViewModel(
    private val authRepository: AuthRepository,
    private val sessionManager: SessionManager
) : ViewModel() {
    var password by mutableStateOf("")
        private set
    var isLoading by mutableStateOf(false)
        private set
    var isGoogleLoading by mutableStateOf(false)
        private set
    var error by mutableStateOf<AppError?>(null)
        private set

    fun updatePassword(value: String) {
        password = value
        error = null
    }

    fun clearPassword() {
        password = ""
    }

    fun clearError() {
        error = null
    }

    fun showError(value: AppError) {
        error = value
    }

    fun login(identifier: String) {
        if (isLoading || isGoogleLoading) return
        error = null
        isLoading = true
        val typedPassword = password
        viewModelScope.launch {
            val result = sessionManager.signIn { authRepository.loginWithIdentifier(identifier, typedPassword) }
            if (result is ApiResult.Failure) error = result.error
            isLoading = false
        }
    }

    fun signInWithGoogle(idToken: String) {
        if (isLoading || isGoogleLoading) return
        error = null
        isGoogleLoading = true
        viewModelScope.launch {
            val result = sessionManager.signIn { authRepository.signInWithGoogleIdToken(idToken) }
            if (result is ApiResult.Failure) {
                val link = AccountLinkRules.fromGoogleCollision(result.error, idToken)
                if (link != null) sessionManager.showAccountExists(link) else error = result.error
            }
            isGoogleLoading = false
        }
    }
}
