package com.zolie.app.core.network

import android.content.Context
import androidx.annotation.StringRes
import com.zolie.app.R
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import retrofit2.HttpException
import retrofit2.Response

@Serializable
data class ErrorResponseDto(
    val status: Int,
    val code: String,
    val message: String,
    val methods: List<String> = emptyList()
)

object ApiErrorCode {
    const val VALIDATION_FAILED = "VALIDATION_FAILED"
    const val AUTH_REQUIRED = "AUTH_REQUIRED"
    const val INVALID_TOKEN = "INVALID_TOKEN"
    const val FORBIDDEN = "FORBIDDEN"
    const val PROFILE_REQUIRED = "PROFILE_REQUIRED"
    const val ACCOUNT_SUSPENDED = "ACCOUNT_SUSPENDED"
    const val UNDER_18 = "UNDER_18"
    const val UNDER_13 = "UNDER_13"
    const val NOT_FOUND = "NOT_FOUND"
    const val USERNAME_TAKEN = "USERNAME_TAKEN"
    const val EMAIL_TAKEN = "EMAIL_TAKEN"
    const val EMAIL_ALREADY_REGISTERED = "EMAIL_ALREADY_REGISTERED"
    const val FILE_TOO_LARGE = "FILE_TOO_LARGE"
    const val RULE_VIOLATION = "RULE_VIOLATION"
    const val RATE_LIMITED = "RATE_LIMITED"
    const val INTERNAL_ERROR = "INTERNAL_ERROR"
    const val INVALID_CODE = "INVALID_CODE"
    const val CODE_EXPIRED = "CODE_EXPIRED"
    const val TOO_MANY_ATTEMPTS = "TOO_MANY_ATTEMPTS"
    const val INVALID_CREDENTIALS = "INVALID_CREDENTIALS"
    const val CONFLICT = "CONFLICT"
    const val EMAIL_UNAVAILABLE = "EMAIL_UNAVAILABLE"
    const val LOGIN_UNAVAILABLE = "LOGIN_UNAVAILABLE"
    const val STORAGE_UNAVAILABLE = "STORAGE_UNAVAILABLE"
    const val HTTP_PREFIX = "HTTP_"
}

sealed interface AppError {
    val userMessage: String
    @get:StringRes val messageResId: Int? get() = null

    data class Api(
        val status: Int,
        val code: String,
        override val userMessage: String,
        val retryAfterSeconds: Long? = null,
        /** For EMAIL_ALREADY_REGISTERED: how the existing account signs in ("password", "google.com"). */
        val methods: List<String> = emptyList()
    ) : AppError {
        val isEmailAlreadyRegistered: Boolean get() = code == ApiErrorCode.EMAIL_ALREADY_REGISTERED
        val isProfileRequired: Boolean get() = code == ApiErrorCode.PROFILE_REQUIRED
        val isAccountSuspended: Boolean get() = code == ApiErrorCode.ACCOUNT_SUSPENDED
        val isInvalidCredentials: Boolean get() = code == ApiErrorCode.INVALID_CREDENTIALS
        val isAuthError: Boolean
            get() = !isInvalidCredentials &&
                (status == 401 || code == ApiErrorCode.AUTH_REQUIRED || code == ApiErrorCode.INVALID_TOKEN)
        val isUsernameTaken: Boolean get() = code == ApiErrorCode.USERNAME_TAKEN
        val isEmailTaken: Boolean get() = code == ApiErrorCode.EMAIL_TAKEN
        val isUnder13: Boolean get() = code == ApiErrorCode.UNDER_13
        val isUnder18: Boolean get() = code == ApiErrorCode.UNDER_18
        val isRateLimited: Boolean get() = status == 429 || code == ApiErrorCode.RATE_LIMITED
        val isInvalidCode: Boolean get() = code == ApiErrorCode.INVALID_CODE
        val isCodeExpired: Boolean get() = code == ApiErrorCode.CODE_EXPIRED
        val isTooManyAttempts: Boolean get() = code == ApiErrorCode.TOO_MANY_ATTEMPTS
        val isCodeGone: Boolean get() = isInvalidCode && userMessage.contains(CODE_GONE_MARKER, ignoreCase = true)
        val requiresNewCode: Boolean get() = isCodeExpired || isTooManyAttempts || isCodeGone
        val triesLeft: Int?
            get() = if (isInvalidCode) TRIES_LEFT_REGEX.find(userMessage)?.groupValues?.get(1)?.toIntOrNull() else null

        override val messageResId: Int?
            get() = when {
                isUsernameTaken -> R.string.signup_username_taken
                isEmailTaken -> R.string.error_auth_email_taken
                isUnder13 -> R.string.signup_error_under_13
                isCodeGone -> R.string.error_code_gone
                isInvalidCode -> R.string.error_code_invalid
                isCodeExpired -> R.string.error_code_expired
                isTooManyAttempts -> R.string.error_code_too_many_attempts
                isInvalidCredentials -> R.string.error_auth_invalid_credentials
                isAccountSuspended -> R.string.error_account_suspended
                code == ApiErrorCode.EMAIL_UNAVAILABLE -> R.string.error_email_unavailable
                code == ApiErrorCode.LOGIN_UNAVAILABLE -> R.string.error_login_unavailable
                code == ApiErrorCode.STORAGE_UNAVAILABLE -> R.string.error_storage_unavailable
                code == ApiErrorCode.FILE_TOO_LARGE || status == 413 -> R.string.error_file_too_large
                code == ApiErrorCode.CONFLICT -> R.string.error_conflict
                code == ApiErrorCode.NOT_FOUND || status == 404 -> R.string.error_not_found
                isRateLimited -> R.string.error_api_rate_limited
                isAuthError -> R.string.error_auth_session_rejected
                code == ApiErrorCode.INTERNAL_ERROR || status >= 500 -> R.string.error_server_unavailable
                code.startsWith(ApiErrorCode.HTTP_PREFIX) -> R.string.state_error_generic
                else -> null
            }
    }

    data class Network(
        val cause: Throwable,
        override val userMessage: String = "Unable to reach Zolie. Check your internet connection.",
        @param:StringRes override val messageResId: Int? = R.string.error_network
    ) : AppError

    data class Auth(
        override val userMessage: String,
        val cause: Throwable? = null,
        @param:StringRes override val messageResId: Int? = null
    ) : AppError

    data class Unexpected(
        override val userMessage: String = "Something went wrong.",
        val cause: Throwable? = null,
        @param:StringRes override val messageResId: Int? = R.string.state_error_generic
    ) : AppError
}

fun AppError.resolveMessage(context: Context): String {
    if (this is AppError.Api) {
        triesLeft?.let { tries ->
            return context.resources.getQuantityString(R.plurals.error_code_invalid_tries, tries, tries)
        }
        if (isRateLimited && !isTooManyAttempts) {
            retryAfterSeconds?.takeIf { it > 0 }?.let { seconds ->
                return context.getString(R.string.error_rate_limited_wait, seconds / 60, seconds % 60)
            }
        }
    }
    return messageResId?.let { context.getString(it) } ?: userMessage
}

private const val CODE_GONE_MARKER = "Ask for a new one"
private val TRIES_LEFT_REGEX = Regex("""(\d+)\s+tr(?:y|ies)\s+left""", RegexOption.IGNORE_CASE)

sealed interface ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>
    data class Failure(val error: AppError) : ApiResult<Nothing>
}

suspend fun <T> safeApiCall(
    json: Json,
    block: suspend () -> T
): ApiResult<T> {
    return try {
        ApiResult.Success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: HttpException) {
        ApiResult.Failure(parseHttpException(json, e))
    } catch (e: IOException) {
        ApiResult.Failure(AppError.Network(e))
    } catch (e: Exception) {
        ApiResult.Failure(AppError.Unexpected(e.message ?: "Something went wrong.", e))
    }
}

suspend fun safeEmptyApiCall(
    json: Json,
    block: suspend () -> Response<Unit>
): ApiResult<Unit> {
    return try {
        val response = block()
        if (response.isSuccessful) {
            ApiResult.Success(Unit)
        } else {
            ApiResult.Failure(parseErrorBody(json, response.code(), response.errorBody()?.string(), response.headers()["Retry-After"]))
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: HttpException) {
        ApiResult.Failure(parseHttpException(json, e))
    } catch (e: IOException) {
        ApiResult.Failure(AppError.Network(e))
    } catch (e: Exception) {
        ApiResult.Failure(AppError.Unexpected(e.message ?: "Something went wrong.", e))
    }
}

fun parseHttpException(json: Json, exception: HttpException): AppError.Api {
    val response = exception.response()
    val rawBody = runCatching { response?.errorBody()?.string() }.getOrNull()
    val retryAfter = response?.headers()?.get("Retry-After")
    return parseErrorBody(json, exception.code(), rawBody, retryAfter)
}

fun parseErrorBody(
    json: Json,
    httpStatus: Int,
    rawBody: String?,
    retryAfterHeader: String? = null
): AppError.Api {
    val retrySeconds = retryAfterHeader?.trim()?.toLongOrNull()
    if (!rawBody.isNullOrBlank()) {
        val parsed = runCatching { json.decodeFromString<ErrorResponseDto>(rawBody) }.getOrNull()
        if (parsed != null) {
            return AppError.Api(
                status = parsed.status,
                code = parsed.code,
                userMessage = parsed.message,
                retryAfterSeconds = retrySeconds,
                methods = parsed.methods
            )
        }
    }
    return AppError.Api(
        status = httpStatus,
        code = "${ApiErrorCode.HTTP_PREFIX}$httpStatus",
        userMessage = "Request failed ($httpStatus).",
        retryAfterSeconds = retrySeconds
    )
}