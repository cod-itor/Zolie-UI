package com.zolie.app.core.auth

import androidx.annotation.StringRes
import com.zolie.app.R
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.SessionEvent
import com.zolie.app.core.network.SessionEventBus
import com.zolie.app.core.network.SessionExpiredException
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.preferences.PreferencesRepository
import com.zolie.app.core.preferences.ThemeMode
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

sealed interface SessionState {
    data object Loading : SessionState
    data object Unauthenticated : SessionState
    data object Guest : SessionState
    data class NeedsProfileSync(val account: FirebaseAuthAccount) : SessionState
    data class NeedsInterests(
        val account: FirebaseAuthAccount,
        val me: MeDto
    ) : SessionState
    data class Suspended(val me: MeDto?) : SessionState
    data class Authenticated(
        val account: FirebaseAuthAccount,
        val me: MeDto
    ) : SessionState
    data class ConnectionError(
        val message: String,
        @param:StringRes val messageResId: Int? = null
    ) : SessionState
}

class SessionManager(
    private val authRepository: AuthRepository,
    private val preferences: PreferencesRepository,
    private val sessionEvents: SessionEventBus = SessionEventBus(),
    private val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) {
    private val _state = MutableStateFlow<SessionState>(SessionState.Loading)
    val state: StateFlow<SessionState> = _state.asStateFlow()

    private val _notice = MutableStateFlow<Int?>(null)
    val notice: StateFlow<Int?> = _notice.asStateFlow()

    private val _pendingLink = MutableStateFlow<PendingLink?>(null)
    /** Set while someone must log in to an account that already uses their email. */
    val pendingLink: StateFlow<PendingLink?> = _pendingLink.asStateFlow()

    private val sessionCheckMutex = Mutex()
    private val activeRenewals = AtomicInteger(0)
    private val signOutHooks = CopyOnWriteArrayList<suspend () -> Unit>()

    init {
        appScope.launch {
            sessionEvents.events.collect { event ->
                when (event) {
                    SessionEvent.Expired -> handlePossibleSessionEnd()
                    SessionEvent.Suspended -> handleSuspendedEvent()
                }
            }
        }
        authRepository.setSignedOutListener {
            appScope.launch { handlePossibleSessionEnd() }
        }
    }

    fun consumeNotice() {
        _notice.value = null
    }

    fun addSignOutHook(hook: suspend () -> Unit) {
        signOutHooks += hook
    }

    suspend fun bootstrap(): SessionState {
        _state.value = SessionState.Loading
        val account = authRepository.currentAccount()
        if (account == null) {
            val next = if (preferences.isGuestNow()) SessionState.Guest else SessionState.Unauthenticated
            _state.value = next
            return next
        }
        return when (val resolved = resolveSignedInSession(account)) {
            is ApiResult.Success -> resolved.data
            is ApiResult.Failure -> SessionState.Unauthenticated
        }
    }

    fun launchSignIn(
        signIn: suspend () -> ApiResult<FirebaseAuthAccount>
    ): Deferred<ApiResult<SessionState>> = appScope.async {
        when (val result = signIn()) {
            is ApiResult.Success -> onFirebaseSignedIn(result.data)
            is ApiResult.Failure -> result
        }
    }

    suspend fun signIn(signIn: suspend () -> ApiResult<FirebaseAuthAccount>): ApiResult<SessionState> =
        launchSignIn(signIn).await()

    suspend fun onFirebaseSignedIn(account: FirebaseAuthAccount): ApiResult<SessionState> {
        preferences.setGuest(false)
        val result = resolveSignedInSession(account)
        val signedIn = (result as? ApiResult.Success)?.data
        if (signedIn is SessionState.Authenticated || signedIn is SessionState.NeedsInterests) {
            connectPendingGoogle(account)
        }
        return result
    }

    /** Shows "you already have an account" for [link]; any login after it connects the waiting Google sign-in. */
    fun showAccountExists(link: PendingLink) {
        _pendingLink.value = link
        _state.value = SessionState.Unauthenticated
    }

    fun clearPendingLink() {
        _pendingLink.value = null
        authRepository.forgetGoogleIdToken()
    }

    /**
     * POST /me/sync said the email already has a Zolie account. The Firebase user made just now is removed
     * (when it holds nothing else), the person is signed out and asked to log in to the account they have.
     */
    suspend fun onEmailAlreadyRegistered(error: AppError): Boolean = sessionCheckMutex.withLock {
        val account = authRepository.currentAccount() ?: return@withLock false
        val link = AccountLinkRules.fromSyncConflict(error, account, authRepository.lastGoogleIdToken) ?: return@withLock false
        activeRenewals.incrementAndGet()
        try {
            if (AccountLinkRules.shouldDeleteStrayUser(account)) authRepository.deleteCurrentUser()
            authRepository.signOutFirebase()
            preferences.setGuest(false)
            preferences.setPendingInterestsUserId(null)
            showAccountExists(link)
        } finally {
            activeRenewals.decrementAndGet()
        }
        true
    }

    private suspend fun connectPendingGoogle(account: FirebaseAuthAccount): LinkOutcome {
        val link = _pendingLink.value ?: return LinkOutcome.NOT_NEEDED
        _pendingLink.value = null
        authRepository.forgetGoogleIdToken()
        if (!AccountLinkRules.shouldLink(link, account)) return LinkOutcome.NOT_NEEDED
        return when (authRepository.linkGoogle(link.googleIdToken.orEmpty())) {
            is ApiResult.Success -> {
                _notice.value = R.string.notice_google_connected
                authRepository.currentAccount()?.let { linked ->
                    (_state.value as? SessionState.Authenticated)?.let { _state.value = it.copy(account = linked) }
                    (_state.value as? SessionState.NeedsInterests)?.let { _state.value = it.copy(account = linked) }
                }
                LinkOutcome.LINKED
            }
            is ApiResult.Failure -> {
                _notice.value = R.string.notice_google_connect_failed
                LinkOutcome.FAILED
            }
        }
    }

    suspend fun markInterestsPending(userId: String) {
        preferences.setPendingInterestsUserId(userId)
    }

    suspend fun onProfileSynced(me: MeDto, showInterests: Boolean = true): SessionState {
        preferences.setGuest(false)
        preferences.setPendingInterestsUserId(if (showInterests) me.id else null)
        val syncedMe = syncLocalLocaleToServer(me)
        val account = authRepository.currentAccount()
        val next = when {
            account == null -> SessionState.Unauthenticated
            showInterests -> SessionState.NeedsInterests(account = account, me = syncedMe)
            else -> SessionState.Authenticated(account = account, me = syncedMe)
        }
        _state.value = next
        return next
    }

    fun finishInterestsOnboarding() {
        val current = _state.value
        if (current is SessionState.NeedsInterests) {
            _state.value = SessionState.Authenticated(account = current.account, me = current.me)
            _notice.value = R.string.notice_welcome
        }
        appScope.launch { preferences.setPendingInterestsUserId(null) }
    }

    fun updateCachedMe(me: MeDto) {
        val current = _state.value
        _state.value = when (current) {
            is SessionState.Authenticated -> current.copy(me = me)
            is SessionState.NeedsInterests -> current.copy(me = me)
            else -> current
        }
    }

    suspend fun refreshSession(): ApiResult<SessionState> {
        val reloaded = authRepository.reloadAccount()
        val account = when (reloaded) {
            is ApiResult.Success -> reloaded.data ?: authRepository.currentAccount()
            is ApiResult.Failure -> authRepository.currentAccount()
        }
        if (account == null) {
            _state.value = SessionState.Unauthenticated
            return ApiResult.Success(SessionState.Unauthenticated)
        }
        return when (val meResult = authRepository.fetchMe()) {
            is ApiResult.Success -> {
                val next = handleMeResponse(account, meResult.data)
                ApiResult.Success(next)
            }
            is ApiResult.Failure -> ApiResult.Failure(meResult.error)
        }
    }

    suspend fun changePassword(
        currentPassword: String?,
        newPassword: String,
        revokeOtherDevices: Boolean
    ): ApiResult<ChangePasswordResult> = appScope.async {
        activeRenewals.incrementAndGet()
        try {
            val result = authRepository.changePassword(currentPassword, newPassword, revokeOtherDevices)
            if (result is ApiResult.Success && result.data.needsLogin) {
                sessionCheckMutex.withLock { endSession(R.string.notice_password_changed_login_again) }
            }
            result
        } finally {
            activeRenewals.decrementAndGet()
        }
    }.await()

    suspend fun enterGuestMode() {
        authRepository.signOutFirebase()
        preferences.setGuest(true)
        _state.value = SessionState.Guest
    }

    suspend fun exitGuestToAuth() {
        preferences.setGuest(false)
        _state.value = SessionState.Unauthenticated
    }

    suspend fun logout(rememberLogin: Boolean, identifierToRemember: String? = null) {
        if (rememberLogin) {
            val fallback = (_state.value as? SessionState.Authenticated)?.me?.username
            preferences.setRememberedLogin(identifierToRemember ?: fallback)
        } else {
            preferences.setRememberedLogin(null)
        }
        preferences.setGuest(false)
        preferences.setPendingInterestsUserId(null)
        runSignOutHooks()
        authRepository.signOutFirebase()
        _state.value = SessionState.Unauthenticated
    }

    private suspend fun runSignOutHooks() {
        withTimeoutOrNull(SIGN_OUT_HOOK_TIMEOUT_MS) {
            signOutHooks.forEach { hook ->
                try {
                    hook()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
            }
        }
    }

    private suspend fun handlePossibleSessionEnd() = sessionCheckMutex.withLock {
        if (activeRenewals.get() > 0) return@withLock
        if (!_state.value.isSignedIn()) return@withLock
        if (isSessionDefinitelyEnded()) {
            endSession(R.string.notice_session_expired)
        }
    }

    private suspend fun isSessionDefinitelyEnded(): Boolean {
        if (authRepository.currentAccount() == null) return true
        return when (val me = authRepository.fetchMe()) {
            is ApiResult.Success -> false
            is ApiResult.Failure -> {
                val error = me.error
                (error is AppError.Api && error.isAuthError) ||
                    (error is AppError.Network && error.cause is SessionExpiredException)
            }
        }
    }

    private suspend fun handleSuspendedEvent() = sessionCheckMutex.withLock {
        val current = _state.value
        if (current !is SessionState.Authenticated && current !is SessionState.NeedsInterests) return@withLock
        val refreshed = refreshSession()
        if (refreshed is ApiResult.Failure) {
            val error = refreshed.error
            if (error is AppError.Api && error.isAccountSuspended) {
                _state.value = SessionState.Suspended(null)
            }
        }
    }

    private suspend fun endSession(@StringRes notice: Int) {
        authRepository.signOutFirebase()
        preferences.setGuest(false)
        preferences.setPendingInterestsUserId(null)
        _state.value = SessionState.Unauthenticated
        _notice.value = notice
    }

    private suspend fun resolveSignedInSession(account: FirebaseAuthAccount): ApiResult<SessionState> {
        return when (val meResult = authRepository.fetchMe()) {
            is ApiResult.Success -> ApiResult.Success(handleMeResponse(account, meResult.data))
            is ApiResult.Failure -> handleMeError(account, meResult.error)
        }
    }

    private suspend fun handleMeResponse(account: FirebaseAuthAccount, me: MeDto): SessionState {
        val next = if (me.status.equals("suspended", ignoreCase = true)) {
            SessionState.Suspended(me)
        } else {
            syncThemeFromServer(me)
            if (preferences.pendingInterestsUserId() == me.id) {
                SessionState.NeedsInterests(account = account, me = me)
            } else {
                SessionState.Authenticated(account = account, me = me)
            }
        }
        _state.value = next
        return next
    }

    private suspend fun handleMeError(account: FirebaseAuthAccount, error: AppError): ApiResult<SessionState> {
        return when {
            error is AppError.Api && error.isProfileRequired -> {
                val next = SessionState.NeedsProfileSync(account)
                _state.value = next
                ApiResult.Success(next)
            }
            error is AppError.Api && error.isAccountSuspended -> {
                val next = SessionState.Suspended(null)
                _state.value = next
                ApiResult.Success(next)
            }
            error is AppError.Api && error.isAuthError -> {
                authRepository.signOutFirebase()
                preferences.setGuest(false)
                _state.value = SessionState.Unauthenticated
                ApiResult.Failure(error)
            }
            error is AppError.Network && error.cause is SessionExpiredException -> {
                authRepository.signOutFirebase()
                preferences.setGuest(false)
                _state.value = SessionState.Unauthenticated
                ApiResult.Failure(error)
            }
            else -> {
                val next = SessionState.ConnectionError(error.userMessage, error.messageResId)
                _state.value = next
                ApiResult.Success(next)
            }
        }
    }

    private suspend fun syncThemeFromServer(me: MeDto) {
        preferences.setThemeMode(ThemeMode.fromApi(me.settings.theme))
    }

    private suspend fun syncLocalLocaleToServer(me: MeDto): MeDto {
        val localLocale = preferences.locale.first()
        if (me.settings.locale.equals(localLocale.tag, ignoreCase = true)) {
            return me
        }
        return when (val updated = authRepository.updateLocaleSetting(localLocale.tag)) {
            is ApiResult.Success -> me.copy(settings = updated.data)
            is ApiResult.Failure -> me
        }
    }

    private companion object {
        const val SIGN_OUT_HOOK_TIMEOUT_MS = 4_000L
    }

    private fun SessionState.isSignedIn(): Boolean = when (this) {
        is SessionState.Authenticated,
        is SessionState.NeedsInterests,
        is SessionState.NeedsProfileSync,
        is SessionState.Suspended,
        is SessionState.ConnectionError -> true
        SessionState.Loading, SessionState.Unauthenticated, SessionState.Guest -> false
    }
}
