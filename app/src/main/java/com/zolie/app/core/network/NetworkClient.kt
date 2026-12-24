package com.zolie.app.core.network

import android.os.Build
import com.zolie.app.BuildConfig
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import okhttp3.Authenticator
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

interface TokenProvider {
    fun hasSignedInUser(): Boolean = false
    suspend fun getIdToken(forceRefresh: Boolean): String?
}

const val HEADER_SKIP_AUTH = "X-Zolie-Skip-Auth"
const val SKIP_AUTH_HEADER = "$HEADER_SKIP_AUTH: true"

internal class TokenFetcher(
    private val tokenProvider: TokenProvider,
    private val sessionEvents: SessionEventBus,
    private val timeoutMs: Long = TOKEN_TIMEOUT_MS
) {
    private val refreshMutex = Mutex()

    fun currentToken(): String? = fetch { tokenProvider.getIdToken(forceRefresh = false) }

    fun refreshedToken(rejectedToken: String): String? = fetch {
        refreshMutex.withLock {
            val current = tokenProvider.getIdToken(forceRefresh = false)
            if (current != null && current != rejectedToken) {
                current
            } else {
                tokenProvider.getIdToken(forceRefresh = true)
            }
        }
    }

    private fun fetch(block: suspend () -> String?): String? {
        return try {
            runBlocking { withTimeout(timeoutMs) { block() } }
        } catch (e: SessionExpiredException) {
            sessionEvents.emit(SessionEvent.Expired)
            throw e
        } catch (e: IOException) {
            throw e
        } catch (e: TimeoutCancellationException) {
            throw IOException("Timed out while getting the sign-in token.", e)
        } catch (e: Exception) {
            if (tokenProvider.hasSignedInUser()) {
                throw IOException("Could not get the sign-in token.", e)
            }
            null
        }
    }
}

class AuthInterceptor internal constructor(
    private val tokens: TokenFetcher
) : Interceptor {
    constructor(tokenProvider: TokenProvider, sessionEvents: SessionEventBus = SessionEventBus()) :
        this(TokenFetcher(tokenProvider, sessionEvents))

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        if (original.header(HEADER_SKIP_AUTH) != null) {
            return chain.proceed(original.newBuilder().removeHeader(HEADER_SKIP_AUTH).build())
        }
        if (original.header(HEADER_AUTHORIZATION) != null) {
            return chain.proceed(original)
        }
        val token = tokens.currentToken()
        val request = if (token.isNullOrBlank()) {
            original
        } else {
            original.newBuilder()
                .header(HEADER_AUTHORIZATION, "$BEARER_PREFIX$token")
                .build()
        }
        return chain.proceed(request)
    }
}

class TokenRefreshAuthenticator internal constructor(
    private val tokens: TokenFetcher
) : Authenticator {
    constructor(tokenProvider: TokenProvider, sessionEvents: SessionEventBus = SessionEventBus()) :
        this(TokenFetcher(tokenProvider, sessionEvents))

    override fun authenticate(route: Route?, response: Response): Request? {
        if (response.priorResponse != null) {
            return null
        }
        val sentHeader = response.request.header(HEADER_AUTHORIZATION)
        if (sentHeader.isNullOrBlank() || !sentHeader.startsWith(BEARER_PREFIX)) {
            return null
        }
        val refreshedToken = tokens.refreshedToken(sentHeader.removePrefix(BEARER_PREFIX))
        if (refreshedToken.isNullOrBlank()) {
            return null
        }
        return response.request.newBuilder()
            .header(HEADER_AUTHORIZATION, "$BEARER_PREFIX$refreshedToken")
            .build()
    }
}

class SessionEventInterceptor(
    private val sessionEvents: SessionEventBus,
    private val json: Json
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        if (response.request.header(HEADER_AUTHORIZATION).isNullOrBlank()) {
            return response
        }
        when (response.code) {
            401 -> {
                val code = errorCodeOf(response)
                if (code != ApiErrorCode.INVALID_CREDENTIALS) {
                    sessionEvents.emit(SessionEvent.Expired)
                }
            }
            403 -> {
                if (errorCodeOf(response) == ApiErrorCode.ACCOUNT_SUSPENDED) {
                    sessionEvents.emit(SessionEvent.Suspended)
                }
            }
        }
        return response
    }

    private fun errorCodeOf(response: Response): String? {
        val body = runCatching { response.peekBody(ERROR_PEEK_BYTES).string() }.getOrNull()
        if (body.isNullOrBlank()) return null
        return runCatching { json.decodeFromString<ErrorResponseDto>(body).code }.getOrNull()
    }
}

object NetworkClient {
    fun createJson(): Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        coerceInputValues = true
        isLenient = true
    }

    fun createOkHttpClient(
        tokenProvider: TokenProvider,
        sessionEvents: SessionEventBus,
        json: Json
    ): OkHttpClient {
        val tokens = TokenFetcher(tokenProvider, sessionEvents)
        val builder = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .callTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .addInterceptor(SessionEventInterceptor(sessionEvents, json))
            .addInterceptor(AuthInterceptor(tokens))
            .authenticator(TokenRefreshAuthenticator(tokens))

        if (BuildConfig.DEBUG) {
            val logger = HttpLoggingInterceptor().apply {
                level = HttpLoggingInterceptor.Level.BASIC
                redactHeader(HEADER_AUTHORIZATION)
            }
            builder.addInterceptor(logger)
        }
        return builder.build()
    }

    // Separate bare OkHttp client for direct presigned PUT uploads to Cloudflare R2 (never attach Firebase Bearer token!)
    fun createUploadClient(): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    fun resolveApiBaseUrl(
        configuredUrl: String,
        isDebug: Boolean = BuildConfig.DEBUG,
        isEmulator: Boolean = isRunningOnEmulator()
    ): String {
        val trimmed = configuredUrl.trim()
        val normalized = if (trimmed.endsWith("/")) trimmed else "$trimmed/"
        if (!isDebug || isEmulator) return normalized
        val parsed = normalized.toHttpUrlOrNull() ?: return normalized
        if (parsed.host != EMULATOR_HOST) return normalized
        return parsed.newBuilder().host(USB_LOOPBACK_HOST).build().toString()
    }

    fun isRunningOnEmulator(): Boolean {
        val fingerprint = Build.FINGERPRINT.orEmpty()
        val model = Build.MODEL.orEmpty()
        val product = Build.PRODUCT.orEmpty()
        val hardware = Build.HARDWARE.orEmpty()
        val device = Build.DEVICE.orEmpty()
        val brand = Build.BRAND.orEmpty()
        val manufacturer = Build.MANUFACTURER.orEmpty()
        return hardware.contains("goldfish") ||
            hardware.contains("ranchu") ||
            fingerprint.startsWith("generic") ||
            fingerprint.startsWith("unknown") ||
            fingerprint.contains("emulator") ||
            model.contains("google_sdk") ||
            model.contains("Emulator") ||
            model.contains("Android SDK built for") ||
            model.contains("sdk_gphone") ||
            manufacturer.contains("Genymotion") ||
            product.contains("sdk_gphone") ||
            product.contains("sdk_google") ||
            product.contains("google_sdk") ||
            product.contains("sdk_x86") ||
            product.contains("vbox86p") ||
            product.contains("emulator") ||
            product.contains("simulator") ||
            device.startsWith("emu64") ||
            (brand.startsWith("generic") && device.startsWith("generic"))
    }

    fun createRetrofit(
        baseUrl: String,
        okHttpClient: OkHttpClient,
        json: Json
    ): Retrofit {
        val resolvedUrl = resolveApiBaseUrl(baseUrl)
        return Retrofit.Builder()
            .baseUrl(resolvedUrl)
            .client(okHttpClient)
            .addConverterFactory(json.asConverterFactory("application/json; charset=UTF-8".toMediaType()))
            .build()
    }
}

private const val HEADER_AUTHORIZATION = "Authorization"
private const val BEARER_PREFIX = "Bearer "
private const val EMULATOR_HOST = "10.0.2.2"
private const val USB_LOOPBACK_HOST = "127.0.0.1"
private const val TOKEN_TIMEOUT_MS = 10_000L
private const val ERROR_PEEK_BYTES = 8_192L