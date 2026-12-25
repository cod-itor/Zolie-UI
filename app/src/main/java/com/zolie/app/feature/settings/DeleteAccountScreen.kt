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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.R
import com.zolie.app.core.auth.AuthRepository
import com.zolie.app.core.auth.DeletionConfirmation
import com.zolie.app.core.auth.DeletionConfirmationKind
import com.zolie.app.core.auth.FirebaseAuthAccount
import com.zolie.app.core.auth.GoogleSignInHelper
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
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.resolveMessage
import com.zolie.app.feature.auth.findActivity
import kotlinx.coroutines.launch

@Composable
fun DeleteAccountScreen(
    account: FirebaseAuthAccount,
    username: String,
    authRepository: AuthRepository,
    googleSignInHelper: GoogleSignInHelper,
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
    val viewModel = viewModel { DeleteAccountViewModel(authRepository) }
    var isPickingGoogleAccount by remember { mutableStateOf(false) }
    val confirmationKind = account.deletionConfirmationKind
    val password = viewModel.password
    val isSubmitting = viewModel.isSubmitting || isPickingGoogleAccount
    val errorMessage = viewModel.error?.resolveMessage(context)
    val canSubmit = when (confirmationKind) {
        DeletionConfirmationKind.PASSWORD -> password.isNotEmpty()
        DeletionConfirmationKind.GOOGLE -> true
        DeletionConfirmationKind.USERNAME -> viewModel.typedUsername.isNotBlank()
    }

    LaunchedEffect(viewModel.scheduled) {
        if (viewModel.scheduled) onDeletionScheduled()
    }

    fun submitDelete() {
        if (isSubmitting) return
        when (confirmationKind) {
            DeletionConfirmationKind.PASSWORD -> viewModel.requestDeletion(
                selectedReason,
                DeletionConfirmation.Password(password)
            )
            DeletionConfirmationKind.USERNAME -> viewModel.requestDeletion(
                selectedReason,
                DeletionConfirmation.Username(typed = viewModel.typedUsername, expected = username)
            )
            DeletionConfirmationKind.GOOGLE -> {
                viewModel.clearError()
                val activityContext = context.findActivity() ?: context
                scope.launch {
                    isPickingGoogleAccount = true
                    val tokenResult = googleSignInHelper.requestIdToken(activityContext)
                    isPickingGoogleAccount = false
                    when (tokenResult) {
                        is ApiResult.Success -> viewModel.requestDeletion(
                            selectedReason,
                            DeletionConfirmation.Google(tokenResult.data)
                        )
                        is ApiResult.Failure -> viewModel.showError(tokenResult.error)
                    }
                }
            }
        }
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

            when (confirmationKind) {
                DeletionConfirmationKind.PASSWORD -> {
                    Spacer(modifier = Modifier.height(ZolieSpacing.xl))
                    ZolieTextField(
                        value = password,
                        onValueChange = viewModel::updatePassword,
                        label = stringResource(R.string.delete_password_label),
                        isPassword = true,
                        enabled = !isSubmitting,
                        leadingIcon = {
                            Icon(ZolieIcons.Lock, contentDescription = null, tint = colors.textTertiary)
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() })
                    )
                }
                DeletionConfirmationKind.USERNAME -> {
                    Spacer(modifier = Modifier.height(ZolieSpacing.xl))
                    ZolieTextField(
                        value = viewModel.typedUsername,
                        onValueChange = viewModel::updateTypedUsername,
                        label = stringResource(R.string.delete_username_label, username),
                        placeholder = username,
                        enabled = !isSubmitting,
                        leadingIcon = {
                            Text(
                                text = "@",
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textSecondary
                            )
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() })
                    )
                }
                DeletionConfirmationKind.GOOGLE -> {
                    Spacer(modifier = Modifier.height(ZolieSpacing.xl))
                    Text(
                        text = stringResource(R.string.delete_google_hint),
                        style = MaterialTheme.typography.bodyMedium,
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
                enabled = canSubmit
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