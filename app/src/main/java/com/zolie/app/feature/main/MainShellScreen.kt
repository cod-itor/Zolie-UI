package com.zolie.app.feature.main

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zolie.app.R
import com.zolie.app.core.auth.FirebaseAuthAccount
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.preferences.ThemeMode
import com.zolie.app.core.navigation.ZolieRoute
import com.zolie.app.core.push.PushDestination
import com.zolie.app.core.push.toRoute
import com.zolie.app.core.ui.ScopedViewModelOwner
import com.zolie.app.feature.auth.AuthRoutes
import com.zolie.app.feature.auth.EmailVerificationScreen
import com.zolie.app.feature.auth.GuestPromptSheet
import com.zolie.app.feature.chat.ChatScreen
import com.zolie.app.feature.chat.rememberChatUnreadCount
import com.zolie.app.feature.notifications.NotificationBadge
import com.zolie.app.feature.notifications.NotificationsScreen
import com.zolie.app.feature.clips.ClipsPlaceholderScreen
import com.zolie.app.feature.home.CreatePostScreen
import com.zolie.app.feature.home.HomeScreen
import com.zolie.app.feature.home.SearchScreen
import com.zolie.app.feature.home.StoryViewerOverlay
import com.zolie.app.feature.profile.EditProfileScreen
import com.zolie.app.feature.profile.ProfileScreen
import com.zolie.app.feature.settings.AccountScreen
import com.zolie.app.feature.settings.ChangePasswordScreen
import com.zolie.app.feature.settings.DeleteAccountScreen
import com.zolie.app.feature.settings.PrivacyScreen
import com.zolie.app.feature.settings.SettingsScreen
import com.zolie.app.feature.sneh.SnehScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

private enum class MainOverlay(val depth: Int, val allowGuest: Boolean = false) {
    NONE(0, allowGuest = true),
    SEARCH(1, allowGuest = true),
    MESSAGES(1),
    ACTIVITY(1),
    CREATE_POST(1),
    EDIT_PROFILE(1),
    SETTINGS(1),
    ACCOUNT(2),
    PRIVACY(2),
    CHANGE_PASSWORD(3),
    DELETE_ACCOUNT(3),
    VERIFY_EMAIL(3)
}

@Composable
fun MainShellScreen(
    container: AppContainer,
    account: FirebaseAuthAccount?,
    me: MeDto?,
    themeMode: ThemeMode,
    onNavigateToAuth: (String) -> Unit,
    onLogOut: (rememberLogin: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    // DEMO: replaced by the last area to finish (removes the demoStore wiring)
    val demoState by container.demoStore.state.collectAsStateWithLifecycle()
    val tabStateHolder = rememberSaveableStateHolder()

    var selectedTab by rememberSaveable { mutableStateOf(MainTab.HOME) }
    var overlay by rememberSaveable { mutableStateOf(MainOverlay.NONE) }
    var showGuestPrompt by rememberSaveable { mutableStateOf(false) }
    var openStoryIndex by rememberSaveable { mutableStateOf<Int?>(null) }
    var initialChatId by rememberSaveable { mutableStateOf<String?>(null) }
    var initialChatUserId by rememberSaveable { mutableStateOf<String?>(null) }
    var chatLaunchKey by rememberSaveable { mutableIntStateOf(0) }
    var newestCreatedPost by remember { mutableStateOf<PostDto?>(null) }
    var postsRefreshKey by rememberSaveable { mutableIntStateOf(0) }

    val postedToast = stringResource(R.string.composer_posted_toast)
    val storyReplyToast = stringResource(R.string.story_reply_sent)
    val deleteScheduledMsg = stringResource(R.string.delete_scheduled_toast)
    val emailVerifiedMsg = stringResource(R.string.verify_email_done)

    fun showMessage(message: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    val context = LocalContext.current
    val pendingPush by container.pushRouter.pending.collectAsStateWithLifecycle()
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {}

    // CHAT ROUTES
    val chatUnread by rememberChatUnreadCount(container, me?.id)
    val notificationBadge = remember(container, me?.id) {
        if (me == null) {
            null
        } else {
            val badgeScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
            NotificationBadge(container.notificationsApi, container.realtime, container.json, badgeScope) to badgeScope
        }
    }
    DisposableEffect(notificationBadge) {
        notificationBadge?.first?.refresh()
        onDispose {
            notificationBadge?.first?.clear()
            notificationBadge?.second?.cancel()
        }
    }
    val noNotificationCount = remember { MutableStateFlow(0L) }
    val notificationUnread by (notificationBadge?.first?.unreadCount ?: noNotificationCount).collectAsStateWithLifecycle()

    fun openChat(conversationId: String? = null, userId: String? = null) {
        initialChatId = conversationId
        initialChatUserId = if (conversationId == null) userId else null
        chatLaunchKey += 1
        overlay = MainOverlay.MESSAGES
    }

    fun openRoute(route: ZolieRoute) {
        when (route) {
            is ZolieRoute.Conversation -> openChat(conversationId = route.conversationId)
            is ZolieRoute.DirectMessage -> openChat(userId = route.userId)
            ZolieRoute.Inbox -> openChat()
            ZolieRoute.Notifications -> overlay = MainOverlay.ACTIVITY
            ZolieRoute.Sneh -> {
                overlay = MainOverlay.NONE
                selectedTab = MainTab.SNEH
            }
            is ZolieRoute.Profile -> {
                overlay = MainOverlay.NONE
                selectedTab = if (route.userId != null && route.userId == me?.id) MainTab.ME else MainTab.HOME
            }
            is ZolieRoute.Clip -> {
                overlay = MainOverlay.NONE
                selectedTab = MainTab.CLIPS
            }
            is ZolieRoute.PostDetail, is ZolieRoute.Story, is ZolieRoute.Event, ZolieRoute.Home -> {
                overlay = MainOverlay.NONE
                selectedTab = MainTab.HOME
            }
        }
    }

    fun openPushDestination(destination: PushDestination) {
        if (me == null) {
            overlay = MainOverlay.NONE
            selectedTab = MainTab.HOME
            return
        }
        openRoute(destination.toRoute())
    }
    // END CHAT ROUTES

    LaunchedEffect(me != null) {
        if (me != null &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED &&
            !container.preferences.notificationPermissionAsked()
        ) {
            container.preferences.setNotificationPermissionAsked()
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(pendingPush) {
        val destination = pendingPush ?: return@LaunchedEffect
        openPushDestination(destination)
        container.pushRouter.consume()
    }

    fun navigateOverlayBack() {
        if (openStoryIndex != null) {
            openStoryIndex = null
            return
        }
        overlay = when (overlay) {
            MainOverlay.CHANGE_PASSWORD, MainOverlay.DELETE_ACCOUNT, MainOverlay.VERIFY_EMAIL -> MainOverlay.ACCOUNT
            MainOverlay.ACCOUNT, MainOverlay.PRIVACY -> MainOverlay.SETTINGS
            MainOverlay.SETTINGS,
            MainOverlay.EDIT_PROFILE,
            MainOverlay.CREATE_POST,
            MainOverlay.SEARCH,
            MainOverlay.MESSAGES,
            MainOverlay.ACTIVITY -> {
                initialChatId = null
                initialChatUserId = null
                MainOverlay.NONE
            }
            MainOverlay.NONE -> MainOverlay.NONE
        }
    }

    BackHandler(enabled = overlay != MainOverlay.NONE || openStoryIndex != null) {
        navigateOverlayBack()
    }

    val activeOverlay = if (me == null && !overlay.allowGuest) MainOverlay.NONE else overlay

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ZolieTheme.colors.surfaceBackground)
    ) {
        AnimatedContent(
            targetState = activeOverlay,
            transitionSpec = {
                val isModalTarget = targetState == MainOverlay.EDIT_PROFILE || targetState == MainOverlay.CREATE_POST
                val isModalInitial = initialState == MainOverlay.EDIT_PROFILE || initialState == MainOverlay.CREATE_POST
                val transform = when {
                    isModalTarget -> {
                        ZolieMotion.modalEnter() togetherWith ZolieMotion.modalBackgroundExit()
                    }
                    isModalInitial -> {
                        ZolieMotion.modalBackgroundEnter() togetherWith ZolieMotion.modalExit()
                    }
                    targetState.depth > initialState.depth -> {
                        ZolieMotion.slideInForward() togetherWith ZolieMotion.slideOutForward()
                    }
                    else -> {
                        ZolieMotion.slideInBack() togetherWith ZolieMotion.slideOutBack()
                    }
                }
                ContentTransform(
                    targetContentEnter = transform.targetContentEnter,
                    initialContentExit = transform.initialContentExit,
                    targetContentZIndex = targetState.depth.toFloat()
                )
            },
            modifier = Modifier.fillMaxSize(),
            label = "mainOverlayTransition"
        ) { currentOverlay ->
            if (currentOverlay == MainOverlay.NONE) {
                Box(modifier = Modifier.fillMaxSize()) {
                    // 4-Tab Root Shell
                    AnimatedContent(
                        targetState = selectedTab,
                        transitionSpec = { ZolieMotion.tabEnter() togetherWith ZolieMotion.tabExit() },
                        label = "mainTabTransition"
                    ) { tab ->
                        tabStateHolder.SaveableStateProvider(tab.name) {
                            when (tab) {
                                MainTab.HOME -> {
                                    HomeScreen(
                                        feedRepository = container.feedRepository,
                                        demoStore = container.demoStore,
                                        me = me,
                                        newestCreatedPost = newestCreatedPost,
                                        onLogInClick = { onNavigateToAuth(AuthRoutes.LOGIN) },
                                        onRequireAuth = { showGuestPrompt = true },
                                        onProfileClick = { selectedTab = MainTab.ME },
                                        onOpenSearch = { overlay = MainOverlay.SEARCH },
                                        onOpenMessages = { openChat() },
                                        onOpenActivity = { overlay = MainOverlay.ACTIVITY },
                                        onOpenStory = { idx -> openStoryIndex = idx },
                                        onShowMessage = ::showMessage,
                                        hasUnreadMessages = chatUnread > 0,
                                        hasUnreadActivity = notificationUnread > 0
                                    )
                                }

                                MainTab.CLIPS -> {
                                    ClipsPlaceholderScreen(
                                        me = me,
                                        feedRepository = container.feedRepository,
                                        demoStore = container.demoStore,
                                        onRequireAuth = { showGuestPrompt = true },
                                        onOpenSearch = { overlay = MainOverlay.SEARCH },
                                        onShowMessage = ::showMessage
                                    )
                                }

                                MainTab.SNEH -> {
                                    SnehScreen(
                                        container = container,
                                        me = me,
                                        onRequireAuth = { showGuestPrompt = true },
                                        onOpenChat = { convId -> openChat(conversationId = convId) },
                                        onShowMessage = ::showMessage
                                    )
                                }

                                MainTab.ME -> {
                                    ProfileScreen(
                                        me = me,
                                        authRepository = container.authRepository,
                                        feedRepository = container.feedRepository,
                                        demoStore = container.demoStore,
                                        sessionManager = container.sessionManager,
                                        postsRefreshKey = postsRefreshKey,
                                        onRequireAuth = { showGuestPrompt = true },
                                        onEditProfile = { overlay = MainOverlay.EDIT_PROFILE },
                                        onOpenSettings = { overlay = MainOverlay.SETTINGS },
                                        onShowMessage = ::showMessage
                                    )
                                }
                            }
                        }
                    }

                    // Snackbar + Floating Dock
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                    ) {
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier.padding(horizontal = ZolieSpacing.lg)
                        )
                        ZolieDock(
                            selectedTab = selectedTab,
                            onSelectTab = { selectedTab = it },
                            onCreateClick = {
                                if (me == null) showGuestPrompt = true else overlay = MainOverlay.CREATE_POST
                            }
                        )
                    }
                }
            } else {
                // Full-Screen Overlays (no Dock)
                Box(modifier = Modifier.fillMaxSize()) {
                    ScopedViewModelOwner {
                        when (currentOverlay) {
                            MainOverlay.SEARCH -> {
                                SearchScreen(
                                    feedRepository = container.feedRepository,
                                    profileRepository = container.profileRepository,
                                    demoStore = container.demoStore,
                                    isGuest = me == null,
                                    onRequireAuth = { showGuestPrompt = true },
                                    onBack = { overlay = MainOverlay.NONE }
                                )
                            }

                            MainOverlay.MESSAGES -> {
                                key(chatLaunchKey) {
                                    ChatScreen(
                                        container = container,
                                        me = me,
                                        initialConversationId = initialChatId,
                                        initialUserId = initialChatUserId,
                                        onBack = {
                                            initialChatId = null
                                            initialChatUserId = null
                                            overlay = MainOverlay.NONE
                                        },
                                        onOpenRoute = ::openRoute,
                                        onShowMessage = ::showMessage
                                    )
                                }
                            }

                            MainOverlay.ACTIVITY -> {
                                NotificationsScreen(
                                    container = container,
                                    onBack = { overlay = MainOverlay.NONE },
                                    onOpenRoute = ::openRoute,
                                    onShowMessage = ::showMessage
                                )
                            }

                            MainOverlay.CREATE_POST -> {
                                if (me != null) {
                                    CreatePostScreen(
                                        me = me,
                                        feedRepository = container.feedRepository,
                                        profileRepository = container.profileRepository,
                                        onClose = { overlay = MainOverlay.NONE },
                                        onPostCreated = { created ->
                                            newestCreatedPost = created
                                            postsRefreshKey += 1
                                            overlay = MainOverlay.NONE
                                            selectedTab = MainTab.HOME
                                            showMessage(postedToast)
                                            scope.launch { container.sessionManager.refreshSession() }
                                        }
                                    )
                                }
                            }

                            MainOverlay.EDIT_PROFILE -> {
                                if (me != null) {
                                    EditProfileScreen(
                                        me = me,
                                        profileRepository = container.profileRepository,
                                        sessionManager = container.sessionManager,
                                        onClose = { overlay = MainOverlay.NONE },
                                        onSaved = { msg ->
                                            overlay = MainOverlay.NONE
                                            showMessage(msg)
                                        }
                                    )
                                }
                            }

                            MainOverlay.SETTINGS -> {
                                if (me != null) {
                                    SettingsScreen(
                                        me = me,
                                        themeMode = themeMode,
                                        preferences = container.preferences,
                                        profileRepository = container.profileRepository,
                                        sessionManager = container.sessionManager,
                                        onBack = { overlay = MainOverlay.NONE },
                                        onOpenAccount = { overlay = MainOverlay.ACCOUNT },
                                        onOpenPrivacy = { overlay = MainOverlay.PRIVACY },
                                        onLogOut = onLogOut,
                                        onShowMessage = ::showMessage
                                    )
                                }
                            }

                            MainOverlay.ACCOUNT -> {
                                if (account != null && me != null) {
                                    AccountScreen(
                                        account = account,
                                        me = me,
                                        authRepository = container.authRepository,
                                        profileRepository = container.profileRepository,
                                        sessionManager = container.sessionManager,
                                        onBack = { overlay = MainOverlay.SETTINGS },
                                        onChangePassword = { overlay = MainOverlay.CHANGE_PASSWORD },
                                        onVerifyEmail = { overlay = MainOverlay.VERIFY_EMAIL },
                                        onDeleteAccount = { overlay = MainOverlay.DELETE_ACCOUNT },
                                        onShowMessage = ::showMessage
                                    )
                                } else {
                                    LaunchedEffect(Unit) { overlay = MainOverlay.SETTINGS }
                                }
                            }

                            MainOverlay.PRIVACY -> {
                                if (me != null) {
                                    PrivacyScreen(
                                        me = me,
                                        profileRepository = container.profileRepository,
                                        sessionManager = container.sessionManager,
                                        onBack = { overlay = MainOverlay.SETTINGS },
                                        onShowMessage = ::showMessage
                                    )
                                }
                            }

                            MainOverlay.CHANGE_PASSWORD -> {
                                ChangePasswordScreen(
                                    sessionManager = container.sessionManager,
                                    onBack = { overlay = MainOverlay.ACCOUNT },
                                    onPasswordUpdated = { msg ->
                                        overlay = MainOverlay.ACCOUNT
                                        showMessage(msg)
                                    }
                                )
                            }

                            MainOverlay.VERIFY_EMAIL -> {
                                EmailVerificationScreen(
                                    authRepository = container.authRepository,
                                    onBack = { overlay = MainOverlay.ACCOUNT },
                                    onVerified = {
                                        scope.launch {
                                            container.sessionManager.refreshSession()
                                            overlay = MainOverlay.ACCOUNT
                                            showMessage(emailVerifiedMsg)
                                        }
                                    }
                                )
                            }

                            MainOverlay.DELETE_ACCOUNT -> {
                                if (account != null && me != null) {
                                    DeleteAccountScreen(
                                        account = account,
                                        username = me.username,
                                        authRepository = container.authRepository,
                                        googleSignInHelper = container.googleSignInHelper,
                                        onBack = { overlay = MainOverlay.ACCOUNT },
                                        onDeletionScheduled = {
                                            scope.launch {
                                                container.sessionManager.refreshSession()
                                                overlay = MainOverlay.ACCOUNT
                                                showMessage(deleteScheduledMsg)
                                            }
                                        }
                                    )
                                } else {
                                    LaunchedEffect(Unit) { overlay = MainOverlay.ACCOUNT }
                                }
                            }

                            MainOverlay.NONE -> {}
                        }
                    }

                    SnackbarHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(ZolieSpacing.lg)
                    )
                }
            }
        }

        val storyIdx = openStoryIndex
        if (storyIdx != null) {
            StoryViewerOverlay(
                stories = demoState.stories,
                initialIndex = storyIdx,
                isGuest = me == null,
                onMarkSeen = { container.demoStore.markStorySeen(it) },
                onRequireAuth = { showGuestPrompt = true },
                onSendReply = { showMessage(storyReplyToast) },
                onClose = { openStoryIndex = null }
            )
        }
    }

    if (showGuestPrompt) {
        GuestPromptSheet(
            onDismiss = { showGuestPrompt = false },
            onCreateAccount = {
                showGuestPrompt = false
                onNavigateToAuth(AuthRoutes.SIGN_UP)
            },
            onLogIn = {
                showGuestPrompt = false
                onNavigateToAuth(AuthRoutes.LOGIN)
            }
        )
    }
}