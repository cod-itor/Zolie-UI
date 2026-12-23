package com.zolie.app.core.push

import android.os.Build
import com.google.firebase.messaging.FirebaseMessaging
import com.zolie.app.core.auth.SessionState
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.api.AccountApi
import com.zolie.app.core.network.dto.DeviceRegistrationDto
import com.zolie.app.core.network.safeEmptyApiCall
import java.util.Locale
import java.util.concurrent.Executors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json

interface PushTokenSource {
    suspend fun token(): String?
    suspend fun deleteToken()
}

class FirebasePushTokenSource : PushTokenSource {
    override suspend fun token(): String? = FirebaseMessaging.getInstance().token.await()

    override suspend fun deleteToken() {
        FirebaseMessaging.getInstance().deleteToken().await()
    }
}

sealed interface PushTarget {
    data class Active(val uid: String) : PushTarget
    data class PendingDeletion(val uid: String) : PushTarget
    data object SignedOut : PushTarget
}

class PushRegistrar(
    private val accountApi: AccountApi,
    private val tokenSource: PushTokenSource,
    private val json: Json,
    private val deviceName: String = defaultDeviceName(),
    private val dispatcher: CoroutineDispatcher = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "zolie-push").apply { isDaemon = true }
    }.asCoroutineDispatcher(),
    private val retryDelaysMs: List<Long> = listOf(10_000L, 60_000L, 300_000L)
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private var target: PushTarget = PushTarget.SignedOut
    private var registeredToken: String? = null
    private var registerJob: Job? = null

    fun bind(state: StateFlow<SessionState>) {
        scope.launch {
            state.mapNotNull { it.toPushTarget() }
                .distinctUntilChanged()
                .collect { applyTarget(it) }
        }
    }

    fun onNewToken(token: String) {
        scope.launch {
            if (target is PushTarget.Active) {
                startRegistration(token)
            }
        }
    }

    suspend fun applyTarget(next: PushTarget) = withContext(dispatcher) {
        target = next
        when (next) {
            is PushTarget.Active -> startRegistration(null)
            is PushTarget.PendingDeletion -> {
                cancelRegistration()
                removeFromServer()
                forgetToken()
            }
            PushTarget.SignedOut -> {
                cancelRegistration()
                if (registeredToken != null) forgetToken()
            }
        }
    }

    suspend fun unregisterBeforeSignOut() = withContext(dispatcher) {
        target = PushTarget.SignedOut
        cancelRegistration()
        removeFromServer()
        forgetToken()
    }

    private fun startRegistration(tokenOverride: String?) {
        registerJob?.cancel()
        registerJob = scope.launch {
            for (attempt in 0..retryDelaysMs.size) {
                if (attempt > 0) delay(retryDelaysMs[attempt - 1])
                val token = tokenOverride ?: fetchToken() ?: continue
                val result = safeEmptyApiCall(json) {
                    accountApi.registerDevice(DeviceRegistrationDto(token = token, deviceName = deviceName))
                }
                when (result) {
                    is ApiResult.Success -> {
                        registeredToken = token
                        return@launch
                    }
                    is ApiResult.Failure -> if (!result.error.isRetryable()) return@launch
                }
            }
        }
    }

    private fun cancelRegistration() {
        registerJob?.cancel()
        registerJob = null
    }

    private suspend fun removeFromServer() {
        val token = registeredToken ?: fetchToken() ?: return
        safeEmptyApiCall(json) { accountApi.removeDevice(token) }
    }

    private suspend fun forgetToken() {
        registeredToken = null
        try {
            withTimeout(TOKEN_TIMEOUT_MS) { tokenSource.deleteToken() }
        } catch (e: TimeoutCancellationException) {
            return
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    private suspend fun fetchToken(): String? {
        return try {
            withTimeout(TOKEN_TIMEOUT_MS) { tokenSource.token() }?.takeIf { it.isNotBlank() }
        } catch (e: TimeoutCancellationException) {
            null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private fun AppError.isRetryable(): Boolean = when (this) {
        is AppError.Network -> true
        is AppError.Api -> status >= 500 || status == 429
        else -> false
    }

    companion object {
        private const val TOKEN_TIMEOUT_MS = 15_000L

        fun defaultDeviceName(): String {
            val manufacturer = Build.MANUFACTURER.orEmpty().trim()
                .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
            val model = Build.MODEL.orEmpty().trim()
            val name = if (model.startsWith(manufacturer, ignoreCase = true)) model else "$manufacturer $model"
            return name.trim().take(100).ifEmpty { "Android" }
        }
    }
}

internal fun SessionState.toPushTarget(): PushTarget? = when (this) {
    is SessionState.Authenticated -> if (me.deleteAfter.isNullOrBlank()) {
        PushTarget.Active(account.uid)
    } else {
        PushTarget.PendingDeletion(account.uid)
    }
    SessionState.Unauthenticated, SessionState.Guest -> PushTarget.SignedOut
    else -> null
}
