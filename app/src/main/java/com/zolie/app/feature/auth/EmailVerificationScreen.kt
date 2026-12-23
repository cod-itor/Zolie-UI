package com.zolie.app.feature.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.R
import com.zolie.app.core.auth.AuthRepository
import com.zolie.app.core.auth.AuthValidator
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieCircleBackButton
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.resolveMessage
import kotlinx.coroutines.delay

@Composable
fun EmailVerificationScreen(
    authRepository: AuthRepository,
    onVerified: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    onLater: (() -> Unit)? = null,
    hostError: String? = null,
    hostBusy: Boolean = false
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val viewModel = viewModel { EmailVerificationViewModel(authRepository) }

    val codeSent = viewModel.codeSent
    val sentEmail = viewModel.sentEmail
    val code = viewModel.code
    val resendSeconds = viewModel.countdown.seconds
    val isSending = viewModel.isSending
    val isVerifying = viewModel.isVerifying || hostBusy
    val errorMessage = viewModel.error?.resolveMessage(context) ?: hostError

    LaunchedEffect(viewModel.verified) {
        if (viewModel.verified) {
            delay(CODE_ACCEPTED_PAUSE_MS)
            onVerified()
        }
    }

    fun sendCode() {
        viewModel.sendCode()
    }

    fun verifyCode() {
        viewModel.verify()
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onBack != null) {
                    ZolieCircleBackButton(onClick = onBack)
                } else {
                    Spacer(modifier = Modifier.size(40.dp))
                }
                if (onLater != null) {
                    Text(
                        text = stringResource(R.string.verify_email_later),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textSecondary,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(enabled = !isVerifying, onClick = onLater)
                            .padding(horizontal = ZolieSpacing.md, vertical = ZolieSpacing.xs)
                    )
                }
            }

            Spacer(modifier = Modifier.height(ZolieSpacing.xxl))

            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(ZolieRadius.lg))
                    .background(colors.sunContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.MarkEmailRead,
                    contentDescription = null,
                    tint = colors.textPrimary,
                    modifier = Modifier.size(28.dp)
                )
            }

            Spacer(modifier = Modifier.height(ZolieSpacing.xl))

            Text(
                text = stringResource(R.string.verify_email_title),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(ZolieSpacing.sm))
            Text(
                text = if (codeSent) {
                    stringResource(R.string.verify_email_subtitle, maskEmail(sentEmail))
                } else {
                    stringResource(R.string.verify_email_sending, maskEmail(sentEmail))
                },
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textSecondary
            )

            AnimatedVisibility(
                visible = codeSent,
                enter = expandVertically(tween(ZolieMotion.STANDARD_MS, easing = FastOutSlowInEasing)) +
                    fadeIn(tween(ZolieMotion.STANDARD_MS, easing = FastOutSlowInEasing)),
                exit = shrinkVertically(tween(ZolieMotion.FAST_MS, easing = FastOutSlowInEasing)) +
                    fadeOut(tween(ZolieMotion.FAST_MS, easing = FastOutSlowInEasing))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(ZolieSpacing.xxl))
                    EmailCodeEntry(
                        code = code,
                        onCodeChange = viewModel::updateCode,
                        resendSeconds = resendSeconds,
                        onResend = ::sendCode,
                        enabled = !isVerifying,
                        resendEnabled = !isSending && !isVerifying,
                        helperText = null,
                        errorText = errorMessage,
                        onDone = ::verifyCode,
                        isSuccess = viewModel.verified
                    )
                    Spacer(modifier = Modifier.height(ZolieSpacing.lg))
                    EmailCodeInfoBanner()
                }
            }

            if (!codeSent && !errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(ZolieSpacing.lg))
                Text(
                    text = errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.statusError
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = ZolieSpacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ZolieButton(
                text = stringResource(if (codeSent) R.string.verify_email_cta else R.string.phone_send_code),
                onClick = { if (codeSent) verifyCode() else sendCode() },
                modifier = Modifier.fillMaxWidth(),
                style = ZolieButtonStyle.Primary,
                size = ZolieButtonSize.Pill,
                loading = if (codeSent) isVerifying else isSending,
                enabled = if (codeSent) {
                    code.length == AuthValidator.EMAIL_CODE_LENGTH && !isSending
                } else {
                    !isSending
                }
            )
        }
    }
}
