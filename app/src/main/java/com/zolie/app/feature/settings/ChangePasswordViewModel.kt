package com.zolie.app.feature.settings

import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zolie.app.R
import com.zolie.app.core.auth.AuthValidator
import com.zolie.app.core.auth.SessionManager
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import kotlinx.coroutines.launch

class ChangePasswordViewModel(
    private val sessionManager: SessionManager
) : ViewModel() {
    var currentPassword by mutableStateOf("")
        private set
    var newPassword by mutableStateOf("")
        private set
    var confirmPassword by mutableStateOf("")
        private set
    var revokeOthers by mutableStateOf(true)
        private set
    var isSaving by mutableStateOf(false)
        private set
    var error by mutableStateOf<AppError?>(null)
        private set

    @get:StringRes
    var savedMessageResId by mutableStateOf<Int?>(null)
        private set

    val canSubmit: Boolean
        get() = currentPassword.isNotEmpty() &&
            newPassword.length >= AuthValidator.MIN_PASSWORD_LENGTH &&
            newPassword == confirmPassword

    fun updateCurrentPassword(value: String) {
        currentPassword = value
        error = null
    }

    fun updateNewPassword(value: String) {
        newPassword = value
        error = null
    }

    fun updateConfirmPassword(value: String) {
        confirmPassword = value
        error = null
    }

    fun toggleRevokeOthers() {
        if (!isSaving) revokeOthers = !revokeOthers
    }

    fun submit() {
        if (isSaving) return
        if (newPassword != confirmPassword) {
            error = AppError.Auth("Passwords do not match.", messageResId = R.string.new_password_mismatch)
            return
        }
        error = null
        isSaving = true
        val current = currentPassword.takeIf { it.isNotEmpty() }
        val updated = newPassword
        val revoke = revokeOthers
        viewModelScope.launch {
            when (val result = sessionManager.changePassword(current, updated, revoke)) {
                is ApiResult.Success -> {
                    savedMessageResId = if (result.data.otherSessionsRevoked) {
                        R.string.new_password_saved
                    } else {
                        R.string.new_password_saved_revoke_failed
                    }
                }
                is ApiResult.Failure -> error = result.error
            }
            isSaving = false
        }
    }
}
