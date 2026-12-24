package com.zolie.app.feature.settings

import com.zolie.app.feature.people.PeopleRoutes
import com.zolie.app.feature.people.LocalPeopleHost
import com.zolie.app.core.designsystem.components.ZolieIcons
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PersonAddAlt
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Snooze
import androidx.compose.material.icons.outlined.VolunteerActivism
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.R
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.NotificationPreferencesDto
import com.zolie.app.core.network.dto.UpdateNotificationPreferencesRequestDto
import com.zolie.app.core.ui.OptimisticToggles
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.ZolieStateContent
import com.zolie.app.core.ui.dataOrNull
import com.zolie.app.feature.home.RelativeTimeFormatter
import com.zolie.app.feature.people.MessageEffect
import com.zolie.app.feature.people.PeopleScaffold
import com.zolie.app.feature.people.PeopleSheet
import com.zolie.app.feature.people.PeopleViewModel
import com.zolie.app.feature.people.SheetAction
import com.zolie.app.feature.people.UserRowsSkeleton
import com.zolie.app.feature.people.formatDateTime
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.launch

/** One on/off notification setting and the field it reads and sends. */
enum class NotificationTopic(
    val icon: ImageVector,
    val title: Int,
    val isOn: (NotificationPreferencesDto) -> Boolean,
    val with: (NotificationPreferencesDto, Boolean) -> NotificationPreferencesDto,
    val change: (Boolean) -> UpdateNotificationPreferencesRequestDto
) {
    LIKES(
        Icons.Outlined.FavoriteBorder, R.string.people_notify_likes,
        { it.likes }, { p, on -> p.copy(likes = on) }, { UpdateNotificationPreferencesRequestDto(likes = it) }
    ),
    COMMENTS(
        Icons.Outlined.ChatBubbleOutline, R.string.people_notify_comments,
        { it.comments }, { p, on -> p.copy(comments = on) }, { UpdateNotificationPreferencesRequestDto(comments = it) }
    ),
    FOLLOWS(
        Icons.Outlined.PersonAddAlt, R.string.people_notify_follows,
        { it.follows }, { p, on -> p.copy(follows = on) }, { UpdateNotificationPreferencesRequestDto(follows = it) }
    ),
    MENTIONS(
        Icons.Outlined.AlternateEmail, R.string.people_notify_mentions,
        { it.mentions }, { p, on -> p.copy(mentions = on) }, { UpdateNotificationPreferencesRequestDto(mentions = it) }
    ),
    MESSAGES(
        ZolieIcons.Chat, R.string.people_notify_messages,
        { it.messages }, { p, on -> p.copy(messages = on) }, { UpdateNotificationPreferencesRequestDto(messages = it) }
    ),
    STORIES(
        Icons.Outlined.AutoStories, R.string.people_notify_stories,
        { it.storyInteractions }, { p, on -> p.copy(storyInteractions = on) },
        { UpdateNotificationPreferencesRequestDto(storyInteractions = it) }
    ),
    MATCHES(
        Icons.Outlined.VolunteerActivism, R.string.people_notify_matches,
        { it.matches }, { p, on -> p.copy(matches = on) }, { UpdateNotificationPreferencesRequestDto(matches = it) }
    ),
    EVENTS(
        Icons.Outlined.Event, R.string.people_notify_events,
        { it.events }, { p, on -> p.copy(events = on) }, { UpdateNotificationPreferencesRequestDto(events = it) }
    )
}

fun isoInstant(millis: Long): String =
    SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.ROOT).apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(millis))

class NotificationPreferencesViewModel(
    private val repository: SafetyRepository,
    private val now: () -> Long = System::currentTimeMillis
) : PeopleViewModel() {
    var state by mutableStateOf<UiState<NotificationPreferencesDto>>(UiState.Loading)
        private set
    private val toggles = OptimisticToggles<String>(viewModelScope)

    init {
        load()
    }

    fun load() {
        state = UiState.Loading
        viewModelScope.launch {
            state = when (val result = repository.notificationPreferences()) {
                is ApiResult.Success -> UiState.Content(result.data)
                is ApiResult.Failure -> UiState.Error(result.error)
            }
        }
    }

    /** Sends only the changed field, so two quick changes never undo each other. */
    fun set(topic: NotificationTopic, on: Boolean) {
        toggles.toggle(
            key = topic.name, current = !on, optimistic = on,
            apply = { value -> update { topic.with(it, value) } },
            request = { repository.updateNotificationPreferences(topic.change(on)) },
            onError = ::showError
        )
    }

    fun isPaused(preferences: NotificationPreferencesDto): Boolean =
        (preferences.pausedUntil?.let(RelativeTimeFormatter::parseIsoMillis) ?: 0L) > now()

    fun pauseFor(hours: Int) = setPausedUntil(isoInstant(now() + hours * HOUR_MS))

    /** The server ignores an empty date, so resuming sends one that has already passed. */
    fun resume() = setPausedUntil(isoInstant(now() - 60_000L))

    private fun setPausedUntil(until: String) {
        val before = state.dataOrNull() ?: return
        toggles.toggle(
            key = "pause", current = before.pausedUntil, optimistic = until,
            apply = { value -> update { it.copy(pausedUntil = value) } },
            request = { repository.updateNotificationPreferences(UpdateNotificationPreferencesRequestDto(pausedUntil = until)) },
            onError = ::showError
        )
    }

    private fun update(transform: (NotificationPreferencesDto) -> NotificationPreferencesDto) {
        state.dataOrNull()?.let { state = UiState.Content(transform(it)) }
    }

    private companion object {
        const val HOUR_MS = 3_600_000L
    }
}

@Composable
fun NotificationPreferencesScreen(container: AppContainer, onBack: () -> Unit) {
    val context = LocalContext.current
    val colors = ZolieTheme.colors
    val viewModel = viewModel { NotificationPreferencesViewModel(container.safetyRepository()) }
    MessageEffect(viewModel)
    var choosePause by rememberSaveable { mutableStateOf(false) }

    PeopleScaffold(
        title = stringResource(R.string.settings_notifications),
        onBack = onBack,
        containerColor = if (colors.isDark) colors.surfaceBackground else colors.surfaceContainerTint
    ) {
        ZolieStateContent(viewModel.state, onRetry = viewModel::load, loading = { UserRowsSkeleton() }) { preferences ->
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(horizontal = ZolieSpacing.lg).padding(bottom = ZolieSpacing.xxxl)
            ) {
                val paused = viewModel.isPaused(preferences)
                SettingsSectionHeader(stringResource(R.string.bubbles_section))
                SettingsCardGroup {
                    val people = LocalPeopleHost.current
                    SettingsNavRow(
                        icon = ZolieIcons.Chat,
                        title = stringResource(R.string.bubbles_title),
                        subtitle = stringResource(R.string.bubbles_row_body),
                        onClick = { people.openSetting(PeopleRoutes.CHAT_BUBBLES) }
                    )
                }
                SettingsSectionHeader(stringResource(R.string.people_notify_pause_section))
                SettingsCardGroup {
                    SettingsNavRow(
                        icon = if (paused) Icons.Outlined.NotificationsOff else Icons.Outlined.Snooze,
                        title = stringResource(if (paused) R.string.people_notify_resume else R.string.people_notify_pause),
                        subtitle = if (paused) {
                            stringResource(R.string.people_notify_paused_until, formatDateTime(preferences.pausedUntil))
                        } else {
                            null
                        },
                        onClick = { if (paused) viewModel.resume() else choosePause = true }
                    )
                }
                SettingsSectionHeader(stringResource(R.string.people_notify_about))
                SettingsCardGroup {
                    NotificationTopic.entries.forEachIndexed { index, topic ->
                        if (index > 0) SettingsDivider()
                        SettingsToggleRow(
                            icon = topic.icon,
                            title = stringResource(topic.title),
                            checked = topic.isOn(preferences),
                            onCheckedChange = { viewModel.set(topic, it) }
                        )
                    }
                }
                SettingsSectionHeader(stringResource(R.string.people_notify_phone_section))
                SettingsCardGroup {
                    SettingsNavRow(
                        icon = Icons.Outlined.PhoneAndroid,
                        title = stringResource(R.string.people_notify_phone),
                        subtitle = stringResource(R.string.people_notify_phone_sub),
                        onClick = { openNotificationSettings(context) }
                    )
                }
            }
        }
    }
    if (choosePause) {
        PeopleSheet(onDismiss = { choosePause = false }, title = stringResource(R.string.people_notify_pause)) {
            listOf(1 to R.string.people_pause_1h, 8 to R.string.people_pause_8h, 24 to R.string.people_pause_24h).forEach { (hours, label) ->
                SheetAction(Icons.Outlined.Snooze, stringResource(label)) {
                    choosePause = false
                    viewModel.pauseFor(hours)
                }
            }
        }
    }
}
