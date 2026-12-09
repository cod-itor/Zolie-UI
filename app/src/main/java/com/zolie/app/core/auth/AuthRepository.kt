package com.zolie.app.core.auth

import android.app.Activity
import com.zolie.app.R
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.api.AccountApi
import com.zolie.app.core.network.api.AuthApi
import com.zolie.app.core.network.api.InterestsApi
import com.zolie.app.core.network.dto.AvailabilityResponseDto
import com.zolie.app.core.network.dto.DeletionRequestDto
import com.zolie.app.core.network.dto.DeletionResponseDto
import com.zolie.app.core.network.dto.InterestDto
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.dto.ResolveLoginRequestDto
import com.zolie.app.core.network.dto.SettingsDto
import com.zolie.app.core.network.dto.SyncRequestDto
import com.zolie.app.core.network.dto.UpdateInterestsRequestDto
import com.zolie.app.core.network.dto.UpdateSettingsRequestDto
import com.zolie.app.core.network.safeApiCall
import com.zolie.app.core.network.safeEmptyApiCall
import kotlinx.serialization.json.Json

data class PasswordResetResult(
    val resolvedEmail: String,
    val isDisplayableEmail: Boolean
)

data class ChangePasswordResult(
    val otherSessionsRevoked: Boolean
)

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

    suspend fun resolveEmailForIdentifier(rawIdentifier: String): ApiResult<String> {
        val trimmed = rawIdentifier.trim()
        if (trimmed.isEmpty()) {
            return ApiResult.Failure(
                AppError.Auth("Please enter your email or username.", messageResId = R.string.error_auth_enter_identifier)
            )
        }
        val looksLikeEmail = !trimmed.startsWith("@") && trimmed.contains("@")
        if (looksLikeEmail) {
            return if (AuthValidator.isValidEmail(trimmed)) {
                ApiResult.Success(trimmed.lowercase())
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
        return when (val resolved = safeApiCall(json) { authApi.resolveLogin(ResolveLoginRequestDto(normalized)) }) {
            is ApiResult.Success -> ApiResult.Success(resolved.data.email)
            is ApiResult.Failure -> resolved
        }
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
        val emailResult = resolveEmailForIdentifier(rawIdentifier)
        if (emailResult is ApiResult.Failure) return emailResult
        val email = (emailResult as ApiResult.Success).data
        return authGateway.signInWithEmail(email, password)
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

    suspend fun signInWithGoogleIdToken(idToken: String): ApiResult<FirebaseAuthAccount> =
        authGateway.signInWithGoogleIdToken(idToken)

    fun sendPhoneOtp(
        activity: Activity,
        phoneE164: String,
        forceResend: Boolean = false,
        onEvent: (PhoneOtpEvent) -> Unit
    ) {
        authGateway.sendPhoneOtp(activity, phoneE164, forceResend, onEvent)
    }

    suspend fun verifyPhoneOtp(verificationId: String, code: String): ApiResult<FirebaseAuthAccount> {
        val cleaned = code.filter { it.isDigit() }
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

    suspend fun sendPasswordReset(rawIdentifier: String): ApiResult<PasswordResetResult> {
        val trimmed = rawIdentifier.trim()
        val typedDirectEmail = !trimmed.startsWith("@") && trimmed.contains("@")
        val emailResult = resolveEmailForIdentifier(trimmed)
        if (emailResult is ApiResult.Failure) return emailResult
        val email = (emailResult as ApiResult.Success).data
        return when (val sendResult = authGateway.sendPasswordResetEmail(email)) {
            is ApiResult.Success -> ApiResult.Success(
                PasswordResetResult(
                    resolvedEmail = email,
                    isDisplayableEmail = typedDirectEmail && !AuthValidator.isInternalEmail(email)
                )
            )
            is ApiResult.Failure -> sendResult
        }
    }

    suspend fun sendEmailVerification(): ApiResult<Unit> = authGateway.sendEmailVerification()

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
        val updateResult = authGateway.updatePassword(currentPassword, newPassword)
        if (updateResult is ApiResult.Failure) return updateResult
        val revoked = if (revokeOtherDevices) {
            safeEmptyApiCall(json) { accountApi.revokeOtherSessions() } is ApiResult.Success
        } else {
            true
        }
        return ApiResult.Success(ChangePasswordResult(otherSessionsRevoked = revoked))
    }

    suspend fun requestAccountDeletion(
        reason: String?,
        passwordConfirmation: String?
    ): ApiResult<DeletionResponseDto> {
        val account = authGateway.currentAccount()
        if (account?.hasPasswordProvider == true) {
            if (passwordConfirmation.isNullOrEmpty()) {
                return ApiResult.Failure(
                    AppError.Auth("Enter your password to confirm.", messageResId = R.string.error_auth_confirm_password)
                )
            }
            val reauth = authGateway.reauthenticateWithPassword(passwordConfirmation)
            if (reauth is ApiResult.Failure) return reauth
        }
        return safeApiCall(json) {
            accountApi.requestDeletion(reason?.takeIf { it.isNotBlank() }?.let { DeletionRequestDto(it) })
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
}