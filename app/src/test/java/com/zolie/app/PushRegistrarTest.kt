package com.zolie.app

import com.zolie.app.core.auth.SessionState
import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.network.dto.DeviceRegistrationDto
import com.zolie.app.core.push.PushRegistrar
import com.zolie.app.core.push.PushTarget
import com.zolie.app.core.push.PushTokenSource
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class FakePushTokenSource(var token: String? = "tok-1") : PushTokenSource {
    var tokenCalls = 0
    var deleteCalls = 0
    var tokenHandler: (suspend () -> String?)? = null
    var deleteThrows: Throwable? = null

    override suspend fun token(): String? {
        tokenCalls++
        return tokenHandler?.invoke() ?: token
    }

    override suspend fun deleteToken() {
        deleteCalls++
        deleteThrows?.let { throw it }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class PushRegistrarTest {
    private val json = NetworkClient.createJson()
    private val delays = listOf(100L, 200L)

    private class Env(
        val api: StubAccountApi,
        val source: FakePushTokenSource,
        val registrar: PushRegistrar
    )

    private fun TestScope.env(token: String? = "tok-1"): Env {
        val api = StubAccountApi()
        val source = FakePushTokenSource(token)
        val registrar = PushRegistrar(
            accountApi = api,
            tokenSource = source,
            json = json,
            deviceName = "Test Phone",
            dispatcher = StandardTestDispatcher(testScheduler),
            retryDelaysMs = delays
        )
        return Env(api, source, registrar)
    }

    private fun pushTest(block: suspend TestScope.() -> Unit) = runTest(testBody = block)

    private fun serverError(status: Int): Response<Unit> =
        testErrorResponse(status, "ERR", "failed")

    @Test
    fun activeTargetRegistersTokenWithDeviceName() = pushTest {
        val e = env()
        e.registrar.applyTarget(PushTarget.Active("u1"))
        advanceUntilIdle()
        assertEquals(listOf(DeviceRegistrationDto("tok-1", "Test Phone")), e.api.registeredDevices)
    }

    @Test
    fun networkErrorRetriesAfterConfiguredDelays() = pushTest {
        val e = env()
        val times = mutableListOf<Long>()
        e.api.registerHandler = {
            times += currentTime
            if (times.size < 3) throw IOException("offline") else Response.success(Unit)
        }
        e.registrar.applyTarget(PushTarget.Active("u1"))
        runCurrent()
        assertEquals(1, e.api.registeredDevices.size)
        advanceTimeBy(99)
        runCurrent()
        assertEquals(1, e.api.registeredDevices.size)
        advanceTimeBy(1)
        runCurrent()
        assertEquals(2, e.api.registeredDevices.size)
        advanceTimeBy(200)
        runCurrent()
        assertEquals(3, e.api.registeredDevices.size)
        assertEquals(listOf(0L, 100L, 300L), times)
        advanceUntilIdle()
        assertEquals(3, e.api.registeredDevices.size)
    }

    @Test
    fun serverErrorAndRateLimitRetry() = pushTest {
        listOf(500, 503, 429).forEach { status ->
            val e = env()
            e.api.registerHandler = { if (e.api.registeredDevices.size == 1) serverError(status) else Response.success(Unit) }
            e.registrar.applyTarget(PushTarget.Active("u1"))
            advanceUntilIdle()
            assertEquals("status $status", 2, e.api.registeredDevices.size)
        }
    }

    @Test
    fun clientErrorDoesNotRetry() = pushTest {
        listOf(400, 401, 404).forEach { status ->
            val e = env()
            e.api.registerHandler = { serverError(status) }
            e.registrar.applyTarget(PushTarget.Active("u1"))
            advanceUntilIdle()
            assertEquals("status $status", 1, e.api.registeredDevices.size)
        }
    }

    @Test
    fun givesUpAfterAllRetries() = pushTest {
        val e = env()
        e.api.registerHandler = { serverError(500) }
        e.registrar.applyTarget(PushTarget.Active("u1"))
        advanceUntilIdle()
        assertEquals(delays.size + 1, e.api.registeredDevices.size)
    }

    @Test
    fun nullTokenIsRetried() = pushTest {
        val e = env(token = null)
        e.registrar.applyTarget(PushTarget.Active("u1"))
        runCurrent()
        assertEquals(0, e.api.registeredDevices.size)
        e.source.token = "tok-late"
        advanceTimeBy(100)
        runCurrent()
        assertEquals(listOf(DeviceRegistrationDto("tok-late", "Test Phone")), e.api.registeredDevices)
        assertEquals(2, e.source.tokenCalls)
    }

    @Test
    fun blankTokenIsRetried() = pushTest {
        val e = env(token = "  ")
        e.registrar.applyTarget(PushTarget.Active("u1"))
        advanceUntilIdle()
        assertEquals(0, e.api.registeredDevices.size)
        assertEquals(delays.size + 1, e.source.tokenCalls)
    }

    @Test
    fun onNewTokenReRegistersWhileActive() = pushTest {
        val e = env()
        e.registrar.applyTarget(PushTarget.Active("u1"))
        advanceUntilIdle()
        e.registrar.onNewToken("tok-2")
        advanceUntilIdle()
        assertEquals(
            listOf("tok-1", "tok-2"),
            e.api.registeredDevices.map { it.token }
        )
    }

    @Test
    fun onNewTokenIgnoredWhenSignedOut() = pushTest {
        val e = env()
        e.registrar.onNewToken("tok-2")
        advanceUntilIdle()
        assertTrue(e.api.registeredDevices.isEmpty())
        e.registrar.applyTarget(PushTarget.SignedOut)
        e.registrar.onNewToken("tok-3")
        advanceUntilIdle()
        assertTrue(e.api.registeredDevices.isEmpty())
    }

    @Test
    fun pendingDeletionDeletesFromServerAndToken() = pushTest {
        val e = env()
        e.registrar.applyTarget(PushTarget.Active("u1"))
        advanceUntilIdle()
        e.registrar.applyTarget(PushTarget.PendingDeletion("u1"))
        advanceUntilIdle()
        assertEquals(listOf("tok-1"), e.api.removedTokens)
        assertEquals(1, e.source.deleteCalls)
    }

    @Test
    fun signedOutAfterRegistrationDeletesTokenWithoutServerCall() = pushTest {
        val e = env()
        e.registrar.applyTarget(PushTarget.Active("u1"))
        advanceUntilIdle()
        e.registrar.applyTarget(PushTarget.SignedOut)
        advanceUntilIdle()
        assertEquals(1, e.source.deleteCalls)
        assertTrue(e.api.removedTokens.isEmpty())
    }

    @Test
    fun signedOutWithNothingRegisteredDoesNothing() = pushTest {
        val e = env()
        e.registrar.applyTarget(PushTarget.SignedOut)
        advanceUntilIdle()
        assertEquals(0, e.source.deleteCalls)
        assertEquals(0, e.source.tokenCalls)
        assertTrue(e.api.removedTokens.isEmpty())
        assertTrue(e.api.registeredDevices.isEmpty())
    }

    @Test
    fun unregisterBeforeSignOutUsesRegisteredToken() = pushTest {
        val e = env()
        e.registrar.applyTarget(PushTarget.Active("u1"))
        advanceUntilIdle()
        e.source.token = "tok-other"
        e.registrar.unregisterBeforeSignOut()
        assertEquals(listOf("tok-1"), e.api.removedTokens)
        assertEquals(1, e.source.deleteCalls)
    }

    @Test
    fun unregisterBeforeSignOutFallsBackToSourceToken() = pushTest {
        val e = env(token = "tok-src")
        e.registrar.unregisterBeforeSignOut()
        assertEquals(listOf("tok-src"), e.api.removedTokens)
        assertEquals(1, e.source.deleteCalls)
    }

    @Test
    fun unregisterBeforeSignOutCancelsPendingRetry() = pushTest {
        val e = env()
        e.api.registerHandler = { serverError(500) }
        e.registrar.applyTarget(PushTarget.Active("u1"))
        runCurrent()
        assertEquals(1, e.api.registeredDevices.size)
        e.registrar.unregisterBeforeSignOut()
        advanceUntilIdle()
        assertEquals(1, e.api.registeredDevices.size)
        assertEquals(1, e.source.deleteCalls)
    }

    @Test
    fun unregisterFailureOnServerStillDeletesToken() = pushTest {
        val e = env()
        e.api.removeHandler = { throw IOException("offline") }
        e.registrar.unregisterBeforeSignOut()
        assertEquals(1, e.api.removedTokens.size)
        assertEquals(1, e.source.deleteCalls)
    }

    @Test
    fun bindMapsSessionStates() = pushTest {
        val e = env()
        val state = MutableStateFlow<SessionState>(SessionState.Loading)
        e.registrar.bind(state)
        advanceUntilIdle()
        assertTrue(e.api.registeredDevices.isEmpty())

        val account = testAccount()
        state.value = SessionState.Authenticated(account, testMe())
        advanceUntilIdle()
        assertEquals(1, e.api.registeredDevices.size)

        state.value = SessionState.ConnectionError("x")
        advanceUntilIdle()
        state.value = SessionState.NeedsInterests(account, testMe())
        advanceUntilIdle()
        state.value = SessionState.Suspended(null)
        advanceUntilIdle()
        assertEquals(1, e.api.registeredDevices.size)
        assertEquals(0, e.source.deleteCalls)

        state.value = SessionState.Unauthenticated
        advanceUntilIdle()
        assertEquals(1, e.source.deleteCalls)
        assertTrue(e.api.removedTokens.isEmpty())
    }

    @Test
    fun bindGuestIsSignedOut() = pushTest {
        val e = env()
        val state = MutableStateFlow<SessionState>(SessionState.Authenticated(testAccount(), testMe()))
        e.registrar.bind(state)
        advanceUntilIdle()
        state.value = SessionState.Guest
        advanceUntilIdle()
        assertEquals(1, e.source.deleteCalls)
    }

    @Test
    fun bindPendingDeletionRemovesDevice() = pushTest {
        val e = env()
        val state = MutableStateFlow<SessionState>(SessionState.Authenticated(testAccount(), testMe()))
        e.registrar.bind(state)
        advanceUntilIdle()
        state.value = SessionState.Authenticated(testAccount(), testMe().copy(deleteAfter = "2027-01-01T00:00:00Z"))
        advanceUntilIdle()
        assertEquals(listOf("tok-1"), e.api.removedTokens)
        assertEquals(1, e.source.deleteCalls)
    }

    @Test
    fun repeatedAuthenticatedUpdatesDoNotReRegister() = pushTest {
        val e = env()
        val account = testAccount()
        val state = MutableStateFlow<SessionState>(SessionState.Authenticated(account, testMe()))
        e.registrar.bind(state)
        advanceUntilIdle()
        state.value = SessionState.Authenticated(account, testMe(theme = "dark"))
        advanceUntilIdle()
        state.value = SessionState.Authenticated(account, testMe(locale = "km"))
        advanceUntilIdle()
        assertEquals(1, e.api.registeredDevices.size)
    }

    @Test
    fun tokenSourceThrowingNeverCrashes() = pushTest {
        val e = env()
        e.source.tokenHandler = { throw IllegalStateException("fcm down") }
        e.source.deleteThrows = IllegalStateException("fcm down")
        e.registrar.applyTarget(PushTarget.Active("u1"))
        advanceUntilIdle()
        assertTrue(e.api.registeredDevices.isEmpty())
        e.registrar.unregisterBeforeSignOut()
        e.registrar.applyTarget(PushTarget.PendingDeletion("u1"))
        advanceUntilIdle()
        assertTrue(e.api.removedTokens.isEmpty())
    }

    @Test
    fun tokenSourceTimingOutNeverCrashes() = pushTest {
        val e = env()
        e.source.tokenHandler = { CompletableDeferred<String?>().await() }
        e.registrar.applyTarget(PushTarget.Active("u1"))
        advanceUntilIdle()
        assertTrue(e.api.registeredDevices.isEmpty())
        assertEquals(delays.size + 1, e.source.tokenCalls)
        e.registrar.unregisterBeforeSignOut()
        assertTrue(e.api.removedTokens.isEmpty())
        assertEquals(1, e.source.deleteCalls)
    }
}
