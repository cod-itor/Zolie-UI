package com.zolie.app.feature.main

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.currentBackStackEntryAsState
import com.zolie.app.R
import com.zolie.app.core.auth.FirebaseAuthAccount
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.navigation.ZolieRoute
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.resolveMessage
import com.zolie.app.core.network.safeApiCall
import com.zolie.app.core.preferences.ThemeMode
import com.zolie.app.core.push.PushDestination
import com.zolie.app.core.push.toRoute
import com.zolie.app.core.ui.ScopedViewModelOwner
import com.zolie.app.core.ui.rememberAnimationsOff
import com.zolie.app.feature.auth.AuthRoutes
import com.zolie.app.feature.auth.EmailVerificationScreen
import com.zolie.app.feature.auth.GuestPromptSheet
import com.zolie.app.feature.chat.ChatScreen
import com.zolie.app.feature.chat.rememberChatUnreadCount
import com.zolie.app.feature.clips.ClipsScreen
import com.zolie.app.feature.clips.ClipsViewRules
import com.zolie.app.feature.clips.ClipsViewStore
import com.zolie.app.feature.explore.SearchScreen
import com.zolie.app.feature.feed.CollectMessages
import com.zolie.app.feature.feed.FeedEnv
import com.zolie.app.feature.feed.FeedRoute
import com.zolie.app.feature.feed.FeedRoutesHost
import com.zolie.app.feature.feed.FeedSync
import com.zolie.app.feature.feed.LocalFeedLinks
import com.zolie.app.feature.feed.rememberFeedNavigator
import com.zolie.app.feature.help.HelpScreen
import com.zolie.app.feature.home.CreatePostScreen
import com.zolie.app.feature.home.HomeScreen
import com.zolie.app.feature.insights.InsightsScreen
import com.zolie.app.feature.media.PublishKind
import com.zolie.app.feature.media.UploadBanner
import com.zolie.app.feature.notifications.BannerScreen
import com.zolie.app.feature.notifications.InAppNotificationsHost
import com.zolie.app.feature.notifications.NotificationBadge
import com.zolie.app.feature.notifications.NotificationsScreen
import com.zolie.app.feature.notifications.OpenChat
import com.zolie.app.feature.people.LocalPeopleHost
import com.zolie.app.feature.people.PeopleNavHost
import com.zolie.app.feature.people.ProvidePeopleHost
import com.zolie.app.feature.people.isCoveringShell
import com.zolie.app.feature.profile.EditProfileScreen
import com.zolie.app.feature.profile.ProfileScreen
import com.zolie.app.feature.settings.AccountScreen
import com.zolie.app.feature.settings.ChangePasswordScreen
import com.zolie.app.feature.settings.DeleteAccountScreen
import com.zolie.app.feature.settings.PrivacyScreen
import com.zolie.app.feature.settings.SettingsScreen
import com.zolie.app.feature.sneh.SnehScreen
import com.zolie.app.feature.stories.HighlightsRow
import com.zolie.app.feature.today.TodayIntroGate
import com.zolie.app.feature.today.TodayPager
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
    INSIGHTS(2),
    HELP(2),
    CHANGE_PASSWORD(3),
    DELETE_ACCOUNT(3),
    VERIFY_EMAIL(3)
}

// PEOPLE ROUTES: every screen in the shell can call LocalPeopleHost.current (open a profile, clip, hashtag…)
@Composable
fun MainShellScreen(
    container: AppContainer,
    account: FirebaseAuthAccount?,
    me: MeDto?,
    themeMode: ThemeMode,
    onNavigateToAuth: (String) -> Unit,
    onLogOut: (rememberLogin: Boolean) -> Unit,
    modifier: Modifier = Modifier
) = ProvidePeopleHost(container, me) {
    val peopleHost = LocalPeopleHost.current
    val onFeedLink = remember(peopleHost) {
        { isTag: Boolean, name: String -> if (isTag) peopleHost.openHashtag(name) else peopleHost.openProfile(name) }
    }
    CompositionLocalProvider(LocalFeedLinks provides onFeedLink) {
        MainShellContent(container, account, me, themeMode, onNavigateToAuth, onLogOut, modifier)
    }
}
// END PEOPLE ROUTES

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MainShellContent(
    container: AppContainer,
    account: FirebaseAuthAccount?,
    me: MeDto?,
    themeMode: ThemeMode,
    onNavigateToAuth: (String) -> Unit,
    onLogOut: (rememberLogin: Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val peopleHost = LocalPeopleHost.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val tabStateHolder = rememberSaveableStateHolder()

    var selectedTab by rememberSaveable { mutableStateOf(MainTab.HOME) }
    var overlay by rememberSaveable { mutableStateOf(MainOverlay.NONE) }
    var showGuestPrompt by rememberSaveable { mutableStateOf(false) }
    var initialChatId by rememberSaveable { mutableStateOf<String?>(null) }
    var initialChatUserId by rememberSaveable { mutableStateOf<String?>(null) }
    var initialChatRequests by rememberSaveable { mutableStateOf(false) }
    var chatLaunchKey by rememberSaveable { mutableIntStateOf(0) }
    var reselected by remember { mutableStateOf<Map<MainTab, Int>>(emptyMap()) }
    val density = LocalDensity.current
    val dockAutoHide = remember(density) { DockAutoHide(with(density) { DOCK_HIDE_THRESHOLD.toPx() }) }
    val animationsOff = rememberAnimationsOff()
    val imeVisible = WindowInsets.isImeVisible
    val dockProgress = remember { Animatable(0f) }
    LaunchedEffect(selectedTab) { dockAutoHide.enabled = selectedTab != MainTab.CLIPS }
    val appContext = LocalContext.current.applicationContext
    val clipsViewStore = remember(appContext) { ClipsViewStore(appContext) }
    val dockStore = remember(appContext) { DockStore(appContext) }
    val savedDock by dockStore.saved.collectAsState(initial = null)
    val dockItems = DockRules.effective(savedDock, snehEligible = me?.dating?.eligible ?: true)
    val swipeTabsOn by dockStore.swipeTabs.collectAsState(initial = true)
    val swipePages = TabSwipeRules.pages(dockItems)
    val swipeOffset = remember { Animatable(0f) }
    var swipeDirection by remember { mutableIntStateOf(0) }
    val haptic = LocalHapticFeedback.current
    val screenWidthPx = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.toPx() }
    var clipsImmersive by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(selectedTab) {
        clipsImmersive = selectedTab == MainTab.CLIPS && clipsViewStore.current()
    }
    val clipsHideDock = ClipsViewRules.hidesDock(
        onClipsTab = selectedTab == MainTab.CLIPS && overlay == MainOverlay.NONE,
        immersive = clipsImmersive,
        covered = peopleHost.isCoveringShell()
    )
    val dockShouldHide = (dockAutoHide.hidden || clipsHideDock) && !imeVisible
    LaunchedEffect(dockShouldHide, animationsOff) {
        val target = if (dockShouldHide) 1f else 0f
        if (animationsOff) dockProgress.snapTo(target)
        else dockProgress.animateTo(target, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow))
    }
    var postsRefreshKey by rememberSaveable { mutableIntStateOf(0) }
    var createMenuOpen by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(dockShouldHide, overlay) { if (dockShouldHide || overlay != MainOverlay.NONE) createMenuOpen = false }

    val deleteScheduledMsg = stringResource(R.string.delete_scheduled_toast)
    val emailVerifiedMsg = stringResource(R.string.verify_email_done)

    fun showMessage(message: String) {
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    // FEED ROUTES
    val feedNavigator = rememberFeedNavigator()
    val feedEnv = remember(container, me, feedNavigator, peopleHost) {
        FeedEnv(
            container = container,
            me = me,
            navigator = feedNavigator,
            snackbar = snackbarHostState,
            onRequireAuth = { showGuestPrompt = true },
            onOpenOwnProfile = {
                feedNavigator.clear()
                peopleHost.closeAll()
                overlay = MainOverlay.NONE
                selectedTab = MainTab.ME
            },
            onOpenProfile = { user -> peopleHost.openProfile(user.username) }
        )
    }
    CollectMessages(FeedSync.shared.messages, ::showMessage)
    val uploads by container.uploadCenter.jobs.collectAsStateWithLifecycle()
    val shownUploads = uploads.filterNot { it.hidden }
    // END FEED ROUTES

    val context = LocalContext.current
    val resources = LocalResources.current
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

    fun openChat(conversationId: String? = null, userId: String? = null, requests: Boolean = false) {
        initialChatRequests = requests
        initialChatId = conversationId
        initialChatUserId = if (conversationId == null) userId else null
        chatLaunchKey += 1
        peopleHost.closeAll()
        feedNavigator.clear()
        overlay = MainOverlay.MESSAGES
    }

    fun openTab(tab: MainTab) {
        feedNavigator.clear()
        peopleHost.closeAll()
        overlay = MainOverlay.NONE
        selectedTab = tab
    }

    fun openStory(storyId: String) {
        scope.launch {
            when (val result = safeApiCall(container.json) { container.storiesApi.getStory(storyId) }) {
                is ApiResult.Success -> {
                    val authorId = result.data.author.id
                    feedEnv.open(FeedRoute.Stories(listOf(authorId), authorId, storyId))
                }
                is ApiResult.Failure -> showMessage(result.error.resolveMessage(context))
            }
        }
    }

    // UPLOADS: tells when a clip, post or story is live, wherever the person is by then
    val viewLabel = stringResource(R.string.video_view)
    LaunchedEffect(container.uploadCenter) {
        container.uploadCenter.published.collect { published ->
            if (published.kind == PublishKind.POST) {
                postsRefreshKey += 1
                container.sessionManager.refreshSession()
            }
            val posted = when (published.kind) {
                PublishKind.CLIP -> R.string.people_clip_ready
                PublishKind.POST -> R.string.video_posted
                PublishKind.STORY -> R.string.feed_story_shared
            }
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                val result = snackbarHostState.showSnackbar(resources.getString(posted), viewLabel, duration = SnackbarDuration.Long)
                if (result == SnackbarResult.ActionPerformed) {
                    when (published.kind) {
                        PublishKind.CLIP -> peopleHost.openClip(published.contentId)
                        PublishKind.POST -> feedEnv.open(FeedRoute.Post(published.contentId))
                        PublishKind.STORY -> openStory(published.contentId)
                    }
                }
            }
        }
    }

    fun openRoute(route: ZolieRoute) {
        when (route) {
            is ZolieRoute.Conversation -> openChat(conversationId = route.conversationId)
            is ZolieRoute.DirectMessage -> openChat(userId = route.userId)
            ZolieRoute.Inbox -> openChat()
            ZolieRoute.MessageRequests -> openChat(requests = true)
            ZolieRoute.Notifications -> overlay = MainOverlay.ACTIVITY
            ZolieRoute.Sneh -> openTab(MainTab.SNEH)
            ZolieRoute.Home -> openTab(MainTab.HOME)
            is ZolieRoute.Profile -> when {
                route.userId != null && route.userId == me?.id -> openTab(MainTab.ME)
                route.username != null && route.username == me?.username -> openTab(MainTab.ME)
                route.username != null -> peopleHost.openProfile(route.username)
                route.userId != null -> peopleHost.openProfile(route.userId)
                else -> Unit
            }
            is ZolieRoute.Clip -> peopleHost.openClip(route.reelId, route.commentId)
            is ZolieRoute.PostDetail -> feedEnv.open(FeedRoute.Post(route.postId, focusComments = route.commentId != null, commentId = route.commentId))
            is ZolieRoute.Story -> openStory(route.storyId)
            is ZolieRoute.Event -> feedEnv.open(FeedRoute.Event(route.eventId))
        }
    }

    SideEffect {
        peopleHost.openChatAction = { profile -> openChat(userId = profile.id) }
        peopleHost.openPlaceAction = { place -> feedEnv.open(FeedRoute.Place(place.id)) }
        peopleHost.openPostAction = { id -> feedEnv.open(FeedRoute.Post(id)) }
        peopleHost.openHomeAction = { openTab(MainTab.HOME) }
        peopleHost.highlightsContent = { userId, isMe ->
            HighlightsRow(
                container = container,
                userId = userId,
                isMe = isMe,
                onOpen = { ids, start -> feedEnv.open(FeedRoute.Highlights(ids, start)) },
                onShowMessage = ::showMessage
            )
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
        if (me != null) TodayIntroGate.awaitClosed() // CAMBODIA TODAY: one question at a time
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

    LaunchedEffect(pendingPush?.id) {
        val pending = pendingPush ?: return@LaunchedEffect
        openPushDestination(pending.destination)
        container.pushRouter.consume(pending.id)
    }

    fun navigateOverlayBack() {
        overlay = when (overlay) {
            MainOverlay.CHANGE_PASSWORD, MainOverlay.DELETE_ACCOUNT, MainOverlay.VERIFY_EMAIL -> MainOverlay.ACCOUNT
            MainOverlay.ACCOUNT, MainOverlay.PRIVACY, MainOverlay.INSIGHTS, MainOverlay.HELP -> MainOverlay.SETTINGS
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

    BackHandler(enabled = overlay != MainOverlay.NONE) {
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
            // FEED ROUTES: hides the shell from screen readers while a feed screen covers it
            modifier = Modifier
                .fillMaxSize()
                .then(if (feedNavigator.current != null) Modifier.clearAndSetSemantics {} else Modifier),
            label = "mainOverlayTransition"
        ) { currentOverlay ->
            if (currentOverlay == MainOverlay.NONE) {
                Box(modifier = Modifier.fillMaxSize().nestedScroll(dockAutoHide)) {
                    // 4-Tab Root Shell
                    Column(Modifier.fillMaxSize()) {
                        AnimatedVisibility(visible = shownUploads.isNotEmpty()) {
                            UploadBanner(
                                jobs = shownUploads,
                                onRetry = container.uploadCenter::retry,
                                onDismiss = container.uploadCenter::dismiss,
                                modifier = Modifier.background(ZolieTheme.colors.surfaceDefault).statusBarsPadding()
                            )
                        }
                        AnimatedContent(
                            targetState = selectedTab,
                            transitionSpec = {
                                val direction = swipeDirection
                                if (direction != 0 && !animationsOff) {
                                    (slideInHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { it * direction } + fadeIn()) togetherWith
                                        (slideOutHorizontally(spring(stiffness = Spring.StiffnessMediumLow)) { -it * direction / 3 } + fadeOut())
                                } else {
                                    ZolieMotion.tabEnter() togetherWith ZolieMotion.tabExit()
                                }
                            },
                            label = "mainTabTransition",
                            modifier = Modifier
                                .weight(1f)
                                .then(if (shownUploads.isEmpty()) Modifier else Modifier.consumeWindowInsets(WindowInsets.statusBars))
                                .tabSwipe(
                                    enabled = swipeTabsOn && !clipsImmersive,
                                    pages = swipePages,
                                    current = selectedTab,
                                    onDrag = { drag -> if (!animationsOff) scope.launch { swipeOffset.snapTo(drag) } },
                                    onSettle = { target, _ ->
                                        if (target != null) {
                                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                            swipeDirection = if (swipePages.indexOf(target) > swipePages.indexOf(selectedTab)) 1 else -1
                                            scope.launch { swipeOffset.snapTo(0f) }
                                            dockAutoHide.show()
                                            selectedTab = target
                                        } else {
                                            scope.launch { swipeOffset.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)) }
                                        }
                                    }
                                )
                                .graphicsLayer {
                                    translationX = swipeOffset.value
                                    alpha = 1f - (kotlin.math.abs(swipeOffset.value) / size.width.coerceAtLeast(1f)) * 0.35f
                                }
                        ) { tab ->
                            tabStateHolder.SaveableStateProvider(tab.name) {
                                when (tab) {
                                    MainTab.HOME -> {
                                        // CAMBODIA TODAY: Home with the panel one swipe to its right (not re-indented, to keep merges easy)
                                        TodayPager(
                                            container = container,
                                            signedIn = me != null,
                                            homeTaps = reselected[MainTab.HOME] ?: 0,
                                            covered = peopleHost.isCoveringShell() || feedNavigator.current != null,
                                            onOpened = dockAutoHide::show,
                                            onShowMessage = ::showMessage
                                        ) { homeTaps ->
                                        HomeScreen(
                                            env = feedEnv,
                                            onLogInClick = { onNavigateToAuth(AuthRoutes.LOGIN) },
                                            onProfileClick = { selectedTab = MainTab.ME },
                                            onOpenSearch = { overlay = MainOverlay.SEARCH },
                                            onOpenMessages = { openChat() },
                                            onOpenActivity = { overlay = MainOverlay.ACTIVITY },
                                            onCreatePost = { feedEnv.member { overlay = MainOverlay.CREATE_POST } },
                                            onShowMessage = ::showMessage,
                                            hasUnreadMessages = chatUnread > 0,
                                        unreadMessages = chatUnread,
                                            hasUnreadActivity = notificationUnread > 0,
                                            scrollToTopKey = homeTaps,
                                            showSearchIcon = DockRules.headerShows(DockItem.EXPLORE, dockItems),
                                            showMessagesIcon = DockRules.headerShows(DockItem.MESSAGES, dockItems),
                                            showActivityIcon = DockRules.headerShows(DockItem.NOTIFICATIONS, dockItems),
                                            chromeHidden = dockShouldHide,
                                            greetingAllowed = feedNavigator.current == null && !peopleHost.isCoveringShell()
                                        )
                                        }
                                        // END CAMBODIA TODAY
                                    }

                                    MainTab.CLIPS -> {
                                        ClipsScreen(
                                            container = container,
                                            onOpenSearch = { overlay = MainOverlay.SEARCH },
                                            immersive = clipsImmersive,
                                            onImmersiveChange = { on ->
                                                clipsImmersive = on
                                                scope.launch { clipsViewStore.setImmersive(on) }
                                            }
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
                                            container = container,
                                            postsRefreshKey = postsRefreshKey,
                                            onRequireAuth = { showGuestPrompt = true },
                                            onEditProfile = { overlay = MainOverlay.EDIT_PROFILE },
                                            onOpenSettings = { overlay = MainOverlay.SETTINGS },
                                            highlights = {
                                                if (me != null) peopleHost.highlightsContent?.invoke(me.id, true)
                                            },
                                            scrollToTopKey = reselected[MainTab.ME] ?: 0
                                        )
                                    }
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
                            modifier = Modifier.graphicsLayer {
                                translationY = dockProgress.value * (size.height + DOCK_HIDE_EXTRA.toPx())
                                alpha = 1f - dockProgress.value
                            },
                            items = dockItems,
                            selected = DockItem.entries.firstOrNull { it.tab == selectedTab }?.takeIf { it in dockItems },
                            badges = mapOf(
                                DockItem.MESSAGES to DockBadge(count = chatUnread),
                                DockItem.NOTIFICATIONS to DockBadge(dot = notificationUnread > 0)
                            ),
                            indicatorShift = run {
                                val drag = swipeOffset.value
                                val target = if (drag == 0f) null else TabSwipeRules.neighbor(swipePages, selectedTab, TabSwipeRules.directionOf(drag))
                                if (target == null) 0f else {
                                    val from = dockItems.indexOfFirst { it.tab == selectedTab }
                                    val to = dockItems.indexOfFirst { it.tab == target }
                                    (to - from) * (kotlin.math.abs(drag) / screenWidthPx).coerceIn(0f, 1f)
                                }
                            },
                            onSelect = { item ->
                                swipeDirection = 0
                                val tab = item.tab
                                when {
                                    tab != null -> {
                                        if (tab == selectedTab) reselected = reselected + (tab to (reselected[tab] ?: 0) + 1)
                                        dockAutoHide.show()
                                        selectedTab = tab
                                    }
                                    item == DockItem.EXPLORE -> overlay = MainOverlay.SEARCH
                                    item == DockItem.EVENTS -> feedEnv.open(FeedRoute.Events)
                                    me == null -> showGuestPrompt = true
                                    item == DockItem.MESSAGES -> openChat()
                                    item == DockItem.NOTIFICATIONS -> overlay = MainOverlay.ACTIVITY
                                }
                            },
                            onCreateClick = {
                                if (me == null) showGuestPrompt = true else overlay = MainOverlay.CREATE_POST
                            },
                            showCreate = false
                        )
                    }
                    CreateMenu(
                        expanded = createMenuOpen,
                        onExpandedChange = { open -> if (open && me == null) showGuestPrompt = true else createMenuOpen = open },
                        hiddenFraction = dockProgress.value,
                        onAction = { action ->
                            when (action) {
                                CreateAction.POST -> overlay = MainOverlay.CREATE_POST
                                CreateAction.STORY -> feedEnv.open(FeedRoute.CreateStory)
                                CreateAction.CLIP -> peopleHost.openClipUpload()
                                CreateAction.EVENT -> feedEnv.open(FeedRoute.EventForm())
                            }
                        }
                    )
                }
            } else {
                // Full-Screen Overlays (no Dock)
                Box(modifier = Modifier.fillMaxSize()) {
                    ScopedViewModelOwner {
                        when (currentOverlay) {
                            MainOverlay.SEARCH -> {
                                SearchScreen(container = container, onBack = { overlay = MainOverlay.NONE })
                            }

                            MainOverlay.MESSAGES -> {
                                key(chatLaunchKey) {
                                    ChatScreen(
                                        container = container,
                                        me = me,
                                        initialConversationId = initialChatId,
                                        initialUserId = initialChatUserId,
                                        initialRequests = initialChatRequests,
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
                                        env = feedEnv,
                                        onClose = { overlay = MainOverlay.NONE },
                                        onShared = {
                                            overlay = MainOverlay.NONE
                                            selectedTab = MainTab.HOME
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
                                        onShowMessage = ::showMessage,
                                        onOpenSneh = { openTab(MainTab.SNEH) },
                                        onOpenInsights = { overlay = MainOverlay.INSIGHTS },
                                        onOpenHelp = { overlay = MainOverlay.HELP },
                                        onEditProfile = { overlay = MainOverlay.EDIT_PROFILE }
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
                                        onShowMessage = ::showMessage,
                                        googleSignInHelper = container.googleSignInHelper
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

                            MainOverlay.INSIGHTS -> {
                                InsightsScreen(
                                    container = container,
                                    onBack = { overlay = MainOverlay.SETTINGS },
                                    onOpenPost = { postId -> feedEnv.open(FeedRoute.Post(postId)) }
                                )
                            }

                            MainOverlay.HELP -> {
                                HelpScreen(
                                    container = container,
                                    signedIn = me != null,
                                    onBack = { overlay = MainOverlay.SETTINGS },
                                    onOpenPrivacy = { overlay = MainOverlay.PRIVACY },
                                    onShowMessage = ::showMessage
                                )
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

        // PEOPLE ROUTES + FEED ROUTES: both draw above the shell; whichever area opened a screen last stays on top
        val peopleCovering = peopleHost.isCoveringShell()
        val peopleEntry by peopleHost.navController.currentBackStackEntryAsState()
        var peopleOnTop by remember { mutableStateOf(false) }
        LaunchedEffect(peopleEntry?.id) { if (peopleCovering) peopleOnTop = true }
        var feedDepth by remember { mutableIntStateOf(feedNavigator.stack.size) }
        LaunchedEffect(feedNavigator.stack.size) {
            if (feedNavigator.stack.size > feedDepth) peopleOnTop = false
            feedDepth = feedNavigator.stack.size
        }
        Box(Modifier.fillMaxSize().zIndex(if (peopleOnTop) 1f else 2f)) {
            FeedRoutesHost(feedEnv)
        }
        Box(Modifier.fillMaxSize().zIndex(if (peopleOnTop) 2f else 1f)) {
            PeopleNavHost(
                container = container,
                snackbarHostState = snackbarHostState,
                onRequireAuth = { showGuestPrompt = true },
                onShowMessage = ::showMessage,
                onEditProfile = {
                    peopleHost.closeAll()
                    feedNavigator.clear()
                    overlay = MainOverlay.EDIT_PROFILE
                },
                onLogOut = onLogOut,
                onLogOutToLogin = { onNavigateToAuth(AuthRoutes.LOGIN) }
            )
        }
        BackHandler(enabled = peopleCovering && feedNavigator.current != null) {
            if (peopleOnTop) peopleHost.back() else feedNavigator.back()
        }
        // END PEOPLE ROUTES + FEED ROUTES

        // IN-APP BANNERS: above every screen of the shell
        if (me != null) {
            val uncovered = !peopleCovering && feedNavigator.current == null
            val introBlocking by TodayIntroGate.blocking.collectAsState()
            InAppNotificationsHost(
                container = container,
                myId = me.id,
                screen = BannerScreen(
                    openConversationId = OpenChat.conversationId.takeIf { uncovered && activeOverlay == MainOverlay.MESSAGES },
                    notificationsOpen = uncovered && activeOverlay == MainOverlay.ACTIVITY
                ),
                // The gate also stays closed until Home has asked, so it only counts while Home is what you see.
                blocked = introBlocking && uncovered && activeOverlay == MainOverlay.NONE && selectedTab == MainTab.HOME,
                onOpenRoute = { route ->
                    if (route == ZolieRoute.Notifications) {
                        feedNavigator.clear()
                        peopleHost.closeAll()
                    }
                    openRoute(route)
                },
                modifier = Modifier.align(Alignment.TopCenter).zIndex(3f)
            )
        }
        // END IN-APP BANNERS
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

private val DOCK_HIDE_THRESHOLD = 8.dp
private val DOCK_HIDE_EXTRA = 24.dp
