package com.zolie.app.feature.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
                onBack = {
                    if (!navController.popBackStack()) {
                        navController.navigate(AuthRoutes.WELCOME) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                },
                onForgotPassword = { navController.navigate(AuthRoutes.FORGOT_PASSWORD) },
                onCreateAccount = { navController.navigate(AuthRoutes.SIGN_UP) }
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
                onBack = { navController.popBackStack() }
            )
        }
    }
}