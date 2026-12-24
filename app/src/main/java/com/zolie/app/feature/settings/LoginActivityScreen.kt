package com.zolie.app.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.PhoneIphone
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ZolieAlertDialog
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.LoginEventDto
import com.zolie.app.core.network.dto.LoginMethodValues
import com.zolie.app.core.network.dto.LoginPlatformValues
import com.zolie.app.core.ui.CursorPager
import com.zolie.app.core.ui.ZolieStateContent
import com.zolie.app.feature.people.ConfirmDialog
import com.zolie.app.feature.people.LoadMoreEffect
import com.zolie.app.feature.people.LoadingMoreFooter
import com.zolie.app.feature.people.MessageEffect
import com.zolie.app.feature.people.PagerErrorEffect
import com.zolie.app.feature.people.PeopleScaffold
import com.zolie.app.feature.people.PeopleViewModel
import com.zolie.app.feature.people.UserRowsSkeleton
import com.zolie.app.feature.people.emptySpec
import com.zolie.app.feature.people.formatDateTime
import kotlinx.coroutines.launch

class LoginActivityViewModel(private val repository: SafetyRepository) : PeopleViewModel() {
    val logins = CursorPager<LoginEventDto, String>(viewModelScope, { it.id }) { repository.logins(it) }
    var reportingId by mutableStateOf<String?>(null)
        private set

    /** True once the server has logged every device out, this one included. */
    var loggedOutEverywhere by mutableStateOf(false)
        private set

    init {
        logins.refresh()
    }

    fun reportNotMe(id: String) {
        if (reportingId != null) return
        reportingId = id
        viewModelScope.launch {
            when (val result = repository.reportNotMe(id)) {
                is ApiResult.Success -> {
                    logins.replace(id) { it.copy(disowned = true) }
                    if (result.data.sessionsRevoked) loggedOutEverywhere = true else showText(R.string.people_login_reported)
                }
                is ApiResult.Failure -> showError(result.error)
            }
            reportingId = null
        }
    }
}

@Composable
fun LoginActivityScreen(container: AppContainer, onBack: () -> Unit, onLogOutToLogin: () -> Unit) {
    val viewModel = viewModel { LoginActivityViewModel(container.safetyRepository()) }
    MessageEffect(viewModel)
    PagerErrorEffect(viewModel.logins)
    var confirm by remember { mutableStateOf<LoginEventDto?>(null) }

    PeopleScaffold(title = stringResource(R.string.people_login_activity), onBack = onBack) {
        ZolieStateContent(
            state = viewModel.logins.state,
            onRetry = { viewModel.logins.refresh() },
            empty = emptySpec(Icons.Outlined.Shield, R.string.people_logins_empty_title, R.string.people_logins_note),
            loading = { UserRowsSkeleton() }
        ) { logins ->
            val listState = rememberLazyListState()
            LoadMoreEffect(listState, viewModel.logins)
            LazyColumn(state = listState) {
                item(key = "note") { Note(stringResource(R.string.people_logins_note)) }
                items(logins, key = { it.id }) { login ->
                    LoginRow(login, reporting = viewModel.reportingId == login.id) { confirm = login }
                    HorizontalDivider(color = ZolieTheme.colors.borderSubtle)
                }
                item(key = "more") { LoadingMoreFooter(viewModel.logins.isLoadingMore) }
            }
        }
    }
    confirm?.let { login ->
        ConfirmDialog(
            title = stringResource(R.string.people_not_me_title),
            body = stringResource(R.string.people_not_me_body),
            confirmLabel = stringResource(R.string.people_not_me),
            onConfirm = { viewModel.reportNotMe(login.id) },
            onDismiss = { confirm = null }
        )
    }
    if (viewModel.loggedOutEverywhere) {
        ZolieAlertDialog(
            onDismissRequest = onLogOutToLogin,
            containerColor = ZolieTheme.colors.surfaceDefault,
            title = { Text(stringResource(R.string.people_logged_out_title), color = ZolieTheme.colors.textPrimary) },
            text = { Text(stringResource(R.string.people_logged_out_body), color = ZolieTheme.colors.textSecondary) },
            confirmButton = { TextButton(onClick = onLogOutToLogin) { Text(stringResource(R.string.welcome_log_in)) } }
        )
    }
}

@Composable
private fun LoginRow(login: LoginEventDto, reporting: Boolean, onNotMe: () -> Unit) {
    val colors = ZolieTheme.colors
    Row(Modifier.fillMaxWidth().padding(ZolieSpacing.lg), verticalAlignment = Alignment.CenterVertically) {
        Icon(
            when (login.platform) {
                LoginPlatformValues.ANDROID -> ZolieIcons.PhoneAndroid
                LoginPlatformValues.IOS -> Icons.Outlined.PhoneIphone
                LoginPlatformValues.WEB -> Icons.Outlined.Computer
                else -> Icons.Outlined.Shield
            },
            contentDescription = null, tint = colors.iconDefault, modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.width(ZolieSpacing.md))
        Column(Modifier.weight(1f)) {
            Text(
                login.deviceName ?: stringResource(R.string.people_unknown_device),
                style = MaterialTheme.typography.titleSmall, color = colors.textPrimary
            )
            val method = when (login.method) {
                LoginMethodValues.PASSWORD -> stringResource(R.string.people_method_password)
                LoginMethodValues.EMAIL_CODE -> stringResource(R.string.people_method_code)
                else -> null
            }
            Text(
                listOfNotNull(formatDateTime(login.createdAt), method, login.network).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = colors.textSecondary
            )
            val (label, color) = when {
                login.current -> R.string.people_this_device to colors.statusSuccess
                login.disowned -> R.string.people_login_disowned to colors.statusError
                login.newDevice -> R.string.people_new_device to colors.textTertiary
                else -> null to colors.textTertiary
            }
            if (label != null) Text(stringResource(label), style = MaterialTheme.typography.labelMedium, color = color)
        }
        if (!login.current && !login.disowned) {
            Spacer(Modifier.width(ZolieSpacing.sm))
            ZolieButton(
                stringResource(R.string.people_not_me), onNotMe,
                style = ZolieButtonStyle.Outline, size = ZolieButtonSize.Small, loading = reporting
            )
        }
    }
}
