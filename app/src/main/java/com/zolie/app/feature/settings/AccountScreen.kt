package com.zolie.app.feature.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.auth.AuthRepository
import com.zolie.app.core.auth.AuthValidator
import com.zolie.app.core.auth.FirebaseAuthAccount
import com.zolie.app.core.auth.SessionManager
import com.zolie.app.core.designsystem.components.DeletionPendingCard
import com.zolie.app.core.designsystem.components.ZolieTopBar
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.resolveMessage
import com.zolie.app.feature.people.LocalPeopleHost
import com.zolie.app.feature.people.PeopleRoutes
import com.zolie.app.feature.profile.ProfileRepository
import kotlinx.coroutines.launch

@Composable
fun AccountScreen(
    account: FirebaseAuthAccount,
    me: MeDto,
    authRepository: AuthRepository,
    profileRepository: ProfileRepository,
    sessionManager: SessionManager,
    onBack: () -> Unit,
    onChangePassword: () -> Unit,
    onVerifyEmail: () -> Unit,
    onDeleteAccount: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val people = LocalPeopleHost.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val visibleEmail = account.email?.takeIf { it.isNotBlank() && !AuthValidator.isInternalEmail(it) }
        ?: me.email.takeIf { it.isNotBlank() && !AuthValidator.isInternalEmail(it) }
    val canVerifyEmail = account.needsEmailVerification

    var deviceCount by rememberSaveable { mutableStateOf<Int?>(null) }
    var devicesLoadFailed by rememberSaveable { mutableStateOf(false) }
    var refreshing by rememberSaveable { mutableStateOf(false) }
    var cancellingDeletion by rememberSaveable { mutableStateOf(false) }

    val deletionCancelledMsg = stringResource(R.string.profile_deletion_cancelled)

    LaunchedEffect(Unit) {
        when (val devices = profileRepository.listDevices()) {
            is ApiResult.Success -> {
                deviceCount = devices.data.size
                devicesLoadFailed = false
            }
            is ApiResult.Failure -> devicesLoadFailed = true
        }
    }

    val screenBg = if (colors.isDark) colors.surfaceBackground else colors.surfaceContainerTint

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(screenBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        ZolieTopBar(
            title = stringResource(R.string.settings_account_title),
            containerColor = screenBg,
            onBack = onBack,
            actions = {
                IconButton(
                    enabled = !refreshing,
                    onClick = {
                        scope.launch {
                            refreshing = true
                            sessionManager.refreshSession()
                            refreshing = false
                        }
                    }
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = stringResource(R.string.account_verify_refresh),
                        tint = colors.iconDefault
                    )
                }
            }
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ZolieSpacing.lg)
                .padding(bottom = ZolieSpacing.xxxl)
        ) {
            if (!me.deleteAfter.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(ZolieSpacing.md))
                DeletionPendingCard(
                    deleteAfter = me.deleteAfter.substringBefore("T"),
                    loading = cancellingDeletion,
                    onCancelDeletion = {
                        if (cancellingDeletion) return@DeletionPendingCard
                        scope.launch {
                            cancellingDeletion = true
                            when (val result = authRepository.cancelAccountDeletion()) {
                                is ApiResult.Success -> {
                                    sessionManager.refreshSession()
                                    onShowMessage(deletionCancelledMsg)
                                }
                                is ApiResult.Failure -> onShowMessage(result.error.resolveMessage(context))
                            }
                            cancellingDeletion = false
                        }
                    }
                )
            }

            Spacer(modifier = Modifier.height(ZolieSpacing.md))

            // Account Details
            SettingsCardGroup {
                // Email Row with Soft Verification Action
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .let { base ->
                            if (canVerifyEmail) base.clickable(onClick = onVerifyEmail) else base
                        }
                        .padding(horizontal = ZolieSpacing.lg, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MailOutline,
                        contentDescription = null,
                        tint = colors.iconDefault,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(ZolieSpacing.md))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.account_email),
                            style = MaterialTheme.typography.titleSmall,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = visibleEmail ?: stringResource(R.string.account_not_added),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textSecondary
                        )
                        if (!visibleEmail.isNullOrBlank() && !account.email.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Surface(
                                shape = CircleShape,
                                color = if (account.isEmailVerified) {
                                    colors.statusSuccess.copy(alpha = 0.14f)
                                } else {
                                    colors.sunContainer
                                }
                            ) {
                                Text(
                                    text = stringResource(
                                        if (account.isEmailVerified) R.string.account_verified else R.string.account_unverified
                                    ),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (account.isEmailVerified) colors.statusSuccess else colors.textPrimary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                    if (canVerifyEmail) {
                        Spacer(modifier = Modifier.width(ZolieSpacing.sm))
                        Text(
                            text = stringResource(R.string.account_verify_action),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = colors.textLink
                        )
                    }
                }

                SettingsDivider()

                SettingsNavRow(
                    icon = Icons.Outlined.PhoneAndroid,
                    title = stringResource(R.string.account_phone),
                    subtitle = account.phoneNumber ?: stringResource(R.string.account_not_added),
                    showChevron = false
                )

                SettingsDivider()

                SettingsNavRow(
                    icon = Icons.Outlined.Lock,
                    title = stringResource(R.string.account_password),
                    subtitle = stringResource(
                        if (account.hasPasswordProvider) R.string.account_password_change
                        else R.string.account_password_provider_none
                    ),
                    showChevron = account.hasPasswordProvider,
                    onClick = if (account.hasPasswordProvider) onChangePassword else null
                )

                SettingsDivider()

                SettingsNavRow(
                    icon = Icons.Outlined.CalendarMonth,
                    title = stringResource(R.string.account_age_group),
                    subtitle = stringResource(
                        if (me.dating.eligible) R.string.account_age_adult else R.string.account_age_teen
                    ),
                    showChevron = false
                )
            }

            // Login & Devices
            SettingsSectionHeader(stringResource(R.string.account_login_section))
            SettingsCardGroup {
                SettingsNavRow(
                    title = stringResource(R.string.login_google),
                    valueText = stringResource(
                        if (account.hasGoogleProvider) R.string.account_connected else R.string.account_not_connected
                    ),
                    showChevron = false,
                    leadingContent = {
                        Image(
                            painter = painterResource(id = R.drawable.ic_google_logo),
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                )
                SettingsDivider()
                SettingsNavRow(
                    icon = Icons.Outlined.Shield,
                    title = stringResource(R.string.account_devices),
                    subtitle = when {
                        (deviceCount ?: 0) > 0 -> pluralStringResource(R.plurals.account_devices_count, deviceCount ?: 0, deviceCount ?: 0)
                        devicesLoadFailed -> stringResource(R.string.account_devices_unavailable)
                        else -> stringResource(R.string.account_devices_this_device)
                    },
                    showChevron = false
                )
                SettingsDivider()
                SettingsNavRow(
                    icon = Icons.Outlined.History,
                    title = stringResource(R.string.people_login_activity),
                    subtitle = stringResource(R.string.people_login_activity_sub),
                    onClick = { people.openSetting(PeopleRoutes.LOGIN_ACTIVITY) }
                )
            }

            Spacer(modifier = Modifier.height(ZolieSpacing.xl))

            // Data, Deactivate and Delete Account
            SettingsCardGroup {
                SettingsNavRow(
                    icon = Icons.Outlined.Download,
                    title = stringResource(R.string.people_export_title),
                    onClick = { people.openSetting(PeopleRoutes.DATA_EXPORT) }
                )
                SettingsDivider()
                SettingsNavRow(
                    icon = Icons.Outlined.PauseCircle,
                    title = stringResource(R.string.people_deactivate),
                    onClick = { people.openSetting(PeopleRoutes.DEACTIVATE) }
                )
                SettingsDivider()
                SettingsNavRow(
                    icon = Icons.Outlined.DeleteOutline,
                    title = stringResource(R.string.account_delete),
                    destructive = true,
                    onClick = onDeleteAccount
                )
            }
        }
    }
}