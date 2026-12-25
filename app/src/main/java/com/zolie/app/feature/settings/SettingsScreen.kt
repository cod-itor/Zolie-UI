package com.zolie.app.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwipeLeft
import androidx.compose.material.icons.outlined.ViewWeek
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.zolie.app.R
import com.zolie.app.core.perf.LiteMode
import com.zolie.app.core.perf.LiteSetting
import com.zolie.app.core.auth.SessionManager
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieModalBottomSheet
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.components.ZolieTopBar
import com.zolie.app.core.designsystem.components.rememberZolieBar
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.media.clearMediaCache
import com.zolie.app.core.media.mediaCacheBytes
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.dto.UpdateSettingsRequestDto
import com.zolie.app.core.network.resolveMessage
import com.zolie.app.core.preferences.AppLocale
import com.zolie.app.core.preferences.LocaleController
import com.zolie.app.core.preferences.PreferencesRepository
import com.zolie.app.core.preferences.ThemeMode
import com.zolie.app.feature.home.HomeLayout
import com.zolie.app.feature.home.HomePrefs
import com.zolie.app.feature.home.HomePrefsStore
import com.zolie.app.feature.main.DockStore
import com.zolie.app.feature.people.LocalPeopleHost
import com.zolie.app.feature.people.PeopleRoutes
import com.zolie.app.feature.profile.ProfileRepository
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    me: MeDto,
    themeMode: ThemeMode,
    preferences: PreferencesRepository,
    profileRepository: ProfileRepository,
    sessionManager: SessionManager,
    onBack: () -> Unit,
    onOpenAccount: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onLogOut: (rememberLogin: Boolean) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier,
    onOpenSneh: (() -> Unit)? = null,
    onOpenInsights: () -> Unit = {},
    onOpenHelp: () -> Unit = {},
    onEditProfile: (() -> Unit)? = null
) {
    var query by rememberSaveable { mutableStateOf("") }
    val colors = ZolieTheme.colors
    val people = LocalPeopleHost.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val currentLocale = LocaleController.current()

    var showThemeSheet by rememberSaveable { mutableStateOf(false) }
    var showHomeLayoutSheet by rememberSaveable { mutableStateOf(false) }
    var showDockSheet by rememberSaveable { mutableStateOf(false) }
    var showLicences by rememberSaveable { mutableStateOf(false) }
    val dockStore = remember(context) { DockStore(context.applicationContext) }
    val swipeTabs by dockStore.swipeTabs.collectAsState(initial = true)
    val homePrefsStore = remember(context) { HomePrefsStore(context.applicationContext) }
    val homePrefs by homePrefsStore.prefs.collectAsState(initial = HomePrefs())
    var showLanguageSheet by rememberSaveable { mutableStateOf(false) }
    var showLogOutDialog by rememberSaveable { mutableStateOf(false) }
    var dataSaver by rememberSaveable(me.settings.dataSaver) { mutableStateOf(me.settings.dataSaver) }
    var updatingDataSaver by rememberSaveable { mutableStateOf(false) }

    var cacheBytes by remember { mutableStateOf<Long?>(null) }
    var clearingCache by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { cacheBytes = mediaCacheBytes(context) }

    var notificationsEnabled by remember { mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled()) }

    LifecycleResumeEffect(Unit) {
        notificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        onPauseOrDispose {}
    }

    val themeLabel = when (themeMode) {
        ThemeMode.LIGHT -> stringResource(R.string.theme_light)
        ThemeMode.DARK -> stringResource(R.string.theme_dark)
        ThemeMode.SYSTEM -> stringResource(R.string.theme_system)
    }

    val languageLabel = when (currentLocale) {
        AppLocale.KHMER -> stringResource(R.string.language_khmer)
        AppLocale.ENGLISH -> stringResource(R.string.language_english)
    }

    val screenBg = if (colors.isDark) colors.surfaceBackground else colors.surfaceContainerTint

    val bar = rememberZolieBar()
    Column(
        modifier = modifier
            .fillMaxSize()
            .nestedScroll(bar.nestedScrollConnection)
            .background(screenBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        ZolieTopBar(
            scrollBehavior = bar,
            title = stringResource(R.string.settings_title),
            containerColor = screenBg,
            onBack = onBack
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ZolieSpacing.lg)
                .padding(bottom = ZolieSpacing.xxxl)
        ) {
            Spacer(modifier = Modifier.height(ZolieSpacing.sm))

            SettingsProfileCard(me = me, onOpenProfile = onBack, onEditProfile = onEditProfile)
            Spacer(modifier = Modifier.height(ZolieSpacing.md))
            ZolieTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = stringResource(R.string.settings_search_hint),
                leadingIcon = { Icon(ZolieIcons.Search, contentDescription = null, tint = colors.iconInactive) },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        IconButton(onClick = { query = "" }) {
                            Icon(ZolieIcons.Close, contentDescription = stringResource(R.string.chat_search_clear), tint = colors.iconInactive)
                        }
                    }
                } else null
            )
            CompositionLocalProvider(LocalSettingsQuery provides query) {

            // Account Section
            SettingsSectionHeader(stringResource(R.string.settings_section_account))
            SettingsCardGroup {
                SettingsNavRow(
                    icon = ZolieIcons.Person,
                    title = stringResource(R.string.settings_account_title),
                    subtitle = stringResource(R.string.settings_account_sub),
                    onClick = onOpenAccount
                )
                SettingsDivider()
                SettingsNavRow(
                    icon = ZolieIcons.Lock,
                    title = stringResource(R.string.settings_privacy_title),
                    subtitle = stringResource(R.string.settings_privacy_sub),
                    onClick = onOpenPrivacy
                )
                SettingsDivider()
                SettingsNavRow(
                    icon = ZolieIcons.Favorite,
                    title = stringResource(R.string.settings_close_friends),
                    onClick = { people.openSetting(PeopleRoutes.CLOSE_FRIENDS) }
                )
                SettingsDivider()
                SettingsNavRow(
                    icon = ZolieIcons.Block,
                    title = stringResource(R.string.settings_blocked),
                    onClick = { people.openSetting(PeopleRoutes.BLOCKED) }
                )
            }

            // App Section
            SettingsSectionHeader(stringResource(R.string.settings_section_app))
            SettingsCardGroup(tint = SettingsTints.app) {
                SettingsNavRow(
                    icon = ZolieIcons.Notifications,
                    title = stringResource(R.string.settings_notifications),
                    valueText = stringResource(
                        if (notificationsEnabled) R.string.settings_notifications_on else R.string.settings_notifications_off
                    ),
                    onClick = { people.openSetting(PeopleRoutes.NOTIFICATIONS) }
                )
                SettingsDivider()
                // CAMBODIA TODAY
                SettingsNavRow(
                    icon = ZolieIcons.LightMode,
                    title = stringResource(R.string.today_title),
                    subtitle = stringResource(R.string.today_settings_sub),
                    onClick = people::openTodaySettings
                )
                SettingsDivider()
                SettingsNavRow(
                    icon = ZolieIcons.DarkMode,
                    title = stringResource(R.string.theme_title),
                    valueText = themeLabel,
                    onClick = { showThemeSheet = true }
                )
                SettingsDivider()
                SettingsNavRow(
                    icon = ZolieIcons.Dashboard,
                    title = stringResource(R.string.home_layout_title),
                    valueText = stringResource(
                        when (homePrefs.layout) {
                            HomeLayout.CLEAN -> R.string.home_layout_clean
                            HomeLayout.LIVELY -> R.string.home_layout_lively
                            HomeLayout.PHOTO -> R.string.home_layout_photo
                            HomeLayout.MIXED -> R.string.home_layout_mixed
                            HomeLayout.CLASSIC -> R.string.home_layout_classic
                            HomeLayout.MOSAIC -> R.string.home_layout_mosaic
                            HomeLayout.FOCUS -> R.string.home_layout_focus
                        }
                    ),
                    onClick = { showHomeLayoutSheet = true }
                )
                SettingsDivider()
                SettingsNavRow(
                    icon = ZolieIcons.ViewWeek,
                    title = stringResource(R.string.dock_settings_title),
                    onClick = { showDockSheet = true }
                )
                SettingsDivider()
                SettingsToggleRow(
                    icon = ZolieIcons.SwipeLeft,
                    title = stringResource(R.string.settings_swipe_tabs),
                    subtitle = stringResource(R.string.settings_swipe_tabs_sub),
                    checked = swipeTabs,
                    onCheckedChange = { on -> scope.launch { dockStore.setSwipeTabs(on) } }
                )
                SettingsDivider()
                SettingsNavRow(
                    icon = ZolieIcons.Language,
                    title = stringResource(R.string.language_title),
                    valueText = languageLabel,
                    onClick = { showLanguageSheet = true }
                )
                SettingsDivider()
                SettingsToggleRow(
                    icon = ZolieIcons.WifiOff,
                    title = stringResource(R.string.settings_data_saver),
                    subtitle = stringResource(R.string.settings_data_saver_sub),
                    checked = dataSaver,
                    enabled = !updatingDataSaver,
                    onCheckedChange = { next ->
                        val previous = dataSaver
                        dataSaver = next
                        scope.launch {
                            updatingDataSaver = true
                            when (val result = profileRepository.updateSettings(UpdateSettingsRequestDto(dataSaver = next))) {
                                is ApiResult.Success -> sessionManager.updateCachedMe(me.copy(settings = result.data))
                                is ApiResult.Failure -> {
                                    dataSaver = previous
                                    onShowMessage(result.error.resolveMessage(context))
                                }
                            }
                            updatingDataSaver = false
                        }
                    }
                )
                SettingsDivider()
                val liteOn by LiteMode.state.collectAsState()
                val liteSetting by LiteMode.setting.collectAsState()
                SettingsToggleRow(
                    icon = ZolieIcons.PhoneAndroid,
                    title = stringResource(R.string.settings_lite_mode),
                    subtitle = if (liteSetting == LiteSetting.AUTO && LiteMode.weakDevice) {
                        stringResource(R.string.settings_lite_mode_auto)
                    } else {
                        stringResource(R.string.settings_lite_mode_sub)
                    },
                    checked = liteOn,
                    onCheckedChange = { on -> LiteMode.set(context, if (on) LiteSetting.ON else LiteSetting.OFF) }
                )
                SettingsDivider()
                SettingsNavRow(
                    icon = ZolieIcons.DeleteSweep,
                    title = cacheBytes?.let { stringResource(R.string.video_cache_clear_size, Formatter.formatShortFileSize(context, it)) }
                        ?: stringResource(R.string.video_cache_clear),
                    subtitle = stringResource(R.string.video_cache_sub),
                    showChevron = false,
                    onClick = {
                        if (!clearingCache) scope.launch {
                            clearingCache = true
                            val cleared = clearMediaCache(context)
                            cacheBytes = mediaCacheBytes(context)
                            clearingCache = false
                            onShowMessage(resources.getString(if (cleared) R.string.video_cache_cleared else R.string.video_cache_clear_failed))
                        }
                    }
                )
            }

            // Sneh Section
            SettingsSectionHeader(stringResource(R.string.settings_section_sneh))
            SettingsCardGroup(tint = colors.brandAccent) {
                val under18 = stringResource(R.string.sneh_under18_badge)
                SettingsNavRow(
                    icon = ZolieIcons.Favorite,
                    title = stringResource(R.string.settings_sneh_profile),
                    valueText = if (me.dating.eligible) null else under18,
                    onClick = { if (me.dating.eligible && onOpenSneh != null) onOpenSneh() else onShowMessage(under18) }
                )
            }

            // More Section
            SettingsSectionHeader(stringResource(R.string.settings_section_more))
            SettingsCardGroup(tint = SettingsTints.more) {
                SettingsNavRow(
                    icon = ZolieIcons.BarChart,
                    title = stringResource(R.string.settings_insights),
                    onClick = onOpenInsights
                )
                SettingsDivider()
                SettingsNavRow(
                    icon = ZolieIcons.Help,
                    title = stringResource(R.string.settings_help),
                    onClick = onOpenHelp
                )
                SettingsDivider()
                SettingsNavRow(
                    icon = ZolieIcons.Link,
                    title = stringResource(R.string.settings_licences),
                    onClick = { showLicences = true }
                )
                SettingsDivider()
                SettingsNavRow(
                    icon = ZolieIcons.Logout,
                    title = stringResource(R.string.action_log_out),
                    destructive = true,
                    showChevron = false,
                    onClick = { showLogOutDialog = true }
                )
            }

            }

            Spacer(modifier = Modifier.height(ZolieSpacing.xxl))

            Text(
                text = stringResource(R.string.settings_footer),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showLicences) {
        ZolieModalBottomSheet(onDismissRequest = { showLicences = false }) {
            Column(Modifier.padding(horizontal = ZolieSpacing.xxl).padding(bottom = ZolieSpacing.xxl).navigationBarsPadding()) {
                Text(stringResource(R.string.settings_licences), style = MaterialTheme.typography.headlineSmall, color = colors.textPrimary)
                Spacer(Modifier.height(ZolieSpacing.lg))
                Text("Material Symbols Rounded", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                Text(stringResource(R.string.settings_licences_symbols), style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
            }
        }
    }
    if (showDockSheet) {
        DockSettingsSheet(snehEligible = me.dating.eligible, onDismiss = { showDockSheet = false })
    }
    if (showHomeLayoutSheet) {
        HomeLayoutSheet(onDismiss = { showHomeLayoutSheet = false })
    }
    if (showThemeSheet) {
        ThemePickerSheet(
            selected = themeMode,
            onSelect = { chosen ->
                scope.launch {
                    preferences.setThemeMode(chosen)
                    when (val result = profileRepository.updateSettings(UpdateSettingsRequestDto(theme = chosen.apiValue))) {
                        is ApiResult.Success -> sessionManager.updateCachedMe(me.copy(settings = result.data))
                        is ApiResult.Failure -> onShowMessage(resources.getString(R.string.settings_sync_local_only))
                    }
                }
            },
            onDismiss = { showThemeSheet = false }
        )
    }

    if (showLanguageSheet) {
        LanguagePickerSheet(
            selected = currentLocale,
            onSelect = { chosen ->
                scope.launch {
                    preferences.setLocale(chosen)
                    when (val result = profileRepository.updateSettings(UpdateSettingsRequestDto(locale = chosen.tag))) {
                        is ApiResult.Success -> sessionManager.updateCachedMe(me.copy(settings = result.data))
                        is ApiResult.Failure -> onShowMessage(resources.getString(R.string.settings_sync_local_only))
                    }
                }
                if (chosen != currentLocale) {
                    LocaleController.apply(chosen)
                }
            },
            onDismiss = { showLanguageSheet = false }
        )
    }

    if (showLogOutDialog) {
        LogOutDialog(
            username = me.username,
            onDismiss = { showLogOutDialog = false },
            onConfirmLogOut = { remember ->
                showLogOutDialog = false
                onLogOut(remember)
            }
        )
    }
}

internal fun openNotificationSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
    }
    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

@Composable
private fun SettingsProfileCard(me: MeDto, onOpenProfile: () -> Unit, onEditProfile: (() -> Unit)?) {
    val colors = ZolieTheme.colors
    val shape = RoundedCornerShape(ZolieRadius.xl)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(colors.brandPrimaryContainer, colors.brandAccentContainer.copy(alpha = 0.7f))))
            .clickable(onClick = onOpenProfile)
            .padding(ZolieSpacing.lg),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier
                .border(2.5.dp, Brush.linearGradient(listOf(colors.brandAccent, colors.brandPrimary)), CircleShape)
                .padding(3.dp)
        ) { UserAvatarCircle(avatarUrl = me.avatarUrl, displayName = me.displayName, size = 58.dp) }
        Spacer(modifier = Modifier.width(ZolieSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = me.displayName,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "@${me.username}",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                maxLines = 1
            )
            Text(
                text = stringResource(R.string.settings_view_profile),
                style = MaterialTheme.typography.labelLarge,
                color = colors.brandPrimary
            )
        }
        if (onEditProfile != null) {
            ZolieButton(
                text = stringResource(R.string.profile_edit),
                onClick = onEditProfile,
                style = ZolieButtonStyle.Primary,
                size = ZolieButtonSize.Small
            )
        }
    }
}
