package com.zolie.app.feature.auth

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zolie.app.R
import com.zolie.app.core.auth.AuthRepository
import com.zolie.app.core.auth.AuthValidator
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.ui.ResendCountdown
import kotlinx.coroutines.launch

enum class ForgotStep {
    IDENTIFIER,
    CODE,
    NEW_PASSWORD,
    DONE
}

class ForgotPasswordViewModel(
    private val authRepository: AuthRepository
) : ViewModel() {
    val countdown = ResendCountdown(viewModelScope)

    var step by mutableStateOf(ForgotStep.IDENTIFIER)
        private set
    var sentIdentifier by mutableStateOf<String?>(null)
        private set
    var displayEmail by mutableStateOf<String?>(null)
        private set
    var expiresMinutes by mutableIntStateOf(DEFAULT_CODE_EXPIRY_MINUTES)
        private set
    var code by mutableStateOf("")
        private set
    var newPassword by mutableStateOf("")
        private set
    var confirmPassword by mutableStateOf("")
        private set
    var isSending by mutableStateOf(false)
        private set
    var isResetting by mutableStateOf(false)
        private set
    var identifierError by mutableStateOf<AppError?>(null)
        private set
    var codeError by mutableStateOf<AppError?>(null)
        private set
    var formError by mutableStateOf<AppError?>(null)
        private set

    val canContinueCode: Boolean
        get() = code.length == AuthValidator.EMAIL_CODE_LENGTH

    val canReset: Boolean
        get() = code.length == AuthValidator.EMAIL_CODE_LENGTH &&
            newPassword.length >= AuthValidator.MIN_PASSWORD_LENGTH &&
            newPassword == confirmPassword

    fun clearIdentifierError() {
        identifierError = null
    }

    fun updateCode(value: String) {
        code = value
        codeError = null
    }

    fun continueToNewPassword() {
        if (isSending || isResetting) return
        if (code.length != AuthValidator.EMAIL_CODE_LENGTH) {
            codeError = AppError.Auth("Enter the 6-digit code.", messageResId = R.string.error_auth_enter_otp)
            return
        }
        codeError = null
        formError = null
        step = ForgotStep.NEW_PASSWORD
    }

    fun backToCode() {
        if (isResetting) return
        formError = null
        step = ForgotStep.CODE
    }

    fun updateNewPassword(value: String) {
        newPassword = value
        formError = null
    }

    fun updateConfirmPassword(value: String) {
        confirmPassword = value
        formError = null
    }

    fun backToIdentifier() {
        if (isResetting) return
        step = ForgotStep.IDENTIFIER
        code = ""
        codeError = null
        formError = null
    }

    fun sendCode(identifier: String) {
        if (isSending || isResetting) return
        identifierError = null
        codeError = null
        isSending = true
        viewModelScope.launch {
            when (val result = authRepository.requestPasswordResetCode(identifier)) {
                is ApiResult.Success -> {
                    val ticket = result.data
                    sentIdentifier = ticket.identifier
                    displayEmail = ticket.displayEmail
                    expiresMinutes = ticket.expiresInMinutes()
                    countdown.start(ticket.resendAfterSeconds)
                    code = ""
                    formError = null
                    step = ForgotStep.CODE
                }
                is ApiResult.Failure -> {
                    result.error.resendWaitSeconds()?.let { countdown.start(it) }
                    if (step == ForgotStep.CODE) codeError = result.error else identifierError = result.error
                }
            }
            isSending = false
        }
    }

    fun resend() {
        sentIdentifier?.let(::sendCode)
    }

    fun resetPassword() {
        val identifier = sentIdentifier ?: return
        if (isResetting || isSending) return
        if (newPassword != confirmPassword) {
            formError = AppError.Auth("Passwords do not match.", messageResId = R.string.new_password_mismatch)
            return
        }
        codeError = null
        formError = null
        isResetting = true
        val typedCode = code
        val typedPassword = newPassword
        viewModelScope.launch {
            when (val result = authRepository.resetPasswordWithCode(identifier, typedCode, typedPassword)) {
                is ApiResult.Success -> {
                    newPassword = ""
                    confirmPassword = ""
                    code = ""
                    step = ForgotStep.DONE
                }
                is ApiResult.Failure -> {
                    if (result.error.isCodeError()) {
                        codeError = result.error
                        code = ""
                        step = ForgotStep.CODE
                    } else {
                        formError = result.error
                    }
                }
            }
            isResetting = false
        }
    }
}