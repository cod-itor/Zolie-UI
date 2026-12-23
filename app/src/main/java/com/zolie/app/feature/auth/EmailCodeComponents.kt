package com.zolie.app.feature.auth

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.auth.AuthValidator
import com.zolie.app.core.auth.EmailCodeTicket
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.AppError

internal const val DEFAULT_CODE_EXPIRY_MINUTES = 10

@Composable
internal fun EmailCodeEntry(
    code: String,
    onCodeChange: (String) -> Unit,
    resendSeconds: Int,
    onResend: () -> Unit,
    enabled: Boolean,
    resendEnabled: Boolean,
    helperText: String?,
    errorText: String?,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    isSuccess: Boolean = false
) {
    val colors = ZolieTheme.colors
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AnimatedContent(
                targetState = isSuccess,
                transitionSpec = {
                    (fadeIn(tween(ZolieMotion.FAST_MS)) + scaleIn(initialScale = 0.8f)) togetherWith
                        fadeOut(tween(ZolieMotion.FAST_MS))
                },
                label = "codeHeader"
            ) { verified ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (verified) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = colors.statusSuccess,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(ZolieSpacing.xs))
                    }
                    Text(
                        text = stringResource(if (verified) R.string.code_verified else R.string.phone_enter_code),
                        style = MaterialTheme.typography.titleSmall,
                        color = if (verified) colors.statusSuccess else colors.textPrimary
                    )
                }
            }
            ResendCodeAction(
                resendSeconds = resendSeconds,
                enabled = resendEnabled && !isSuccess,
                onResend = onResend
            )
        }

        Spacer(modifier = Modifier.height(ZolieSpacing.sm))

        AnimatedCodeField(
            code = code,
            onCodeChange = onCodeChange,
            enabled = enabled && !isSuccess,
            isError = !errorText.isNullOrBlank(),
            isSuccess = isSuccess,
            onComplete = onDone
        )

        AnimatedVisibility(
            visible = !errorText.isNullOrBlank(),
            enter = expandVertically(tween(ZolieMotion.FAST_MS)) + fadeIn(tween(ZolieMotion.FAST_MS)),
            exit = shrinkVertically(tween(ZolieMotion.FAST_MS)) + fadeOut(tween(ZolieMotion.FAST_MS))
        ) {
            var lastError by remember { mutableStateOf(errorText.orEmpty()) }
            if (!errorText.isNullOrBlank()) lastError = errorText
            Text(
                text = lastError,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.statusError,
                modifier = Modifier
                    .padding(top = ZolieSpacing.sm)
                    .semantics { liveRegion = LiveRegionMode.Polite }
            )
        }

        if (!helperText.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(ZolieSpacing.sm))
            Text(
                text = helperText,
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary
            )
        }
    }
}

@Composable
internal fun ResendCodeAction(
    resendSeconds: Int,
    enabled: Boolean,
    onResend: () -> Unit
) {
    val colors = ZolieTheme.colors
    Box(
        modifier = Modifier
            .heightIn(min = MIN_TOUCH_TARGET)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled && resendSeconds == 0, onClick = onResend)
            .padding(horizontal = ZolieSpacing.sm),
        contentAlignment = Alignment.Center
    ) {
        if (resendSeconds > 0) {
            Text(
                text = stringResource(R.string.email_code_resend_in, resendSeconds / 60, resendSeconds % 60),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textSecondary
            )
        } else {
            Text(
                text = stringResource(R.string.phone_resend_now),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (enabled) colors.textLink else colors.textTertiary
            )
        }
    }
}

@Composable
internal fun AnimatedCodeField(
    code: String,
    onCodeChange: (String) -> Unit,
    enabled: Boolean,
    isError: Boolean,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier,
    isSuccess: Boolean = false
) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val haptics = LocalHapticFeedback.current
    val shake = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    LaunchedEffect(isError) {
        if (isError) {
            haptics.performHapticFeedback(HapticFeedbackType.Reject)
            runCatching { focusRequester.requestFocus() }
            keyboard?.show()
            shake.snapTo(0f)
            for (offset in SHAKE_OFFSETS) {
                shake.animateTo(offset, tween(SHAKE_STEP_MS))
            }
        }
    }

    LaunchedEffect(isSuccess) {
        if (isSuccess) {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            keyboard?.hide()
        }
    }

    OtpSixBoxField(
        code = code,
        onCodeChange = { updated ->
            val cleaned = AuthValidator.asciiDigits(updated).take(AuthValidator.EMAIL_CODE_LENGTH)
            onCodeChange(cleaned)
            if (cleaned.length == AuthValidator.EMAIL_CODE_LENGTH && code.length < AuthValidator.EMAIL_CODE_LENGTH) {
                onComplete()
            }
        },
        enabled = enabled,
        onDone = { if (code.length == AuthValidator.EMAIL_CODE_LENGTH) onComplete() },
        isError = isError,
        isSuccess = isSuccess,
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(focusRequester)
            .graphicsLayer { translationX = shake.value.dp.toPx() }
    )
}

@Composable
internal fun PasswordStrengthMeter(password: String, modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    val score = passwordStrengthScore(password)
    val activeColor by animateColorAsState(
        targetValue = when (score) {
            0 -> colors.borderDefault
            1 -> colors.statusError
            2 -> colors.brandAccent
            3 -> colors.brandPrimary
            else -> colors.statusSuccess
        },
        animationSpec = tween(ZolieMotion.STANDARD_MS),
        label = "strengthColor"
    )
    val labelRes = when (score) {
        0, 1 -> R.string.password_strength_weak
        2 -> R.string.password_strength_fair
        3 -> R.string.password_strength_good
        else -> R.string.password_strength_strong
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            repeat(4) { idx ->
                val fill by animateFloatAsState(
                    targetValue = if (idx < score) 1f else 0f,
                    animationSpec = tween(ZolieMotion.STANDARD_MS, delayMillis = idx * 40),
                    label = "strengthFill$idx"
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(colors.surfaceContainer)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fill)
                            .height(6.dp)
                            .clip(CircleShape)
                            .background(activeColor)
                    )
                }
            }
        }
        Text(
            text = if (password.isEmpty()) "" else stringResource(labelRes),
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
            color = activeColor,
            modifier = Modifier
                .padding(top = 6.dp)
                .heightIn(min = 16.dp)
        )
    }
}

internal fun passwordStrengthScore(password: String): Int {
    if (password.isEmpty()) return 0
    var score = 0
    if (password.length >= 8) score++
    if (password.any { it.isLetter() } && password.any { it.isDigit() }) score++
    if (password.any { !it.isLetterOrDigit() }) score++
    if (password.length >= 12 || (password.any { it.isUpperCase() } && password.any { it.isLowerCase() })) score++
    return score.coerceIn(1, 4)
}

internal fun <S : Comparable<S>> AnimatedContentTransitionScope<S>.sharedAxisTransition(): ContentTransform {
    val forward = targetState > initialState
    val distance = { width: Int -> width / 6 }
    val enter = slideInHorizontally(tween(ZolieMotion.STANDARD_MS, easing = FastOutSlowInEasing)) {
        if (forward) distance(it) else -distance(it)
    } + fadeIn(tween(ZolieMotion.STANDARD_MS, delayMillis = 60, easing = LinearOutSlowInEasing))
    val exit = slideOutHorizontally(tween(ZolieMotion.STANDARD_MS, easing = FastOutSlowInEasing)) {
        if (forward) -distance(it) else distance(it)
    } + fadeOut(tween(ZolieMotion.FAST_MS, easing = FastOutLinearInEasing))
    return (enter togetherWith exit).using(SizeTransform(clip = false))
}

internal fun maskEmail(email: String): String {
    val at = email.indexOf('@')
    if (at <= 0) return email
    val local = email.substring(0, at)
    val visible = local.take(if (local.length > 3) 2 else 1)
    return "$visible\u2022\u2022\u2022${email.substring(at)}"
}

@Composable
internal fun sendCodeLabel(waitSeconds: Int): String =
    if (waitSeconds > 0) {
        stringResource(R.string.code_retry_in, waitSeconds / 60, waitSeconds % 60)
    } else {
        stringResource(R.string.phone_send_code)
    }

internal fun normalizeTypedIdentifier(raw: String): String =
    raw.trim().removePrefix("@").lowercase()

internal val MIN_TOUCH_TARGET = 48.dp
private val SHAKE_OFFSETS = listOf(14f, -12f, 9f, -6f, 3f, 0f)
private const val SHAKE_STEP_MS = 45

@Composable
internal fun EmailCodeInfoBanner(modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ZolieRadius.md))
            .background(colors.infoContainer)
            .padding(ZolieSpacing.lg),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
            contentDescription = null,
            tint = colors.textPrimary,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(ZolieSpacing.md))
        Text(
            text = stringResource(R.string.forgot_info_hint),
            style = MaterialTheme.typography.bodySmall,
            color = colors.textPrimary
        )
    }
}

@Composable
internal fun emailCodeSentText(displayEmail: String?, expiresInMinutes: Int): String =
    if (!displayEmail.isNullOrBlank()) {
        stringResource(R.string.email_code_sent_to, maskEmail(displayEmail), expiresInMinutes)
    } else {
        stringResource(R.string.email_code_sent_generic, expiresInMinutes)
    }

internal fun EmailCodeTicket.expiresInMinutes(): Int =
    ((expiresInSeconds + 59) / 60).coerceAtLeast(1)

internal fun AppError.resendWaitSeconds(): Int? {
    val api = this as? AppError.Api ?: return null
    if (!api.isRateLimited || api.isTooManyAttempts) return null
    return api.retryAfterSeconds?.toInt()?.takeIf { it > 0 }
}

internal fun AppError.isCodeError(): Boolean {
    val api = this as? AppError.Api ?: return false
    return api.isInvalidCode || api.requiresNewCode
}
