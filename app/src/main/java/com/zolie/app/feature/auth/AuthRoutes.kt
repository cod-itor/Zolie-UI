package com.zolie.app.feature.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme

object AuthRoutes {
    const val WELCOME = "auth/welcome"
    const val LOGIN = "auth/login"
    const val PHONE = "auth/phone"
    const val SIGN_UP = "auth/signup"
    const val FORGOT_PASSWORD = "auth/forgot_password"
    const val EMAIL_CODE_LOGIN = "auth/email_code_login"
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
            val segmentModifier = Modifier
                .weight(1f)
                .height(4.dp)
                .clip(CircleShape)
                .background(if (active) colors.brandPrimary else colors.surfaceContainer)
            Box(modifier = segmentModifier)
        }
    }
}

internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}