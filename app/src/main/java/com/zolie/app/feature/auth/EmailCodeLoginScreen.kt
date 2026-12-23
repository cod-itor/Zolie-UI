package com.zolie.app.feature.auth

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Mail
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.R
import com.zolie.app.core.auth.AuthRepository
import com.zolie.app.core.auth.AuthValidator
import com.zolie.app.core.auth.SessionManager
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieCircleBackButton
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.theme.ZolieMotion
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.resolveMessage

@Composable
fun EmailCodeLoginScreen(
    authRepository: AuthRepository,
    sessionManager: SessionManager,
    initialIdentifier: String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val viewModel = viewModel { EmailCodeLoginViewModel(authRepository, sessionManager) }

    var identifier by rememberSaveable { mutableStateOf(initialIdentifier.orEmpty()) }
    val code = viewModel.code
    val resendSeconds = viewModel.countdown.seconds
    val sendWaitSeconds = if (resendSeconds > 0) viewModel.sendBlockedSeconds(identifier) else 0
    val isSending = viewModel.isSending
    val isVerifying = viewModel.isVerifying
    val waitingForCode = viewModel.waitingForCode
    val identifierError = viewModel.identifierError?.resolveMessage(context)
    val codeError = viewModel.codeError?.resolveMessage(context)

    fun sendCode() {
        viewModel.sendCode(identifier)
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
            ZolieCircleBackButton(onClick = onBack)

            Spacer(modifier = Modifier.height(ZolieSpacing.xxl))

            Text(
                text = stringResource(R.string.email_code_login_title),
                style = MaterialTheme.typography.headlineLarge,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(ZolieSpacing.sm))
            Text(
                text = stringResource(R.string.email_code_login_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textSecondary
            )

            Spacer(modifier = Modifier.height(ZolieSpacing.xxl))

            ZolieTextField(
                value = identifier,
                onValueChange = { updated ->
                    if (updated.trim() != identifier.trim()) {
                        viewModel.onIdentifierEdited()
                    }
                    identifier = updated
                },
                label = stringResource(R.string.login_identifier_label),
                placeholder = stringResource(R.string.signup_email_hint),
                enabled = !isSending && !isVerifying,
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
                    onDone = { if (!waitingForCode && identifier.isNotBlank() && sendWaitSeconds == 0) sendCode() }
                )
            )

            AnimatedVisibility(
                visible = waitingForCode,
                enter = expandVertically(tween(ZolieMotion.STANDARD_MS, easing = FastOutSlowInEasing)) +
                    fadeIn(tween(ZolieMotion.STANDARD_MS, easing = FastOutSlowInEasing)),
                exit = shrinkVertically(tween(ZolieMotion.FAST_MS, easing = FastOutSlowInEasing)) +
                    fadeOut(tween(ZolieMotion.FAST_MS, easing = FastOutSlowInEasing))
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Spacer(modifier = Modifier.height(ZolieSpacing.xl))
                    EmailCodeEntry(
                        code = code,
                        onCodeChange = viewModel::updateCode,
                        resendSeconds = resendSeconds,
                        onResend = ::sendCode,
                        enabled = !isVerifying,
                        resendEnabled = !isSending && !isVerifying,
                        helperText = emailCodeSentText(viewModel.displayEmail, viewModel.expiresMinutes),
                        errorText = codeError,
                        onDone = ::verifyCode
                    )
                    Spacer(modifier = Modifier.height(ZolieSpacing.lg))
                    EmailCodeInfoBanner()
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = ZolieSpacing.lg),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            ZolieButton(
                text = if (waitingForCode) stringResource(R.string.login_cta) else sendCodeLabel(sendWaitSeconds),
                onClick = { if (waitingForCode) verifyCode() else sendCode() },
                modifier = Modifier.fillMaxWidth(),
                style = ZolieButtonStyle.Primary,
                size = ZolieButtonSize.Pill,
                loading = if (waitingForCode) isVerifying else isSending,
                enabled = if (waitingForCode) {
                    code.length == AuthValidator.EMAIL_CODE_LENGTH && !isSending
                } else {
                    identifier.isNotBlank() && sendWaitSeconds == 0
                }
            )
        }
    }
}
