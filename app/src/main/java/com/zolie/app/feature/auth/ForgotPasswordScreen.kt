package com.zolie.app.feature.auth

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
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
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.resolveMessage
import kotlinx.coroutines.launch

@Composable
fun ForgotPasswordScreen(
    authRepository: AuthRepository,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var identifier by rememberSaveable { mutableStateOf("") }
    var resetSent by rememberSaveable { mutableStateOf(false) }
    var displayEmail by rememberSaveable { mutableStateOf<String?>(null) }
    var isLoading by rememberSaveable { mutableStateOf(false) }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }

    fun submitReset() {
        if (isLoading) return
        errorMessage = null
        scope.launch {
            isLoading = true
            when (val result = authRepository.sendPasswordReset(identifier)) {
                is ApiResult.Success -> {
                    resetSent = true
                    displayEmail = if (result.data.isDisplayableEmail) result.data.resolvedEmail else null
                }
                is ApiResult.Failure -> errorMessage = result.error.resolveMessage(context)
            }
            isLoading = false
        }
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

            // Warm Icon Tile
            val iconTileBg by animateColorAsState(
                targetValue = if (resetSent) colors.infoContainer else colors.sunContainer,
                animationSpec = tween(ZolieMotion.STANDARD_MS),
                label = "forgotIconTileBg"
            )
            val iconTint by animateColorAsState(
                targetValue = if (resetSent) colors.statusSuccess else colors.textPrimary,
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
                    targetState = resetSent,
                    transitionSpec = {
                        fadeIn(tween(ZolieMotion.TAB_MS)) togetherWith fadeOut(tween(ZolieMotion.FAST_MS))
                    },
                    label = "forgotIcon"
                ) { sent ->
                    Icon(
                        imageVector = if (sent) Icons.Outlined.CheckCircle else Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(ZolieSpacing.xl))

            AnimatedContent(
                targetState = resetSent,
                transitionSpec = {
                    (slideInVertically(tween(ZolieMotion.STANDARD_MS, easing = FastOutSlowInEasing)) { it / 8 } +
                        fadeIn(tween(ZolieMotion.STANDARD_MS, easing = FastOutSlowInEasing))) togetherWith
                        fadeOut(tween(ZolieMotion.FAST_MS, easing = FastOutSlowInEasing))
                },
                label = "forgotBody"
            ) { sent ->
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (sent) {
                        Text(
                            text = stringResource(R.string.forgot_sent_title),
                            style = MaterialTheme.typography.headlineMedium,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(ZolieSpacing.sm))
                        Text(
                            text = if (!displayEmail.isNullOrBlank()) {
                                stringResource(R.string.forgot_sent_body, displayEmail.orEmpty())
                            } else {
                                stringResource(R.string.forgot_sent_body_generic)
                            },
                            style = MaterialTheme.typography.bodyLarge,
                            color = colors.textSecondary
                        )
                    } else {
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
                                errorMessage = null
                            },
                            label = stringResource(R.string.login_identifier_label),
                            placeholder = stringResource(R.string.signup_email_hint),
                            enabled = !isLoading,
                            errorText = errorMessage,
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
                            keyboardActions = KeyboardActions(onDone = { submitReset() })
                        )

                        Spacer(modifier = Modifier.height(ZolieSpacing.lg))

                        // Info Tip Banner
                        Row(
                            modifier = Modifier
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
                }
            }
        }

        // Bottom Actions
        AnimatedContent(
            targetState = resetSent,
            transitionSpec = {
                fadeIn(tween(ZolieMotion.STANDARD_MS)) togetherWith fadeOut(tween(ZolieMotion.FAST_MS))
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = ZolieSpacing.lg),
            label = "forgotBottomActions"
        ) { sent ->
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (sent) {
                    ZolieButton(
                        text = stringResource(R.string.forgot_back_login),
                        onClick = onBack,
                        modifier = Modifier.fillMaxWidth(),
                        style = ZolieButtonStyle.Primary,
                        size = ZolieButtonSize.Pill
                    )
                } else {
                    ZolieButton(
                        text = stringResource(R.string.forgot_send_link),
                        onClick = ::submitReset,
                        modifier = Modifier.fillMaxWidth(),
                        style = ZolieButtonStyle.Primary,
                        size = ZolieButtonSize.Pill,
                        loading = isLoading,
                        enabled = identifier.isNotBlank()
                    )
                    Spacer(modifier = Modifier.height(ZolieSpacing.lg))
                    Text(
                        text = stringResource(R.string.forgot_back_login),
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = colors.textLink,
                        modifier = Modifier
                            .clickable(onClick = onBack)
                            .padding(vertical = ZolieSpacing.xs)
                    )
                }
            }
        }
    }
}