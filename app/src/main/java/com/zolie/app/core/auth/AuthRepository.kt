package com.zolie.app.core.auth

import android.app.Activity
import com.zolie.app.R
import com.zolie.app.core.network.ApiErrorCode
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.api.AccountApi
import com.zolie.app.core.network.api.AuthApi
import com.zolie.app.core.network.api.InterestsApi
import com.zolie.app.core.network.dto.AvailabilityResponseDto
import com.zolie.app.core.network.dto.DeletionRequestDto
import com.zolie.app.core.network.dto.DeletionResponseDto
import com.zolie.app.core.network.dto.EmailCodeLoginRequestDto
import com.zolie.app.core.network.dto.EmailCodePurpose
import com.zolie.app.core.network.dto.EmailCodeRequestDto
import com.zolie.app.core.network.dto.EmailVerificationConfirmRequestDto
import com.zolie.app.core.network.dto.InterestDto
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.dto.PasswordLoginRequestDto
import com.zolie.app.core.network.dto.PasswordResetRequestDto
import com.zolie.app.core.network.dto.SettingsDto
import com.zolie.app.core.network.dto.SyncRequestDto
import com.zolie.app.core.network.dto.UpdateInterestsRequestDto
import com.zolie.app.core.network.dto.UpdateSettingsRequestDto
import com.zolie.app.core.network.safeApiCall
import com.zolie.app.core.network.safeEmptyApiCall
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json

data class LoginIdentifier(
    val value: String,
    val isEmail: Boolean
)

data class EmailCodeTicket(
    val identifier: String,
    val displayEmail: String?,
    val expiresInSeconds: Int,
    val resendAfterSeconds: Int
)

sealed interface EmailVerificationStart {
    data class CodeSent(val ticket: EmailCodeTicket) : EmailVerificationStart
    data object AlreadyVerified : EmailVerificationStart
}

data class ChangePasswordResult(
    val otherSessionsRevoked: Boolean,
    val needsLogin: Boolean = false
)

sealed interface DeletionConfirmation {
    data class Password(val password: String) : DeletionConfirmation
    data class Google(val idToken: String) : DeletionConfirmation
    data class Username(val typed: String, val expected: String) : DeletionConfirmation
}

class AuthRepository(
    private val authGateway: AuthGateway,
    private val authApi: AuthApi,
    private val accountApi: AccountApi,
    private val interestsApi: InterestsApi,
    private val json: Json
) {
    fun currentAccount(): FirebaseAuthAccount? = authGateway.currentAccount()

    suspend fun reloadAccount(): ApiResult<FirebaseAuthAccount?> = authGateway.reloadCurrentAccount()

    suspend fun fetchMe(): ApiResult<MeDto> = safeApiCall(json) { accountApi.getMe() }

    suspend fun checkUsernameAvailability(rawUsername: String): ApiResult<AvailabilityResponseDto> {
        val normalized = AuthValidator.normalizeUsername(rawUsername)
        if (!AuthValidator.isValidUsername(normalized)) {
            return ApiResult.Success(AvailabilityResponseDto(normalized, available = false))
        }
        return safeApiCall(json) { authApi.checkUsername(normalized) }
    }

    fun parseIdentifier(rawIdentifier: String): ApiResult<LoginIdentifier> {
        val trimmed = rawIdentifier.trim()
        if (trimmed.isEmpty()) {
            return ApiResult.Failure(
                AppError.Auth("Please enter your email or username.", messageResId = R.string.error_auth_enter_identifier)
            )
        }
        val looksLikeEmail = !trimmed.startsWith("@") && trimmed.contains("@")
        if (looksLikeEmail) {
            return if (AuthValidator.isValidEmail(trimmed)) {
                ApiResult.Success(LoginIdentifier(trimmed.lowercase(Locale.US), isEmail = true))
            } else {
                ApiResult.Failure(
                    AppError.Auth("Please enter a valid email address.", messageResId = R.string.error_auth_invalid_email)
                )
            }
        }
        val normalized = AuthValidator.normalizeUsername(trimmed)
        if (!AuthValidator.isValidUsername(normalized)) {
            return ApiResult.Failure(
                AppError.Auth("Please enter a valid email or username.", messageResId = R.string.error_auth_invalid_identifier)
            )
        }
        return ApiResult.Success(LoginIdentifier(normalized, isEmail = false))
    }

    suspend fun loginWithIdentifier(
        rawIdentifier: String,
        password: String
    ): ApiResult<FirebaseAuthAccount> {
        if (password.isEmpty()) {
            return ApiResult.Failure(
                AppError.Auth("Please enter your password.", messageResId = R.string.error_auth_enter_password)
            )
        }
        val identifier = when (val parsed = parseIdentifier(rawIdentifier)) {
            is ApiResult.Success -> parsed.data
            is ApiResult.Failure -> return parsed
        }
        return signInWithPassword(identifier.value, password)
    }

    private suspend fun signInWithPassword(identifier: String, password: String): ApiResult<FirebaseAuthAccount> {
        val tokenResult = safeApiCall(json) {
            authApi.loginWithPassword(PasswordLoginRequestDto(identifier = identifier, password = password))
        }
        return when (tokenResult) {
            is ApiResult.Success -> authGateway.signInWithCustomToken(tokenResult.data.customToken)
            is ApiResult.Failure -> tokenResult
        }
    }

    suspend fun signUpWithEmail(
        email: String,
        password: String
    ): ApiResult<FirebaseAuthAccount> {
        if (!AuthValidator.isValidEmail(email)) {
            return ApiResult.Failure(
                AppError.Auth("Please enter a valid email address.", messageResId = R.string.error_auth_invalid_email)
            )
        }
        if (!AuthValidator.isValidPassword(password)) {
            return ApiResult.Failure(
                AppError.Auth(
                    "Password must be at least ${AuthValidator.MIN_PASSWORD_LENGTH} characters.",
                    messageResId = R.string.error_auth_password_short
                )
            )
        }
        return authGateway.signUpWithEmail(email.trim(), password)
    }

    /** The Google token of the last Google sign-in, kept so it can be connected to an existing account. */
    var lastGoogleIdToken: String? = null
        private set

    suspend fun signInWithGoogleIdToken(idToken: String): ApiResult<FirebaseAuthAccount> {
        lastGoogleIdToken = idToken
        return authGateway.signInWithGoogleIdToken(idToken)
    }

    suspend fun linkGoogle(idToken: String): ApiResult<FirebaseAuthAccount> = authGateway.linkGoogle(idToken)

    suspend fun linkPassword(password: String): ApiResult<FirebaseAuthAccount> {
        if (password.length < AuthValidator.MIN_PASSWORD_LENGTH) {
            return ApiResult.Failure(
                AppError.Auth("Password is too weak. Use at least 8 characters.", messageResId = R.string.error_auth_password_weak)
            )
        }
        return authGateway.linkPassword(password)
    }

    suspend fun unlink(method: SignInMethod): ApiResult<FirebaseAuthAccount> = authGateway.unlink(method)

    suspend fun deleteCurrentUser(): ApiResult<Unit> = authGateway.deleteCurrentUser()

    fun forgetGoogleIdToken() {
        lastGoogleIdToken = null
    }

    fun sendPhoneOtp(
        activity: Activity,
        phoneE164: String,
        forceResend: Boolean = false,
        onEvent: (PhoneOtpEvent) -> Unit
    ) {
        authGateway.sendPhoneOtp(activity, phoneE164, forceResend, onEvent)
    }

    suspend fun verifyPhoneOtp(verificationId: String, code: String): ApiResult<FirebaseAuthAccount> {
        val cleaned = AuthValidator.asciiDigits(code)
        if (cleaned.length != 6) {
            return ApiResult.Failure(
                AppError.Auth("Enter the 6-digit verification code.", messageResId = R.string.error_auth_enter_otp)
            )
        }
        return authGateway.verifyPhoneOtp(verificationId, cleaned)
    }

    fun validateProfileSync(
        username: String,
        displayName: String,
        birthDate: BirthDate,
        termsAccepted: Boolean
    ): AppError.Auth? {
        val normalizedUsername = AuthValidator.normalizeUsername(username)
        val trimmedName = displayName.trim()
        return when {
            !AuthValidator.isValidUsername(normalizedUsername) ->
                AppError.Auth(
                    "Username must be 3–30 letters, numbers, dots or underscores.",
                    messageResId = R.string.signup_username_invalid
                )
            !AuthValidator.isValidDisplayName(trimmedName) ->
                AppError.Auth(
                    "Display name must be 1–50 characters.",
                    messageResId = R.string.error_auth_display_name_length
                )
            !AuthValidator.isAtLeastMinimumAge(birthDate) ->
                AppError.Auth(
                    "You must be at least ${AuthValidator.MIN_AGE} years old to join Zolie.",
                    messageResId = R.string.signup_error_under_13
                )
            !termsAccepted ->
                AppError.Auth(
                    "You must accept the Terms and Privacy Policy.",
                    messageResId = R.string.error_auth_terms_required
                )
            else -> null
        }
    }

    suspend fun syncProfile(
        username: String,
        displayName: String,
        birthDate: BirthDate,
        termsAccepted: Boolean
    ): ApiResult<MeDto> {
        val validationError = validateProfileSync(username, displayName, birthDate, termsAccepted)
        if (validationError != null) {
            return ApiResult.Failure(validationError)
        }
        val request = SyncRequestDto(
            username = AuthValidator.normalizeUsername(username),
            displayName = displayName.trim(),
            dateOfBirth = birthDate.toIsoString(),
            termsAccepted = true
        )
        return safeApiCall(json) { accountApi.sync(request) }
    }

    suspend fun updateLocaleSetting(localeTag: String): ApiResult<SettingsDto> =
        safeApiCall(json) { accountApi.updateSettings(UpdateSettingsRequestDto(locale = localeTag)) }

    suspend fun requestLoginCode(rawIdentifier: String): ApiResult<EmailCodeTicket> =
        requestEmailCode(rawIdentifier, EmailCodePurpose.LOGIN)

    suspend fun requestPasswordResetCode(rawIdentifier: String): ApiResult<EmailCodeTicket> =
        requestEmailCode(rawIdentifier, EmailCodePurpose.RESET_PASSWORD)

    suspend fun loginWithEmailCode(identifier: String, rawCode: String): ApiResult<FirebaseAuthAccount> {
        val code = AuthValidator.normalizeEmailCode(rawCode) ?: return enterCodeFailure()
        val tokenResult = safeApiCall(json) {
            authApi.loginWithEmailCode(EmailCodeLoginRequestDto(identifier = identifier.trim(), code = code))
        }
        return when (tokenResult) {
            is ApiResult.Success -> authGateway.signInWithCustomToken(tokenResult.data.customToken)
            is ApiResult.Failure -> tokenResult
        }
    }

    suspend fun checkPasswordResetCode(identifier: String, rawCode: String): ApiResult<Unit> {
        val code = AuthValidator.normalizeEmailCode(rawCode) ?: return enterCodeFailure()
        return safeEmptyApiCall(json) {
            authApi.checkPasswordResetCode(EmailCodeLoginRequestDto(identifier = identifier.trim(), code = code))
        }
    }

    suspend fun resetPasswordWithCode(
        identifier: String,
        rawCode: String,
        newPassword: String
    ): ApiResult<Unit> {
        val code = AuthValidator.normalizeEmailCode(rawCode) ?: return enterCodeFailure()
        if (!AuthValidator.isValidPassword(newPassword)) {
            return ApiResult.Failure(
                AppError.Auth(
                    "Password must be at least ${AuthValidator.MIN_PASSWORD_LENGTH} characters.",
                    messageResId = R.string.error_auth_password_short
                )
            )
        }
        return safeEmptyApiCall(json) {
            authApi.resetPassword(
                PasswordResetRequestDto(identifier = identifier.trim(), code = code, newPassword = newPassword)
            )
        }
    }

    suspend fun startEmailVerification(): ApiResult<EmailVerificationStart> {
        val account = authGateway.currentAccount()
            ?: return ApiResult.Failure(
                AppError.Auth(
                    "Could not verify your session with Zolie. Please try logging in again.",
                    messageResId = R.string.error_auth_session_rejected
                )
            )
        if (account.isEmailVerified) return ApiResult.Success(EmailVerificationStart.AlreadyVerified)
        val email = account.email?.trim()?.takeIf { it.isNotEmpty() && !AuthValidator.isInternalEmail(it) }
            ?: return ApiResult.Failure(
                AppError.Auth(
                    "This account has no email address to verify.",
                    messageResId = R.string.error_email_verify_no_email
                )
            )
        return when (val sent = safeApiCall(json) { accountApi.requestEmailVerification() }) {
            is ApiResult.Success -> ApiResult.Success(
                EmailVerificationStart.CodeSent(
                    EmailCodeTicket(
                        identifier = email,
                        displayEmail = email,
                        expiresInSeconds = sent.data.expiresInSeconds,
                        resendAfterSeconds = sent.data.resendAfterSeconds
                    )
                )
            )
            is ApiResult.Failure -> {
                val error = sent.error
                if (error is AppError.Api && error.code == ApiErrorCode.RULE_VIOLATION) {
                    val reloaded = (authGateway.reloadCurrentAccount() as? ApiResult.Success)?.data
                    if (reloaded?.isEmailVerified == true) {
                        ApiResult.Success(EmailVerificationStart.AlreadyVerified)
                    } else {
                        ApiResult.Failure(
                            AppError.Auth(
                                "This email can't be verified with a code right now.",
                                messageResId = R.string.error_email_verify_unavailable
                            )
                        )
                    }
                } else {
                    sent
                }
            }
        }
    }

    suspend fun confirmEmailVerification(rawCode: String): ApiResult<FirebaseAuthAccount?> {
        val code = AuthValidator.normalizeEmailCode(rawCode) ?: return enterCodeFailure()
        val confirmed = safeEmptyApiCall(json) {
            accountApi.confirmEmailVerification(EmailVerificationConfirmRequestDto(code))
        }
        if (confirmed is ApiResult.Failure) return confirmed
        val reloaded = authGateway.reloadCurrentAccount()
        refreshTokenQuietly()
        val account = when (reloaded) {
            is ApiResult.Success -> reloaded.data ?: authGateway.currentAccount()
            is ApiResult.Failure -> authGateway.currentAccount()
        }
        return ApiResult.Success(account)
    }

    private suspend fun requestEmailCode(rawIdentifier: String, purpose: String): ApiResult<EmailCodeTicket> {
        val identifier = when (val parsed = parseIdentifier(rawIdentifier)) {
            is ApiResult.Success -> parsed.data
            is ApiResult.Failure -> return parsed
        }
        if (identifier.isEmail && AuthValidator.isInternalEmail(identifier.value)) {
            return ApiResult.Failure(
                AppError.Auth(
                    "This account has no email address. Log in with your phone number instead.",
                    messageResId = R.string.error_email_code_no_email
                )
            )
        }
        val sent = safeApiCall(json) {
            authApi.requestEmailCode(EmailCodeRequestDto(identifier = identifier.value, purpose = purpose))
        }
        return when (sent) {
            is ApiResult.Success -> ApiResult.Success(
                EmailCodeTicket(
                    identifier = identifier.value,
                    displayEmail = identifier.value.takeIf { identifier.isEmail },
                    expiresInSeconds = sent.data.expiresInSeconds,
                    resendAfterSeconds = sent.data.resendAfterSeconds
                )
            )
            is ApiResult.Failure -> sent
        }
    }

    private suspend fun refreshTokenQuietly() {
        try {
            authGateway.getIdToken(forceRefresh = true)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    private fun enterCodeFailure(): ApiResult.Failure = ApiResult.Failure(
        AppError.Auth("Enter the 6-digit verification code.", messageResId = R.string.error_auth_enter_otp)
    )

    suspend fun changePassword(
        currentPassword: String?,
        newPassword: String,
        revokeOtherDevices: Boolean
    ): ApiResult<ChangePasswordResult> {
        if (!AuthValidator.isValidPassword(newPassword)) {
            return ApiResult.Failure(
                AppError.Auth(
                    "Password must be at least ${AuthValidator.MIN_PASSWORD_LENGTH} characters.",
                    messageResId = R.string.error_auth_password_short
                )
            )
        }
        val email = authGateway.currentAccount()?.email?.trim()?.takeIf { it.isNotEmpty() }
        val updateResult = authGateway.updatePassword(currentPassword, newPassword)
        if (updateResult is ApiResult.Failure) return updateResult
        if (!revokeOtherDevices) {
            return ApiResult.Success(ChangePasswordResult(otherSessionsRevoked = true))
        }
        if (safeEmptyApiCall(json) { accountApi.revokeOtherSessions() } is ApiResult.Failure) {
            return ApiResult.Success(ChangePasswordResult(otherSessionsRevoked = false))
        }
        if (email == null) {
            return ApiResult.Success(ChangePasswordResult(otherSessionsRevoked = true, needsLogin = true))
        }
        delay(REVOKE_SETTLE_MS)
        val signedIn = signInWithPassword(email.lowercase(Locale.US), newPassword)
        return ApiResult.Success(
            ChangePasswordResult(otherSessionsRevoked = true, needsLogin = signedIn is ApiResult.Failure)
        )
    }

    suspend fun requestAccountDeletion(
        reason: String?,
        confirmation: DeletionConfirmation
    ): ApiResult<DeletionResponseDto> {
        val account = authGateway.currentAccount()
            ?: return ApiResult.Failure(
                AppError.Auth(
                    "Could not verify your session with Zolie. Please try logging in again.",
                    messageResId = R.string.error_auth_session_rejected
                )
            )
        val confirmed: ApiResult<Unit> = when (account.deletionConfirmationKind) {
            DeletionConfirmationKind.PASSWORD -> {
                val password = (confirmation as? DeletionConfirmation.Password)?.password
                if (password.isNullOrEmpty()) {
                    ApiResult.Failure(
                        AppError.Auth("Enter your password to confirm.", messageResId = R.string.error_auth_confirm_password)
                    )
                } else {
                    authGateway.reauthenticateWithPassword(password)
                }
            }
            DeletionConfirmationKind.GOOGLE -> {
                val idToken = (confirmation as? DeletionConfirmation.Google)?.idToken
                if (idToken.isNullOrBlank()) {
                    ApiResult.Failure(
                        AppError.Auth(
                            "Confirm with your Google account to continue.",
                            messageResId = R.string.error_delete_google_required
                        )
                    )
                } else {
                    authGateway.reauthenticateWithGoogle(idToken)
                }
            }
            DeletionConfirmationKind.USERNAME -> {
                val typed = confirmation as? DeletionConfirmation.Username
                val matches = typed != null &&
                    typed.typed.isNotBlank() &&
                    AuthValidator.normalizeUsername(typed.typed) == AuthValidator.normalizeUsername(typed.expected)
                if (matches) {
                    ApiResult.Success(Unit)
                } else {
                    ApiResult.Failure(
                        AppError.Auth(
                            "That username doesn't match your account.",
                            messageResId = R.string.error_delete_username_mismatch
                        )
                    )
                }
            }
        }
        if (confirmed is ApiResult.Failure) return confirmed
        return safeApiCall(json) {
            accountApi.requestDeletion(DeletionRequestDto(reason?.takeIf { it.isNotBlank() }))
        }
    }

    suspend fun cancelAccountDeletion(): ApiResult<Unit> =
        safeEmptyApiCall(json) { accountApi.cancelDeletion() }

    suspend fun listAllInterests(): ApiResult<List<InterestDto>> =
        safeApiCall(json) { interestsApi.listAll() }

    suspend fun saveMyInterests(interestIds: List<Int>): ApiResult<List<InterestDto>> {
        if (interestIds.size < 3) {
            return ApiResult.Failure(
                AppError.Auth("Pick at least 3 interests.", messageResId = R.string.error_auth_pick_interests)
            )
        }
        return safeApiCall(json) { interestsApi.replaceMine(UpdateInterestsRequestDto(interestIds)) }
    }

    fun signOutFirebase() {
        authGateway.signOut()
    }

    fun setSignedOutListener(listener: (() -> Unit)?) {
        authGateway.setSignedOutListener(listener)
    }

    private companion object {
        const val REVOKE_SETTLE_MS = 1_500L
    }
}