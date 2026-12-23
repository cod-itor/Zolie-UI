package com.zolie.app.feature.auth

import android.app.Activity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zolie.app.R
import com.zolie.app.core.auth.AuthRepository
import com.zolie.app.core.auth.PhoneOtpEvent
import com.zolie.app.core.auth.SessionManager
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.ui.ResendCountdown
import kotlinx.coroutines.launch

class PhoneLoginViewModel(
    private val authRepository: AuthRepository,
    private val sessionManager: SessionManager
) : ViewModel() {
    val countdown = ResendCountdown(viewModelScope)

    var verificationId by mutableStateOf<String?>(null)
        private set
    var sentPhoneE164 by mutableStateOf<String?>(null)
        private set
    var code by mutableStateOf("")
        private set
    var isSending by mutableStateOf(false)
        private set
    var isVerifying by mutableStateOf(false)
        private set
    var error by mutableStateOf<AppError?>(null)
        private set

    private var pendingPhoneE164: String? = null

    fun updateCode(value: String) {
        code = value
        error = null
    }

    fun clearError() {
        error = null
    }

    fun showError(value: AppError) {
        error = value
    }

    fun onPhoneEdited() {
        if (verificationId != null) {
            verificationId = null
            sentPhoneE164 = null
            code = ""
            countdown.reset()
        }
        error = null
    }

    fun sendCode(activity: Activity, phoneE164: String, forceResend: Boolean) {
        if (isSending) return
        error = null
        isSending = true
        pendingPhoneE164 = phoneE164
        authRepository.sendPhoneOtp(activity, phoneE164, forceResend, ::onOtpEvent)
    }

    fun reattach(activity: Activity) {
        val phone = pendingPhoneE164 ?: return
        if (isSending) {
            authRepository.sendPhoneOtp(activity, phone, forceResend = false, onEvent = ::onOtpEvent)
        }
    }

    fun verifyCode() {
        val id = verificationId ?: return
        if (isVerifying || code.length != 6) return
        error = null
        isVerifying = true
        val typedCode = code
        viewModelScope.launch {
            val result = sessionManager.signIn { authRepository.verifyPhoneOtp(id, typedCode) }
            if (result is ApiResult.Failure) {
                error = result.error
                if (result.error.messageResId in WRONG_CODE_MESSAGES) code = ""
            }
            isVerifying = false
        }
    }

    private fun onOtpEvent(event: PhoneOtpEvent) {
        when (event) {
            is PhoneOtpEvent.CodeSent -> {
                isSending = false
                pendingPhoneE164 = null
                verificationId = event.verificationId
                sentPhoneE164 = event.phoneNumber
                countdown.start(RESEND_SECONDS)
            }
            is PhoneOtpEvent.AutoSignedIn -> {
                isSending = false
                pendingPhoneE164 = null
                isVerifying = true
                val completion = sessionManager.launchSignIn { ApiResult.Success(event.account) }
                viewModelScope.launch {
                    val result = completion.await()
                    if (result is ApiResult.Failure) error = result.error
                    isVerifying = false
                }
            }
            is PhoneOtpEvent.Failed -> {
                isSending = false
                pendingPhoneE164 = null
                error = event.error
            }
        }
    }

    private companion object {
        const val RESEND_SECONDS = 60
        val WRONG_CODE_MESSAGES = setOf(R.string.error_auth_invalid_otp, R.string.error_auth_otp_expired)
    }
}
