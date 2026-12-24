package com.zolie.app.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.zolie.app.core.auth.AuthRepository
import com.zolie.app.core.auth.GoogleSignInHelper
import com.zolie.app.core.auth.SessionManager
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.preferences.AppLocale

@Composable
fun AuthNavHost(
    authRepository: AuthRepository,
    googleSignInHelper: GoogleSignInHelper,
    sessionManager: SessionManager,
    currentLocale: AppLocale,
    rememberedLogin: String?,
    onSelectLocale: (AppLocale) -> Unit,
    onBrowseAsGuest: () -> Unit,
    startDestination: String = AuthRoutes.WELCOME,
    modifier: Modifier = Modifier
) {
    val navController = rememberNavController()
    var loginPrefill by rememberSaveable { mutableStateOf<String?>(null) }
    var emailCodePrefill by rememberSaveable { mutableStateOf<String?>(null) }
    var forgotPrefill by rememberSaveable { mutableStateOf<String?>(null) }
    val pendingLink by sessionManager.pendingLink.collectAsStateWithLifecycle()
    LaunchedEffect(pendingLink) {
        if (pendingLink != null && navController.currentDestination?.route != AuthRoutes.ACCOUNT_EXISTS) {
            navController.navigate(AuthRoutes.ACCOUNT_EXISTS) { launchSingleTop = true }
        }
    }

    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = modifier
            .fillMaxSize()
            .background(ZolieTheme.colors.surfaceBackground),
        enterTransition = {
            if (targetState.destination.route == AuthRoutes.WELCOME) {
                ZolieMotion.slideInBackEdge()
            } else {
                ZolieMotion.slideInForward()
            }
        },
        exitTransition = {
            if (targetState.destination.route == AuthRoutes.WELCOME) {
                ZolieMotion.slideOutBackEdge()
            } else {
                ZolieMotion.slideOutForward()
            }
        },
        popEnterTransition = { ZolieMotion.slideInBack() },
        popExitTransition = { ZolieMotion.slideOutBack() }
    ) {
        composable(AuthRoutes.WELCOME) {
            WelcomeScreen(
                currentLocale = currentLocale,
                onSelectLocale = onSelectLocale,
                onContinueWithPhone = { navController.navigate(AuthRoutes.PHONE) },
                onUseEmail = { navController.navigate(AuthRoutes.SIGN_UP) },
                onLogIn = { navController.navigate(AuthRoutes.LOGIN) },
                onBrowseAsGuest = onBrowseAsGuest
            )
        }

        composable(AuthRoutes.PHONE) {
            PhoneLoginScreen(
                authRepository = authRepository,
                sessionManager = sessionManager,
                onBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(AuthRoutes.WELCOME) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                }
            )
        }

        composable(AuthRoutes.LOGIN) {
            LoginScreen(
                authRepository = authRepository,
                googleSignInHelper = googleSignInHelper,
                sessionManager = sessionManager,
                rememberedLogin = rememberedLogin,
                prefillIdentifier = loginPrefill,
                onPrefillConsumed = { loginPrefill = null },
                onBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(AuthRoutes.WELCOME) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                },
                onForgotPassword = { typedIdentifier ->
                    forgotPrefill = typedIdentifier.trim().takeIf { it.isNotEmpty() }
                    navController.navigate(AuthRoutes.FORGOT_PASSWORD) { launchSingleTop = true }
                },
                onLogInWithEmailCode = { typedIdentifier ->
                    emailCodePrefill = typedIdentifier.trim().takeIf { it.isNotEmpty() }
                    navController.navigate(AuthRoutes.EMAIL_CODE_LOGIN) { launchSingleTop = true }
                },
                onCreateAccount = { navController.navigate(AuthRoutes.SIGN_UP) }
            )
        }

        composable(AuthRoutes.ACCOUNT_EXISTS) {
            val link = pendingLink
            if (link != null) {
                AccountExistsScreen(
                    link = link,
                    onPassword = {
                        loginPrefill = link.email
                        navController.navigate(AuthRoutes.LOGIN) { launchSingleTop = true }
                    },
                    onEmailCode = {
                        emailCodePrefill = link.email
                        navController.navigate(AuthRoutes.EMAIL_CODE_LOGIN) { launchSingleTop = true }
                    },
                    onGoogle = {
                        loginPrefill = link.email
                        navController.navigate(AuthRoutes.LOGIN) { launchSingleTop = true }
                    },
                    onBack = {
                        sessionManager.clearPendingLink()
                        if (!navController.popBackStack()) {
                            navController.navigate(AuthRoutes.WELCOME) { popUpTo(0) { inclusive = true } }
                        }
                    }
                )
            }
        }

        composable(AuthRoutes.EMAIL_CODE_LOGIN) {
            EmailCodeLoginScreen(
                authRepository = authRepository,
                sessionManager = sessionManager,
                initialIdentifier = emailCodePrefill,
                onBack = { navController.popBackStack() }
            )
        }

        composable(AuthRoutes.SIGN_UP) {
            SignUpScreen(
                authRepository = authRepository,
                sessionManager = sessionManager,
                onBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(AuthRoutes.WELCOME) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                }
            )
        }

        composable(AuthRoutes.FORGOT_PASSWORD) {
            ForgotPasswordScreen(
                authRepository = authRepository,
                initialIdentifier = forgotPrefill,
                onBack = { navController.popBackStack() },
                onBackToLogin = { prefillIdentifier ->
                    loginPrefill = prefillIdentifier
                    if (!navController.popBackStack(AuthRoutes.LOGIN, inclusive = false)) {
                        navController.navigate(AuthRoutes.LOGIN) {
                            popUpTo(AuthRoutes.FORGOT_PASSWORD) { inclusive = true }
                        }
                    }
                }
            )
        }
    }
}