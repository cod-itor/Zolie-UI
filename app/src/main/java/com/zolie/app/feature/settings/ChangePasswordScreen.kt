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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.R
import com.zolie.app.core.auth.AuthValidator
import com.zolie.app.core.auth.SessionManager
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.components.ZolieTopBar
import com.zolie.app.core.designsystem.components.rememberZolieBar
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.resolveMessage

@Composable
fun ChangePasswordScreen(
    sessionManager: SessionManager,
    onBack: () -> Unit,
    onPasswordUpdated: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val resources = LocalResources.current
    val viewModel = viewModel { ChangePasswordViewModel(sessionManager) }

    val currentPassword = viewModel.currentPassword
    val newPassword = viewModel.newPassword
    val confirmPassword = viewModel.confirmPassword
    val revokeOthers = viewModel.revokeOthers
    val isSaving = viewModel.isSaving
    val errorMessage = viewModel.error?.resolveMessage(context)

    val mismatchText = stringResource(R.string.new_password_mismatch)
    val isStrong = AuthValidator.isStrongPassword(newPassword)
    val confirmMismatch = confirmPassword.isNotEmpty() && confirmPassword != newPassword
    val canSubmit = viewModel.canSubmit

    LaunchedEffect(viewModel.savedMessageResId) {
        viewModel.savedMessageResId?.let { onPasswordUpdated(resources.getString(it)) }
    }

    fun submit() {
        viewModel.submit()
    }

    val bar = rememberZolieBar()
    Column(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(bar.nestedScrollConnection)
            .background(colors.surfaceBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        ZolieTopBar(
            scrollBehavior = bar,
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
                onValueChange = viewModel::updateCurrentPassword,
                label = stringResource(R.string.new_password_current),
                isPassword = true,
                enabled = !isSaving,
                leadingIcon = {
                    Icon(ZolieIcons.Lock, contentDescription = null, tint = colors.textTertiary)
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Next
                )
            )

            Spacer(modifier = Modifier.height(ZolieSpacing.lg))

            ZolieTextField(
                value = newPassword,
                onValueChange = viewModel::updateNewPassword,
                label = stringResource(R.string.new_password_new),
                helperText = if (isStrong) stringResource(R.string.new_password_strong) else null,
                helperColor = colors.statusSuccess,
                reserveSupportingSpace = true,
                isPassword = true,
                enabled = !isSaving,
                leadingIcon = {
                    Icon(ZolieIcons.Lock, contentDescription = null, tint = colors.textTertiary)
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Next
                )
            )

            Spacer(modifier = Modifier.height(ZolieSpacing.xs))

            ZolieTextField(
                value = confirmPassword,
                onValueChange = viewModel::updateConfirmPassword,
                label = stringResource(R.string.new_password_confirm),
                errorText = if (confirmMismatch) mismatchText else null,
                reserveSupportingSpace = true,
                isPassword = true,
                enabled = !isSaving,
                leadingIcon = {
                    Icon(ZolieIcons.Lock, contentDescription = null, tint = colors.textTertiary)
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
                    .clickable(enabled = !isSaving) { viewModel.toggleRevokeOthers() }
                    .padding(ZolieSpacing.md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = revokeOthers,
                    onCheckedChange = { viewModel.toggleRevokeOthers() },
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