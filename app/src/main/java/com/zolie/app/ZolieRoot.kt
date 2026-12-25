package com.zolie.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zolie.app.core.auth.SessionState
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieEmptyState
import com.zolie.app.core.designsystem.components.ZolieErrorState
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.preferences.AppLocale
import com.zolie.app.core.preferences.LocaleController
import com.zolie.app.core.preferences.ThemeMode
import com.zolie.app.core.ui.RetryWhenOnline
import com.zolie.app.core.ui.ScopedViewModelOwner
import com.zolie.app.feature.auth.AuthNavHost
import com.zolie.app.feature.auth.AuthRoutes
import com.zolie.app.feature.auth.InterestsScreen
import com.zolie.app.feature.auth.SignUpScreen
import com.zolie.app.feature.auth.SplashScreen
import com.zolie.app.feature.home.RelativeTimeFormatter
import com.zolie.app.feature.main.MainShellScreen
import com.zolie.app.feature.people.OnboardingPeopleStep
import com.zolie.app.feature.people.peopleRepository
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ZolieRoot(container: AppContainer) {
    val scope = rememberCoroutineScope()
    val sessionState by container.sessionManager.state.collectAsStateWithLifecycle()
    val themeMode by container.preferences.themeMode.collectAsStateWithLifecycle(ThemeMode.SYSTEM)
    val rememberedLogin by container.preferences.rememberedLogin.collectAsStateWithLifecycle(null)
    val currentLocale = LocaleController.current()
    val latestLocale by rememberUpdatedState(currentLocale)

    var splashDelayDone by rememberSaveable { mutableStateOf(false) }
    var authStartRoute by rememberSaveable { mutableStateOf(AuthRoutes.WELCOME) }
    val snackbarHostState = remember { SnackbarHostState() }
    val sessionNotice by container.sessionManager.notice.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current

    LaunchedEffect(sessionNotice) {
        val noticeResId = sessionNotice ?: return@LaunchedEffect
        container.sessionManager.consumeNotice()
        snackbarHostState.currentSnackbarData?.dismiss()
        snackbarHostState.showSnackbar(resources.getString(noticeResId))
    }

    LaunchedEffect(Unit) {
        if (container.sessionManager.state.value !is SessionState.Loading) {
            splashDelayDone = true
            return@LaunchedEffect
        }
        val bootstrapJob = async { container.sessionManager.bootstrap() }
        delay(500L)
        bootstrapJob.await()
        splashDelayDone = true
    }

    fun selectLocale(locale: AppLocale) {
        if (locale == latestLocale) return
        scope.launch { container.preferences.setLocale(locale) }
        LocaleController.apply(locale)
    }

    val effectiveState = if (!splashDelayDone) SessionState.Loading else sessionState

    Box(modifier = Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = effectiveState,
            contentKey = { state -> state::class },
            transitionSpec = {
                val transform = when {
                    initialState is SessionState.Loading -> {
                        ZolieMotion.rootEnter() togetherWith ZolieMotion.rootExit()
                    }
                    targetState is SessionState.NeedsInterests -> {
                        ZolieMotion.slideInForward() togetherWith ZolieMotion.slideOutForward()
                    }
                    initialState is SessionState.Guest && targetState is SessionState.Unauthenticated -> {
                        ZolieMotion.modalEnter() togetherWith ZolieMotion.modalBackgroundExit()
                    }
                    initialState is SessionState.Authenticated && targetState is SessionState.Unauthenticated -> {
                        ZolieMotion.logoutEnter() togetherWith ZolieMotion.logoutExit()
                    }
                    else -> {
                        ZolieMotion.rootEnter() togetherWith ZolieMotion.rootExit()
                    }
                }
                ContentTransform(
                    targetContentEnter = transform.targetContentEnter,
                    initialContentExit = transform.initialContentExit,
                    targetContentZIndex = sessionZIndex(targetState)
                )
            },
            modifier = Modifier
                .fillMaxSize()
                .background(ZolieTheme.colors.surfaceBackground),
            label = "rootSessionTransition"
        ) { state ->
            when (state) {
                SessionState.Loading -> SplashScreen()

                SessionState.Unauthenticated -> {
                    ScopedViewModelOwner {
                        AuthNavHost(
                            authRepository = container.authRepository,
                            googleSignInHelper = container.googleSignInHelper,
                            sessionManager = container.sessionManager,
                            currentLocale = currentLocale,
                            rememberedLogin = rememberedLogin,
                            onSelectLocale = { selectLocale(it) },
                            onBrowseAsGuest = {
                                authStartRoute = AuthRoutes.WELCOME
                                scope.launch { container.sessionManager.enterGuestMode() }
                            },
                            startDestination = authStartRoute
                        )
                    }
                }

                is SessionState.NeedsProfileSync -> {
                    ScopedViewModelOwner {
                        SignUpScreen(
                            authRepository = container.authRepository,
                            sessionManager = container.sessionManager,
                            existingFirebaseAccount = state.account,
                            onBack = {
                                authStartRoute = AuthRoutes.WELCOME
                                scope.launch { container.sessionManager.logout(rememberLogin = false) }
                            }
                        )
                    }
                }

                is SessionState.NeedsInterests -> {
                    ScopedViewModelOwner {
                        InterestsScreen(
                            authRepository = container.authRepository,
                            onDone = { container.sessionManager.finishInterestsOnboarding() },
                            peopleStep = {
                                OnboardingPeopleStep(
                                    repository = remember { container.peopleRepository() },
                                    onDone = { followed ->
                                        val me = state.me
                                        container.sessionManager.updateCachedMe(me.copy(followingCount = me.followingCount + followed))
                                        container.sessionManager.finishInterestsOnboarding()
                                    }
                                )
                            }
                        )
                    }
                }

                is SessionState.Suspended -> {
                    val suspendedUntil = state.me?.suspendedUntil?.let { formatSuspendedUntil(it, currentLocale) }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(ZolieTheme.colors.surfaceBackground)
                            .statusBarsPadding()
                            .navigationBarsPadding(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        ZolieEmptyState(
                            icon = ZolieIcons.Block,
                            title = stringResource(R.string.suspended_title),
                            subtitle = if (suspendedUntil != null) {
                                stringResource(R.string.suspended_body_until, suspendedUntil)
                            } else {
                                stringResource(R.string.suspended_body)
                            },
                            actionLabel = stringResource(R.string.action_retry),
                            onAction = { scope.launch { container.sessionManager.bootstrap() } },
                            modifier = Modifier.weight(1f)
                        )
                        ZolieButton(
                            text = stringResource(R.string.action_log_out),
                            onClick = {
                                authStartRoute = AuthRoutes.WELCOME
                                scope.launch { container.sessionManager.logout(rememberLogin = false) }
                            },
                            style = ZolieButtonStyle.Tonal,
                            size = ZolieButtonSize.Small,
                            modifier = Modifier.padding(bottom = ZolieSpacing.xxl)
                        )
                    }
                }

                is SessionState.ConnectionError -> {
                    RetryWhenOnline { scope.launch { container.sessionManager.bootstrap() } }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(ZolieTheme.colors.surfaceBackground)
                            .statusBarsPadding()
                            .navigationBarsPadding(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        ZolieErrorState(
                            onRetry = { scope.launch { container.sessionManager.bootstrap() } },
                            message = state.messageResId?.let { stringResource(it) } ?: state.message,
                            modifier = Modifier.weight(1f)
                        )
                        ZolieButton(
                            text = stringResource(R.string.action_log_out),
                            onClick = {
                                authStartRoute = AuthRoutes.WELCOME
                                scope.launch { container.sessionManager.logout(rememberLogin = false) }
                            },
                            style = ZolieButtonStyle.Tonal,
                            size = ZolieButtonSize.Small,
                            modifier = Modifier.padding(bottom = ZolieSpacing.xxl)
                        )
                    }
                }

                SessionState.Guest -> {
                    ScopedViewModelOwner {
                        MainShellScreen(
                            container = container,
                            account = null,
                            me = null,
                            themeMode = themeMode,
                            onNavigateToAuth = { route ->
                                authStartRoute = route
                                scope.launch { container.sessionManager.exitGuestToAuth() }
                            },
                            onLogOut = {}
                        )
                    }
                }

                is SessionState.Authenticated -> {
                    ScopedViewModelOwner {
                        MainShellScreen(
                            container = container,
                            account = state.account,
                            me = state.me,
                            themeMode = themeMode,
                            onNavigateToAuth = { route ->
                                authStartRoute = route
                                scope.launch { container.sessionManager.logout(rememberLogin = true) }
                            },
                            onLogOut = { remember ->
                                authStartRoute = AuthRoutes.WELCOME
                                scope.launch { container.sessionManager.logout(rememberLogin = remember) }
                            }
                        )
                    }
                }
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

private fun formatSuspendedUntil(isoInstant: String, locale: AppLocale): String? {
    val millis = RelativeTimeFormatter.parseIsoMillis(isoInstant) ?: return null
    val javaLocale = Locale.forLanguageTag(locale.tag)
    return DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, javaLocale).format(Date(millis))
}

private fun sessionZIndex(state: SessionState): Float = when (state) {
    SessionState.Loading -> 0f
    SessionState.Guest, is SessionState.Authenticated -> 1f
    SessionState.Unauthenticated -> 2f
    is SessionState.NeedsProfileSync -> 3f
    is SessionState.NeedsInterests -> 4f
    is SessionState.Suspended, is SessionState.ConnectionError -> 5f
}