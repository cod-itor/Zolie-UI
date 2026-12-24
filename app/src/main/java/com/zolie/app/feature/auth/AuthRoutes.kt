package com.zolie.app.feature.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme

object AuthRoutes {
    const val WELCOME = "auth/welcome"
    const val LOGIN = "auth/login"
    const val PHONE = "auth/phone"
    const val SIGN_UP = "auth/signup"
    const val FORGOT_PASSWORD = "auth/forgot_password"
    const val EMAIL_CODE_LOGIN = "auth/email_code_login"
    const val ACCOUNT_EXISTS = "auth/account_exists"
}

@Composable
fun OnboardingStepBar(
    currentStep: Int,
    totalSteps: Int = 2,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
    ) {
        for (step in 1..totalSteps) {
            val active = step <= currentStep
            val fill = remember { Animatable(if (step < currentStep) 1f else 0f) }
            LaunchedEffect(active) {
                fill.animateTo(
                    targetValue = if (active) 1f else 0f,
                    animationSpec = tween(ZolieMotion.EMPHASIZED_MS, delayMillis = 120, easing = FastOutSlowInEasing)
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(colors.surfaceContainer)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fill.value)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(colors.brandPrimary)
                )
            }
        }
    }
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}