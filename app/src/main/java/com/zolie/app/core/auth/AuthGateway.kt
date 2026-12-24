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

/** Firebase refused a sign-in because another account already uses this email. */
class AccountExistsException(val email: String?) : Exception("An account with this email already exists.")

/** Ways to sign in that can be connected to one account. */
enum class SignInMethod(val providerId: String) {
    PASSWORD("password"),
    GOOGLE("google.com"),
    PHONE("phone");

    companion object {
        fun fromProviderId(id: String): SignInMethod? = entries.firstOrNull { it.providerId == id }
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

    /** Adds Google to the signed-in account. */
    suspend fun linkGoogle(idToken: String): ApiResult<FirebaseAuthAccount> = unsupported()

    /** Adds email and password to the signed-in account, using its email. */
    suspend fun linkPassword(password: String): ApiResult<FirebaseAuthAccount> = unsupported()

    suspend fun unlink(method: SignInMethod): ApiResult<FirebaseAuthAccount> = unsupported()

    /** Deletes the signed-in Firebase user. Only for a user created a moment ago by mistake. */
    suspend fun deleteCurrentUser(): ApiResult<Unit> = unsupported()
}

private fun <T> unsupported(): ApiResult<T> =
    ApiResult.Failure(AppError.Auth("This isn't available.", messageResId = com.zolie.app.R.string.error_auth_failed))
