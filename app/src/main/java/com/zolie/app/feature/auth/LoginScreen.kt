package com.zolie.app.feature.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.R
import com.zolie.app.core.auth.AuthRepository
import com.zolie.app.core.auth.GoogleSignInHelper
import com.zolie.app.core.auth.SessionManager
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieCircleBackButton
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.resolveMessage
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(
    authRepository: AuthRepository,
    googleSignInHelper: GoogleSignInHelper,
    sessionManager: SessionManager,
    rememberedLogin: String?,
    onBack: () -> Unit,
    onForgotPassword: (typedIdentifier: String) -> Unit,
    onLogInWithEmailCode: (typedIdentifier: String) -> Unit,
    onCreateAccount: () -> Unit,
    modifier: Modifier = Modifier,
    prefillIdentifier: String? = null,
    onPrefillConsumed: () -> Unit = {}
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val viewModel = viewModel { LoginViewModel(authRepository, sessionManager) }

    var identifier by rememberSaveable { mutableStateOf("") }
    var initializedRemembered by rememberSaveable { mutableStateOf(false) }
    var isPickingGoogleAccount by remember { mutableStateOf(false) }
    val password = viewModel.password
    val isLoading = viewModel.isLoading
    val isGoogleLoading = viewModel.isGoogleLoading || isPickingGoogleAccount
    val errorMessage = viewModel.error?.resolveMessage(context)

    LaunchedEffect(rememberedLogin) {
        if (!initializedRemembered && !rememberedLogin.isNullOrBlank()) {
            identifier = rememberedLogin
            initializedRemembered = true
        }
    }

    LaunchedEffect(prefillIdentifier) {
        if (!prefillIdentifier.isNullOrBlank()) {
            identifier = prefillIdentifier
            viewModel.clearPassword()
            viewModel.clearError()
            initializedRemembered = true
            onPrefillConsumed()
        }
    }

    fun submitLogin() {
        viewModel.login(identifier)
    }

    fun submitGoogleLogin() {
        if (isLoading || isGoogleLoading) return
        viewModel.clearError()
        val activityContext = context.findActivity() ?: context
        scope.launch {
            isPickingGoogleAccount = true
            val tokenResult = googleSignInHelper.requestIdToken(activityContext)
            isPickingGoogleAccount = false
            when (tokenResult) {
                is ApiResult.Success -> viewModel.signInWithGoogle(tokenResult.data)
                is ApiResult.Failure -> viewModel.showError(tokenResult.error)
            }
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

            Text(
                text = stringResource(R.string.login_title),
                style = MaterialTheme.typography.headlineLarge,
                color = colors.textPrimary
            )
            Spacer(modifier = Modifier.height(ZolieSpacing.sm))
            Text(
                text = stringResource(R.string.login_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = colors.textSecondary
            )

            Spacer(modifier = Modifier.height(ZolieSpacing.xxl))

            ZolieTextField(
                value = identifier,
                onValueChange = {
                    identifier = it
                    viewModel.clearError()
                },
                label = stringResource(R.string.login_identifier_label),
                placeholder = stringResource(R.string.login_identifier_placeholder),
                enabled = !isLoading && !isGoogleLoading,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Person,
                        contentDescription = null,
                        tint = colors.textTertiary
                    )
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Next
                )
            )

            Spacer(modifier = Modifier.height(ZolieSpacing.lg))

            ZolieTextField(
                value = password,
                onValueChange = viewModel::updatePassword,
                label = stringResource(R.string.login_password_label),
                placeholder = stringResource(R.string.login_password_placeholder),
                enabled = !isLoading && !isGoogleLoading,
                isPassword = true,
                leadingIcon = {
                    Icon(
                        imageVector = ZolieIcons.Lock,
                        contentDescription = null,
                        tint = colors.textTertiary
                    )
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { submitLogin() })
            )

            Spacer(modifier = Modifier.height(ZolieSpacing.md))

            Text(
                text = stringResource(R.string.login_forgot_password),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = colors.textLink,
                modifier = Modifier
                    .heightIn(min = MIN_TOUCH_TARGET)
                    .clickable(enabled = !isLoading && !isGoogleLoading) { onForgotPassword(identifier) }
                    .padding(vertical = ZolieSpacing.md)
            )

            if (!errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(ZolieSpacing.md))
                Text(
                    text = errorMessage.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.statusError
                )
            }

            Spacer(modifier = Modifier.height(ZolieSpacing.xl))

            ZolieButton(
                text = stringResource(R.string.login_cta),
                onClick = ::submitLogin,
                modifier = Modifier.fillMaxWidth(),
                style = ZolieButtonStyle.Primary,
                size = ZolieButtonSize.Pill,
                loading = isLoading,
                enabled = !isGoogleLoading && identifier.isNotBlank() && password.isNotEmpty()
            )

            Spacer(modifier = Modifier.height(ZolieSpacing.md))

            ZolieButton(
                text = stringResource(R.string.login_with_email_code),
                onClick = { onLogInWithEmailCode(identifier) },
                modifier = Modifier.fillMaxWidth(),
                style = ZolieButtonStyle.Tonal,
                size = ZolieButtonSize.Pill,
                enabled = !isLoading && !isGoogleLoading,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Mail,
                        contentDescription = null,
                        tint = colors.textPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            )

            Spacer(modifier = Modifier.height(ZolieSpacing.xxl))

            // Divider
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HorizontalDivider(modifier = Modifier.weight(1f), color = colors.borderSubtle)
                Text(
                    text = stringResource(R.string.login_or_continue),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textTertiary,
                    modifier = Modifier.padding(horizontal = ZolieSpacing.md)
                )
                HorizontalDivider(modifier = Modifier.weight(1f), color = colors.borderSubtle)
            }

            Spacer(modifier = Modifier.height(ZolieSpacing.xl))

            // Google Sign-In
            ZolieButton(
                text = stringResource(R.string.login_google),
                onClick = ::submitGoogleLogin,
                modifier = Modifier.fillMaxWidth(),
                style = ZolieButtonStyle.Outline,
                size = ZolieButtonSize.Pill,
                loading = isGoogleLoading,
                enabled = !isLoading,
                leadingIcon = {
                    Image(
                        painter = painterResource(id = R.drawable.ic_google_logo),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
            )
        }

        // Create Account Footer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = ZolieSpacing.xl),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.login_new_to_zolie),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
            Spacer(modifier = Modifier.width(ZolieSpacing.xs))
            Text(
                text = stringResource(R.string.login_create_account),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = colors.textLink,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onCreateAccount)
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }
    }
}