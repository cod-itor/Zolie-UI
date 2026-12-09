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
    val message: String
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
    const val FILE_TOO_LARGE = "FILE_TOO_LARGE"
    const val RULE_VIOLATION = "RULE_VIOLATION"
    const val RATE_LIMITED = "RATE_LIMITED"
    const val INTERNAL_ERROR = "INTERNAL_ERROR"
}

sealed interface AppError {
    val userMessage: String
    @get:StringRes val messageResId: Int? get() = null

    data class Api(
        val status: Int,
        val code: String,
        override val userMessage: String,
        val retryAfterSeconds: Long? = null
    ) : AppError {
        val isProfileRequired: Boolean get() = code == ApiErrorCode.PROFILE_REQUIRED
        val isAccountSuspended: Boolean get() = code == ApiErrorCode.ACCOUNT_SUSPENDED
        val isAuthError: Boolean
            get() = status == 401 || code == ApiErrorCode.AUTH_REQUIRED || code == ApiErrorCode.INVALID_TOKEN
        val isUsernameTaken: Boolean get() = code == ApiErrorCode.USERNAME_TAKEN
        val isEmailTaken: Boolean get() = code == ApiErrorCode.EMAIL_TAKEN
        val isUnder13: Boolean get() = code == ApiErrorCode.UNDER_13
        val isUnder18: Boolean get() = code == ApiErrorCode.UNDER_18
        val isRateLimited: Boolean get() = status == 429 || code == ApiErrorCode.RATE_LIMITED

        override val messageResId: Int?
            get() = when {
                isUsernameTaken -> R.string.signup_username_taken
                isEmailTaken -> R.string.error_auth_email_taken
                isUnder13 -> R.string.signup_error_under_13
                isRateLimited -> R.string.error_api_rate_limited
                isAuthError -> R.string.error_auth_session_rejected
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

fun AppError.resolveMessage(context: Context): String =
    messageResId?.let { context.getString(it) } ?: userMessage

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
                retryAfterSeconds = retrySeconds
            )
        }
    }
    return AppError.Api(
        status = httpStatus,
        code = "HTTP_$httpStatus",
        userMessage = "Request failed ($httpStatus).",
        retryAfterSeconds = retrySeconds
    )
}