package com.zolie.app

import android.app.Activity
import com.zolie.app.core.auth.AuthGateway
import com.zolie.app.core.auth.AuthRepository
import com.zolie.app.core.auth.FirebaseAuthAccount
import com.zolie.app.core.auth.PhoneOtpEvent
import com.zolie.app.core.auth.SessionManager
import com.zolie.app.core.auth.SessionState
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.network.api.AccountApi
import com.zolie.app.core.network.api.AuthApi
import com.zolie.app.core.network.api.InterestsApi
import com.zolie.app.core.network.dto.AvailabilityResponseDto
import com.zolie.app.core.network.dto.DatingSummaryDto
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
import com.zolie.app.core.preferences.AppLocale
import com.zolie.app.core.preferences.PreferencesRepository
import com.zolie.app.core.preferences.ThemeMode
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response

class SessionManagerTest {
    private val json = NetworkClient.createJson()

    @Test
    fun bootstrapReturnsUnauthenticatedWhenSignedOutAndNotGuest() = runTest {
        val prefs = FakePreferences()
        val gateway = FakeAuthGateway(account = null)
        val manager = createManager(gateway, FakeAccountApi(), prefs)

        val result = manager.bootstrap()
        assertEquals(SessionState.Unauthenticated, result)
    }

    @Test
    fun bootstrapReturnsGuestWhenSavedAsGuest() = runTest {
        val prefs = FakePreferences(initialGuest = true)
        val gateway = FakeAuthGateway(account = null)
        val manager = createManager(gateway, FakeAccountApi(), prefs)

        val result = manager.bootstrap()
        assertEquals(SessionState.Guest, result)
    }

    @Test
    fun bootstrapRoutesToNeedsProfileSyncOn403ProfileRequired() = runTest {
        val account = sampleAccount()
        val gateway = FakeAuthGateway(account = account)
        val api = FakeAccountApi(
            getMeHandler = { throw httpError(403, "PROFILE_REQUIRED", "Finish sign-up first.") }
        )
        val manager = createManager(gateway, api, FakePreferences())

        val result = manager.bootstrap()
        assertEquals(SessionState.NeedsProfileSync(account), result)
        assertFalse(gateway.signedOutCalled)
    }

    @Test
    fun bootstrapRoutesToSuspendedOn403Suspended() = runTest {
        val gateway = FakeAuthGateway(account = sampleAccount())
        val api = FakeAccountApi(
            getMeHandler = { throw httpError(403, "ACCOUNT_SUSPENDED", "Suspended.") }
        )
        val manager = createManager(gateway, api, FakePreferences())

        val result = manager.bootstrap()
        assertEquals(SessionState.Suspended(null), result)
    }

    @Test
    fun bootstrapSignsOutStaleSessionOn401() = runTest {
        val gateway = FakeAuthGateway(account = sampleAccount())
        val api = FakeAccountApi(
            getMeHandler = { throw httpError(401, "INVALID_TOKEN", "Expired.") }
        )
        val manager = createManager(gateway, api, FakePreferences())

        val result = manager.bootstrap()
        assertEquals(SessionState.Unauthenticated, result)
        assertTrue(gateway.signedOutCalled)
    }

    @Test
    fun bootstrapKeepsSessionAndReportsConnectionErrorOnNetworkDrop() = runTest {
        val gateway = FakeAuthGateway(account = sampleAccount())
        val api = FakeAccountApi(getMeHandler = { throw IOException("No internet") })
        val manager = createManager(gateway, api, FakePreferences())

        val result = manager.bootstrap()
        assertTrue(result is SessionState.ConnectionError)
        assertFalse(gateway.signedOutCalled)
    }

    @Test
    fun bootstrapAuthenticatesAndSyncsThemeFromServer() = runTest {
        val prefs = FakePreferences()
        val account = sampleAccount()
        val me = sampleMe(theme = "dark")
        val gateway = FakeAuthGateway(account = account)
        val api = FakeAccountApi(getMeHandler = { me })
        val manager = createManager(gateway, api, prefs)

        val result = manager.bootstrap()
        assertEquals(SessionState.Authenticated(account, me), result)
        assertEquals(ThemeMode.DARK, prefs.themeModeFlow.value)

        // Logout remembering login keeps username
        manager.logout(rememberLogin = true)
        assertEquals(SessionState.Unauthenticated, manager.state.value)
        assertEquals("sreypich.k", prefs.rememberedLoginFlow.value)
        assertTrue(gateway.signedOutCalled)

        // Logout without remembering clears it
        manager.logout(rememberLogin = false)
        assertNull(prefs.rememberedLoginFlow.value)
    }

    @Test
    fun profileSyncTransitionsThroughNeedsInterestsToAuthenticated() = runTest {
        val account = sampleAccount()
        val me = sampleMe()
        val gateway = FakeAuthGateway(account = account)
        val manager = createManager(gateway, FakeAccountApi(getMeHandler = { me }), FakePreferences())

        val afterSync = manager.onProfileSynced(me, showInterests = true)
        assertEquals(SessionState.NeedsInterests(account, me), afterSync)

        manager.finishInterestsOnboarding()
        assertEquals(SessionState.Authenticated(account, me), manager.state.value)
    }

    @Test
    fun updateCachedMeDuringNeedsInterestsPersistsAvatarIntoAuthenticated() = runTest {
        val account = sampleAccount()
        val initialMe = sampleMe()
        val withAvatar = initialMe.copy(avatarUrl = "https://r2.example.com/avatar.jpg")
        val gateway = FakeAuthGateway(account = account)
        val manager = createManager(gateway, FakeAccountApi(getMeHandler = { initialMe }), FakePreferences())

        manager.onProfileSynced(initialMe, showInterests = true)
        manager.updateCachedMe(withAvatar)
        assertEquals(SessionState.NeedsInterests(account, withAvatar), manager.state.value)

        manager.finishInterestsOnboarding()
        assertEquals(SessionState.Authenticated(account, withAvatar), manager.state.value)
    }

    @Test
    fun onFirebaseSignedInSurfacesFailureAndSignsOutOn401() = runTest {
        val account = sampleAccount()
        val gateway = FakeAuthGateway(account = account)
        val api = FakeAccountApi(
            getMeHandler = { throw httpError(401, "INVALID_TOKEN", "Expired.") }
        )
        val manager = createManager(gateway, api, FakePreferences())

        val result = manager.onFirebaseSignedIn(account)
        assertTrue(result is ApiResult.Failure)
        assertEquals(R.string.error_auth_session_rejected, (result as ApiResult.Failure).error.messageResId)
        assertEquals(SessionState.Unauthenticated, manager.state.value)
        assertTrue(gateway.signedOutCalled)
    }

    @Test
    fun onFirebaseSignedInRoutesToNeedsProfileSyncAndConnectionError() = runTest {
        val account = sampleAccount()
        val profileReqManager = createManager(
            FakeAuthGateway(account),
            FakeAccountApi(getMeHandler = { throw httpError(403, "PROFILE_REQUIRED", "Sync first.") }),
            FakePreferences()
        )
        val syncResult = profileReqManager.onFirebaseSignedIn(account)
        assertEquals(ApiResult.Success(SessionState.NeedsProfileSync(account)), syncResult)

        val offlineGateway = FakeAuthGateway(account)
        val offlineManager = createManager(
            offlineGateway,
            FakeAccountApi(getMeHandler = { throw IOException("Offline") }),
            FakePreferences()
        )
        val offlineResult = offlineManager.onFirebaseSignedIn(account)
        assertTrue(offlineResult is ApiResult.Success)
        val state = (offlineResult as ApiResult.Success).data as SessionState.ConnectionError
        assertEquals(R.string.error_network, state.messageResId)
        assertFalse(offlineGateway.signedOutCalled)
    }

    @Test
    fun onProfileSyncedPushesWelcomeLocaleAndPreservesLocalTheme() = runTest {
        val account = sampleAccount()
        val prefs = FakePreferences().apply {
            themeModeFlow.value = ThemeMode.DARK
            localeFlow.value = AppLocale.ENGLISH
        }
        val backendDefaultMe = sampleMe(theme = "system", locale = "km")
        var pushedLocale: String? = null
        val api = FakeAccountApi(
            getMeHandler = { backendDefaultMe },
            updateSettingsHandler = { body ->
                pushedLocale = body.locale
                backendDefaultMe.settings.copy(locale = body.locale ?: backendDefaultMe.settings.locale)
            }
        )
        val manager = createManager(FakeAuthGateway(account), api, prefs)

        val next = manager.onProfileSynced(backendDefaultMe, showInterests = true) as SessionState.NeedsInterests
        assertEquals("en", pushedLocale)
        assertEquals("en", next.me.settings.locale)
        assertEquals(ThemeMode.DARK, prefs.themeModeFlow.value)
    }

    @Test
    fun onProfileSyncedStillCompletesWhenLocalePushFails() = runTest {
        val account = sampleAccount()
        val prefs = FakePreferences().apply { localeFlow.value = AppLocale.ENGLISH }
        val backendDefaultMe = sampleMe(locale = "km")
        val api = FakeAccountApi(
            getMeHandler = { backendDefaultMe },
            updateSettingsHandler = { throw IOException("Timeout") }
        )
        val manager = createManager(FakeAuthGateway(account), api, prefs)

        val next = manager.onProfileSynced(backendDefaultMe, showInterests = true)
        assertEquals(SessionState.NeedsInterests(account, backendDefaultMe), next)
    }

    private fun createManager(
        gateway: AuthGateway,
        accountApi: AccountApi,
        prefs: PreferencesRepository
    ): SessionManager {
        val repo = AuthRepository(
            authGateway = gateway,
            authApi = FakeAuthApi(),
            accountApi = accountApi,
            interestsApi = FakeInterestsApi(),
            json = json
        )
        return SessionManager(repo, prefs)
    }

    private fun httpError(status: Int, code: String, message: String): HttpException {
        val body = """{"status":$status,"code":"$code","message":"$message"}"""
            .toResponseBody("application/problem+json".toMediaType())
        return HttpException(Response.error<MeDto>(status, body))
    }

    private fun sampleAccount() = FirebaseAuthAccount(
        uid = "uid-1",
        email = "sreypich@zolie.app",
        phoneNumber = null,
        displayName = "Sreypich",
        isEmailVerified = true,
        hasPasswordProvider = true,
        hasGoogleProvider = false,
        hasPhoneProvider = false
    )

    private fun sampleMe(theme: String = "light", locale: String = "en") = MeDto(
        id = "user-uuid-1",
        username = "sreypich.k",
        displayName = "Sreypich Kim",
        email = "sreypich@zolie.app",
        accountType = "public",
        role = "user",
        status = "active",
        ageGroup = "adult",
        settings = SettingsDto(
            isPrivate = false,
            showOnlineStatus = true,
            readReceipts = true,
            dataSaver = false,
            hideDatingFromFollowing = false,
            whoCanMessage = "followers",
            whoCanMention = "everyone",
            storyRepliesFrom = "followers",
            theme = theme,
            locale = locale
        ),
        dating = DatingSummaryDto(eligible = true, status = null),
        createdAt = "2026-12-01T00:00:00Z"
    )
}

private class FakePreferences(initialGuest: Boolean = false) : PreferencesRepository {
    val themeModeFlow = MutableStateFlow(ThemeMode.SYSTEM)
    val localeFlow = MutableStateFlow(AppLocale.ENGLISH)
    val guestFlow = MutableStateFlow(initialGuest)
    val rememberedLoginFlow = MutableStateFlow<String?>(null)

    override val themeMode: Flow<ThemeMode> = themeModeFlow
    override val locale: Flow<AppLocale> = localeFlow
    override val isGuest: Flow<Boolean> = guestFlow
    override val rememberedLogin: Flow<String?> = rememberedLoginFlow

    override suspend fun setThemeMode(mode: ThemeMode) { themeModeFlow.value = mode }
    override suspend fun setLocale(locale: AppLocale) { localeFlow.value = locale }
    override suspend fun setGuest(guest: Boolean) { guestFlow.value = guest }
    override suspend fun setRememberedLogin(identifier: String?) { rememberedLoginFlow.value = identifier }
    override suspend fun isGuestNow(): Boolean = guestFlow.value
}

private class FakeAuthGateway(var account: FirebaseAuthAccount?) : AuthGateway {
    var signedOutCalled = false

    override fun currentAccount(): FirebaseAuthAccount? = account
    override suspend fun getIdToken(forceRefresh: Boolean): String? = account?.let { "fake-token" }
    override suspend fun reloadCurrentAccount(): ApiResult<FirebaseAuthAccount?> = ApiResult.Success(account)
    override suspend fun signInWithEmail(email: String, password: String): ApiResult<FirebaseAuthAccount> =
        ApiResult.Success(requireNotNull(account))
    override suspend fun signUpWithEmail(email: String, password: String): ApiResult<FirebaseAuthAccount> =
        ApiResult.Success(requireNotNull(account))
    override suspend fun signInWithGoogleIdToken(idToken: String): ApiResult<FirebaseAuthAccount> =
        ApiResult.Success(requireNotNull(account))
    override fun sendPhoneOtp(
        activity: Activity,
        phoneE164: String,
        forceResend: Boolean,
        onEvent: (PhoneOtpEvent) -> Unit
    ) {}
    override suspend fun verifyPhoneOtp(verificationId: String, code: String): ApiResult<FirebaseAuthAccount> =
        ApiResult.Success(requireNotNull(account))
    override suspend fun sendPasswordResetEmail(email: String): ApiResult<Unit> = ApiResult.Success(Unit)
    override suspend fun sendEmailVerification(): ApiResult<Unit> = ApiResult.Success(Unit)
    override suspend fun reauthenticateWithPassword(password: String): ApiResult<Unit> = ApiResult.Success(Unit)
    override suspend fun updatePassword(currentPassword: String?, newPassword: String): ApiResult<Unit> = ApiResult.Success(Unit)
    override fun signOut() {
        signedOutCalled = true
        account = null
    }
}

private class FakeAuthApi : AuthApi {
    override suspend fun checkUsername(username: String) = AvailabilityResponseDto(username, true)
    override suspend fun resolveLogin(body: ResolveLoginRequestDto) = ResolveLoginResponseDto("${body.username}@zolie.app")
}

private class FakeAccountApi(
    private val getMeHandler: suspend () -> MeDto = { error("Not configured") },
    private val updateSettingsHandler: (suspend (UpdateSettingsRequestDto) -> SettingsDto)? = null
) : AccountApi {
    override suspend fun sync(body: SyncRequestDto): MeDto = getMeHandler()
    override suspend fun getMe(): MeDto = getMeHandler()
    override suspend fun updateProfile(body: UpdateProfileRequestDto): MeDto = getMeHandler()
    override suspend fun requestDeletion(body: DeletionRequestDto?) = DeletionResponseDto("2027-01-01T00:00:00Z")
    override suspend fun cancelDeletion(): Response<Unit> = Response.success(Unit)
    override suspend fun revokeOtherSessions(): Response<Unit> = Response.success(Unit)
    override suspend fun deleteAccountNow(): Response<Unit> = Response.success(Unit)
    override suspend fun getSettings(): SettingsDto = getMeHandler().settings
    override suspend fun updateSettings(body: UpdateSettingsRequestDto): SettingsDto =
        updateSettingsHandler?.invoke(body) ?: getMeHandler().settings
    override suspend fun listDevices(): List<DeviceDto> = emptyList()
}

private class FakeInterestsApi : InterestsApi {
    override suspend fun listAll(): List<InterestDto> = emptyList()
    override suspend fun listMine(): List<InterestDto> = emptyList()
    override suspend fun replaceMine(body: UpdateInterestsRequestDto): List<InterestDto> = emptyList()
}