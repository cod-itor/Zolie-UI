package com.zolie.app

import com.zolie.app.core.auth.AuthRepository
import com.zolie.app.core.auth.BirthDate
import com.zolie.app.core.auth.DeletionConfirmation
import com.zolie.app.core.auth.DeletionConfirmationKind
import com.zolie.app.core.auth.EmailVerificationStart
import com.zolie.app.core.auth.FirebaseAuthAccount
import com.zolie.app.core.auth.LoginIdentifier
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.network.api.AccountApi
import com.zolie.app.core.network.api.AuthApi
import com.zolie.app.core.network.dto.DeletionRequestDto
import com.zolie.app.core.network.dto.EmailCodeLoginRequestDto
import com.zolie.app.core.network.dto.EmailCodeRequestDto
import com.zolie.app.core.network.dto.EmailCodeSentDto
import com.zolie.app.core.network.dto.EmailVerificationConfirmRequestDto
import com.zolie.app.core.network.dto.PasswordLoginRequestDto
import com.zolie.app.core.network.dto.PasswordResetRequestDto
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

@OptIn(ExperimentalCoroutinesApi::class)
class AuthRepositoryTest {
    private val json = NetworkClient.createJson()

    @Test
    fun parseIdentifierNormalizesEmailsAndUsernames() {
        val repo = createRepo(RecordingAuthGateway(), RecordingAuthApi())

        assertEquals(
            ApiResult.Success(LoginIdentifier("sreypich@gmail.com", isEmail = true)),
            repo.parseIdentifier("  SreyPich@Gmail.com ")
        )
        assertEquals(
            ApiResult.Success(LoginIdentifier("sreypich.k", isEmail = false)),
            repo.parseIdentifier("  @Sreypich.K  ")
        )
        assertEquals(
            ApiResult.Success(LoginIdentifier("sreypich.k", isEmail = false)),
            repo.parseIdentifier("sreypich.k")
        )
    }

    @Test
    fun parseIdentifierRejectsBadInputWithoutNetwork() {
        val authApi = RecordingAuthApi()
        val repo = createRepo(RecordingAuthGateway(), authApi)

        assertEquals(R.string.error_auth_enter_identifier, (repo.parseIdentifier("   ") as ApiResult.Failure).error.messageResId)
        assertEquals(R.string.error_auth_invalid_email, (repo.parseIdentifier("foo@bar") as ApiResult.Failure).error.messageResId)
        assertEquals(R.string.error_auth_invalid_identifier, (repo.parseIdentifier("@ab") as ApiResult.Failure).error.messageResId)
        assertEquals(R.string.error_auth_invalid_identifier, (repo.parseIdentifier("@bad name!") as ApiResult.Failure).error.messageResId)
        assertEquals(R.string.error_auth_invalid_identifier, (repo.parseIdentifier("ab") as ApiResult.Failure).error.messageResId)
        assertTrue(authApi.passwordLoginRequests.isEmpty())
    }

    @Test
    fun loginWithUsernameSendsNormalizedUsernameAndSignsInWithCustomToken() = runTest {
        val gateway = RecordingAuthGateway()
        val authApi = RecordingAuthApi()
        authApi.passwordLoginToken = "token-for-username"
        val repo = createRepo(gateway, authApi)

        val result = repo.loginWithIdentifier("  @Sreypich.K  ", "Pass1234!")

        assertTrue(result is ApiResult.Success)
        assertEquals(PasswordLoginRequestDto("sreypich.k", "Pass1234!"), authApi.lastPasswordLoginRequest)
        assertEquals("token-for-username", gateway.lastCustomToken)
    }

    @Test
    fun loginWithEmailLowercasesAndSendsEmailAsIdentifier() = runTest {
        val gateway = RecordingAuthGateway()
        val authApi = RecordingAuthApi()
        val repo = createRepo(gateway, authApi)

        val result = repo.loginWithIdentifier("  SreyPich@Gmail.com ", "Pass1234!")

        assertTrue(result is ApiResult.Success)
        assertEquals(PasswordLoginRequestDto("sreypich@gmail.com", "Pass1234!"), authApi.lastPasswordLoginRequest)
        assertEquals("password-token", gateway.lastCustomToken)
    }

    @Test
    fun loginRejectsInvalidIdentifiersAndEmptyPasswordBeforeCallingNetwork() = runTest {
        val gateway = RecordingAuthGateway()
        val authApi = RecordingAuthApi()
        val repo = createRepo(gateway, authApi)

        val emptyPassword = repo.loginWithIdentifier("sreypich.k", "")
        assertEquals(R.string.error_auth_enter_password, (emptyPassword as ApiResult.Failure).error.messageResId)

        val badEmail = repo.loginWithIdentifier("foo@bar", "Pass1234!")
        assertEquals(R.string.error_auth_invalid_email, (badEmail as ApiResult.Failure).error.messageResId)

        val shortAtHandle = repo.loginWithIdentifier("@ab", "Pass1234!")
        assertEquals(R.string.error_auth_invalid_identifier, (shortAtHandle as ApiResult.Failure).error.messageResId)

        val badAtHandle = repo.loginWithIdentifier("@bad name!", "Pass1234!")
        assertEquals(R.string.error_auth_invalid_identifier, (badAtHandle as ApiResult.Failure).error.messageResId)

        assertTrue(authApi.passwordLoginRequests.isEmpty())
        assertNull(gateway.lastCustomToken)
    }

    @Test
    fun loginWithWrongCredentialsMapsToInvalidCredentialsAndIsNotAnAuthError() = runTest {
        val gateway = RecordingAuthGateway()
        val authApi = RecordingAuthApi(
            passwordLoginThrows = httpError(401, "INVALID_CREDENTIALS", "Wrong username, email or password.")
        )
        val repo = createRepo(gateway, authApi)

        val result = repo.loginWithIdentifier("sreypich.k", "WrongPass1!")

        val error = (result as ApiResult.Failure).error as AppError.Api
        assertEquals(R.string.error_auth_invalid_credentials, error.messageResId)
        assertTrue(error.isInvalidCredentials)
        assertFalse(error.isAuthError)
        assertNull(gateway.lastCustomToken)
    }

    @Test
    fun loginPropagatesNetworkFailureAndGatewayFailure() = runTest {
        val offline = createRepo(RecordingAuthGateway(), RecordingAuthApi(passwordLoginThrows = IOException("offline")))
        val offlineResult = offline.loginWithIdentifier("sreypich.k", "Pass1234!")
        assertEquals(R.string.error_network, (offlineResult as ApiResult.Failure).error.messageResId)

        val gateway = RecordingAuthGateway()
        val failure = ApiResult.Failure(AppError.Auth("Token rejected"))
        gateway.customTokenResult = failure
        val rejected = createRepo(gateway, RecordingAuthApi()).loginWithIdentifier("sreypich.k", "Pass1234!")
        assertEquals(failure, rejected)
    }

    @Test
    fun passwordResetCodeForUsernameSendsUsernameAndHidesEmail() = runTest {
        val authApi = RecordingAuthApi()
        val repo = createRepo(RecordingAuthGateway(), authApi)

        val result = repo.requestPasswordResetCode("@Sreypich.K")

        val ticket = (result as ApiResult.Success).data
        assertEquals(EmailCodeRequestDto("sreypich.k", "reset_password"), authApi.lastEmailCodeRequest)
        assertEquals("sreypich.k", ticket.identifier)
        assertNull(ticket.displayEmail)
    }

    @Test
    fun passwordResetCodeForEmailSendsLowercasedEmailAndKeepsDisplayEmail() = runTest {
        val authApi = RecordingAuthApi()
        val repo = createRepo(RecordingAuthGateway(), authApi)

        val result = repo.requestPasswordResetCode("SreyPich@Gmail.com")

        val ticket = (result as ApiResult.Success).data
        assertEquals(EmailCodeRequestDto("sreypich@gmail.com", "reset_password"), authApi.lastEmailCodeRequest)
        assertEquals("sreypich@gmail.com", ticket.identifier)
        assertEquals("sreypich@gmail.com", ticket.displayEmail)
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
    fun loginCodeRequestLowercasesDirectEmailAndSendsLoginPurpose() = runTest {
        val authApi = RecordingAuthApi()
        val repo = createRepo(RecordingAuthGateway(), authApi)

        val result = repo.requestLoginCode("  SreyPich@Gmail.com ")

        assertTrue(result is ApiResult.Success)
        assertEquals(EmailCodeRequestDto("sreypich@gmail.com", "login"), authApi.lastEmailCodeRequest)
    }

    @Test
    fun loginCodeRequestForUsernameSendsUsernameAndHasNoDisplayEmail() = runTest {
        val authApi = RecordingAuthApi()
        val repo = createRepo(RecordingAuthGateway(), authApi)

        val result = repo.requestLoginCode("@SreyPich.K")

        val ticket = (result as ApiResult.Success).data
        assertEquals(EmailCodeRequestDto("sreypich.k", "login"), authApi.lastEmailCodeRequest)
        assertEquals("sreypich.k", ticket.identifier)
        assertNull(ticket.displayEmail)
    }

    @Test
    fun codeRequestsRefuseTypedPhoneDomainEmailsWithoutCallingApi() = runTest {
        val authApi = RecordingAuthApi()
        val repo = createRepo(RecordingAuthGateway(), authApi)

        listOf("uid1@phone.zolie.app", "Someone@PHONE.zolie.app").forEach { email ->
            val login = repo.requestLoginCode(email)
            assertEquals(R.string.error_email_code_no_email, (login as ApiResult.Failure).error.messageResId)
            val reset = repo.requestPasswordResetCode(email)
            assertEquals(R.string.error_email_code_no_email, (reset as ApiResult.Failure).error.messageResId)
        }
        assertNull(authApi.lastEmailCodeRequest)
    }

    @Test
    fun codeRequestsNoLongerTreatLoginDomainAsInternal() = runTest {
        val authApi = RecordingAuthApi()
        val repo = createRepo(RecordingAuthGateway(), authApi)

        val result = repo.requestLoginCode("someone@login.zolie.app")

        assertTrue(result is ApiResult.Success)
        assertEquals(EmailCodeRequestDto("someone@login.zolie.app", "login"), authApi.lastEmailCodeRequest)
    }

    @Test
    fun codeRequestsRejectInvalidIdentifiersLocally() = runTest {
        val authApi = RecordingAuthApi()
        val repo = createRepo(RecordingAuthGateway(), authApi)

        assertEquals(
            R.string.error_auth_enter_identifier,
            ((repo.requestLoginCode("   ")) as ApiResult.Failure).error.messageResId
        )
        assertEquals(
            R.string.error_auth_invalid_email,
            ((repo.requestLoginCode("foo@bar")) as ApiResult.Failure).error.messageResId
        )
        assertEquals(
            R.string.error_auth_invalid_identifier,
            ((repo.requestPasswordResetCode("@ab")) as ApiResult.Failure).error.messageResId
        )
        assertNull(authApi.lastEmailCodeRequest)
    }

    @Test
    fun codeRequestTicketCarriesServerTimings() = runTest {
        val authApi = RecordingAuthApi(sentResponse = EmailCodeSentDto(expiresInSeconds = 300, resendAfterSeconds = 30))
        val repo = createRepo(RecordingAuthGateway(), authApi)

        val ticket = (repo.requestLoginCode("sreypich@gmail.com") as ApiResult.Success).data

        assertEquals(300, ticket.expiresInSeconds)
        assertEquals(30, ticket.resendAfterSeconds)
    }

    @Test
    fun codeRequestRateLimitSurfacesRetryAfter() = runTest {
        val authApi = RecordingAuthApi(
            emailCodeThrows = httpError(429, "RATE_LIMITED", "Slow down", retryAfter = "42")
        )
        val repo = createRepo(RecordingAuthGateway(), authApi)

        val result = repo.requestPasswordResetCode("sreypich@gmail.com")

        val error = (result as ApiResult.Failure).error as AppError.Api
        assertTrue(error.isRateLimited)
        assertEquals(42L, error.retryAfterSeconds)
        assertEquals(R.string.error_api_rate_limited, error.messageResId)
        assertEquals(EmailCodeRequestDto("sreypich@gmail.com", "reset_password"), authApi.lastEmailCodeRequest)
    }

    @Test
    fun loginWithEmailCodeRejectsMalformedCodeWithoutCalling() = runTest {
        val gateway = RecordingAuthGateway()
        val authApi = RecordingAuthApi()
        val repo = createRepo(gateway, authApi)

        listOf("", "12345", "1234567", "abcdef", "12 34 5").forEach { bad ->
            val result = repo.loginWithEmailCode("sreypich@gmail.com", bad)
            assertEquals(R.string.error_auth_enter_otp, (result as ApiResult.Failure).error.messageResId)
        }
        assertNull(authApi.lastLoginRequest)
        assertNull(gateway.lastCustomToken)
    }

    @Test
    fun loginWithEmailCodeNormalizesCodeAndSignsInWithCustomToken() = runTest {
        val gateway = RecordingAuthGateway()
        val authApi = RecordingAuthApi()
        val repo = createRepo(gateway, authApi)

        val result = repo.loginWithEmailCode("  sreypich@gmail.com ", "123 456")

        assertTrue(result is ApiResult.Success)
        assertEquals(EmailCodeLoginRequestDto("sreypich@gmail.com", "123456"), authApi.lastLoginRequest)
        assertEquals("custom-token", gateway.lastCustomToken)
    }

    @Test
    fun loginWithEmailCodePropagatesGatewayFailure() = runTest {
        val gateway = RecordingAuthGateway()
        val failure = ApiResult.Failure(AppError.Auth("Token rejected"))
        gateway.customTokenResult = failure
        val repo = createRepo(gateway, RecordingAuthApi())

        val result = repo.loginWithEmailCode("sreypich@gmail.com", "123456")

        assertEquals(failure, result)
    }

    @Test
    fun loginWithEmailCodeMapsServerCodeErrorsAndSkipsSignIn() = runTest {
        data class Case(val status: Int, val code: String, val resId: Int, val requiresNew: Boolean)
        val cases = listOf(
            Case(422, "INVALID_CODE", R.string.error_code_invalid, false),
            Case(422, "CODE_EXPIRED", R.string.error_code_expired, true),
            Case(429, "TOO_MANY_ATTEMPTS", R.string.error_code_too_many_attempts, true)
        )
        cases.forEach { case ->
            val gateway = RecordingAuthGateway()
            val authApi = RecordingAuthApi(loginThrows = httpError(case.status, case.code, "nope"))
            val repo = createRepo(gateway, authApi)

            val result = repo.loginWithEmailCode("sreypich@gmail.com", "123456")

            val error = (result as ApiResult.Failure).error as AppError.Api
            assertEquals(case.code, error.code)
            assertEquals(case.resId, error.messageResId)
            assertEquals(case.requiresNew, error.requiresNewCode)
            assertNull(gateway.lastCustomToken)
        }
    }

    @Test
    fun resetPasswordWithCodeRejectsShortPasswordBeforeCallingApi() = runTest {
        val authApi = RecordingAuthApi()
        val repo = createRepo(RecordingAuthGateway(), authApi)

        val result = repo.resetPasswordWithCode("sreypich@gmail.com", "123456", "short12")

        assertEquals(R.string.error_auth_password_short, (result as ApiResult.Failure).error.messageResId)
        assertNull(authApi.lastResetRequest)
    }

    @Test
    fun resetPasswordWithCodeRejectsMalformedCodeBeforeCallingApi() = runTest {
        val authApi = RecordingAuthApi()
        val repo = createRepo(RecordingAuthGateway(), authApi)

        val result = repo.resetPasswordWithCode("sreypich@gmail.com", "12345", "NewPass123!")

        assertEquals(R.string.error_auth_enter_otp, (result as ApiResult.Failure).error.messageResId)
        assertNull(authApi.lastResetRequest)
    }

    @Test
    fun resetPasswordWithCodeSendsNormalizedRequestAndSucceedsOnNoContent() = runTest {
        val authApi = RecordingAuthApi(resetResponse = Response.success(Unit))
        val repo = createRepo(RecordingAuthGateway(), authApi)

        val result = repo.resetPasswordWithCode(" sreypich@gmail.com ", "123-456", "NewPass123!")

        assertEquals(ApiResult.Success(Unit), result)
        assertEquals(
            PasswordResetRequestDto(identifier = "sreypich@gmail.com", code = "123456", newPassword = "NewPass123!"),
            authApi.lastResetRequest
        )
    }

    @Test
    fun resetPasswordWithCodeMapsServerCodeErrors() = runTest {
        val cases = listOf(
            Triple(422, "INVALID_CODE", R.string.error_code_invalid),
            Triple(422, "CODE_EXPIRED", R.string.error_code_expired),
            Triple(429, "TOO_MANY_ATTEMPTS", R.string.error_code_too_many_attempts)
        )
        cases.forEach { (status, code, resId) ->
            val authApi = RecordingAuthApi(resetResponse = errorResponse(status, code, "nope"))
            val repo = createRepo(RecordingAuthGateway(), authApi)

            val result = repo.resetPasswordWithCode("sreypich@gmail.com", "123456", "NewPass123!")

            val error = (result as ApiResult.Failure).error as AppError.Api
            assertEquals(code, error.code)
            assertEquals(resId, error.messageResId)
        }
    }

    @Test
    fun startEmailVerificationFailsWithoutSignedInAccount() = runTest {
        val accountApi = StubAccountApi()
        val repo = createRepo(RecordingAuthGateway(), RecordingAuthApi(), accountApi)

        val result = repo.startEmailVerification()

        assertEquals(R.string.error_auth_session_rejected, (result as ApiResult.Failure).error.messageResId)
        assertEquals(0, accountApi.verificationRequestCalls)
    }

    @Test
    fun startEmailVerificationSkipsApiWhenAlreadyVerified() = runTest {
        val gateway = RecordingAuthGateway()
        gateway.account = gateway.dummyAccount.copy(isEmailVerified = true)
        val accountApi = StubAccountApi()
        val repo = createRepo(gateway, RecordingAuthApi(), accountApi)

        val result = repo.startEmailVerification()

        assertEquals(ApiResult.Success(EmailVerificationStart.AlreadyVerified), result)
        assertEquals(0, accountApi.verificationRequestCalls)
    }

    @Test
    fun startEmailVerificationRejectsInternalOrBlankEmail() = runTest {
        listOf("uid1@phone.zolie.app", "   ", null).forEach { email ->
            val gateway = RecordingAuthGateway()
            gateway.account = gateway.dummyAccount.copy(email = email)
            val accountApi = StubAccountApi()
            val repo = createRepo(gateway, RecordingAuthApi(), accountApi)

            val result = repo.startEmailVerification()

            assertEquals(R.string.error_email_verify_no_email, (result as ApiResult.Failure).error.messageResId)
            assertEquals(0, accountApi.verificationRequestCalls)
        }
    }

    @Test
    fun startEmailVerificationReturnsCodeSentWithAccountEmail() = runTest {
        val gateway = RecordingAuthGateway()
        gateway.account = gateway.dummyAccount.copy(email = " sreypich@gmail.com ")
        val accountApi = StubAccountApi(verificationSent = EmailCodeSentDto(expiresInSeconds = 420, resendAfterSeconds = 45))
        val repo = createRepo(gateway, RecordingAuthApi(), accountApi)

        val result = repo.startEmailVerification()

        val started = (result as ApiResult.Success).data as EmailVerificationStart.CodeSent
        assertEquals("sreypich@gmail.com", started.ticket.identifier)
        assertEquals("sreypich@gmail.com", started.ticket.displayEmail)
        assertEquals(420, started.ticket.expiresInSeconds)
        assertEquals(45, started.ticket.resendAfterSeconds)
        assertEquals(1, accountApi.verificationRequestCalls)
    }

    @Test
    fun startEmailVerificationRuleViolationWithReloadedVerifiedAccountIsAlreadyVerified() = runTest {
        val gateway = RecordingAuthGateway()
        gateway.account = gateway.dummyAccount
        gateway.reloadResult = ApiResult.Success(gateway.dummyAccount.copy(isEmailVerified = true))
        val accountApi = StubAccountApi(
            verificationRequestThrows = httpError(422, "RULE_VIOLATION", "Already verified")
        )
        val repo = createRepo(gateway, RecordingAuthApi(), accountApi)

        val result = repo.startEmailVerification()

        assertEquals(ApiResult.Success(EmailVerificationStart.AlreadyVerified), result)
        assertEquals(1, gateway.reloadCalls)
    }

    @Test
    fun startEmailVerificationRuleViolationWhileUnverifiedReportsUnavailable() = runTest {
        val gateway = RecordingAuthGateway()
        gateway.account = gateway.dummyAccount
        gateway.reloadResult = ApiResult.Success(gateway.dummyAccount)
        val accountApi = StubAccountApi(
            verificationRequestThrows = httpError(422, "RULE_VIOLATION", "Not allowed")
        )
        val repo = createRepo(gateway, RecordingAuthApi(), accountApi)

        val result = repo.startEmailVerification()

        assertEquals(R.string.error_email_verify_unavailable, (result as ApiResult.Failure).error.messageResId)
    }

    @Test
    fun startEmailVerificationPropagatesOtherApiErrors() = runTest {
        val gateway = RecordingAuthGateway()
        gateway.account = gateway.dummyAccount
        val accountApi = StubAccountApi(
            verificationRequestThrows = httpError(429, "RATE_LIMITED", "Slow down", retryAfter = "30")
        )
        val repo = createRepo(gateway, RecordingAuthApi(), accountApi)

        val result = repo.startEmailVerification()

        val error = (result as ApiResult.Failure).error as AppError.Api
        assertTrue(error.isRateLimited)
        assertEquals(30L, error.retryAfterSeconds)
        assertEquals(0, gateway.reloadCalls)
    }

    @Test
    fun confirmEmailVerificationRejectsMalformedCodeWithoutCalling() = runTest {
        val gateway = RecordingAuthGateway()
        val accountApi = StubAccountApi()
        val repo = createRepo(gateway, RecordingAuthApi(), accountApi)

        val result = repo.confirmEmailVerification("12ab56")

        assertEquals(R.string.error_auth_enter_otp, (result as ApiResult.Failure).error.messageResId)
        assertEquals(0, accountApi.confirmCalls)
        assertEquals(0, gateway.reloadCalls)
    }

    @Test
    fun confirmEmailVerificationReloadsAccountAndForceRefreshesToken() = runTest {
        val gateway = RecordingAuthGateway()
        val verified = gateway.dummyAccount.copy(isEmailVerified = true)
        gateway.reloadResult = ApiResult.Success(verified)
        val accountApi = StubAccountApi()
        val repo = createRepo(gateway, RecordingAuthApi(), accountApi)

        val result = repo.confirmEmailVerification("123 456")

        assertEquals(ApiResult.Success<FirebaseAuthAccount?>(verified), result)
        assertEquals(EmailVerificationConfirmRequestDto("123456"), accountApi.lastConfirmRequest)
        assertEquals(1, gateway.reloadCalls)
        assertEquals(1, gateway.forceRefreshCalls)
    }

    @Test
    fun confirmEmailVerificationFallsBackToCurrentAccountWhenReloadFails() = runTest {
        val gateway = RecordingAuthGateway()
        gateway.account = gateway.dummyAccount
        gateway.reloadResult = ApiResult.Failure(AppError.Network(IOException("offline")))
        val repo = createRepo(gateway, RecordingAuthApi(), StubAccountApi())

        val result = repo.confirmEmailVerification("123456")

        assertEquals(ApiResult.Success<FirebaseAuthAccount?>(gateway.dummyAccount), result)
        assertEquals(1, gateway.forceRefreshCalls)
    }

    @Test
    fun confirmEmailVerificationPropagatesCodeErrorsWithoutReload() = runTest {
        val cases = listOf(
            Triple(422, "INVALID_CODE", R.string.error_code_invalid),
            Triple(422, "CODE_EXPIRED", R.string.error_code_expired),
            Triple(429, "TOO_MANY_ATTEMPTS", R.string.error_code_too_many_attempts)
        )
        cases.forEach { (status, code, resId) ->
            val gateway = RecordingAuthGateway()
            val accountApi = StubAccountApi(confirmResponse = errorResponse(status, code, "nope"))
            val repo = createRepo(gateway, RecordingAuthApi(), accountApi)

            val result = repo.confirmEmailVerification("123456")

            val error = (result as ApiResult.Failure).error as AppError.Api
            assertEquals(code, error.code)
            assertEquals(resId, error.messageResId)
            assertEquals(0, gateway.reloadCalls)
            assertEquals(0, gateway.forceRefreshCalls)
        }
    }

    @Test
    fun needsEmailVerificationOnlyForUnverifiedRealEmails() {
        val base = FirebaseAuthAccount("u", "sreypich@gmail.com", null, null, false, true, false, false)

        assertTrue(base.needsEmailVerification)
        assertFalse(base.copy(isEmailVerified = true).needsEmailVerification)
        assertFalse(base.copy(email = null).needsEmailVerification)
        assertFalse(base.copy(email = "  ").needsEmailVerification)
        assertFalse(base.copy(email = "u@phone.zolie.app").needsEmailVerification)
        assertTrue(base.copy(email = "U@LOGIN.ZOLIE.APP").needsEmailVerification)
    }

    @Test
    fun confirmEmailVerificationSwallowsThrowingTokenRefresh() = runTest {
        val gateway = RecordingAuthGateway()
        gateway.account = gateway.dummyAccount
        gateway.reloadResult = ApiResult.Success(gateway.dummyAccount.copy(isEmailVerified = true))
        gateway.tokenHandler = { forceRefresh -> if (forceRefresh) throw IOException("token refresh failed") else "t" }
        val repo = createRepo(gateway, RecordingAuthApi(), StubAccountApi())

        val result = repo.confirmEmailVerification("123456")

        assertTrue(result is ApiResult.Success)
        assertEquals(true, (result as ApiResult.Success).data?.isEmailVerified)
        assertEquals(1, gateway.forceRefreshCalls)
    }

    @Test
    fun changePasswordWithoutRevokeSucceedsWithoutExtraCalls() = runTest {
        val gateway = RecordingAuthGateway(testAccount())
        val authApi = RecordingAuthApi()
        val accountApi = StubAccountApi()
        val repo = createRepo(gateway, authApi, accountApi)

        val result = repo.changePassword("OldPass1!", "NewPass1!", revokeOtherDevices = false)

        val data = (result as ApiResult.Success).data
        assertTrue(data.otherSessionsRevoked)
        assertFalse(data.needsLogin)
        assertEquals("OldPass1!" to "NewPass1!", gateway.lastUpdatePassword)
        assertEquals(0, accountApi.revokeCalls)
        assertTrue(authApi.passwordLoginRequests.isEmpty())
        assertEquals(0L, currentTime)
    }

    @Test
    fun changePasswordRejectsShortPasswordAndPropagatesUpdateFailure() = runTest {
        val gateway = RecordingAuthGateway(testAccount())
        val accountApi = StubAccountApi()
        val repo = createRepo(gateway, RecordingAuthApi(), accountApi)

        val short = repo.changePassword("OldPass1!", "short", revokeOtherDevices = true)
        assertEquals(R.string.error_auth_password_short, (short as ApiResult.Failure).error.messageResId)
        assertNull(gateway.lastUpdatePassword)

        val failure = ApiResult.Failure(AppError.Auth("Wrong current password"))
        gateway.updatePasswordResult = failure
        val rejected = repo.changePassword("bad", "NewPass1!", revokeOtherDevices = true)
        assertEquals(failure, rejected)
        assertEquals(0, accountApi.revokeCalls)
    }

    @Test
    fun changePasswordReportsWhenRevokeOtherSessionsFails() = runTest {
        val authApi = RecordingAuthApi()
        val repo = createRepo(
            RecordingAuthGateway(testAccount()),
            authApi,
            StubAccountApi(revokeThrows = IOException("Offline"))
        )

        val result = repo.changePassword("OldPass1!", "NewPass1!", revokeOtherDevices = true)

        val data = (result as ApiResult.Success).data
        assertFalse(data.otherSessionsRevoked)
        assertFalse(data.needsLogin)
        assertTrue(authApi.passwordLoginRequests.isEmpty())
        assertEquals(0L, currentTime)
    }

    @Test
    fun changePasswordAfterRevokeWaitsThenSignsBackInWithLowercasedEmail() = runTest {
        val gateway = RecordingAuthGateway(testAccount(email = " SreyPich@Gmail.com "))
        val authApi = RecordingAuthApi()
        authApi.passwordLoginToken = "renewed-token"
        val accountApi = StubAccountApi()
        val repo = createRepo(gateway, authApi, accountApi)

        val deferred = async { repo.changePassword("OldPass1!", "NewPass1!", revokeOtherDevices = true) }
        runCurrent()
        assertEquals(1, accountApi.revokeCalls)
        assertFalse(deferred.isCompleted)
        assertTrue(authApi.passwordLoginRequests.isEmpty())

        advanceTimeBy(1_499)
        runCurrent()
        assertFalse(deferred.isCompleted)
        assertTrue(authApi.passwordLoginRequests.isEmpty())

        advanceTimeBy(1)
        runCurrent()
        assertTrue(deferred.isCompleted)
        val data = (deferred.await() as ApiResult.Success).data
        assertTrue(data.otherSessionsRevoked)
        assertFalse(data.needsLogin)
        assertEquals(PasswordLoginRequestDto("sreypich@gmail.com", "NewPass1!"), authApi.lastPasswordLoginRequest)
        assertEquals("renewed-token", gateway.lastCustomToken)
    }

    @Test
    fun changePasswordNeedsLoginWhenRenewalSignInFails() = runTest {
        val gateway = RecordingAuthGateway(testAccount())
        val authApi = RecordingAuthApi(passwordLoginThrows = httpError(401, "INVALID_CREDENTIALS", "nope"))
        val repo = createRepo(gateway, authApi, StubAccountApi())

        val deferred = async { repo.changePassword("OldPass1!", "NewPass1!", revokeOtherDevices = true) }
        advanceTimeBy(1_500)
        runCurrent()

        val data = (deferred.await() as ApiResult.Success).data
        assertTrue(data.otherSessionsRevoked)
        assertTrue(data.needsLogin)
        assertNull(gateway.lastCustomToken)
    }

    @Test
    fun changePasswordNeedsLoginWhenCustomTokenSignInFails() = runTest {
        val gateway = RecordingAuthGateway(testAccount())
        gateway.customTokenResult = ApiResult.Failure(AppError.Auth("rejected"))
        val repo = createRepo(gateway, RecordingAuthApi(), StubAccountApi())

        val deferred = async { repo.changePassword("OldPass1!", "NewPass1!", revokeOtherDevices = true) }
        advanceTimeBy(1_500)
        runCurrent()

        assertTrue((deferred.await() as ApiResult.Success).data.needsLogin)
    }

    @Test
    fun changePasswordNeedsLoginImmediatelyWhenAccountHasNoEmail() = runTest {
        val gateway = RecordingAuthGateway(testAccount(email = null))
        val authApi = RecordingAuthApi()
        val repo = createRepo(gateway, authApi, StubAccountApi())

        val result = repo.changePassword("OldPass1!", "NewPass1!", revokeOtherDevices = true)

        val data = (result as ApiResult.Success).data
        assertTrue(data.otherSessionsRevoked)
        assertTrue(data.needsLogin)
        assertTrue(authApi.passwordLoginRequests.isEmpty())
        assertEquals(0L, currentTime)
    }

    @Test
    fun deletionConfirmationKindFollowsProviders() {
        assertEquals(DeletionConfirmationKind.PASSWORD, testAccount(hasPassword = true, hasGoogle = true).deletionConfirmationKind)
        assertEquals(DeletionConfirmationKind.GOOGLE, testAccount(hasPassword = false, hasGoogle = true).deletionConfirmationKind)
        assertEquals(
            DeletionConfirmationKind.USERNAME,
            testAccount(hasPassword = false, hasGoogle = false, hasPhone = true).deletionConfirmationKind
        )
    }

    @Test
    fun deletionWithPasswordReauthenticatesThenSendsReason() = runTest {
        val gateway = RecordingAuthGateway(testAccount(hasPassword = true))
        val accountApi = StubAccountApi()
        val repo = createRepo(gateway, RecordingAuthApi(), accountApi)

        val result = repo.requestAccountDeletion("Taking a break", DeletionConfirmation.Password("Pass1234!"))

        assertTrue(result is ApiResult.Success)
        assertEquals("Pass1234!", gateway.lastReauthPassword)
        assertEquals(DeletionRequestDto("Taking a break"), accountApi.lastDeletionRequest)
    }

    @Test
    fun deletionSendsNullReasonWhenBlank() = runTest {
        val accountApi = StubAccountApi()
        val repo = createRepo(RecordingAuthGateway(testAccount()), RecordingAuthApi(), accountApi)

        repo.requestAccountDeletion("   ", DeletionConfirmation.Password("Pass1234!"))

        assertEquals(DeletionRequestDto(null), accountApi.lastDeletionRequest)
    }

    @Test
    fun deletionWithPasswordRequiresPasswordOfTheRightKind() = runTest {
        val gateway = RecordingAuthGateway(testAccount(hasPassword = true))
        val accountApi = StubAccountApi()
        val repo = createRepo(gateway, RecordingAuthApi(), accountApi)

        val empty = repo.requestAccountDeletion(null, DeletionConfirmation.Password(""))
        assertEquals(R.string.error_auth_confirm_password, (empty as ApiResult.Failure).error.messageResId)

        val wrongKind = repo.requestAccountDeletion(null, DeletionConfirmation.Google("id-token"))
        assertEquals(R.string.error_auth_confirm_password, (wrongKind as ApiResult.Failure).error.messageResId)

        assertNull(gateway.lastReauthPassword)
        assertEquals(0, accountApi.deletionCalls)
    }

    @Test
    fun deletionStopsWhenReauthenticationFails() = runTest {
        val gateway = RecordingAuthGateway(testAccount(hasPassword = true))
        val failure = ApiResult.Failure(AppError.Auth("Wrong password"))
        gateway.reauthPasswordResult = failure
        val accountApi = StubAccountApi()
        val repo = createRepo(gateway, RecordingAuthApi(), accountApi)

        val result = repo.requestAccountDeletion(null, DeletionConfirmation.Password("bad"))

        assertEquals(failure, result)
        assertEquals(0, accountApi.deletionCalls)
    }

    @Test
    fun deletionWithGoogleUsesGoogleReauthentication() = runTest {
        val gateway = RecordingAuthGateway(testAccount(hasPassword = false, hasGoogle = true))
        val accountApi = StubAccountApi()
        val repo = createRepo(gateway, RecordingAuthApi(), accountApi)

        val missing = repo.requestAccountDeletion(null, DeletionConfirmation.Google(" "))
        assertEquals(R.string.error_delete_google_required, (missing as ApiResult.Failure).error.messageResId)
        assertEquals(0, accountApi.deletionCalls)

        val ok = repo.requestAccountDeletion("bye", DeletionConfirmation.Google("google-id-token"))
        assertTrue(ok is ApiResult.Success)
        assertEquals("google-id-token", gateway.lastReauthGoogleToken)
        assertNull(gateway.lastReauthPassword)
        assertEquals(DeletionRequestDto("bye"), accountApi.lastDeletionRequest)
    }

    @Test
    fun deletionWithUsernameRequiresMatchingNormalizedUsername() = runTest {
        val gateway = RecordingAuthGateway(testAccount(hasPassword = false, hasGoogle = false, hasPhone = true))
        val accountApi = StubAccountApi()
        val repo = createRepo(gateway, RecordingAuthApi(), accountApi)

        listOf(
            DeletionConfirmation.Username("someone.else", "sreypich.k"),
            DeletionConfirmation.Username("   ", "sreypich.k"),
            DeletionConfirmation.Password("Pass1234!")
        ).forEach { confirmation ->
            val result = repo.requestAccountDeletion(null, confirmation)
            assertEquals(R.string.error_delete_username_mismatch, (result as ApiResult.Failure).error.messageResId)
        }
        assertEquals(0, accountApi.deletionCalls)

        val ok = repo.requestAccountDeletion(null, DeletionConfirmation.Username(" @SreyPich.K ", "sreypich.k"))
        assertTrue(ok is ApiResult.Success)
        assertEquals(1, accountApi.deletionCalls)
        assertNull(gateway.lastReauthPassword)
        assertNull(gateway.lastReauthGoogleToken)
    }

    @Test
    fun deletionFailsWithoutSignedInAccount() = runTest {
        val accountApi = StubAccountApi()
        val repo = createRepo(RecordingAuthGateway(null), RecordingAuthApi(), accountApi)

        val result = repo.requestAccountDeletion(null, DeletionConfirmation.Password("Pass1234!"))

        assertEquals(R.string.error_auth_session_rejected, (result as ApiResult.Failure).error.messageResId)
        assertEquals(0, accountApi.deletionCalls)
    }

    @Test
    fun deletionSurfacesServerError() = runTest {
        val accountApi = StubAccountApi().apply { deletionThrows = httpError(500, "INTERNAL_ERROR", "boom") }
        val repo = createRepo(RecordingAuthGateway(testAccount()), RecordingAuthApi(), accountApi)

        val result = repo.requestAccountDeletion(null, DeletionConfirmation.Password("Pass1234!"))

        assertEquals(R.string.error_server_unavailable, (result as ApiResult.Failure).error.messageResId)
    }


    private fun httpError(status: Int, code: String, message: String, retryAfter: String? = null): HttpException =
        testHttpError(status, code, message, retryAfter)

    private fun <T> errorResponse(status: Int, code: String, message: String, retryAfter: String? = null): Response<T> =
        testErrorResponse(status, code, message, retryAfter)

    private fun createRepo(gateway: RecordingAuthGateway, authApi: AuthApi): AuthRepository =
        createRepo(gateway, authApi, StubAccountApi())

    private fun createRepo(gateway: RecordingAuthGateway, authApi: AuthApi, accountApi: AccountApi): AuthRepository =
        AuthRepository(
            authGateway = gateway,
            authApi = authApi,
            accountApi = accountApi,
            interestsApi = StubInterestsApi(),
            json = json
        )
}
