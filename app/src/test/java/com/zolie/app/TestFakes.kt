package com.zolie.app

import android.app.Activity
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.zolie.app.core.auth.AuthGateway
import com.zolie.app.core.auth.FirebaseAuthAccount
import com.zolie.app.core.auth.PhoneOtpEvent
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.api.AccountApi
import com.zolie.app.core.network.api.AuthApi
import com.zolie.app.core.network.api.InterestsApi
import com.zolie.app.core.network.dto.AvailabilityResponseDto
import com.zolie.app.core.network.dto.CommentDto
import com.zolie.app.core.network.dto.CustomTokenResponseDto
import com.zolie.app.core.network.dto.DatingSummaryDto
import com.zolie.app.core.network.dto.DeletionRequestDto
import com.zolie.app.core.network.dto.DeletionResponseDto
import com.zolie.app.core.network.dto.DeviceDto
import com.zolie.app.core.network.dto.DeviceRegistrationDto
import com.zolie.app.core.network.dto.EmailCodeLoginRequestDto
import com.zolie.app.core.network.dto.EmailCodeRequestDto
import com.zolie.app.core.network.dto.EmailCodeSentDto
import com.zolie.app.core.network.dto.EmailVerificationConfirmRequestDto
import com.zolie.app.core.network.dto.EventDto
import com.zolie.app.core.network.dto.InterestDto
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.dto.PasswordLoginRequestDto
import com.zolie.app.core.network.dto.PasswordResetRequestDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.SettingsDto
import com.zolie.app.core.network.dto.StoryDto
import com.zolie.app.core.network.dto.SyncRequestDto
import com.zolie.app.core.network.dto.UpdateInterestsRequestDto
import com.zolie.app.core.network.dto.UpdateProfileRequestDto
import com.zolie.app.core.network.dto.UpdateSettingsRequestDto
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.core.preferences.AppLocale
import com.zolie.app.core.preferences.PreferencesRepository
import com.zolie.app.core.preferences.ThemeMode
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.feature.feed.FeedMessage
import com.zolie.app.feature.feed.FeedRealtime
import com.zolie.app.feature.feed.FeedSync
import com.zolie.app.feature.feed.MediaUploader
import com.zolie.app.feature.media.PickedVideo
import com.zolie.app.feature.media.Published
import com.zolie.app.feature.media.UploadCenter
import com.zolie.app.feature.media.VideoPurpose
import com.zolie.app.feature.media.VideoUploads
import java.lang.reflect.Proxy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Before
import retrofit2.HttpException
import retrofit2.Response

fun testHttpError(status: Int, code: String, message: String, retryAfter: String? = null): HttpException =
    HttpException(testErrorResponse<Any>(status, code, message, retryAfter))

fun <T> testErrorResponse(status: Int, code: String, message: String, retryAfter: String? = null): Response<T> {
    val body = """{"status":$status,"code":"$code","message":"$message"}"""
        .toResponseBody("application/problem+json".toMediaType())
    val raw = okhttp3.Response.Builder()
        .code(status)
        .message("error")
        .protocol(okhttp3.Protocol.HTTP_1_1)
        .request(okhttp3.Request.Builder().url("http://localhost/").build())
        .apply { retryAfter?.let { header("Retry-After", it) } }
        .build()
    return Response.error(body, raw)
}

fun testAccount(
    uid: String = "uid-1",
    email: String? = "sreypich@gmail.com",
    isEmailVerified: Boolean = true,
    hasPassword: Boolean = true,
    hasGoogle: Boolean = false,
    hasPhone: Boolean = false
) = FirebaseAuthAccount(
    uid = uid,
    email = email,
    phoneNumber = null,
    displayName = "Sreypich",
    isEmailVerified = isEmailVerified,
    hasPasswordProvider = hasPassword,
    hasGoogleProvider = hasGoogle,
    hasPhoneProvider = hasPhone
)

fun testMe(theme: String = "light", locale: String = "en", status: String = "active", id: String = "user-uuid-1") = MeDto(
    id = id,
    username = "sreypich.k",
    displayName = "Sreypich Kim",
    email = "sreypich@zolie.app",
    accountType = "public",
    role = "user",
    status = status,
    ageGroup = "adult",
    settings = SettingsDto(
        isPrivate = false,
        showOnlineStatus = true,
        readReceipts = true,
        dataSaver = false,
        hideDatingFromFollowing = false,
        whoCanMessage = "followers",
        whoCanMention = "everyone",
        storyRepliesFrom = "followers",
        theme = theme,
        locale = locale
    ),
    dating = DatingSummaryDto(eligible = true, status = null),
    createdAt = "2026-12-01T00:00:00Z"
)

class FakePreferences(initialGuest: Boolean = false) : PreferencesRepository {
    val themeModeFlow = MutableStateFlow(ThemeMode.SYSTEM)
    val localeFlow = MutableStateFlow(AppLocale.ENGLISH)
    val guestFlow = MutableStateFlow(initialGuest)
    val rememberedLoginFlow = MutableStateFlow<String?>(null)
    val pendingInterestsFlow = MutableStateFlow<String?>(null)
    var notificationAsked = false

    override val themeMode: Flow<ThemeMode> = themeModeFlow
    override val locale: Flow<AppLocale> = localeFlow
    override val isGuest: Flow<Boolean> = guestFlow
    override val rememberedLogin: Flow<String?> = rememberedLoginFlow

    override suspend fun setThemeMode(mode: ThemeMode) { themeModeFlow.value = mode }
    override suspend fun setLocale(locale: AppLocale) { localeFlow.value = locale }
    override suspend fun setGuest(guest: Boolean) { guestFlow.value = guest }
    override suspend fun setRememberedLogin(identifier: String?) { rememberedLoginFlow.value = identifier }
    override suspend fun isGuestNow(): Boolean = guestFlow.value
    override suspend fun pendingInterestsUserId(): String? = pendingInterestsFlow.value
    override suspend fun setPendingInterestsUserId(userId: String?) { pendingInterestsFlow.value = userId }
    override suspend fun notificationPermissionAsked(): Boolean = notificationAsked
    override suspend fun setNotificationPermissionAsked() { notificationAsked = true }
}

class RecordingAuthGateway(var account: FirebaseAuthAccount? = null) : AuthGateway {
    val dummyAccount: FirebaseAuthAccount = testAccount(isEmailVerified = false)
    var lastCustomToken: String? = null
    val customTokens = mutableListOf<String>()
    var signUpCalled = false
    var verifyOtpCalled = false
    var verifyOtpCalls = 0
    var verifyOtpResult: ApiResult<FirebaseAuthAccount>? = null
    var otpEvent: PhoneOtpEvent? = null
    var signedOutCalled = false
    var signOutCount = 0
    var reloadResult: ApiResult<FirebaseAuthAccount?>? = null
    var customTokenResult: ApiResult<FirebaseAuthAccount>? = null
    var reauthPasswordResult: ApiResult<Unit> = ApiResult.Success(Unit)
    var reauthGoogleResult: ApiResult<Unit> = ApiResult.Success(Unit)
    var updatePasswordResult: ApiResult<Unit> = ApiResult.Success(Unit)
    var tokenHandler: suspend (Boolean) -> String? = { "fake-token" }
    var reloadCalls = 0
    var forceRefreshCalls = 0
    var lastReauthPassword: String? = null
    var lastReauthGoogleToken: String? = null
    var lastUpdatePassword: Pair<String?, String>? = null
    var capturedSignedOutListener: (() -> Unit)? = null

    override fun currentAccount(): FirebaseAuthAccount? = account
    override suspend fun getIdToken(forceRefresh: Boolean): String? {
        if (forceRefresh) forceRefreshCalls++
        return tokenHandler(forceRefresh)
    }
    override suspend fun reloadCurrentAccount(): ApiResult<FirebaseAuthAccount?> {
        reloadCalls++
        return reloadResult ?: ApiResult.Success(account)
    }
    override suspend fun signUpWithEmail(email: String, password: String): ApiResult<FirebaseAuthAccount> {
        signUpCalled = true
        return ApiResult.Success(dummyAccount.copy(email = email))
    }
    override suspend fun signInWithGoogleIdToken(idToken: String): ApiResult<FirebaseAuthAccount> =
        ApiResult.Success(account ?: dummyAccount)
    override suspend fun signInWithCustomToken(customToken: String): ApiResult<FirebaseAuthAccount> {
        lastCustomToken = customToken
        customTokens += customToken
        return customTokenResult ?: ApiResult.Success(account ?: dummyAccount)
    }
    override fun sendPhoneOtp(
        activity: Activity,
        phoneE164: String,
        forceResend: Boolean,
        onEvent: (PhoneOtpEvent) -> Unit
    ) {
        otpEvent?.let(onEvent)
    }
    override suspend fun verifyPhoneOtp(verificationId: String, code: String): ApiResult<FirebaseAuthAccount> {
        verifyOtpCalled = true
        verifyOtpCalls++
        return verifyOtpResult ?: ApiResult.Success(account ?: dummyAccount)
    }
    override suspend fun reauthenticateWithPassword(password: String): ApiResult<Unit> {
        lastReauthPassword = password
        return reauthPasswordResult
    }
    override suspend fun reauthenticateWithGoogle(idToken: String): ApiResult<Unit> {
        lastReauthGoogleToken = idToken
        return reauthGoogleResult
    }
    override suspend fun updatePassword(currentPassword: String?, newPassword: String): ApiResult<Unit> {
        lastUpdatePassword = currentPassword to newPassword
        return updatePasswordResult
    }
    override fun setSignedOutListener(listener: (() -> Unit)?) {
        capturedSignedOutListener = listener
    }
    override fun signOut() {
        signedOutCalled = true
        signOutCount++
        account = null
    }

    var linkGoogleResult: ApiResult<FirebaseAuthAccount>? = null
    var linkedGoogleToken: String? = null
    var deleteCalls = 0
    override suspend fun linkGoogle(idToken: String): ApiResult<FirebaseAuthAccount> {
        linkedGoogleToken = idToken
        val result = linkGoogleResult ?: ApiResult.Success((account ?: dummyAccount).copy(hasGoogleProvider = true))
        if (result is ApiResult.Success) account = result.data
        return result
    }
    override suspend fun deleteCurrentUser(): ApiResult<Unit> {
        deleteCalls++
        account = null
        return ApiResult.Success(Unit)
    }
}

class RecordingAuthApi(
    private val checkUsernameThrows: Throwable? = null,
    private val emailCodeThrows: Throwable? = null,
    private val sentResponse: EmailCodeSentDto = EmailCodeSentDto(expiresInSeconds = 600, resendAfterSeconds = 60),
    private val loginThrows: Throwable? = null,
    private val passwordLoginThrows: Throwable? = null,
    private val resetResponse: Response<Unit> = Response.success(Unit)
) : AuthApi {
    var lastEmailCodeRequest: EmailCodeRequestDto? = null
    var lastLoginRequest: EmailCodeLoginRequestDto? = null
    var lastResetRequest: PasswordResetRequestDto? = null
    val passwordLoginRequests = mutableListOf<PasswordLoginRequestDto>()
    var passwordLoginToken: String = "password-token"
    val checkRequests = mutableListOf<EmailCodeLoginRequestDto>()
    var checkHandler: suspend (EmailCodeLoginRequestDto) -> Response<Unit> = { Response.success(Unit) }
    var passwordLoginHandler: (suspend (PasswordLoginRequestDto) -> CustomTokenResponseDto)? = null

    val lastPasswordLoginRequest: PasswordLoginRequestDto? get() = passwordLoginRequests.lastOrNull()

    override suspend fun checkUsername(username: String): AvailabilityResponseDto {
        checkUsernameThrows?.let { throw it }
        return AvailabilityResponseDto(username, available = true)
    }

    override suspend fun loginWithPassword(body: PasswordLoginRequestDto): CustomTokenResponseDto {
        passwordLoginRequests += body
        passwordLoginHandler?.let { return it(body) }
        passwordLoginThrows?.let { throw it }
        return CustomTokenResponseDto(passwordLoginToken)
    }

    override suspend fun requestEmailCode(body: EmailCodeRequestDto): EmailCodeSentDto {
        lastEmailCodeRequest = body
        emailCodeThrows?.let { throw it }
        return sentResponse
    }

    override suspend fun loginWithEmailCode(body: EmailCodeLoginRequestDto): CustomTokenResponseDto {
        lastLoginRequest = body
        loginThrows?.let { throw it }
        return CustomTokenResponseDto("custom-token")
    }

    override suspend fun checkPasswordResetCode(body: EmailCodeLoginRequestDto): Response<Unit> {
        checkRequests += body
        return checkHandler(body)
    }

    override suspend fun resetPassword(body: PasswordResetRequestDto): Response<Unit> {
        lastResetRequest = body
        return resetResponse
    }
}

class StubAccountApi(
    private val revokeThrows: Throwable? = null,
    private val verificationRequestThrows: Throwable? = null,
    private val verificationSent: EmailCodeSentDto = EmailCodeSentDto(),
    private val confirmResponse: Response<Unit> = Response.success(Unit),
    private val getMeHandler: suspend () -> MeDto = { error("Not configured") },
    private val updateSettingsHandler: (suspend (UpdateSettingsRequestDto) -> SettingsDto)? = null
) : AccountApi {
    var verificationRequestCalls = 0
    var confirmCalls = 0
    var revokeCalls = 0
    var getMeCalls = 0
    var lastConfirmRequest: EmailVerificationConfirmRequestDto? = null
    var lastDeletionRequest: DeletionRequestDto? = null
    var deletionCalls = 0
    var deletionThrows: Throwable? = null
    val registeredDevices = mutableListOf<DeviceRegistrationDto>()
    val removedTokens = mutableListOf<String>()
    var registerHandler: suspend (DeviceRegistrationDto) -> Response<Unit> = { Response.success(Unit) }
    var removeHandler: suspend (String) -> Response<Unit> = { Response.success(Unit) }

    override suspend fun sync(body: SyncRequestDto): MeDto = getMeHandler()
    override suspend fun getMe(): MeDto {
        getMeCalls++
        return getMeHandler()
    }
    override suspend fun updateProfile(body: UpdateProfileRequestDto): MeDto = getMeHandler()
    override suspend fun requestDeletion(body: DeletionRequestDto): DeletionResponseDto {
        deletionCalls++
        lastDeletionRequest = body
        deletionThrows?.let { throw it }
        return DeletionResponseDto("2027-01-01T00:00:00Z")
    }
    override suspend fun cancelDeletion(): Response<Unit> = Response.success(Unit)
    override suspend fun revokeOtherSessions(): Response<Unit> {
        revokeCalls++
        revokeThrows?.let { throw it }
        return Response.success(Unit)
    }
    override suspend fun deleteAccountNow(): Response<Unit> = Response.success(Unit)
    override suspend fun getSettings(): SettingsDto = getMeHandler().settings
    override suspend fun updateSettings(body: UpdateSettingsRequestDto): SettingsDto =
        updateSettingsHandler?.invoke(body) ?: getMeHandler().settings
    override suspend fun listDevices(): List<DeviceDto> = emptyList()
    override suspend fun registerDevice(body: DeviceRegistrationDto): Response<Unit> {
        registeredDevices += body
        return registerHandler(body)
    }
    override suspend fun removeDevice(token: String): Response<Unit> {
        removedTokens += token
        return removeHandler(token)
    }
    override suspend fun requestEmailVerification(): EmailCodeSentDto {
        verificationRequestCalls++
        verificationRequestThrows?.let { throw it }
        return verificationSent
    }
    override suspend fun confirmEmailVerification(body: EmailVerificationConfirmRequestDto): Response<Unit> {
        confirmCalls++
        lastConfirmRequest = body
        return confirmResponse
    }
}

class StubInterestsApi : InterestsApi {
    override suspend fun listAll(): List<InterestDto> = emptyList()
    override suspend fun listMine(): List<InterestDto> = emptyList()
    override suspend fun replaceMine(body: UpdateInterestsRequestDto): List<InterestDto> = emptyList()
}

/** An API whose every call fails the test, so a fake only overrides what it expects to be used. */
inline fun <reified T : Any> unimplemented(): T =
    Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, _ ->
        throw AssertionError("Unexpected call: ${T::class.java.simpleName}.${method.name}")
    } as T

/** Main and the FeedSync scope run on one test dispatcher, so runCurrent() drives both. */
@OptIn(ExperimentalCoroutinesApi::class)
abstract class MainDispatcherTest {
    protected val dispatcher = StandardTestDispatcher()
    protected val sync by lazy { FeedSync(CoroutineScope(dispatcher)) }
    protected val center by lazy { UploadCenter(CoroutineScope(SupervisorJob() + dispatcher)) }

    protected fun TestScope.collectPublished(): List<Published> {
        val published = mutableListOf<Published>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { center.published.collect { published += it } }
        return published
    }

    @Before
    fun setMainDispatcher() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    protected fun test(body: suspend TestScope.() -> Unit) = runTest(dispatcher) { body() }

    protected fun TestScope.collectMessages(): List<FeedMessage> {
        val messages = mutableListOf<FeedMessage>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { sync.messages.collect { messages += it } }
        return messages
    }
}

class FakeFeedRealtime : FeedRealtime {
    private val eventFlow = MutableSharedFlow<RealtimeEvent>(extraBufferCapacity = 16)
    override val events: Flow<RealtimeEvent> = eventFlow
    override val connected: Flow<Boolean> = MutableStateFlow(false)
    val watched = mutableListOf<List<String>>()

    override fun watchPosts(ids: List<String>): Boolean {
        watched += ids
        return true
    }

    fun emit(event: RealtimeEvent) {
        check(eventFlow.tryEmit(event))
    }
}

class FakeUploader : MediaUploader {
    val uploaded = mutableListOf<String>()
    var handler: suspend (String) -> ApiResult<String> = { ApiResult.Success("media-$it") }

    override suspend fun uploadImage(uri: String, purpose: String, onProgress: (Float) -> Unit): ApiResult<String> {
        uploaded += uri
        return handler(uri)
    }
}

/** Destroys [viewModel] the way leaving its screen does, which calls onCleared. */
@Suppress("UNCHECKED_CAST")
fun clearViewModel(viewModel: ViewModel) {
    val store = ViewModelStore()
    val factory = object : ViewModelProvider.Factory {
        override fun <T : ViewModel> create(modelClass: Class<T>): T = viewModel as T
    }
    ViewModelProvider(store, factory)[viewModel.javaClass]
    store.clear()
}

fun testVideo(
    uri: String = "video",
    mimeType: String? = "video/mp4",
    sizeBytes: Long = 1_000,
    durationMs: Int = 10_000,
    isHdr: Boolean = false
) = PickedVideo(uri, mimeType, sizeBytes, durationMs, isHdr = isHdr)

/** Every picked uri is a good 10 second MP4 until [readHandler] says otherwise. */
class FakeVideoUploads : VideoUploads {
    val uploaded = mutableListOf<String>()
    val purposes = mutableListOf<VideoPurpose>()
    var readHandler: suspend (String) -> PickedVideo? = { testVideo(it) }
    var handler: suspend (PickedVideo, (Float) -> Unit) -> ApiResult<String> =
        { video, _ -> ApiResult.Success("media-${video.uri}") }

    override suspend fun read(uri: String): PickedVideo? = readHandler(uri)
    override suspend fun frame(uri: String, atMs: Int): Bitmap? = null
    override suspend fun upload(video: PickedVideo, purpose: VideoPurpose, onProgress: (Float) -> Unit): ApiResult<String> {
        uploaded += video.uri
        purposes += purpose
        return handler(video, onProgress)
    }
}

fun testUser(id: String = "u1") = UserSummaryDto(id = id, username = "user.$id", displayName = "User $id")

fun testPost(id: String, isMine: Boolean = false) = PostDto(
    id = id,
    type = "text",
    caption = "Post $id",
    visibility = "public",
    author = testUser(),
    isMine = isMine,
    createdAt = "2026-12-01T00:00:00Z"
)

fun testComment(id: String, parentId: String? = null) = CommentDto(
    id = id,
    author = testUser(),
    text = "Comment $id",
    parentId = parentId,
    createdAt = "2026-12-01T00:00:00Z"
)

fun testStory(id: String, seen: Boolean = false, isMine: Boolean = false) = StoryDto(
    id = id,
    author = testUser(),
    text = "Story $id",
    audience = "everyone",
    seen = seen,
    isMine = isMine,
    createdAt = "2026-12-24T00:00:00Z",
    expiresAt = "2026-12-25T00:00:00Z"
)

fun testEvent(id: String = "e1", myRsvp: String? = null, going: Int = 0, interested: Int = 0) = EventDto(
    id = id,
    title = "Water Festival",
    startsAt = "2026-12-30T10:00:00Z",
    host = testUser(),
    myRsvp = myRsvp,
    goingCount = going,
    interestedCount = interested
)
