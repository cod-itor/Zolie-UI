package com.zolie.app.core.auth

import android.app.Activity
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.TokenProvider

enum class DeletionConfirmationKind {
    PASSWORD,
    GOOGLE,
    USERNAME
}

data class FirebaseAuthAccount(
    val uid: String,
    val email: String?,
    val phoneNumber: String?,
    val displayName: String?,
    val isEmailVerified: Boolean,
    val hasPasswordProvider: Boolean,
    val hasGoogleProvider: Boolean,
    val hasPhoneProvider: Boolean
) {
    val needsEmailVerification: Boolean
        get() = !isEmailVerified && !email.isNullOrBlank() && !AuthValidator.isInternalEmail(email)

    val deletionConfirmationKind: DeletionConfirmationKind
        get() = when {
            hasPasswordProvider -> DeletionConfirmationKind.PASSWORD
            hasGoogleProvider -> DeletionConfirmationKind.GOOGLE
            else -> DeletionConfirmationKind.USERNAME
        }
}

sealed interface PhoneOtpEvent {
    data class CodeSent(val verificationId: String, val phoneNumber: String) : PhoneOtpEvent
    data class AutoSignedIn(val account: FirebaseAuthAccount) : PhoneOtpEvent
    data class Failed(val error: AppError) : PhoneOtpEvent
}

interface AuthGateway : TokenProvider {
    fun currentAccount(): FirebaseAuthAccount?
    override fun hasSignedInUser(): Boolean = currentAccount() != null
    suspend fun reloadCurrentAccount(): ApiResult<FirebaseAuthAccount?>
    suspend fun signUpWithEmail(email: String, password: String): ApiResult<FirebaseAuthAccount>
    suspend fun signInWithGoogleIdToken(idToken: String): ApiResult<FirebaseAuthAccount>
    suspend fun signInWithCustomToken(customToken: String): ApiResult<FirebaseAuthAccount>
    fun sendPhoneOtp(
        activity: Activity,
        phoneE164: String,
        forceResend: Boolean = false,
        onEvent: (PhoneOtpEvent) -> Unit
    )
    suspend fun verifyPhoneOtp(verificationId: String, code: String): ApiResult<FirebaseAuthAccount>
    suspend fun reauthenticateWithPassword(password: String): ApiResult<Unit>
    suspend fun reauthenticateWithGoogle(idToken: String): ApiResult<Unit>
    suspend fun updatePassword(currentPassword: String?, newPassword: String): ApiResult<Unit>
    fun setSignedOutListener(listener: (() -> Unit)?) {}
    fun signOut()
}
