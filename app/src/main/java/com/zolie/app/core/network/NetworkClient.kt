package com.zolie.app.core.network

import android.os.Build
import com.zolie.app.BuildConfig
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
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
    suspend fun getIdToken(forceRefresh: Boolean): String?
}

class AuthInterceptor(
    private val tokenProvider: TokenProvider
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        if (original.header(HEADER_AUTHORIZATION) != null) {
            return chain.proceed(original)
        }
        val token = runBlocking { tokenProvider.getIdToken(forceRefresh = false) }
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

class TokenRefreshAuthenticator(
    private val tokenProvider: TokenProvider
) : Authenticator {
    override fun authenticate(route: Route?, response: Response): Request? {
        if (response.priorResponse != null) {
            return null
        }
        if (response.request.header(HEADER_AUTHORIZATION).isNullOrBlank()) {
            return null
        }
        val refreshedToken = runBlocking { tokenProvider.getIdToken(forceRefresh = true) }
        if (refreshedToken.isNullOrBlank()) {
            return null
        }
        return response.request.newBuilder()
            .header(HEADER_AUTHORIZATION, "$BEARER_PREFIX$refreshedToken")
            .build()
    }
}

object NetworkClient {
    fun createJson(): Json = Json {
        ignoreUnknownKeys = true
        explicitNulls = false
        isLenient = true
    }

    fun createOkHttpClient(tokenProvider: TokenProvider): OkHttpClient {
        val builder = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .addInterceptor(AuthInterceptor(tokenProvider))
            .authenticator(TokenRefreshAuthenticator(tokenProvider))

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
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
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