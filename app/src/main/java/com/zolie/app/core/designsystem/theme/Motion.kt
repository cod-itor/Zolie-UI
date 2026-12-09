package com.zolie.app.core.designsystem.theme

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically

object ZolieMotion {
    const val FAST_MS = 180
    const val TAB_MS = 240
    const val STANDARD_MS = 320
    const val PUSH_MS = 340
    const val EMPHASIZED_MS = 360

    fun slideInForward(): EnterTransition =
        slideInHorizontally(
            animationSpec = tween(PUSH_MS, easing = FastOutSlowInEasing),
            initialOffsetX = { fullWidth -> fullWidth }
        )

    fun slideOutForward(): ExitTransition =
        slideOutHorizontally(
            animationSpec = tween(PUSH_MS, easing = FastOutSlowInEasing),
            targetOffsetX = { fullWidth -> -fullWidth / 3 }
        ) + fadeOut(
            animationSpec = tween(PUSH_MS, easing = FastOutSlowInEasing),
            targetAlpha = 0.85f
        )

    fun slideInBack(): EnterTransition =
        slideInHorizontally(
            animationSpec = tween(STANDARD_MS, easing = FastOutSlowInEasing),
            initialOffsetX = { fullWidth -> -fullWidth / 3 }
        ) + fadeIn(
            animationSpec = tween(STANDARD_MS, easing = FastOutSlowInEasing),
            initialAlpha = 0.85f
        )

    fun slideOutBack(): ExitTransition =
        slideOutHorizontally(
            animationSpec = tween(STANDARD_MS, easing = FastOutSlowInEasing),
            targetOffsetX = { fullWidth -> fullWidth }
        )

    fun slideInBackEdge(): EnterTransition =
        slideInHorizontally(
            animationSpec = tween(STANDARD_MS, easing = FastOutSlowInEasing),
            initialOffsetX = { fullWidth -> -fullWidth }
        )

    fun slideOutBackEdge(): ExitTransition =
        slideOutHorizontally(
            animationSpec = tween(STANDARD_MS, easing = FastOutSlowInEasing),
            targetOffsetX = { fullWidth -> fullWidth }
        )

    fun modalEnter(): EnterTransition =
        slideInVertically(
            animationSpec = tween(EMPHASIZED_MS, easing = FastOutSlowInEasing),
            initialOffsetY = { fullHeight -> fullHeight }
        )

    fun modalExit(): ExitTransition =
        slideOutVertically(
            animationSpec = tween(STANDARD_MS, easing = FastOutSlowInEasing),
            targetOffsetY = { fullHeight -> fullHeight }
        )

    fun modalBackgroundExit(): ExitTransition =
        fadeOut(
            animationSpec = tween(EMPHASIZED_MS, easing = FastOutSlowInEasing),
            targetAlpha = 0.9f
        )

    fun modalBackgroundEnter(): EnterTransition =
        fadeIn(
            animationSpec = tween(STANDARD_MS, easing = FastOutSlowInEasing),
            initialAlpha = 0.9f
        )

    fun tabEnter(): EnterTransition =
        fadeIn(tween(TAB_MS, easing = FastOutSlowInEasing)) +
            scaleIn(
                initialScale = 0.985f,
                animationSpec = tween(TAB_MS, easing = FastOutSlowInEasing)
            )

    fun tabExit(): ExitTransition =
        fadeOut(tween(FAST_MS, easing = FastOutSlowInEasing))

    fun rootEnter(): EnterTransition =
        fadeIn(tween(EMPHASIZED_MS, easing = FastOutSlowInEasing)) +
            scaleIn(
                initialScale = 0.96f,
                animationSpec = tween(EMPHASIZED_MS, easing = FastOutSlowInEasing)
            )

    fun rootExit(): ExitTransition =
        fadeOut(tween(260, easing = FastOutSlowInEasing))

    fun logoutEnter(): EnterTransition =
        fadeIn(tween(STANDARD_MS, easing = FastOutSlowInEasing))

    fun logoutExit(): ExitTransition =
        fadeOut(tween(260, easing = FastOutSlowInEasing)) +
            scaleOut(
                targetScale = 0.96f,
                animationSpec = tween(260, easing = FastOutSlowInEasing)
            )
}