package com.zolie.app.core.auth

import android.app.Activity
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.TokenProvider

data class FirebaseAuthAccount(
    val uid: String,
    val email: String?,
    val phoneNumber: String?,
    val displayName: String?,
    val isEmailVerified: Boolean,
    val hasPasswordProvider: Boolean,
    val hasGoogleProvider: Boolean,
    val hasPhoneProvider: Boolean
)

sealed interface PhoneOtpEvent {
    data class CodeSent(val verificationId: String, val phoneNumber: String) : PhoneOtpEvent
    data class AutoSignedIn(val account: FirebaseAuthAccount) : PhoneOtpEvent
    data class Failed(val error: AppError) : PhoneOtpEvent
}

interface AuthGateway : TokenProvider {
    fun currentAccount(): FirebaseAuthAccount?
    suspend fun reloadCurrentAccount(): ApiResult<FirebaseAuthAccount?>
    suspend fun signInWithEmail(email: String, password: String): ApiResult<FirebaseAuthAccount>
    suspend fun signUpWithEmail(email: String, password: String): ApiResult<FirebaseAuthAccount>
    suspend fun signInWithGoogleIdToken(idToken: String): ApiResult<FirebaseAuthAccount>
    fun sendPhoneOtp(
        activity: Activity,
        phoneE164: String,
        forceResend: Boolean = false,
        onEvent: (PhoneOtpEvent) -> Unit
    )
    suspend fun verifyPhoneOtp(verificationId: String, code: String): ApiResult<FirebaseAuthAccount>
    suspend fun sendPasswordResetEmail(email: String): ApiResult<Unit>
    suspend fun sendEmailVerification(): ApiResult<Unit>
    suspend fun reauthenticateWithPassword(password: String): ApiResult<Unit>
    suspend fun updatePassword(currentPassword: String?, newPassword: String): ApiResult<Unit>
    fun signOut()
}