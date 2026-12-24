package com.zolie.app

import com.zolie.app.core.auth.AuthRepository
import com.zolie.app.core.auth.SessionManager
import com.zolie.app.core.auth.SessionState
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.network.SessionEvent
import com.zolie.app.core.network.SessionEventBus
import com.zolie.app.core.network.SessionExpiredException
import com.zolie.app.core.network.api.AccountApi
import com.zolie.app.core.preferences.AppLocale
import com.zolie.app.core.preferences.PreferencesRepository
import com.zolie.app.core.preferences.ThemeMode
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SessionManagerTest {
    private val json = NetworkClient.createJson()
    private var events = SessionEventBus()

    private fun sessionTest(block: suspend TestScope.() -> Unit) =
        runTest(UnconfinedTestDispatcher(), testBody = block)

    fun bootstrapReturnsUnauthenticatedWhenSignedOutAndNotGuest() = sessionTest {
        val prefs = FakePreferences()
        val gateway = RecordingAuthGateway(account = null)
        val manager = createManager(gateway, StubAccountApi(), prefs)

        val result = manager.bootstrap()
        assertEquals(SessionState.Unauthenticated, result)
    }

    @Test
    fun bootstrapReturnsGuestWhenSavedAsGuest() = sessionTest {
        val prefs = FakePreferences(initialGuest = true)
        val gateway = RecordingAuthGateway(account = null)
        val manager = createManager(gateway, StubAccountApi(), prefs)

        val result = manager.bootstrap()
        assertEquals(SessionState.Guest, result)
    }

    @Test
    fun bootstrapRoutesToNeedsProfileSyncOn403ProfileRequired() = sessionTest {
        val account = testAccount(email = "sreypich@zolie.app")
        val gateway = RecordingAuthGateway(account = account)
        val api = StubAccountApi(
            getMeHandler = { throw testHttpError(403, "PROFILE_REQUIRED", "Finish sign-up first.") }
        )
        val manager = createManager(gateway, api, FakePreferences())

        val result = manager.bootstrap()
        assertEquals(SessionState.NeedsProfileSync(account), result)
        assertFalse(gateway.signedOutCalled)
    }

    @Test
    fun bootstrapRoutesToSuspendedOn403Suspended() = sessionTest {
        val gateway = RecordingAuthGateway(account = testAccount(email = "sreypich@zolie.app"))
        val api = StubAccountApi(
            getMeHandler = { throw testHttpError(403, "ACCOUNT_SUSPENDED", "Suspended.") }
        )
        val manager = createManager(gateway, api, FakePreferences())

        val result = manager.bootstrap()
        assertEquals(SessionState.Suspended(null), result)
    }

    @Test
    fun bootstrapSignsOutStaleSessionOn401() = sessionTest {
        val gateway = RecordingAuthGateway(account = testAccount(email = "sreypich@zolie.app"))
        val api = StubAccountApi(
            getMeHandler = { throw testHttpError(401, "INVALID_TOKEN", "Expired.") }
        )
        val manager = createManager(gateway, api, FakePreferences())

        val result = manager.bootstrap()
        assertEquals(SessionState.Unauthenticated, result)
        assertTrue(gateway.signedOutCalled)
    }

    @Test
    fun bootstrapKeepsSessionAndReportsConnectionErrorOnNetworkDrop() = sessionTest {
        val gateway = RecordingAuthGateway(account = testAccount(email = "sreypich@zolie.app"))
        val api = StubAccountApi(getMeHandler = { throw IOException("No internet") })
        val manager = createManager(gateway, api, FakePreferences())

        val result = manager.bootstrap()
        assertTrue(result is SessionState.ConnectionError)
        assertFalse(gateway.signedOutCalled)
    }

    @Test
    fun bootstrapAuthenticatesAndSyncsThemeFromServer() = sessionTest {
        val prefs = FakePreferences()
        val account = testAccount(email = "sreypich@zolie.app")
        val me = testMe(theme = "dark")
        val gateway = RecordingAuthGateway(account = account)
        val api = StubAccountApi(getMeHandler = { me })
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
    fun profileSyncTransitionsThroughNeedsInterestsToAuthenticated() = sessionTest {
        val account = testAccount(email = "sreypich@zolie.app")
        val me = testMe()
        val gateway = RecordingAuthGateway(account = account)
        val manager = createManager(gateway, StubAccountApi(getMeHandler = { me }), FakePreferences())

        val afterSync = manager.onProfileSynced(me, showInterests = true)
        assertEquals(SessionState.NeedsInterests(account, me), afterSync)

        assertNull(manager.notice.value)

        manager.finishInterestsOnboarding()
        assertEquals(SessionState.Authenticated(account, me), manager.state.value)
        assertEquals(R.string.notice_welcome, manager.notice.value)
    }

    @Test
    fun updateCachedMeDuringNeedsInterestsPersistsAvatarIntoAuthenticated() = sessionTest {
        val account = testAccount(email = "sreypich@zolie.app")
        val initialMe = testMe()
        val withAvatar = initialMe.copy(avatarUrl = "https://r2.example.com/avatar.jpg")
        val gateway = RecordingAuthGateway(account = account)
        val manager = createManager(gateway, StubAccountApi(getMeHandler = { initialMe }), FakePreferences())

        manager.onProfileSynced(initialMe, showInterests = true)
        manager.updateCachedMe(withAvatar)
        assertEquals(SessionState.NeedsInterests(account, withAvatar), manager.state.value)

        manager.finishInterestsOnboarding()
        assertEquals(SessionState.Authenticated(account, withAvatar), manager.state.value)
    }

    @Test
    fun onFirebaseSignedInSurfacesFailureAndSignsOutOn401() = sessionTest {
        val account = testAccount(email = "sreypich@zolie.app")
        val gateway = RecordingAuthGateway(account = account)
        val api = StubAccountApi(
            getMeHandler = { throw testHttpError(401, "INVALID_TOKEN", "Expired.") }
        )
        val manager = createManager(gateway, api, FakePreferences())

        val result = manager.onFirebaseSignedIn(account)
        assertTrue(result is ApiResult.Failure)
        assertEquals(R.string.error_auth_session_rejected, (result as ApiResult.Failure).error.messageResId)
        assertEquals(SessionState.Unauthenticated, manager.state.value)
        assertTrue(gateway.signedOutCalled)
    }

    @Test
    fun onFirebaseSignedInRoutesToNeedsProfileSyncAndConnectionError() = sessionTest {
        val account = testAccount(email = "sreypich@zolie.app")
        val profileReqManager = createManager(
            RecordingAuthGateway(account),
            StubAccountApi(getMeHandler = { throw testHttpError(403, "PROFILE_REQUIRED", "Sync first.") }),
            FakePreferences()
        )
        val syncResult = profileReqManager.onFirebaseSignedIn(account)
        assertEquals(ApiResult.Success(SessionState.NeedsProfileSync(account)), syncResult)

        val offlineGateway = RecordingAuthGateway(account)
        val offlineManager = createManager(
            offlineGateway,
            StubAccountApi(getMeHandler = { throw IOException("Offline") }),
            FakePreferences()
        )
        val offlineResult = offlineManager.onFirebaseSignedIn(account)
        assertTrue(offlineResult is ApiResult.Success)
        val state = (offlineResult as ApiResult.Success).data as SessionState.ConnectionError
        assertEquals(R.string.error_network, state.messageResId)
        assertFalse(offlineGateway.signedOutCalled)
    }

    @Test
    fun onProfileSyncedPushesWelcomeLocaleAndPreservesLocalTheme() = sessionTest {
        val account = testAccount(email = "sreypich@zolie.app")
        val prefs = FakePreferences().apply {
            themeModeFlow.value = ThemeMode.DARK
            localeFlow.value = AppLocale.ENGLISH
        }
        val backendDefaultMe = testMe(theme = "system", locale = "km")
        var pushedLocale: String? = null
        val api = StubAccountApi(
            getMeHandler = { backendDefaultMe },
            updateSettingsHandler = { body ->
                pushedLocale = body.locale
                backendDefaultMe.settings.copy(locale = body.locale ?: backendDefaultMe.settings.locale)
            }
        )
        val manager = createManager(RecordingAuthGateway(account), api, prefs)

        val next = manager.onProfileSynced(backendDefaultMe, showInterests = true) as SessionState.NeedsInterests
        assertEquals("en", pushedLocale)
        assertEquals("en", next.me.settings.locale)
        assertEquals(ThemeMode.DARK, prefs.themeModeFlow.value)
    }

    @Test
    fun onProfileSyncedStillCompletesWhenLocalePushFails() = sessionTest {
        val account = testAccount(email = "sreypich@zolie.app")
        val prefs = FakePreferences().apply { localeFlow.value = AppLocale.ENGLISH }
        val backendDefaultMe = testMe(locale = "km")
        val api = StubAccountApi(
            getMeHandler = { backendDefaultMe },
            updateSettingsHandler = { throw IOException("Timeout") }
        )
        val manager = createManager(RecordingAuthGateway(account), api, prefs)

        val next = manager.onProfileSynced(backendDefaultMe, showInterests = true)
        assertEquals(SessionState.NeedsInterests(account, backendDefaultMe), next)
    }

    @Test
    fun bootstrapReturnsNeedsInterestsWhenInterestsAreStillPending() = sessionTest {
        val account = testAccount()
        val me = testMe()
        val prefs = FakePreferences().apply { pendingInterestsFlow.value = me.id }
        val manager = createManager(RecordingAuthGateway(account), StubAccountApi(getMeHandler = { me }), prefs)

        assertEquals(SessionState.NeedsInterests(account, me), manager.bootstrap())
    }

    @Test
    fun bootstrapIgnoresPendingInterestsOfAnotherUser() = sessionTest {
        val account = testAccount()
        val me = testMe()
        val prefs = FakePreferences().apply { pendingInterestsFlow.value = "someone-else" }
        val manager = createManager(RecordingAuthGateway(account), StubAccountApi(getMeHandler = { me }), prefs)

        assertEquals(SessionState.Authenticated(account, me), manager.bootstrap())
    }

    @Test
    fun pendingInterestsFlagFollowsOnboardingLifecycle() = sessionTest {
        val account = testAccount()
        val me = testMe()
        val prefs = FakePreferences()
        val gateway = RecordingAuthGateway(account)
        val manager = createManager(gateway, StubAccountApi(getMeHandler = { me }), prefs)

        manager.onProfileSynced(me, showInterests = true)
        assertEquals(me.id, prefs.pendingInterestsFlow.value)

        manager.finishInterestsOnboarding()
        runCurrent()
        assertNull(prefs.pendingInterestsFlow.value)

        manager.markInterestsPending(me.id)
        assertEquals(me.id, prefs.pendingInterestsFlow.value)

        manager.onProfileSynced(me, showInterests = false)
        assertNull(prefs.pendingInterestsFlow.value)
        assertTrue(manager.state.value is SessionState.Authenticated)

        manager.markInterestsPending(me.id)
        manager.logout(rememberLogin = false)
        assertNull(prefs.pendingInterestsFlow.value)
    }

    @Test
    fun expiredEventEndsSessionWhenServerConfirmsItIsDead() = sessionTest {
        val prefs = FakePreferences()
        val gateway = RecordingAuthGateway(testAccount())
        var dead = false
        val api = StubAccountApi(getMeHandler = {
            if (dead) throw testHttpError(401, "INVALID_TOKEN", "Expired.") else testMe()
        })
        val manager = createManager(gateway, api, prefs)
        manager.bootstrap()
        prefs.pendingInterestsFlow.value = "stale"
        dead = true

        events.emit(SessionEvent.Expired)

        assertEquals(SessionState.Unauthenticated, manager.state.value)
        assertEquals(R.string.notice_session_expired, manager.notice.value)
        assertTrue(gateway.signedOutCalled)
        assertNull(prefs.pendingInterestsFlow.value)
        assertFalse(prefs.guestFlow.value)

        manager.consumeNotice()
        assertNull(manager.notice.value)
    }

    @Test
    fun expiredEventIsIgnoredWhenSessionStillWorks() = sessionTest {
        val gateway = RecordingAuthGateway(testAccount())
        val manager = createManager(gateway, StubAccountApi(getMeHandler = { testMe() }), FakePreferences())
        manager.bootstrap()
        val before = manager.state.value

        events.emit(SessionEvent.Expired)

        assertEquals(before, manager.state.value)
        assertNull(manager.notice.value)
        assertFalse(gateway.signedOutCalled)
    }

    @Test
    fun expiredEventKeepsSessionOnPlainNetworkFailure() = sessionTest {
        val gateway = RecordingAuthGateway(testAccount())
        var offline = false
        val api = StubAccountApi(getMeHandler = { if (offline) throw IOException("offline") else testMe() })
        val manager = createManager(gateway, api, FakePreferences())
        manager.bootstrap()
        offline = true

        events.emit(SessionEvent.Expired)

        assertTrue(manager.state.value is SessionState.Authenticated)
        assertNull(manager.notice.value)
        assertFalse(gateway.signedOutCalled)
    }

    @Test
    fun expiredEventEndsSessionWhenTokenFetchReportsExpiredSession() = sessionTest {
        val gateway = RecordingAuthGateway(testAccount())
        var expired = false
        val api = StubAccountApi(getMeHandler = { if (expired) throw SessionExpiredException() else testMe() })
        val manager = createManager(gateway, api, FakePreferences())
        manager.bootstrap()
        expired = true

        events.emit(SessionEvent.Expired)

        assertEquals(SessionState.Unauthenticated, manager.state.value)
        assertEquals(R.string.notice_session_expired, manager.notice.value)
    }

    @Test
    fun expiredEventEndsSessionWhenFirebaseUserIsGone() = sessionTest {
        val gateway = RecordingAuthGateway(testAccount())
        val api = StubAccountApi(getMeHandler = { testMe() })
        val manager = createManager(gateway, api, FakePreferences())
        manager.bootstrap()
        gateway.account = null
        val callsBefore = api.getMeCalls

        events.emit(SessionEvent.Expired)

        assertEquals(SessionState.Unauthenticated, manager.state.value)
        assertEquals(R.string.notice_session_expired, manager.notice.value)
        assertEquals(callsBefore, api.getMeCalls)
    }

    @Test
    fun expiredEventIsIgnoredWhenNobodyIsSignedIn() = sessionTest {
        val api = StubAccountApi(getMeHandler = { throw testHttpError(401, "INVALID_TOKEN", "Expired.") })
        val manager = createManager(RecordingAuthGateway(null), api, FakePreferences(initialGuest = true))
        manager.bootstrap()
        assertEquals(SessionState.Guest, manager.state.value)

        events.emit(SessionEvent.Expired)

        assertEquals(SessionState.Guest, manager.state.value)
        assertEquals(0, api.getMeCalls)
        assertNull(manager.notice.value)
    }

    @Test
    fun firebaseSignedOutListenerTriggersSessionCheck() = sessionTest {
        val gateway = RecordingAuthGateway(testAccount())
        var dead = false
        val api = StubAccountApi(getMeHandler = {
            if (dead) throw testHttpError(401, "INVALID_TOKEN", "Expired.") else testMe()
        })
        val manager = createManager(gateway, api, FakePreferences())
        manager.bootstrap()
        dead = true

        gateway.capturedSignedOutListener!!.invoke()

        assertEquals(SessionState.Unauthenticated, manager.state.value)
        assertEquals(R.string.notice_session_expired, manager.notice.value)
    }

    @Test
    fun suspendedEventRefreshesIntoSuspendedWithProfile() = sessionTest {
        val gateway = RecordingAuthGateway(testAccount())
        var suspended = false
        val api = StubAccountApi(getMeHandler = { testMe(status = if (suspended) "suspended" else "active") })
        val manager = createManager(gateway, api, FakePreferences())
        manager.bootstrap()
        suspended = true

        events.emit(SessionEvent.Suspended)

        assertEquals(SessionState.Suspended(testMe(status = "suspended")), manager.state.value)
        assertNull(manager.notice.value)
    }

    @Test
    fun suspendedEventFallsBackToSuspendedWithoutProfileWhenMeIsForbidden() = sessionTest {
        val gateway = RecordingAuthGateway(testAccount())
        var suspended = false
        val api = StubAccountApi(getMeHandler = {
            if (suspended) throw testHttpError(403, "ACCOUNT_SUSPENDED", "Suspended.") else testMe()
        })
        val manager = createManager(gateway, api, FakePreferences())
        manager.bootstrap()
        suspended = true

        events.emit(SessionEvent.Suspended)

        assertEquals(SessionState.Suspended(null), manager.state.value)
    }

    @Test
    fun suspendedEventIsIgnoredWhenNotAuthenticated() = sessionTest {
        val api = StubAccountApi(getMeHandler = { testMe(status = "suspended") })
        val manager = createManager(RecordingAuthGateway(null), api, FakePreferences())
        manager.bootstrap()

        events.emit(SessionEvent.Suspended)

        assertEquals(SessionState.Unauthenticated, manager.state.value)
        assertEquals(0, api.getMeCalls)
    }

    @Test
    fun passwordRenewalSuppressesSessionEndChecks() = sessionTest {
        val gateway = RecordingAuthGateway(testAccount())
        var rejectMe = false
        val api = StubAccountApi(getMeHandler = {
            if (rejectMe) throw testHttpError(401, "INVALID_TOKEN", "Expired.") else testMe()
        })
        val manager = createManager(gateway, api, FakePreferences())
        manager.bootstrap()

        val renewal = async { manager.changePassword("OldPass1!", "NewPass1!", revokeOtherDevices = true) }
        runCurrent()
        assertFalse(renewal.isCompleted)

        rejectMe = true
        events.emit(SessionEvent.Expired)
        gateway.capturedSignedOutListener!!.invoke()
        assertTrue(manager.state.value is SessionState.Authenticated)
        assertNull(manager.notice.value)
        assertFalse(gateway.signedOutCalled)

        advanceTimeBy(1_500)
        runCurrent()
        assertTrue(renewal.isCompleted)
        assertFalse((renewal.await() as ApiResult.Success).data.needsLogin)
        assertTrue(manager.state.value is SessionState.Authenticated)
        assertNull(manager.notice.value)
    }

    @Test
    fun changePasswordEndsSessionWithNoticeWhenRenewalNeedsLogin() = sessionTest {
        val gateway = RecordingAuthGateway(testAccount(email = null))
        val prefs = FakePreferences()
        val manager = createManager(gateway, StubAccountApi(getMeHandler = { testMe() }), prefs)
        manager.bootstrap()
        prefs.pendingInterestsFlow.value = "stale"

        val result = manager.changePassword("OldPass1!", "NewPass1!", revokeOtherDevices = true)

        assertTrue((result as ApiResult.Success).data.needsLogin)
        assertEquals(SessionState.Unauthenticated, manager.state.value)
        assertEquals(R.string.notice_password_changed_login_again, manager.notice.value)
        assertTrue(gateway.signedOutCalled)
        assertNull(prefs.pendingInterestsFlow.value)
    }

    @Test
    fun changePasswordKeepsSessionWhenNoRevokeRequested() = sessionTest {
        val gateway = RecordingAuthGateway(testAccount())
        val manager = createManager(gateway, StubAccountApi(getMeHandler = { testMe() }), FakePreferences())
        manager.bootstrap()

        val result = manager.changePassword("OldPass1!", "NewPass1!", revokeOtherDevices = false)

        assertFalse((result as ApiResult.Success).data.needsLogin)
        assertTrue(manager.state.value is SessionState.Authenticated)
        assertNull(manager.notice.value)
    }

    @Test
    fun signInRunsInAppScopeAndResolvesSession() = sessionTest {
        val account = testAccount()
        val me = testMe()
        val prefs = FakePreferences(initialGuest = true)
        val manager = createManager(RecordingAuthGateway(account), StubAccountApi(getMeHandler = { me }), prefs)

        val result = manager.signIn { ApiResult.Success(account) }

        assertEquals(ApiResult.Success<SessionState>(SessionState.Authenticated(account, me)), result)
        assertFalse(prefs.guestFlow.value)
    }

    @Test
    fun signInFailureIsReturnedWithoutChangingState() = sessionTest {
        val failure = ApiResult.Failure(AppError.Auth("nope"))
        val manager = createManager(RecordingAuthGateway(null), StubAccountApi(), FakePreferences())
        manager.bootstrap()

        val result = manager.signIn { failure }

        assertEquals(failure, result)
        assertEquals(SessionState.Unauthenticated, manager.state.value)
    }

    @Test
    fun signInSurvivesCancellationOfTheCaller() = sessionTest {
        val account = testAccount()
        val me = testMe()
        val manager = createManager(RecordingAuthGateway(account), StubAccountApi(getMeHandler = { me }), FakePreferences())

        val caller = launch {
            manager.signIn {
                delay(100)
                ApiResult.Success(account)
            }
        }
        runCurrent()
        caller.cancel()
        advanceTimeBy(100)
        runCurrent()

        assertEquals(SessionState.Authenticated(account, me), manager.state.value)
    }

    @Test
    fun logoutRunsHooksBeforeFirebaseSignOut() = sessionTest {
        val gateway = RecordingAuthGateway(testAccount())
        val manager = createManager(gateway, StubAccountApi(), FakePreferences())
        var signedInDuringHook: Boolean? = null
        manager.addSignOutHook { signedInDuringHook = gateway.currentAccount() != null && !gateway.signedOutCalled }

        manager.logout(rememberLogin = false)

        assertEquals(true, signedInDuringHook)
        assertTrue(gateway.signedOutCalled)
        assertEquals(SessionState.Unauthenticated, manager.state.value)
    }

    @Test
    fun throwingHookDoesNotStopLogout() = sessionTest {
        val gateway = RecordingAuthGateway(testAccount())
        val manager = createManager(gateway, StubAccountApi(), FakePreferences())
        var secondRan = false
        manager.addSignOutHook { throw IllegalStateException("boom") }
        manager.addSignOutHook { secondRan = true }

        manager.logout(rememberLogin = false)

        assertTrue(secondRan)
        assertTrue(gateway.signedOutCalled)
        assertEquals(SessionState.Unauthenticated, manager.state.value)
    }

    @Test
    fun hangingHookIsCutOffAfterFourSeconds() = sessionTest {
        val gateway = RecordingAuthGateway(testAccount())
        val manager = createManager(gateway, StubAccountApi(), FakePreferences())
        manager.addSignOutHook { delay(60_000) }
        val start = currentTime

        manager.logout(rememberLogin = false)

        assertEquals(4_000L, currentTime - start)
        assertTrue(gateway.signedOutCalled)
        assertEquals(SessionState.Unauthenticated, manager.state.value)
    }

    @Test
    fun sessionExpiredPathDoesNotRunHooks() = sessionTest {
        val gateway = RecordingAuthGateway(testAccount())
        var dead = false
        val api = StubAccountApi(getMeHandler = {
            if (dead) throw testHttpError(401, "INVALID_TOKEN", "Expired.") else testMe()
        })
        val manager = createManager(gateway, api, FakePreferences())
        manager.bootstrap()
        var hookRuns = 0
        manager.addSignOutHook { hookRuns++ }
        dead = true

        events.emit(SessionEvent.Expired)

        assertEquals(SessionState.Unauthenticated, manager.state.value)
        assertTrue(gateway.signedOutCalled)
        assertEquals(0, hookRuns)
    }

    private fun TestScope.createManager(
        gateway: RecordingAuthGateway,
        accountApi: AccountApi,
        prefs: PreferencesRepository
    ): SessionManager {
        events = SessionEventBus()
        val repo = AuthRepository(
            authGateway = gateway,
            authApi = RecordingAuthApi(),
            accountApi = accountApi,
            interestsApi = StubInterestsApi(),
            json = json
        )
        return SessionManager(repo, prefs, events, backgroundScope)
    }
}
