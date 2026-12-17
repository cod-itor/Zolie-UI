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
import androidx.compose.runtime.getValue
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
import com.zolie.app.core.preferences.ThemeMode
import com.zolie.app.core.push.PushDestination
import com.zolie.app.core.ui.ScopedViewModelOwner
import com.zolie.app.feature.auth.AuthRoutes
import com.zolie.app.feature.auth.EmailVerificationScreen
import com.zolie.app.feature.auth.GuestPromptSheet
import com.zolie.app.feature.clips.ClipsPlaceholderScreen
import com.zolie.app.feature.home.HomeScreen
import com.zolie.app.feature.profile.EditProfileScreen
import com.zolie.app.feature.profile.ProfileScreen
import com.zolie.app.feature.settings.AccountScreen
import com.zolie.app.feature.settings.ChangePasswordScreen
import com.zolie.app.feature.settings.DeleteAccountScreen
import com.zolie.app.feature.settings.PrivacyScreen
import com.zolie.app.feature.settings.SettingsScreen
import com.zolie.app.feature.sneh.SnehPlaceholderScreen
import kotlinx.coroutines.launch

private enum class MainOverlay(val depth: Int) {
    NONE(0),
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
    val tabStateHolder = rememberSaveableStateHolder()

    var selectedTab by rememberSaveable { mutableStateOf(MainTab.HOME) }
    var overlay by rememberSaveable { mutableStateOf(MainOverlay.NONE) }
    var showGuestPrompt by rememberSaveable { mutableStateOf(false) }

    val createSoonMsg = stringResource(R.string.home_coming_soon_create)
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

    fun openPushDestination(destination: PushDestination) {
        when (destination) {
            is PushDestination.Conversation,
            is PushDestination.Activity,
            is PushDestination.Reel,
            PushDestination.Home -> {
                overlay = MainOverlay.NONE
                selectedTab = MainTab.HOME
            }
        }
    }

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
        overlay = when (overlay) {
            MainOverlay.CHANGE_PASSWORD, MainOverlay.DELETE_ACCOUNT, MainOverlay.VERIFY_EMAIL -> MainOverlay.ACCOUNT
            MainOverlay.ACCOUNT, MainOverlay.PRIVACY -> MainOverlay.SETTINGS
            MainOverlay.SETTINGS, MainOverlay.EDIT_PROFILE -> MainOverlay.NONE
            MainOverlay.NONE -> MainOverlay.NONE
        }
    }

    BackHandler(enabled = overlay != MainOverlay.NONE) {
        navigateOverlayBack()
    }

    val activeOverlay = if (me == null) MainOverlay.NONE else overlay

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ZolieTheme.colors.surfaceBackground)
    ) {
        AnimatedContent(
            targetState = activeOverlay,
            transitionSpec = {
                val transform = when {
                    targetState == MainOverlay.EDIT_PROFILE -> {
                        ZolieMotion.modalEnter() togetherWith ZolieMotion.modalBackgroundExit()
                    }
                    initialState == MainOverlay.EDIT_PROFILE -> {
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
            if (currentOverlay == MainOverlay.NONE || me == null) {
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
                                        me = me,
                                        onLogInClick = { onNavigateToAuth(AuthRoutes.LOGIN) },
                                        onRequireAuth = { showGuestPrompt = true },
                                        onProfileClick = { selectedTab = MainTab.ME },
                                        onShowMessage = ::showMessage
                                    )
                                }

                                MainTab.CLIPS -> {
                                    ClipsPlaceholderScreen(
                                        isGuest = me == null,
                                        onRequireAuth = { showGuestPrompt = true },
                                        onShowMessage = ::showMessage
                                    )
                                }

                                MainTab.SNEH -> {
                                    SnehPlaceholderScreen(
                                        me = me,
                                        onRequireAuth = { showGuestPrompt = true },
                                        onShowMessage = ::showMessage
                                    )
                                }

                                MainTab.ME -> {
                                    ProfileScreen(
                                        me = me,
                                        authRepository = container.authRepository,
                                        sessionManager = container.sessionManager,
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
                                if (me == null) showGuestPrompt = true else showMessage(createSoonMsg)
                            }
                        )
                    }
                }
            } else {
                // Full-Screen Profile / Settings Overlays (no Dock)
                Box(modifier = Modifier.fillMaxSize()) {
                    ScopedViewModelOwner {
                        when (currentOverlay) {
                            MainOverlay.EDIT_PROFILE -> {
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

                            MainOverlay.SETTINGS -> {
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

                            MainOverlay.ACCOUNT -> {
                                if (account != null) {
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
                                PrivacyScreen(
                                    me = me,
                                    profileRepository = container.profileRepository,
                                    sessionManager = container.sessionManager,
                                    onBack = { overlay = MainOverlay.SETTINGS },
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
                                if (account != null) {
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