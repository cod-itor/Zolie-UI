package com.zolie.app.feature.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zolie.app.core.auth.AuthRepository
import com.zolie.app.core.auth.DeletionConfirmation
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import kotlinx.coroutines.launch

class DeleteAccountViewModel(
    private val authRepository: AuthRepository
) : ViewModel() {
    var password by mutableStateOf("")
        private set
    var typedUsername by mutableStateOf("")
        private set
    var isSubmitting by mutableStateOf(false)
        private set
    var error by mutableStateOf<AppError?>(null)
        private set
    var scheduled by mutableStateOf(false)
        private set

    fun updatePassword(value: String) {
        password = value
        error = null
    }

    fun updateTypedUsername(value: String) {
        typedUsername = value
        error = null
    }

    fun showError(value: AppError) {
        error = value
    }

    fun clearError() {
        error = null
    }

    fun requestDeletion(reason: String, confirmation: DeletionConfirmation) {
        if (isSubmitting) return
        error = null
        isSubmitting = true
        viewModelScope.launch {
            when (val result = authRepository.requestAccountDeletion(reason, confirmation)) {
                is ApiResult.Success -> scheduled = true
                is ApiResult.Failure -> error = result.error
            }
            isSubmitting = false
        }
    }
}
