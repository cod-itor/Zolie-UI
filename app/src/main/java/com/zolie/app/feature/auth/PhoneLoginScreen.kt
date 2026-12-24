package com.zolie.app.feature.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.autofill.ContentType
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentType
import androidx.compose.ui.semantics.semantics
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.R
import com.zolie.app.core.auth.AuthRepository
import com.zolie.app.core.auth.AuthValidator
import com.zolie.app.core.auth.SessionManager
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieCircleBackButton
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.resolveMessage

@Composable
fun PhoneLoginScreen(
    authRepository: AuthRepository,
    sessionManager: SessionManager,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val viewModel = viewModel { PhoneLoginViewModel(authRepository, sessionManager) }
    val activity = context.findActivity()

    var localPhone by rememberSaveable { mutableStateOf("") }
    val otpCode = viewModel.code
    val verificationId = viewModel.verificationId
    val sentPhoneE164 = viewModel.sentPhoneE164
    val resendSeconds = viewModel.countdown.seconds
    val isSending = viewModel.isSending
    val isVerifying = viewModel.isVerifying
    val errorMessage = viewModel.error?.resolveMessage(context)

    LaunchedEffect(activity) {
        if (activity != null) viewModel.reattach(activity)
    }

    fun requestOtp(forceResend: Boolean = false) {
        val formatted = AuthValidator.formatCambodiaE164(localPhone)
        if (formatted == null) {
            viewModel.showError(AppError.Auth("Enter a valid Cambodia phone number.", messageResId = R.string.phone_invalid))
            return
        }
        if (activity == null) {
            viewModel.showError(
                AppError.Auth("Unable to start phone verification.", messageResId = R.string.error_phone_start_failed)
            )
            return
        }
        viewModel.sendCode(activity, formatted, forceResend)
    }

    fun verifyCode() {
        viewModel.verifyCode()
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
            ZolieCircleBackButton(onClick = onBack)

            Spacer(modifier = Modifier.height(ZolieSpacing.xxl))

            Text(
                text = stringResource(R.string.phone_title),
                style = MaterialTheme.typography.headlineLarge,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(ZolieSpacing.sm))
            Text(
                text = stringResource(R.string.phone_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textSecondary
            )

            Spacer(modifier = Modifier.height(ZolieSpacing.xxl))

            // Combined KH +855 Phone Field
            val phoneBorderColor by animateColorAsState(
                targetValue = if (verificationId == null) colors.brandPrimary else colors.borderSubtle,
                animationSpec = tween(ZolieMotion.FAST_MS),
                label = "phoneBorderColor"
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(ZolieRadius.lg))
                    .background(colors.surfaceContainer)
                    .border(
                        width = 1.5.dp,
                        color = phoneBorderColor,
                        shape = RoundedCornerShape(ZolieRadius.lg)
                    )
                    .padding(horizontal = ZolieSpacing.md, vertical = ZolieSpacing.md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(ZolieRadius.sm))
                        .background(colors.surfaceDefault)
                        .padding(horizontal = ZolieSpacing.md, vertical = ZolieSpacing.sm)
                ) {
                    Text(
                        text = stringResource(R.string.phone_prefix),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary
                    )
                }

                Spacer(modifier = Modifier.width(ZolieSpacing.md))

                BasicTextField(
                    value = localPhone,
                    onValueChange = { updated ->
                        val cleaned = updated.filter { it.isDigit() || it == ' ' }.take(14)
                        if (cleaned != localPhone) {
                            viewModel.onPhoneEdited()
                        }
                        localPhone = cleaned
                        viewModel.clearError()
                    },
                    modifier = Modifier.weight(1f),
                    enabled = !isSending && !isVerifying,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleMedium.copy(color = colors.textPrimary),
                    cursorBrush = SolidColor(colors.brandPrimary),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Phone,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = {
                            if (verificationId == null && localPhone.isNotBlank() && !isSending) {
                                requestOtp()
                            }
                        }
                    ),
                    decorationBox = { inner ->
                        if (localPhone.isEmpty()) {
                            Text(
                                text = stringResource(R.string.phone_placeholder),
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textTertiary
                            )
                        }
                        inner()
                    }
                )
            }

            Spacer(modifier = Modifier.height(ZolieSpacing.sm))
            Text(
                text = stringResource(R.string.phone_helper),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary
            )

            // OTP Code Section
            AnimatedVisibility(
                visible = verificationId != null,
                enter = expandVertically(tween(ZolieMotion.STANDARD_MS, easing = FastOutSlowInEasing)) +
                    fadeIn(tween(ZolieMotion.STANDARD_MS, easing = FastOutSlowInEasing)),
                exit = shrinkVertically(tween(ZolieMotion.FAST_MS, easing = FastOutSlowInEasing)) +
                    fadeOut(tween(ZolieMotion.FAST_MS, easing = FastOutSlowInEasing))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(ZolieSpacing.xxl))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.phone_enter_code),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textPrimary
                        )
                        if (resendSeconds > 0) {
                            Text(
                                text = stringResource(R.string.phone_resend_in, resendSeconds),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.phone_resend_now),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = colors.textLink,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = !isSending) { requestOtp(forceResend = true) }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(ZolieSpacing.md))

                    AnimatedCodeField(
                        code = otpCode,
                        onCodeChange = viewModel::updateCode,
                        enabled = !isVerifying,
                        isError = errorMessage != null,
                        onComplete = ::verifyCode
                    )

                    if (!sentPhoneE164.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(ZolieSpacing.sm))
                        Text(
                            text = stringResource(R.string.phone_sent_to, sentPhoneE164.orEmpty()),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textTertiary
                        )
                    }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(ZolieSpacing.lg))
                Text(
                    text = errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.statusError
                )
            }
        }

        // Bottom CTA
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = ZolieSpacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val waitingForOtp = verificationId != null
            ZolieButton(
                text = stringResource(if (waitingForOtp) R.string.action_continue else R.string.phone_send_code),
                onClick = { if (waitingForOtp) verifyCode() else requestOtp() },
                modifier = Modifier.fillMaxWidth(),
                style = ZolieButtonStyle.Primary,
                size = ZolieButtonSize.Pill,
                loading = isSending || isVerifying,
                enabled = if (waitingForOtp) otpCode.length == 6 else localPhone.isNotBlank()
            )
            Spacer(modifier = Modifier.height(ZolieSpacing.md))
            Text(
                text = stringResource(R.string.signup_terms),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
internal fun OtpSixBoxField(
    code: String,
    onCodeChange: (String) -> Unit,
    enabled: Boolean,
    onDone: () -> Unit = {},
    isError: Boolean = false,
    isSuccess: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors

    BasicTextField(
        value = code,
        onValueChange = onCodeChange,
        enabled = enabled,
        modifier = modifier.semantics { contentType = ContentType.SmsOtpCode },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.NumberPassword,
            imeAction = ImeAction.Done
        ),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        decorationBox = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
            ) {
                for (index in 0 until 6) {
                    val digit = code.getOrNull(index)?.toString().orEmpty()
                    val isFocused = enabled && index == code.length
                    val isFilled = digit.isNotEmpty()
                    val boxColor by animateColorAsState(
                        targetValue = when {
                            isSuccess -> colors.statusSuccess.copy(alpha = 0.14f)
                            isFilled -> colors.brandPrimaryContainer
                            isFocused -> colors.surfaceDefault
                            else -> colors.surfaceContainer
                        },
                        animationSpec = tween(ZolieMotion.FAST_MS),
                        label = "otpBox$index"
                    )
                    val borderColor by animateColorAsState(
                        targetValue = when {
                            isSuccess -> colors.statusSuccess
                            isError -> colors.statusError
                            isFocused -> colors.brandPrimary
                            else -> boxColor
                        },
                        animationSpec = tween(ZolieMotion.FAST_MS),
                        label = "otpBorder$index"
                    )
                    val digitScale by animateFloatAsState(
                        targetValue = if (isFilled) 1f else 0.6f,
                        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
                        label = "otpDigit$index"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .clip(RoundedCornerShape(ZolieRadius.md))
                            .background(boxColor)
                            .border(1.5.dp, borderColor, RoundedCornerShape(ZolieRadius.md)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = digit,
                            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (isSuccess) colors.statusSuccess else colors.brandPrimary,
                            modifier = Modifier.graphicsLayer {
                                scaleX = digitScale
                                scaleY = digitScale
                            }
                        )
                    }
                }
            }
        }
    )
}
