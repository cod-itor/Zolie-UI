package com.zolie.app.feature.auth

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zolie.app.core.auth.AuthRepository
import com.zolie.app.core.auth.AuthValidator
import com.zolie.app.core.auth.SessionManager
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.ui.ResendCountdown
import kotlinx.coroutines.launch

class EmailCodeLoginViewModel(
    private val authRepository: AuthRepository,
    private val sessionManager: SessionManager
) : ViewModel() {
    val countdown = ResendCountdown(viewModelScope)
    private var lastRequestedIdentifier: String? = null

    fun sendBlockedSeconds(identifier: String): Int =
        if (lastRequestedIdentifier == normalizeTypedIdentifier(identifier)) countdown.seconds else 0

    var sentIdentifier by mutableStateOf<String?>(null)
        private set
    var displayEmail by mutableStateOf<String?>(null)
        private set
    var expiresMinutes by mutableIntStateOf(DEFAULT_CODE_EXPIRY_MINUTES)
        private set
    var code by mutableStateOf("")
        private set
    var isSending by mutableStateOf(false)
        private set
    var isVerifying by mutableStateOf(false)
        private set
    var identifierError by mutableStateOf<AppError?>(null)
        private set
    var codeError by mutableStateOf<AppError?>(null)
        private set

    val waitingForCode: Boolean get() = sentIdentifier != null

    fun onIdentifierEdited() {
        if (sentIdentifier != null) {
            sentIdentifier = null
            displayEmail = null
            code = ""
            codeError = null
        }
        identifierError = null
    }

    fun updateCode(value: String) {
        code = value
        codeError = null
    }

    fun sendCode(identifier: String) {
        if (isSending || isVerifying) return
        val requested = normalizeTypedIdentifier(identifier)
        identifierError = null
        codeError = null
        isSending = true
        viewModelScope.launch {
            when (val result = authRepository.requestLoginCode(identifier)) {
                is ApiResult.Success -> {
                    val ticket = result.data
                    sentIdentifier = ticket.identifier
                    displayEmail = ticket.displayEmail
                    expiresMinutes = ticket.expiresInMinutes()
                    lastRequestedIdentifier = requested
                    countdown.start(ticket.resendAfterSeconds)
                    code = ""
                }
                is ApiResult.Failure -> {
                    result.error.resendWaitSeconds()?.let {
                        lastRequestedIdentifier = requested
                        countdown.start(it)
                    }
                    if (sentIdentifier == null) identifierError = result.error else codeError = result.error
                }
            }
            isSending = false
        }
    }

    fun verify() {
        val identifier = sentIdentifier ?: return
        if (isVerifying || code.length != AuthValidator.EMAIL_CODE_LENGTH) return
        codeError = null
        isVerifying = true
        val typedCode = code
        viewModelScope.launch {
            val result = sessionManager.signIn { authRepository.loginWithEmailCode(identifier, typedCode) }
            if (result is ApiResult.Failure) {
                codeError = result.error
                if (result.error.isCodeError()) code = ""
            }
            isVerifying = false
        }
    }
}
