package com.zolie.app.feature.settings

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
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.auth.AuthRepository
import com.zolie.app.core.auth.FirebaseAuthAccount
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.components.ZolieTopBar
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.resolveMessage
import kotlinx.coroutines.launch

@Composable
fun DeleteAccountScreen(
    account: FirebaseAuthAccount,
    authRepository: AuthRepository,
    onBack: () -> Unit,
    onDeletionScheduled: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val scope = rememberCoroutineScope()

    val reasons = listOf(
        stringResource(R.string.delete_reason_time),
        stringResource(R.string.delete_reason_privacy),
        stringResource(R.string.delete_reason_another),
        stringResource(R.string.delete_reason_other)
    )

    var selectedReasonIndex by rememberSaveable { mutableIntStateOf(0) }
    val selectedReason = reasons.getOrElse(selectedReasonIndex) { reasons.first() }
    var password by rememberSaveable { mutableStateOf("") }
    var isSubmitting by rememberSaveable { mutableStateOf(false) }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }

    fun submitDelete() {
        if (isSubmitting) return
        errorMessage = null
        scope.launch {
            isSubmitting = true
            when (val result = authRepository.requestAccountDeletion(
                reason = selectedReason,
                passwordConfirmation = if (account.hasPasswordProvider) password else null
            )) {
                is ApiResult.Success -> onDeletionScheduled()
                is ApiResult.Failure -> errorMessage = result.error.resolveMessage(context)
            }
            isSubmitting = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        ZolieTopBar(
            title = stringResource(R.string.delete_title),
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ZolieSpacing.xxl, vertical = ZolieSpacing.lg)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(ZolieRadius.lg))
                    .background(colors.brandAccentContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = null,
                    tint = colors.statusError,
                    modifier = Modifier.size(28.dp)
                )
            }

            Spacer(modifier = Modifier.height(ZolieSpacing.lg))

            Text(
                text = stringResource(R.string.delete_headline),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(ZolieSpacing.sm))
            Text(
                text = stringResource(R.string.delete_body),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )

            Spacer(modifier = Modifier.height(ZolieSpacing.xl))

            Text(
                text = stringResource(R.string.delete_why),
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(ZolieSpacing.sm))

            SettingsCardGroup {
                reasons.forEachIndexed { index, reason ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !isSubmitting) { selectedReasonIndex = index }
                            .padding(horizontal = ZolieSpacing.md, vertical = ZolieSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedReasonIndex == index,
                            onClick = { selectedReasonIndex = index },
                            enabled = !isSubmitting
                        )
                        Spacer(modifier = Modifier.width(ZolieSpacing.xs))
                        Text(
                            text = reason,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textPrimary
                        )
                    }
                    if (index < reasons.lastIndex) {
                        SettingsDivider()
                    }
                }
            }

            if (account.hasPasswordProvider) {
                Spacer(modifier = Modifier.height(ZolieSpacing.xl))
                ZolieTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        errorMessage = null
                    },
                    label = stringResource(R.string.delete_password_label),
                    isPassword = true,
                    enabled = !isSubmitting,
                    leadingIcon = {
                        Icon(Icons.Outlined.Lock, contentDescription = null, tint = colors.textTertiary)
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() })
                )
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

        // Bottom Buttons
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ZolieSpacing.xxl, vertical = ZolieSpacing.lg)
        ) {
            ZolieButton(
                text = stringResource(R.string.delete_cta),
                onClick = ::submitDelete,
                modifier = Modifier.fillMaxWidth(),
                style = ZolieButtonStyle.Destructive,
                size = ZolieButtonSize.Pill,
                loading = isSubmitting,
                enabled = !account.hasPasswordProvider || password.isNotEmpty()
            )
            Spacer(modifier = Modifier.height(ZolieSpacing.md))
            ZolieButton(
                text = stringResource(R.string.delete_keep),
                onClick = onBack,
                modifier = Modifier.fillMaxWidth(),
                style = ZolieButtonStyle.Outline,
                size = ZolieButtonSize.Pill,
                enabled = !isSubmitting
            )
        }
    }
}