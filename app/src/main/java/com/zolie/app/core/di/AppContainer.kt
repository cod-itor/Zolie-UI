package com.zolie.app.core.di

import android.content.Context
import com.zolie.app.BuildConfig
import com.zolie.app.core.auth.AuthRepository
import com.zolie.app.core.auth.FirebaseAuthGateway
import com.zolie.app.core.auth.GoogleSignInHelper
import com.zolie.app.core.auth.SessionManager
import com.zolie.app.core.auth.SessionState
import com.zolie.app.core.media.VideoCache
import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.network.NetworkMonitor
import com.zolie.app.core.network.SessionEventBus
import com.zolie.app.core.network.api.AccountApi
import com.zolie.app.core.network.api.AccountExtrasApi
import com.zolie.app.core.network.api.AuthApi
import com.zolie.app.core.network.api.ChatApi
import com.zolie.app.core.network.api.CollectionsApi
import com.zolie.app.core.network.api.DatingApi
import com.zolie.app.core.network.api.EventsApi
import com.zolie.app.core.network.api.ExploreApi
import com.zolie.app.core.network.api.FeedApi
import com.zolie.app.core.network.api.HashtagsApi
import com.zolie.app.core.network.api.HelpApi
import com.zolie.app.core.network.api.InsightsApi
import com.zolie.app.core.network.api.InterestsApi
import com.zolie.app.core.network.api.MediaApi
import com.zolie.app.core.network.api.NotesApi
import com.zolie.app.core.network.api.NotificationsApi
import com.zolie.app.core.network.api.PlacesApi
import com.zolie.app.core.network.api.PostsApi
import com.zolie.app.core.network.api.ProfilesApi
import com.zolie.app.core.network.api.ReelsApi
import com.zolie.app.core.network.api.ReportsApi
import com.zolie.app.core.network.api.SearchApi
import com.zolie.app.core.network.api.SoundsApi
import com.zolie.app.core.network.api.StoriesApi
import com.zolie.app.core.preferences.PreferencesRepository
import com.zolie.app.core.preferences.UserPreferencesStore
import com.zolie.app.core.push.FirebasePushTokenSource
import com.zolie.app.core.push.PushNotifier
import com.zolie.app.core.push.PushRegistrar
import com.zolie.app.core.push.PushRouter
import com.zolie.app.core.realtime.RealtimeClient
import com.zolie.app.feature.home.FeedRepository
import com.zolie.app.feature.home.GreetingGate
import com.zolie.app.feature.chat.ChatMediaServices
import com.zolie.app.feature.chat.chatMediaServices
import com.zolie.app.feature.media.UploadCenter
import com.zolie.app.feature.profile.ProfileRepository
import com.zolie.app.feature.today.TodayIntroGate
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import retrofit2.Retrofit

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val json: Json = NetworkClient.createJson()
    val preferences: PreferencesRepository = UserPreferencesStore(appContext)
    val authGateway: FirebaseAuthGateway = FirebaseAuthGateway()
    val googleSignInHelper: GoogleSignInHelper = GoogleSignInHelper()
    val sessionEvents: SessionEventBus = SessionEventBus()

    val apiClient: OkHttpClient = NetworkClient.createOkHttpClient(authGateway, sessionEvents, json)
    val uploadClient: OkHttpClient = NetworkClient.createUploadClient()

    val retrofit: Retrofit = NetworkClient.createRetrofit(
        baseUrl = BuildConfig.API_BASE_URL,
        okHttpClient = apiClient,
        json = json
    )

    val authApi: AuthApi = retrofit.create(AuthApi::class.java)
    val accountApi: AccountApi = retrofit.create(AccountApi::class.java)
    val interestsApi: InterestsApi = retrofit.create(InterestsApi::class.java)
    val feedApi: FeedApi = retrofit.create(FeedApi::class.java)
    val postsApi: PostsApi = retrofit.create(PostsApi::class.java)
    val searchApi: SearchApi = retrofit.create(SearchApi::class.java)
    val mediaApi: MediaApi = retrofit.create(MediaApi::class.java)
    val placesApi: PlacesApi = retrofit.create(PlacesApi::class.java)
    val storiesApi: StoriesApi = retrofit.create(StoriesApi::class.java)
    val eventsApi: EventsApi = retrofit.create(EventsApi::class.java)
    val hashtagsApi: HashtagsApi = retrofit.create(HashtagsApi::class.java)
    val reelsApi: ReelsApi = retrofit.create(ReelsApi::class.java)
    val soundsApi: SoundsApi = retrofit.create(SoundsApi::class.java)
    val exploreApi: ExploreApi = retrofit.create(ExploreApi::class.java)
    val collectionsApi: CollectionsApi = retrofit.create(CollectionsApi::class.java)
    val reportsApi: ReportsApi = retrofit.create(ReportsApi::class.java)
    val insightsApi: InsightsApi = retrofit.create(InsightsApi::class.java)
    val helpApi: HelpApi = retrofit.create(HelpApi::class.java)
    val profilesApi: ProfilesApi = retrofit.create(ProfilesApi::class.java)
    val chatApi: ChatApi = retrofit.create(ChatApi::class.java)
    val notesApi: NotesApi = retrofit.create(NotesApi::class.java)
    val notificationsApi: NotificationsApi = retrofit.create(NotificationsApi::class.java)
    val datingApi: DatingApi = retrofit.create(DatingApi::class.java)
    val accountExtrasApi: AccountExtrasApi = retrofit.create(AccountExtrasApi::class.java)

    val realtime: RealtimeClient = RealtimeClient(
        socketUrl = RealtimeClient.socketUrlFor(NetworkClient.resolveApiBaseUrl(BuildConfig.API_BASE_URL)),
        baseClient = uploadClient,
        tokenProvider = authGateway,
        json = json
    )

    /** The daily greeting waits until the Cambodia Today intro is closed. */
    val greetingGate: GreetingGate = object : GreetingGate {
        override val blocking = TodayIntroGate.blocking
    }

    val networkMonitor: NetworkMonitor = NetworkMonitor(appContext, listOf(apiClient, uploadClient)) { realtime.reconnectNow() }
        .also { it.start() }

    val authRepository: AuthRepository = AuthRepository(
        authGateway = authGateway,
        authApi = authApi,
        accountApi = accountApi,
        interestsApi = interestsApi,
        json = json
    )

    val sessionManager: SessionManager = SessionManager(
        authRepository = authRepository,
        preferences = preferences,
        sessionEvents = sessionEvents
    )

    val videoCache: VideoCache = VideoCache(appContext, uploadClient) {
        (sessionManager.state.value as? SessionState.Authenticated)?.me?.settings?.dataSaver == true
    }

    val feedRepository: FeedRepository = FeedRepository(
        feedApi = feedApi,
        json = json,
        postsApi = postsApi,
        searchApi = searchApi
    )

    val uploadCenter: UploadCenter = UploadCenter()
    val chatMedia: ChatMediaServices = chatMediaServices(appContext, mediaApi, uploadClient, json)
    val pushRouter: PushRouter = PushRouter()
    val pushNotifier: PushNotifier = PushNotifier(appContext)
    val pushRegistrar: PushRegistrar = PushRegistrar(
        accountApi = accountApi,
        tokenSource = FirebasePushTokenSource(),
        json = json
    )

    val profileRepository: ProfileRepository = ProfileRepository(
        accountApi = accountApi,
        mediaApi = mediaApi,
        placesApi = placesApi,
        uploadClient = uploadClient,
        json = json
    )

    init {
        pushRegistrar.bind(sessionManager.state)
        realtime.bind(sessionManager.state)
        sessionManager.addSignOutHook { uploadCenter.clear() }
        sessionManager.addSignOutHook { chatMedia.outbox.clear() }
        sessionManager.addSignOutHook { pushRegistrar.unregisterBeforeSignOut() }
    }
}
