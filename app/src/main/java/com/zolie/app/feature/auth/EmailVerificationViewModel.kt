package com.zolie.app.feature.auth

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zolie.app.core.auth.AuthRepository
import com.zolie.app.core.auth.AuthValidator
import com.zolie.app.core.auth.EmailVerificationStart
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.ui.ResendCountdown
import kotlinx.coroutines.launch

class EmailVerificationViewModel(
    private val authRepository: AuthRepository
) : ViewModel() {
    val countdown = ResendCountdown(viewModelScope)

    var codeSent by mutableStateOf(false)
        private set
    var sentEmail by mutableStateOf(authRepository.currentAccount()?.email.orEmpty())
        private set
    var code by mutableStateOf("")
        private set
    var isSending by mutableStateOf(false)
        private set
    var isVerifying by mutableStateOf(false)
        private set
    var error by mutableStateOf<AppError?>(null)
        private set
    var verified by mutableStateOf(false)
        private set

    init {
        sendCode()
    }

    fun updateCode(value: String) {
        code = value
        error = null
    }

    fun sendCode() {
        if (isSending || isVerifying || verified) return
        error = null
        isSending = true
        viewModelScope.launch {
            when (val result = authRepository.startEmailVerification()) {
                is ApiResult.Success -> when (val start = result.data) {
                    is EmailVerificationStart.CodeSent -> {
                        codeSent = true
                        sentEmail = start.ticket.identifier
                        countdown.start(start.ticket.resendAfterSeconds)
                        code = ""
                    }
                    EmailVerificationStart.AlreadyVerified -> verified = true
                }
                is ApiResult.Failure -> {
                    val waitSeconds = result.error.resendWaitSeconds()
                    if (waitSeconds != null) {
                        countdown.start(waitSeconds)
                        codeSent = true
                    } else {
                        error = result.error
                    }
                }
            }
            isSending = false
        }
    }

    fun verify() {
        if (isVerifying || isSending || code.length != AuthValidator.EMAIL_CODE_LENGTH) return
        error = null
        isVerifying = true
        val typedCode = code
        viewModelScope.launch {
            when (val result = authRepository.confirmEmailVerification(typedCode)) {
                is ApiResult.Success -> verified = true
                is ApiResult.Failure -> {
                    error = result.error
                    if (result.error.isCodeError()) code = ""
                }
            }
            isVerifying = false
        }
    }
}
