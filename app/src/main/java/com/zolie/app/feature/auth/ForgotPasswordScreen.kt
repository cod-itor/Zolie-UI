package com.zolie.app.feature.auth

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.R
import com.zolie.app.core.auth.AuthRepository
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieCircleBackButton
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.resolveMessage

@Composable
fun ForgotPasswordScreen(
    authRepository: AuthRepository,
    onBack: () -> Unit,
    onBackToLogin: (prefillIdentifier: String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val viewModel = viewModel { ForgotPasswordViewModel(authRepository) }

    var identifier by rememberSaveable { mutableStateOf("") }
    val step = viewModel.step
    val sentIdentifier = viewModel.sentIdentifier
    val code = viewModel.code
    val newPassword = viewModel.newPassword
    val confirmPassword = viewModel.confirmPassword
    val resendSeconds = viewModel.countdown.seconds
    val isSending = viewModel.isSending
    val isResetting = viewModel.isResetting
    val identifierError = viewModel.identifierError?.resolveMessage(context)
    val codeError = viewModel.codeError?.resolveMessage(context)
    val formError = viewModel.formError?.resolveMessage(context)
    val canContinueCode = viewModel.canContinueCode
    val canReset = viewModel.canReset

    val mismatchText = stringResource(R.string.new_password_mismatch)

    fun handleBack() {
        when (step) {
            ForgotStep.IDENTIFIER -> onBack()
            ForgotStep.CODE -> viewModel.backToIdentifier()
            ForgotStep.NEW_PASSWORD -> viewModel.backToCode()
            ForgotStep.DONE -> onBackToLogin(sentIdentifier)
        }
    }

    BackHandler(enabled = step != ForgotStep.IDENTIFIER) {
        handleBack()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = ZolieSpacing.xxl)
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
        ) {
            Spacer(modifier = Modifier.height(ZolieSpacing.md))
            ZolieCircleBackButton(onClick = ::handleBack)

            Spacer(modifier = Modifier.height(ZolieSpacing.xxl))

            val done = step == ForgotStep.DONE
            val iconTileBg by animateColorAsState(
                targetValue = if (done) colors.infoContainer else colors.sunContainer,
                animationSpec = tween(ZolieMotion.STANDARD_MS),
                label = "forgotIconTileBg"
            )
            val iconTint by animateColorAsState(
                targetValue = if (done) colors.statusSuccess else colors.textPrimary,
                animationSpec = tween(ZolieMotion.STANDARD_MS),
                label = "forgotIconTint"
            )
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(ZolieRadius.lg))
                    .background(iconTileBg),
                contentAlignment = Alignment.Center
            ) {
                AnimatedContent(
                    targetState = step,
                    transitionSpec = {
                        fadeIn(tween(ZolieMotion.TAB_MS)) togetherWith fadeOut(tween(ZolieMotion.FAST_MS))
                    },
                    label = "forgotIcon"
                ) { current ->
                    Icon(
                        imageVector = when (current) {
                            ForgotStep.IDENTIFIER, ForgotStep.NEW_PASSWORD -> Icons.Outlined.Lock
                            ForgotStep.CODE -> Icons.Outlined.MarkEmailRead
                            ForgotStep.DONE -> Icons.Outlined.CheckCircle
                        },
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(ZolieSpacing.xl))

            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    (slideInVertically(tween(ZolieMotion.STANDARD_MS, easing = FastOutSlowInEasing)) { it / 8 } +
                        fadeIn(tween(ZolieMotion.STANDARD_MS, easing = FastOutSlowInEasing))) togetherWith
                        fadeOut(tween(ZolieMotion.FAST_MS, easing = FastOutSlowInEasing))
                },
                label = "forgotBody"
            ) { current ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    when (current) {
                        ForgotStep.IDENTIFIER -> {
                            Text(
                                text = stringResource(R.string.forgot_title),
                                style = MaterialTheme.typography.headlineMedium,
                                color = colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(ZolieSpacing.sm))
                            Text(
                                text = stringResource(R.string.forgot_subtitle),
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textSecondary
                            )

                            Spacer(modifier = Modifier.height(ZolieSpacing.xxl))

                            ZolieTextField(
                                value = identifier,
                                onValueChange = {
                                    identifier = it
                                    viewModel.clearIdentifierError()
                                },
                                label = stringResource(R.string.login_identifier_label),
                                placeholder = stringResource(R.string.signup_email_hint),
                                enabled = !isSending,
                                errorText = identifierError,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Outlined.Mail,
                                        contentDescription = null,
                                        tint = colors.textTertiary
                                    )
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Email,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = { if (identifier.isNotBlank()) viewModel.sendCode(identifier) }
                                )
                            )

                            Spacer(modifier = Modifier.height(ZolieSpacing.lg))
                            EmailCodeInfoBanner()
                        }

                        ForgotStep.CODE -> {
                            Text(
                                text = stringResource(R.string.forgot_code_title),
                                style = MaterialTheme.typography.headlineMedium,
                                color = colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(ZolieSpacing.sm))
                            Text(
                                text = emailCodeSentText(viewModel.displayEmail, viewModel.expiresMinutes),
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textSecondary
                            )

                            Spacer(modifier = Modifier.height(ZolieSpacing.xxl))

                            EmailCodeEntry(
                                code = code,
                                onCodeChange = viewModel::updateCode,
                                resendSeconds = resendSeconds,
                                onResend = viewModel::resend,
                                enabled = !isSending,
                                resendEnabled = !isSending,
                                helperText = null,
                                errorText = codeError,
                                onDone = { if (canContinueCode) viewModel.continueToNewPassword() }
                            )
                        }

                        ForgotStep.NEW_PASSWORD -> {
                            Text(
                                text = stringResource(R.string.forgot_new_password_title),
                                style = MaterialTheme.typography.headlineMedium,
                                color = colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(ZolieSpacing.sm))
                            Text(
                                text = stringResource(R.string.forgot_new_password_subtitle),
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textSecondary
                            )

                            Spacer(modifier = Modifier.height(ZolieSpacing.xxl))

                            ZolieTextField(
                                value = newPassword,
                                onValueChange = viewModel::updateNewPassword,
                                label = stringResource(R.string.new_password_new),
                                placeholder = stringResource(R.string.signup_password_hint),
                                isPassword = true,
                                enabled = !isResetting,
                                leadingIcon = {
                                    Icon(Icons.Outlined.Lock, contentDescription = null, tint = colors.textTertiary)
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Next
                                )
                            )

                            Spacer(modifier = Modifier.height(ZolieSpacing.md))
                            PasswordStrengthMeter(password = newPassword)
                            Spacer(modifier = Modifier.height(ZolieSpacing.lg))

                            val confirmMismatch = confirmPassword.isNotEmpty() && confirmPassword != newPassword
                            val confirmMatches = confirmPassword.isNotEmpty() && confirmPassword == newPassword
                            ZolieTextField(
                                value = confirmPassword,
                                onValueChange = viewModel::updateConfirmPassword,
                                label = stringResource(R.string.new_password_confirm),
                                placeholder = stringResource(R.string.signup_confirm_password_hint),
                                errorText = if (confirmMismatch) mismatchText else null,
                                reserveSupportingSpace = true,
                                isPassword = true,
                                enabled = !isResetting,
                                leadingIcon = {
                                    Icon(Icons.Outlined.Lock, contentDescription = null, tint = colors.textTertiary)
                                },
                                trailingIcon = if (confirmMatches) {
                                    {
                                        Icon(
                                            imageVector = Icons.Outlined.Check,
                                            contentDescription = null,
                                            tint = colors.statusSuccess
                                        )
                                    }
                                } else null,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Password,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(
                                    onDone = { if (canReset) viewModel.resetPassword() }
                                )
                            )

                            if (!formError.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(ZolieSpacing.md))
                                Text(
                                    text = formError.orEmpty(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.statusError
                                )
                            }
                        }

                        ForgotStep.DONE -> {
                            Text(
                                text = stringResource(R.string.forgot_done_title),
                                style = MaterialTheme.typography.headlineMedium,
                                color = colors.textPrimary
                            )
                            Spacer(modifier = Modifier.height(ZolieSpacing.sm))
                            Text(
                                text = stringResource(R.string.forgot_done_body),
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.textSecondary
                            )
                        }
                    }
                }
            }
        }

        AnimatedContent(
            targetState = step,
            transitionSpec = {
                fadeIn(tween(ZolieMotion.STANDARD_MS)) togetherWith fadeOut(tween(ZolieMotion.FAST_MS))
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = ZolieSpacing.lg),
            label = "forgotBottomActions"
        ) { current ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                when (current) {
                    ForgotStep.IDENTIFIER -> {
                        ZolieButton(
                            text = stringResource(R.string.phone_send_code),
                            onClick = { viewModel.sendCode(identifier) },
                            modifier = Modifier.fillMaxWidth(),
                            style = ZolieButtonStyle.Primary,
                            size = ZolieButtonSize.Pill,
                            loading = isSending,
                            enabled = identifier.isNotBlank()
                        )
                        Spacer(modifier = Modifier.height(ZolieSpacing.lg))
                        BottomTextLink(text = stringResource(R.string.forgot_back_login), onClick = onBack)
                    }

                    ForgotStep.CODE -> {
                        ZolieButton(
                            text = stringResource(R.string.forgot_otp_verify_cta),
                            onClick = viewModel::continueToNewPassword,
                            modifier = Modifier.fillMaxWidth(),
                            style = ZolieButtonStyle.Primary,
                            size = ZolieButtonSize.Pill,
                            loading = isSending,
                            enabled = canContinueCode && !isSending
                        )
                        Spacer(modifier = Modifier.height(ZolieSpacing.lg))
                        BottomTextLink(
                            text = stringResource(R.string.forgot_different_account),
                            onClick = { if (!isSending) viewModel.backToIdentifier() }
                        )
                    }

                    ForgotStep.NEW_PASSWORD -> {
                        ZolieButton(
                            text = stringResource(R.string.forgot_save_password_cta),
                            onClick = viewModel::resetPassword,
                            modifier = Modifier.fillMaxWidth(),
                            style = ZolieButtonStyle.Primary,
                            size = ZolieButtonSize.Pill,
                            loading = isResetting,
                            enabled = canReset && !isResetting
                        )
                        Spacer(modifier = Modifier.height(ZolieSpacing.lg))
                        BottomTextLink(
                            text = stringResource(R.string.forgot_code_title),
                            onClick = { if (!isResetting) viewModel.backToCode() }
                        )
                    }

                    ForgotStep.DONE -> {
                        ZolieButton(
                            text = stringResource(R.string.forgot_back_login),
                            onClick = { onBackToLogin(sentIdentifier) },
                            modifier = Modifier.fillMaxWidth(),
                            style = ZolieButtonStyle.Primary,
                            size = ZolieButtonSize.Pill
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PasswordStrengthMeter(password: String) {
    val colors = ZolieTheme.colors
    val score = rememberPasswordStrengthScore(password)
    val activeColor = when (score) {
        0 -> colors.borderDefault
        1 -> colors.statusError
        2 -> colors.brandAccent
        3 -> colors.brandPrimary
        else -> colors.statusSuccess
    }
    val labelRes = when (score) {
        0, 1 -> R.string.password_strength_weak
        2 -> R.string.password_strength_fair
        3 -> R.string.password_strength_good
        else -> R.string.password_strength_strong
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            repeat(4) { idx ->
                val filled = idx < score
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(if (filled) activeColor else colors.surfaceContainer)
                )
            }
        }
        if (password.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(labelRes),
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = activeColor
            )
        }
    }
}

private fun rememberPasswordStrengthScore(password: String): Int {
    if (password.isEmpty()) return 0
    var score = 0
    if (password.length >= 8) score++
    if (password.any { it.isLetter() } && password.any { it.isDigit() }) score++
    if (password.any { !it.isLetterOrDigit() }) score++
    if (password.length >= 12 || (password.any { it.isUpperCase() } && password.any { it.isLowerCase() })) score++
    return score.coerceIn(1, 4)
}

@Composable
private fun BottomTextLink(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
        color = ZolieTheme.colors.textLink,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(vertical = ZolieSpacing.xs)
    )
}