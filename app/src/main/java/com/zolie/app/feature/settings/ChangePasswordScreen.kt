package com.zolie.app.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.zolie.app.R
import com.zolie.app.core.auth.AuthRepository
import com.zolie.app.core.auth.AuthValidator
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieTopBar
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.resolveMessage
import kotlinx.coroutines.launch

@Composable
fun ChangePasswordScreen(
    authRepository: AuthRepository,
    onBack: () -> Unit,
    onPasswordUpdated: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentPassword by rememberSaveable { mutableStateOf("") }
    var newPassword by rememberSaveable { mutableStateOf("") }
    var confirmPassword by rememberSaveable { mutableStateOf("") }
    var revokeOthers by rememberSaveable { mutableStateOf(true) }
    var isSaving by rememberSaveable { mutableStateOf(false) }
    var errorMessage by rememberSaveable { mutableStateOf<String?>(null) }

    val mismatchText = stringResource(R.string.new_password_mismatch)
    val savedToast = stringResource(R.string.new_password_saved)
    val savedRevokeFailedToast = stringResource(R.string.new_password_saved_revoke_failed)
    val isStrong = AuthValidator.isStrongPassword(newPassword)
    val confirmMismatch = confirmPassword.isNotEmpty() && confirmPassword != newPassword
    val canSubmit = currentPassword.isNotEmpty() &&
        newPassword.length >= AuthValidator.MIN_PASSWORD_LENGTH &&
        newPassword == confirmPassword

    fun submit() {
        if (isSaving) return
        if (newPassword != confirmPassword) {
            errorMessage = mismatchText
            return
        }
        errorMessage = null
        scope.launch {
            isSaving = true
            when (val result = authRepository.changePassword(
                currentPassword = currentPassword.takeIf { it.isNotEmpty() },
                newPassword = newPassword,
                revokeOtherDevices = revokeOthers
            )) {
                is ApiResult.Success -> {
                    val toast = if (result.data.otherSessionsRevoked) savedToast else savedRevokeFailedToast
                    onPasswordUpdated(toast)
                }
                is ApiResult.Failure -> errorMessage = result.error.resolveMessage(context)
            }
            isSaving = false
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
            title = stringResource(R.string.account_password_change),
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ZolieSpacing.xxl, vertical = ZolieSpacing.lg)
        ) {
            Text(
                text = stringResource(R.string.new_password_title),
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(ZolieSpacing.sm))
            Text(
                text = stringResource(R.string.new_password_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )

            Spacer(modifier = Modifier.height(ZolieSpacing.xxl))

            ZolieTextField(
                value = currentPassword,
                onValueChange = {
                    currentPassword = it
                    errorMessage = null
                },
                label = stringResource(R.string.new_password_current),
                isPassword = true,
                enabled = !isSaving,
                leadingIcon = {
                    Icon(Icons.Outlined.Lock, contentDescription = null, tint = colors.textTertiary)
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Next
                )
            )

            Spacer(modifier = Modifier.height(ZolieSpacing.lg))

            ZolieTextField(
                value = newPassword,
                onValueChange = {
                    newPassword = it
                    errorMessage = null
                },
                label = stringResource(R.string.new_password_new),
                helperText = if (isStrong) stringResource(R.string.new_password_strong) else null,
                helperColor = colors.statusSuccess,
                reserveSupportingSpace = true,
                isPassword = true,
                enabled = !isSaving,
                leadingIcon = {
                    Icon(Icons.Outlined.Lock, contentDescription = null, tint = colors.textTertiary)
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Next
                )
            )

            Spacer(modifier = Modifier.height(ZolieSpacing.xs))

            ZolieTextField(
                value = confirmPassword,
                onValueChange = {
                    confirmPassword = it
                    errorMessage = null
                },
                label = stringResource(R.string.new_password_confirm),
                errorText = if (confirmMismatch) mismatchText else null,
                reserveSupportingSpace = true,
                isPassword = true,
                enabled = !isSaving,
                leadingIcon = {
                    Icon(Icons.Outlined.Lock, contentDescription = null, tint = colors.textTertiary)
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { if (canSubmit) submit() })
            )

            Spacer(modifier = Modifier.height(ZolieSpacing.md))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(ZolieRadius.md))
                    .background(colors.surfaceContainer)
                    .clickable(enabled = !isSaving) { revokeOthers = !revokeOthers }
                    .padding(ZolieSpacing.md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = revokeOthers,
                    onCheckedChange = { revokeOthers = it },
                    enabled = !isSaving
                )
                Spacer(modifier = Modifier.width(ZolieSpacing.xs))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.new_password_revoke),
                        style = MaterialTheme.typography.titleSmall,
                        color = colors.textPrimary
                    )
                    Text(
                        text = stringResource(R.string.new_password_revoke_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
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

        ZolieButton(
            text = stringResource(R.string.new_password_save),
            onClick = ::submit,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ZolieSpacing.xxl, vertical = ZolieSpacing.lg),
            style = ZolieButtonStyle.Primary,
            size = ZolieButtonSize.Pill,
            loading = isSaving,
            enabled = canSubmit
        )
    }
}