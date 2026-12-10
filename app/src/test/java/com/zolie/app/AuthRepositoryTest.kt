package com.zolie.app

import android.app.Activity
import com.zolie.app.core.auth.AuthGateway
import com.zolie.app.core.auth.AuthRepository
import com.zolie.app.core.auth.BirthDate
import com.zolie.app.core.auth.FirebaseAuthAccount
import com.zolie.app.core.auth.PhoneOtpEvent
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.network.api.AccountApi
import com.zolie.app.core.network.api.AuthApi
import com.zolie.app.core.network.api.InterestsApi
import com.zolie.app.core.network.dto.AvailabilityResponseDto
import com.zolie.app.core.network.dto.DeletionRequestDto
import com.zolie.app.core.network.dto.DeletionResponseDto
import com.zolie.app.core.network.dto.DeviceDto
import com.zolie.app.core.network.dto.InterestDto
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.dto.ResolveLoginRequestDto
import com.zolie.app.core.network.dto.ResolveLoginResponseDto
import com.zolie.app.core.network.dto.SettingsDto
import com.zolie.app.core.network.dto.SyncRequestDto
import com.zolie.app.core.network.dto.UpdateInterestsRequestDto
import com.zolie.app.core.network.dto.UpdateProfileRequestDto
import com.zolie.app.core.network.dto.UpdateSettingsRequestDto
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class AuthRepositoryTest {
    private val json = NetworkClient.createJson()

    @Test
    fun loginWithAtPrefixedUsernameResolvesUsernameInsteadOfFailingEmailValidation() = runTest {
        val gateway = RecordingAuthGateway()
        val authApi = RecordingAuthApi(resolvedEmail = "sreypich@gmail.com")
        val repo = createRepo(gateway, authApi)

        val result = repo.loginWithIdentifier("  @Sreypich.K  ", "Pass1234!")
        assertTrue(result is ApiResult.Success)
        assertEquals("sreypich.k", authApi.lastResolvedUsername)
        assertEquals("sreypich@gmail.com", gateway.lastSignInEmail)
    }

    @Test
    fun loginWithDirectEmailSkipsUsernameLookupAndLowercases() = runTest {
        val gateway = RecordingAuthGateway()
        val authApi = RecordingAuthApi(resolvedEmail = "unused@example.com")
        val repo = createRepo(gateway, authApi)

        val result = repo.loginWithIdentifier("  SreyPich@Gmail.com ", "Pass1234!")
        assertTrue(result is ApiResult.Success)
        assertNull(authApi.lastResolvedUsername)
        assertEquals("sreypich@gmail.com", gateway.lastSignInEmail)
    }

    @Test
    fun loginRejectsInvalidIdentifiersAndEmptyPasswordBeforeCallingNetwork() = runTest {
        val gateway = RecordingAuthGateway()
        val authApi = RecordingAuthApi(resolvedEmail = "unused@example.com")
        val repo = createRepo(gateway, authApi)

        val emptyPassword = repo.loginWithIdentifier("sreypich.k", "")
        assertEquals(R.string.error_auth_enter_password, (emptyPassword as ApiResult.Failure).error.messageResId)

        val badEmail = repo.loginWithIdentifier("foo@bar", "Pass1234!")
        assertEquals(R.string.error_auth_invalid_email, (badEmail as ApiResult.Failure).error.messageResId)

        val shortAtHandle = repo.loginWithIdentifier("@ab", "Pass1234!")
        assertEquals(R.string.error_auth_invalid_identifier, (shortAtHandle as ApiResult.Failure).error.messageResId)

        val badAtHandle = repo.loginWithIdentifier("@bad name!", "Pass1234!")
        assertEquals(R.string.error_auth_invalid_identifier, (badAtHandle as ApiResult.Failure).error.messageResId)

        assertNull(authApi.lastResolvedUsername)
        assertNull(gateway.lastSignInEmail)
    }

    @Test
    fun passwordResetNeverExposesInternalDomainsFromUsernameLookup() = runTest {
        val gateway = RecordingAuthGateway()
        val authApi = RecordingAuthApi(resolvedEmail = "typo@login.zolie.app")
        val repo = createRepo(gateway, authApi)

        val usernameReset = repo.sendPasswordReset("@typo_user")
        assertTrue(usernameReset is ApiResult.Success)
        val data = (usernameReset as ApiResult.Success).data
        assertEquals("typo@login.zolie.app", data.resolvedEmail)
        assertFalse(data.isDisplayableEmail)
        assertEquals("typo@login.zolie.app", gateway.lastResetEmail)
    }

    @Test
    fun passwordResetDisplaysDirectUserEmailOnly() = runTest {
        val gateway = RecordingAuthGateway()
        val repo = createRepo(gateway, RecordingAuthApi())

        val emailReset = repo.sendPasswordReset("SreyPich@Gmail.com")
        assertTrue(emailReset is ApiResult.Success)
        val data = (emailReset as ApiResult.Success).data
        assertEquals("sreypich@gmail.com", data.resolvedEmail)
        assertTrue(data.isDisplayableEmail)
    }

    @Test
    fun validateProfileSyncCatchesAllStep2ErrorsBeforeFirebaseSignup() {
        val repo = createRepo(RecordingAuthGateway(), RecordingAuthApi())
        val adultDob = BirthDate(2000, 5, 17)

        assertEquals(
            R.string.signup_username_invalid,
            repo.validateProfileSync("ab", "Sreypich Kim", adultDob, termsAccepted = true)?.messageResId
        )
        assertEquals(
            R.string.error_auth_display_name_length,
            repo.validateProfileSync("sreypich.k", "a".repeat(51), adultDob, termsAccepted = true)?.messageResId
        )
        assertEquals(
            R.string.signup_error_under_13,
            repo.validateProfileSync("sreypich.k", "Sreypich", BirthDate(2020, 1, 1), termsAccepted = true)?.messageResId
        )
        assertEquals(
            R.string.error_auth_terms_required,
            repo.validateProfileSync("sreypich.k", "Sreypich", adultDob, termsAccepted = false)?.messageResId
        )
        assertNull(repo.validateProfileSync("sreypich.k", "Sreypich Kim", adultDob, termsAccepted = true))
    }

    @Test
    fun signUpAndOtpRejectMalformedInputBeforeCallingGateway() = runTest {
        val gateway = RecordingAuthGateway()
        val repo = createRepo(gateway, RecordingAuthApi())

        val badEmail = repo.signUpWithEmail("bad-email", "Pass1234!")
        assertEquals(R.string.error_auth_invalid_email, (badEmail as ApiResult.Failure).error.messageResId)

        val shortPass = repo.signUpWithEmail("sreypich@gmail.com", "short")
        assertEquals(R.string.error_auth_password_short, (shortPass as ApiResult.Failure).error.messageResId)

        val shortOtp = repo.verifyPhoneOtp("vid-1", "123")
        assertEquals(R.string.error_auth_enter_otp, (shortOtp as ApiResult.Failure).error.messageResId)

        assertFalse(gateway.signUpCalled)
        assertFalse(gateway.verifyOtpCalled)
    }

    @Test
    fun checkUsernameAvailabilityReturnsNetworkErrorWhenBackendOffline() = runTest {
        val repo = createRepo(
            RecordingAuthGateway(),
            RecordingAuthApi(checkUsernameThrows = IOException("Connection refused"))
        )

        val result = repo.checkUsernameAvailability("sreypich.k")
        assertTrue(result is ApiResult.Failure)
        val error = (result as ApiResult.Failure).error
        assertNotNull(error.messageResId)
        assertEquals(R.string.error_network, error.messageResId)
    }

    @Test
    fun changePasswordReportsWhenRevokeOtherSessionsFails() = runTest {
        val repo = AuthRepository(
            authGateway = RecordingAuthGateway(),
            authApi = RecordingAuthApi(),
            accountApi = StubAccountApi(revokeThrows = IOException("Offline")),
            interestsApi = StubInterestsApi(),
            json = json
        )

        val result = repo.changePassword("OldPass1!", "NewPass1!", revokeOtherDevices = true)
        assertTrue(result is ApiResult.Success)
        assertFalse((result as ApiResult.Success).data.otherSessionsRevoked)
    }

    private fun createRepo(gateway: AuthGateway, authApi: AuthApi): AuthRepository = AuthRepository(
        authGateway = gateway,
        authApi = authApi,
        accountApi = StubAccountApi(),
        interestsApi = StubInterestsApi(),
        json = json
    )
}

private class RecordingAuthGateway : AuthGateway {
    var lastSignInEmail: String? = null
    var lastResetEmail: String? = null
    var signUpCalled = false
    var verifyOtpCalled = false

    private val dummyAccount = FirebaseAuthAccount(
        uid = "uid-1",
        email = "sreypich@gmail.com",
        phoneNumber = null,
        displayName = "Sreypich",
        isEmailVerified = false,
        hasPasswordProvider = true,
        hasGoogleProvider = false,
        hasPhoneProvider = false
    )

    override fun currentAccount(): FirebaseAuthAccount? = null
    override suspend fun getIdToken(forceRefresh: Boolean): String? = "fake-token"
    override suspend fun reloadCurrentAccount(): ApiResult<FirebaseAuthAccount?> = ApiResult.Success(null)
    override suspend fun signInWithEmail(email: String, password: String): ApiResult<FirebaseAuthAccount> {
        lastSignInEmail = email
        return ApiResult.Success(dummyAccount.copy(email = email))
    }
    override suspend fun signUpWithEmail(email: String, password: String): ApiResult<FirebaseAuthAccount> {
        signUpCalled = true
        return ApiResult.Success(dummyAccount.copy(email = email))
    }
    override suspend fun signInWithGoogleIdToken(idToken: String): ApiResult<FirebaseAuthAccount> =
        ApiResult.Success(dummyAccount)
    override fun sendPhoneOtp(
        activity: Activity,
        phoneE164: String,
        forceResend: Boolean,
        onEvent: (PhoneOtpEvent) -> Unit
    ) {}
    override suspend fun verifyPhoneOtp(verificationId: String, code: String): ApiResult<FirebaseAuthAccount> {
        verifyOtpCalled = true
        return ApiResult.Success(dummyAccount)
    }
    override suspend fun sendPasswordResetEmail(email: String): ApiResult<Unit> {
        lastResetEmail = email
        return ApiResult.Success(Unit)
    }
    override suspend fun sendEmailVerification(): ApiResult<Unit> = ApiResult.Success(Unit)
    override suspend fun reauthenticateWithPassword(password: String): ApiResult<Unit> = ApiResult.Success(Unit)
    override suspend fun updatePassword(currentPassword: String?, newPassword: String): ApiResult<Unit> = ApiResult.Success(Unit)
    override fun signOut() {}
}

private class RecordingAuthApi(
    private val resolvedEmail: String = "sreypich@gmail.com",
    private val checkUsernameThrows: Throwable? = null
) : AuthApi {
    var lastResolvedUsername: String? = null

    override suspend fun checkUsername(username: String): AvailabilityResponseDto {
        checkUsernameThrows?.let { throw it }
        return AvailabilityResponseDto(username, available = true)
    }

    override suspend fun resolveLogin(body: ResolveLoginRequestDto): ResolveLoginResponseDto {
        lastResolvedUsername = body.username
        return ResolveLoginResponseDto(resolvedEmail)
    }
}

private class StubAccountApi(
    private val revokeThrows: Throwable? = null
) : AccountApi {
    override suspend fun sync(body: SyncRequestDto): MeDto = error("Unused")
    override suspend fun getMe(): MeDto = error("Unused")
    override suspend fun updateProfile(body: UpdateProfileRequestDto): MeDto = error("Unused")
    override suspend fun requestDeletion(body: DeletionRequestDto?) = DeletionResponseDto("2027-01-01T00:00:00Z")
    override suspend fun cancelDeletion(): Response<Unit> = Response.success(Unit)
    override suspend fun revokeOtherSessions(): Response<Unit> {
        revokeThrows?.let { throw it }
        return Response.success(Unit)
    }
    override suspend fun deleteAccountNow(): Response<Unit> = Response.success(Unit)
    override suspend fun getSettings(): SettingsDto = error("Unused")
    override suspend fun updateSettings(body: UpdateSettingsRequestDto): SettingsDto = error("Unused")
    override suspend fun listDevices(): List<DeviceDto> = emptyList()
}

private class StubInterestsApi : InterestsApi {
    override suspend fun listAll(): List<InterestDto> = emptyList()
    override suspend fun listMine(): List<InterestDto> = emptyList()
    override suspend fun replaceMine(body: UpdateInterestsRequestDto): List<InterestDto> = emptyList()
}