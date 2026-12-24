package com.zolie.app.feature.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.auth.AccountLinkRules
import com.zolie.app.core.auth.AuthRepository
import com.zolie.app.core.auth.FirebaseAuthAccount
import com.zolie.app.core.auth.GoogleSignInHelper
import com.zolie.app.core.auth.SessionManager
import com.zolie.app.core.auth.SignInMethod
import com.zolie.app.core.designsystem.components.ZolieAlertDialog
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.resolveMessage
import kotlinx.coroutines.launch

/** Password, Google and phone, each with Connect or Disconnect. The last way to sign in can't be removed. */
@Composable
fun SignInMethodsSection(
    account: FirebaseAuthAccount,
    authRepository: AuthRepository,
    sessionManager: SessionManager,
    googleSignInHelper: GoogleSignInHelper?,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf<SignInMethod?>(null) }
    var confirmDisconnect by rememberSaveable { mutableStateOf<SignInMethod?>(null) }
    var settingPassword by rememberSaveable { mutableStateOf(false) }
    val connectedMsg = stringResource(R.string.sign_in_methods_connected_toast)
    val disconnectedMsg = stringResource(R.string.sign_in_methods_disconnected_toast)
    val lastMethodMsg = stringResource(R.string.sign_in_methods_last)

    fun run(method: SignInMethod, done: String, call: suspend () -> ApiResult<*>) {
        busy = method
        scope.launch {
            when (val result = call()) {
                is ApiResult.Success -> {
                    sessionManager.refreshSession()
                    onShowMessage(done)
                }
                is ApiResult.Failure -> onShowMessage(result.error.resolveMessage(context))
            }
            busy = null
        }
    }

    SettingsSectionHeader(stringResource(R.string.sign_in_methods_title))
    SettingsCardGroup {
        SignInMethod.entries.forEachIndexed { index, method ->
            if (index > 0) SettingsDivider()
            val connected = method in AccountLinkRules.connected(account)
            val canConnect = when (method) {
                SignInMethod.PASSWORD -> !account.email.isNullOrBlank()
                SignInMethod.GOOGLE -> googleSignInHelper != null
                SignInMethod.PHONE -> false
            }
            val action = when {
                connected && !AccountLinkRules.canDisconnect(account, method) -> null
                connected -> stringResource(R.string.sign_in_methods_disconnect)
                canConnect -> stringResource(R.string.sign_in_methods_connect)
                else -> null
            }
            SettingsNavRow(
                icon = when (method) {
                    SignInMethod.PASSWORD -> ZolieIcons.Key
                    SignInMethod.PHONE -> ZolieIcons.PhoneAndroid
                    SignInMethod.GOOGLE -> null
                },
                leadingContent = if (method == SignInMethod.GOOGLE) {
                    { Image(painterResource(R.drawable.ic_google_logo), contentDescription = null, modifier = Modifier.size(22.dp)) }
                } else null,
                title = stringResource(
                    when (method) {
                        SignInMethod.PASSWORD -> R.string.sign_in_methods_password
                        SignInMethod.GOOGLE -> R.string.login_google
                        SignInMethod.PHONE -> R.string.account_phone
                    }
                ),
                subtitle = stringResource(if (connected) R.string.account_connected else R.string.account_not_connected),
                valueText = if (busy == method) null else action,
                showChevron = false,
                onClick = when {
                    busy != null -> null
                    connected && !AccountLinkRules.canDisconnect(account, method) -> ({ onShowMessage(lastMethodMsg) })
                    action == null -> null
                    connected -> ({ confirmDisconnect = method })
                    method == SignInMethod.PASSWORD -> ({ settingPassword = true })
                    method == SignInMethod.GOOGLE -> ({
                        val helper = googleSignInHelper
                        if (helper != null) {
                            busy = method
                            scope.launch {
                                when (val token = helper.requestIdToken(context)) {
                                    is ApiResult.Success -> run(method, connectedMsg) { authRepository.linkGoogle(token.data) }
                                    is ApiResult.Failure -> {
                                        onShowMessage(token.error.resolveMessage(context))
                                        busy = null
                                    }
                                }
                            }
                        }
                    })
                    else -> null
                }
            )
            if (busy == method) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(52.dp))
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = ZolieTheme.colors.brandPrimary)
                }
            }
        }
    }

    confirmDisconnect?.let { method ->
        ZolieAlertDialog(
            onDismissRequest = { confirmDisconnect = null },
            title = { Text(stringResource(R.string.sign_in_methods_disconnect_title)) },
            text = { Text(stringResource(R.string.sign_in_methods_disconnect_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDisconnect = null
                    run(method, disconnectedMsg) { authRepository.unlink(method) }
                }) { Text(stringResource(R.string.sign_in_methods_disconnect), color = ZolieTheme.colors.statusError) }
            },
            dismissButton = { TextButton(onClick = { confirmDisconnect = null }) { Text(stringResource(R.string.action_cancel)) } },
            containerColor = ZolieTheme.colors.surfaceDefault
        )
    }

    if (settingPassword) {
        var password by rememberSaveable { mutableStateOf("") }
        ZolieAlertDialog(
            onDismissRequest = { settingPassword = false },
            title = { Text(stringResource(R.string.sign_in_methods_set_password)) },
            text = {
                ZolieTextField(
                    value = password,
                    onValueChange = { password = it },
                    placeholder = stringResource(R.string.sign_in_methods_new_password),
                    isPassword = true
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        settingPassword = false
                        run(SignInMethod.PASSWORD, connectedMsg) { authRepository.linkPassword(password) }
                    },
                    enabled = password.length >= 8
                ) { Text(stringResource(R.string.sign_in_methods_connect)) }
            },
            dismissButton = { TextButton(onClick = { settingPassword = false }) { Text(stringResource(R.string.action_cancel)) } },
            containerColor = ZolieTheme.colors.surfaceDefault
        )
    }
}
