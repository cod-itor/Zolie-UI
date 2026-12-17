package com.zolie.app

import com.zolie.app.core.network.AuthInterceptor
import com.zolie.app.core.network.HEADER_SKIP_AUTH
import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.network.SessionEvent
import com.zolie.app.core.network.SessionEventBus
import com.zolie.app.core.network.SessionEventInterceptor
import com.zolie.app.core.network.SessionExpiredException
import com.zolie.app.core.network.TokenFetcher
import com.zolie.app.core.network.TokenProvider
import com.zolie.app.core.network.TokenRefreshAuthenticator
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import okhttp3.Call
import okhttp3.Connection
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class NetworkInterceptorsTest {
    private val json = NetworkClient.createJson()
    private val bus = SessionEventBus()
    private val received = mutableListOf<SessionEvent>()
    private val collectorScope = CoroutineScope(UnconfinedTestDispatcher())

    init {
        collectorScope.launch { bus.events.collect { received += it } }
    }

    @After
    fun tearDown() {
        collectorScope.cancel()
    }

    @Test
    fun authInterceptorAttachesBearerToken() {
        val provider = FakeTokenProvider(token = "abc")
        val chain = FakeChain(request()) { ok(it) }

        AuthInterceptor(provider, bus).intercept(chain)

        assertEquals("Bearer abc", chain.proceeded.single().header("Authorization"))
        assertEquals(listOf(false), provider.calls)
    }

    @Test
    fun authInterceptorSkipsAuthAndRemovesMarkerHeader() {
        val provider = FakeTokenProvider(token = "abc")
        val chain = FakeChain(request(HEADER_SKIP_AUTH to "true")) { ok(it) }

        AuthInterceptor(provider, bus).intercept(chain)

        val sent = chain.proceeded.single()
        assertNull(sent.header("Authorization"))
        assertNull(sent.header(HEADER_SKIP_AUTH))
        assertTrue(provider.calls.isEmpty())
    }

    @Test
    fun authInterceptorKeepsExistingAuthorizationHeader() {
        val provider = FakeTokenProvider(token = "abc")
        val chain = FakeChain(request("Authorization" to "Bearer custom")) { ok(it) }

        AuthInterceptor(provider, bus).intercept(chain)

        assertEquals("Bearer custom", chain.proceeded.single().header("Authorization"))
        assertTrue(provider.calls.isEmpty())
    }

    @Test
    fun authInterceptorSendsAnonymousRequestWhenNoUserAndNoToken() {
        val provider = FakeTokenProvider(token = null, signedIn = false)
        val chain = FakeChain(request()) { ok(it) }

        AuthInterceptor(provider, bus).intercept(chain)

        assertNull(chain.proceeded.single().header("Authorization"))
    }

    @Test
    fun authInterceptorSendsAnonymousRequestWhenProviderThrowsAndNobodyIsSignedIn() {
        val provider = FakeTokenProvider(signedIn = false) { throw IllegalStateException("no user") }
        val chain = FakeChain(request()) { ok(it) }

        AuthInterceptor(provider, bus).intercept(chain)

        assertNull(chain.proceeded.single().header("Authorization"))
    }

    @Test
    fun authInterceptorFailsTheCallWhenSignedInUserTokenCannotBeFetched() {
        val provider = FakeTokenProvider(signedIn = true) { throw IllegalStateException("firebase down") }
        val chain = FakeChain(request()) { ok(it) }

        assertThrows(IOException::class.java) { AuthInterceptor(provider, bus).intercept(chain) }

        assertTrue(chain.proceeded.isEmpty())
        assertTrue(received.isEmpty())
    }

    @Test
    fun authInterceptorFailsTheCallWhenTokenFetchTimesOut() {
        val provider = FakeTokenProvider(signedIn = true) {
            delay(10_000)
            "late"
        }
        val chain = FakeChain(request()) { ok(it) }
        val interceptor = AuthInterceptor(TokenFetcher(provider, bus, timeoutMs = 50))

        val error = assertThrows(IOException::class.java) { interceptor.intercept(chain) }

        assertTrue(error.message.orEmpty().contains("Timed out"))
        assertTrue(chain.proceeded.isEmpty())
    }

    @Test
    fun authInterceptorEmitsExpiredAndRethrowsWhenSessionIsNoLongerValid() {
        val provider = FakeTokenProvider(signedIn = true) { throw SessionExpiredException() }
        val chain = FakeChain(request()) { ok(it) }

        assertThrows(SessionExpiredException::class.java) { AuthInterceptor(provider, bus).intercept(chain) }

        assertEquals(listOf<SessionEvent>(SessionEvent.Expired), received)
        assertTrue(chain.proceeded.isEmpty())
    }

    @Test
    fun authenticatorRetriesWithTokenThatWasAlreadyRefreshedByAnotherCall() {
        val provider = FakeTokenProvider(token = "new-token")
        val response = unauthorized(request("Authorization" to "Bearer old-token"))

        val retry = TokenRefreshAuthenticator(provider, bus).authenticate(null, response)

        assertEquals("Bearer new-token", retry?.header("Authorization"))
        assertEquals(listOf(false), provider.calls)
    }

    @Test
    fun authenticatorForcesRefreshWhenCurrentTokenIsTheRejectedOne() {
        val provider = FakeTokenProvider(token = "old-token", refreshedToken = "fresh-token")
        val response = unauthorized(request("Authorization" to "Bearer old-token"))

        val retry = TokenRefreshAuthenticator(provider, bus).authenticate(null, response)

        assertEquals("Bearer fresh-token", retry?.header("Authorization"))
        assertEquals(listOf(false, true), provider.calls)
    }

    @Test
    fun authenticatorGivesUpAfterOneRetry() {
        val provider = FakeTokenProvider(token = "new-token")
        val first = unauthorized(request("Authorization" to "Bearer old-token"))
        val second = unauthorized(request("Authorization" to "Bearer new-token"), prior = first)

        assertNull(TokenRefreshAuthenticator(provider, bus).authenticate(null, second))
        assertTrue(provider.calls.isEmpty())
    }

    @Test
    fun authenticatorIgnoresRequestsThatWereNotBearerAuthenticated() {
        val provider = FakeTokenProvider(token = "new-token")
        val authenticator = TokenRefreshAuthenticator(provider, bus)

        assertNull(authenticator.authenticate(null, unauthorized(request())))
        assertNull(authenticator.authenticate(null, unauthorized(request("Authorization" to "Basic abc"))))
        assertTrue(provider.calls.isEmpty())
    }

    @Test
    fun authenticatorGivesUpWhenNoTokenIsAvailable() {
        val provider = FakeTokenProvider(token = "old-token", refreshedToken = null, signedIn = false)
        val response = unauthorized(request("Authorization" to "Bearer old-token"))

        assertNull(TokenRefreshAuthenticator(provider, bus).authenticate(null, response))
    }

    @Test
    fun authenticatorFailsTheCallWhenRefreshThrowsForSignedInUser() {
        val provider = FakeTokenProvider(token = "old-token", signedIn = true) { force ->
            if (force) throw IllegalStateException("refresh failed") else "old-token"
        }
        val response = unauthorized(request("Authorization" to "Bearer old-token"))

        assertThrows(IOException::class.java) {
            TokenRefreshAuthenticator(provider, bus).authenticate(null, response)
        }
    }

    @Test
    fun authenticatorEmitsExpiredWhenRefreshReportsExpiredSession() {
        val provider = FakeTokenProvider(token = "old-token", signedIn = true) { force ->
            if (force) throw SessionExpiredException() else "old-token"
        }
        val response = unauthorized(request("Authorization" to "Bearer old-token"))

        assertThrows(SessionExpiredException::class.java) {
            TokenRefreshAuthenticator(provider, bus).authenticate(null, response)
        }
        assertEquals(listOf<SessionEvent>(SessionEvent.Expired), received)
    }

    @Test
    fun concurrentRefreshesOfTheSameRejectedTokenForceOnlyOneRefresh() {
        val provider = SlowRefreshProvider()
        val fetcher = TokenFetcher(provider, bus)
        val done = CountDownLatch(2)
        val results = java.util.concurrent.ConcurrentLinkedQueue<String?>()

        repeat(2) {
            Thread {
                results += fetcher.refreshedToken("old-token")
                done.countDown()
            }.start()
        }

        assertTrue(done.await(10, TimeUnit.SECONDS))
        assertEquals(1, provider.forcedRefreshes.get())
        assertEquals(listOf("new-token", "new-token"), results.toList())
    }

    @Test
    fun sessionEventInterceptorEmitsExpiredOn401WithToken() {
        val chain = FakeChain(request("Authorization" to "Bearer abc")) {
            error(it, 401, """{"status":401,"code":"INVALID_TOKEN","message":"Expired"}""")
        }

        val response = SessionEventInterceptor(bus, json).intercept(chain)

        assertEquals(listOf<SessionEvent>(SessionEvent.Expired), received)
        assertEquals(401, response.code)
        assertTrue(response.body!!.string().contains("INVALID_TOKEN"))
    }

    @Test
    fun sessionEventInterceptorEmitsExpiredOn401WithUnparseableBody() {
        val chain = FakeChain(request("Authorization" to "Bearer abc")) { error(it, 401, "<html>nope</html>") }

        SessionEventInterceptor(bus, json).intercept(chain)

        assertEquals(listOf<SessionEvent>(SessionEvent.Expired), received)
    }

    @Test
    fun sessionEventInterceptorIgnoresInvalidCredentials() {
        val chain = FakeChain(request("Authorization" to "Bearer abc")) {
            error(it, 401, """{"status":401,"code":"INVALID_CREDENTIALS","message":"Wrong"}""")
        }

        SessionEventInterceptor(bus, json).intercept(chain)

        assertTrue(received.isEmpty())
    }

    @Test
    fun sessionEventInterceptorIgnoresUnauthenticatedRequests() {
        val chain = FakeChain(request()) {
            error(it, 401, """{"status":401,"code":"AUTH_REQUIRED","message":"Login"}""")
        }

        SessionEventInterceptor(bus, json).intercept(chain)

        assertTrue(received.isEmpty())
    }

    @Test
    fun sessionEventInterceptorEmitsSuspendedOnlyForAccountSuspended403() {
        val interceptor = SessionEventInterceptor(bus, json)

        interceptor.intercept(
            FakeChain(request("Authorization" to "Bearer abc")) {
                error(it, 403, """{"status":403,"code":"FORBIDDEN","message":"No"}""")
            }
        )
        assertTrue(received.isEmpty())

        interceptor.intercept(
            FakeChain(request("Authorization" to "Bearer abc")) {
                error(it, 403, """{"status":403,"code":"ACCOUNT_SUSPENDED","message":"Suspended"}""")
            }
        )
        assertEquals(listOf<SessionEvent>(SessionEvent.Suspended), received)
    }

    @Test
    fun sessionEventInterceptorLeavesSuccessAndOtherErrorsAlone() {
        val interceptor = SessionEventInterceptor(bus, json)
        val ok = interceptor.intercept(FakeChain(request("Authorization" to "Bearer abc")) { ok(it) })
        assertEquals(200, ok.code)

        interceptor.intercept(
            FakeChain(request("Authorization" to "Bearer abc")) {
                error(it, 500, """{"status":500,"code":"INTERNAL_ERROR","message":"boom"}""")
            }
        )
        assertTrue(received.isEmpty())
    }

    @Test
    fun sessionEventInterceptorReturnsTheSameResponseInstance() {
        val chain = FakeChain(request("Authorization" to "Bearer abc")) { ok(it) }
        val interceptor = SessionEventInterceptor(bus, json)

        val response = interceptor.intercept(chain)

        assertSame(chain.responses.single(), response)
        assertFalse(response.isRedirect)
    }

    private fun request(vararg headers: Pair<String, String>): Request =
        Request.Builder().url("https://api.zolie.test/me").apply {
            headers.forEach { (name, value) -> header(name, value) }
        }.build()

    private fun ok(request: Request): Response = response(request, 200, "{}")

    private fun error(request: Request, code: Int, body: String): Response = response(request, code, body)

    private fun unauthorized(request: Request, prior: Response? = null): Response =
        response(request, 401, "{}", prior)

    private fun response(request: Request, code: Int, body: String, prior: Response? = null): Response =
        Response.Builder()
            .request(request)
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("msg")
            .body(body.toResponseBody("application/json".toMediaType()))
            .priorResponse(prior?.newBuilder()?.body(null)?.build())
            .build()
}

private class FakeTokenProvider(
    private val token: String? = null,
    private val refreshedToken: String? = token,
    private val signedIn: Boolean = true,
    private val handler: (suspend (Boolean) -> String?)? = null
) : TokenProvider {
    val calls = mutableListOf<Boolean>()

    override fun hasSignedInUser(): Boolean = signedIn

    override suspend fun getIdToken(forceRefresh: Boolean): String? {
        calls += forceRefresh
        handler?.let { return it(forceRefresh) }
        return if (forceRefresh) refreshedToken else token
    }
}

private class SlowRefreshProvider : TokenProvider {
    val forcedRefreshes = java.util.concurrent.atomic.AtomicInteger(0)

    @Volatile
    private var current = "old-token"

    override fun hasSignedInUser(): Boolean = true

    override suspend fun getIdToken(forceRefresh: Boolean): String? {
        if (!forceRefresh) return current
        forcedRefreshes.incrementAndGet()
        delay(200)
        current = "new-token"
        return current
    }
}

private class FakeChain(
    private val original: Request,
    private val respond: (Request) -> Response
) : Interceptor.Chain {
    val proceeded = mutableListOf<Request>()
    val responses = mutableListOf<Response>()

    override fun request(): Request = original

    override fun proceed(request: Request): Response {
        proceeded += request
        return respond(request).also { responses += it }
    }

    override fun connection(): Connection? = null
    override fun call(): Call = throw UnsupportedOperationException()
    override fun connectTimeoutMillis(): Int = 0
    override fun withConnectTimeout(timeout: Int, unit: TimeUnit): Interceptor.Chain = this
    override fun readTimeoutMillis(): Int = 0
    override fun withReadTimeout(timeout: Int, unit: TimeUnit): Interceptor.Chain = this
    override fun writeTimeoutMillis(): Int = 0
    override fun withWriteTimeout(timeout: Int, unit: TimeUnit): Interceptor.Chain = this
}
