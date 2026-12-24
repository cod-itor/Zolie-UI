package com.zolie.app

import com.zolie.app.core.auth.AccountExistsException
import com.zolie.app.core.auth.AccountLinkRules
import com.zolie.app.core.auth.AuthRepository
import com.zolie.app.core.auth.LoginOption
import com.zolie.app.core.auth.PendingLink
import com.zolie.app.core.auth.SessionManager
import com.zolie.app.core.auth.SessionState
import com.zolie.app.core.auth.SignInMethod
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.network.SessionEventBus
import com.zolie.app.core.network.parseErrorBody
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountLinkTest {
    private val json = NetworkClient.createJson()
    private val conflict = AppError.Api(409, "EMAIL_ALREADY_REGISTERED", "Email already registered.", methods = listOf("password"))

    private fun linkTest(block: suspend TestScope.() -> Unit) = runTest(UnconfinedTestDispatcher(), testBody = block)

    private fun TestScope.manager(gateway: RecordingAuthGateway, prefs: FakePreferences = FakePreferences()): Pair<SessionManager, AuthRepository> {
        val repo = AuthRepository(
            authGateway = gateway,
            authApi = RecordingAuthApi(),
            accountApi = StubAccountApi(getMeHandler = { testMe() }),
            interestsApi = StubInterestsApi(),
            json = json
        )
        return SessionManager(repo, prefs, SessionEventBus(), backgroundScope) to repo
    }

    @Test
    fun googleCollisionKeepsTheGoogleTokenAndEmail() {
        val error = AppError.Auth("exists", AccountExistsException("dita@gmail.com"))
        assertEquals(PendingLink("dita@gmail.com", googleIdToken = "g-token"), AccountLinkRules.fromGoogleCollision(error, "g-token"))
        assertNull(AccountLinkRules.fromGoogleCollision(AppError.Auth("wrong password"), "g-token"))
    }

    @Test
    fun syncConflictReadsTheExistingMethods() {
        val link = AccountLinkRules.fromSyncConflict(conflict, testAccount(hasPassword = false, hasGoogle = true), "g-token")!!
        assertEquals(setOf(SignInMethod.PASSWORD), link.methods)
        assertEquals("g-token", link.googleIdToken)
        assertNull(AccountLinkRules.fromSyncConflict(AppError.Api(409, "USERNAME_TAKEN", "Taken."), testAccount(), null))
    }

    @Test
    fun syncConflictWithoutGoogleNeedsNoLink() {
        val link = AccountLinkRules.fromSyncConflict(conflict, testAccount(hasPassword = true), "old-token")!!
        assertNull(link.googleIdToken)
    }

    @Test
    fun loginOptionsFollowTheExistingMethods() {
        assertEquals(listOf(LoginOption.PASSWORD, LoginOption.EMAIL_CODE), AccountLinkRules.options(PendingLink("a@b.com")))
        assertEquals(listOf(LoginOption.EMAIL_CODE, LoginOption.GOOGLE), AccountLinkRules.options(PendingLink("a@b.com", setOf(SignInMethod.GOOGLE))))
        assertEquals(listOf(LoginOption.PASSWORD), AccountLinkRules.options(PendingLink(null, setOf(SignInMethod.PHONE))))
    }

    @Test
    fun linksOnlyIntoTheSameEmailWithoutGoogle() {
        val link = PendingLink("Dita@Gmail.com", googleIdToken = "g")
        assertTrue(AccountLinkRules.shouldLink(link, testAccount(email = "dita@gmail.com")))
        assertFalse(AccountLinkRules.shouldLink(link, testAccount(email = "other@gmail.com")))
        assertFalse(AccountLinkRules.shouldLink(link, testAccount(email = "dita@gmail.com", hasGoogle = true)))
        assertFalse(AccountLinkRules.shouldLink(PendingLink("dita@gmail.com"), testAccount(email = "dita@gmail.com")))
        assertFalse(AccountLinkRules.shouldLink(null, testAccount()))
    }

    @Test
    fun theLastMethodCannotBeDisconnected() {
        assertFalse(AccountLinkRules.canDisconnect(testAccount(hasPassword = true), SignInMethod.PASSWORD))
        assertTrue(AccountLinkRules.canDisconnect(testAccount(hasPassword = true, hasGoogle = true), SignInMethod.GOOGLE))
        assertFalse(AccountLinkRules.canDisconnect(testAccount(hasPassword = true, hasGoogle = true), SignInMethod.PHONE))
        assertTrue(AccountLinkRules.shouldDeleteStrayUser(testAccount(hasPassword = false, hasGoogle = true)))
        assertFalse(AccountLinkRules.shouldDeleteStrayUser(testAccount(hasPassword = true, hasGoogle = true)))
    }

    @Test
    fun errorBodyKeepsTheMethods() {
        val body = """{"status":409,"code":"EMAIL_ALREADY_REGISTERED","message":"Already registered.","methods":["password","google.com"]}"""
        val error = parseErrorBody(json, 409, body)
        assertTrue(error.isEmailAlreadyRegistered)
        assertEquals(listOf("password", "google.com"), error.methods)
    }

    @Test
    fun conflictOnSyncDeletesTheStrayUserAndAsksToLogIn() = linkTest {
        val gateway = RecordingAuthGateway(testAccount(hasPassword = false, hasGoogle = true))
        val (manager, repo) = manager(gateway)
        repo.signInWithGoogleIdToken("g-token")

        assertTrue(manager.onEmailAlreadyRegistered(conflict))

        assertEquals(1, gateway.deleteCalls)
        assertTrue(gateway.signedOutCalled)
        assertEquals(SessionState.Unauthenticated, manager.state.value)
        assertEquals(PendingLink("sreypich@gmail.com", setOf(SignInMethod.PASSWORD), "g-token"), manager.pendingLink.value)
        assertNull(manager.notice.value)
    }

    @Test
    fun conflictKeepsAUserThatHasOtherSignInMethods() = linkTest {
        val gateway = RecordingAuthGateway(testAccount(hasPassword = true, hasPhone = true))
        val (manager, _) = manager(gateway)

        assertTrue(manager.onEmailAlreadyRegistered(conflict))
        assertEquals(0, gateway.deleteCalls)
        assertTrue(gateway.signedOutCalled)
    }

    @Test
    fun otherErrorsAreNotAConflict() = linkTest {
        val gateway = RecordingAuthGateway(testAccount())
        val (manager, _) = manager(gateway)
        assertFalse(manager.onEmailAlreadyRegistered(AppError.Api(409, "USERNAME_TAKEN", "Taken.")))
        assertFalse(gateway.signedOutCalled)
        assertNull(manager.pendingLink.value)
    }

    @Test
    fun loginAfterCollisionConnectsGoogle() = linkTest {
        val gateway = RecordingAuthGateway()
        val (manager, _) = manager(gateway)
        manager.showAccountExists(PendingLink("sreypich@gmail.com", googleIdToken = "g-token"))
        gateway.account = testAccount(hasPassword = true)

        val result = manager.onFirebaseSignedIn(gateway.account!!)

        assertTrue(result is ApiResult.Success)
        assertEquals("g-token", gateway.linkedGoogleToken)
        assertEquals(R.string.notice_google_connected, manager.notice.value)
        assertNull(manager.pendingLink.value)
        assertTrue((manager.state.value as SessionState.Authenticated).account.hasGoogleProvider)
    }

    @Test
    fun failedLinkStillLogsInAndSaysSo() = linkTest {
        val gateway = RecordingAuthGateway()
        gateway.linkGoogleResult = ApiResult.Failure(AppError.Auth("nope"))
        val (manager, _) = manager(gateway)
        manager.showAccountExists(PendingLink("sreypich@gmail.com", googleIdToken = "g-token"))
        gateway.account = testAccount()

        manager.onFirebaseSignedIn(gateway.account!!)

        assertTrue(manager.state.value is SessionState.Authenticated)
        assertEquals(R.string.notice_google_connect_failed, manager.notice.value)
    }

    @Test
    fun loginWithADifferentEmailDoesNotLink() = linkTest {
        val gateway = RecordingAuthGateway()
        val (manager, _) = manager(gateway)
        manager.showAccountExists(PendingLink("dita@gmail.com", googleIdToken = "g-token"))
        gateway.account = testAccount(email = "someone@else.com")

        manager.onFirebaseSignedIn(gateway.account!!)

        assertNull(gateway.linkedGoogleToken)
        assertNull(manager.pendingLink.value)
    }
}
