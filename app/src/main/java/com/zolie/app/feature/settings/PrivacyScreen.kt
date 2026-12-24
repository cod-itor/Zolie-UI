package com.zolie.app.feature.settings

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.FilterAlt
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.PersonOff
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.res.stringResource
import com.zolie.app.R
import com.zolie.app.core.auth.SessionManager
import com.zolie.app.core.designsystem.components.ZolieModalBottomSheet
import com.zolie.app.core.designsystem.components.ZolieTopBar
import com.zolie.app.core.designsystem.components.rememberZolieBar
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.dto.SettingsDto
import com.zolie.app.core.network.dto.UpdateSettingsRequestDto
import com.zolie.app.core.network.resolveMessage
import com.zolie.app.feature.people.LocalPeopleHost
import com.zolie.app.feature.people.PeopleRoutes
import com.zolie.app.feature.profile.ProfileRepository
import kotlinx.coroutines.launch

private enum class AudienceField {
    MESSAGE,
    MENTION,
    STORY_REPLIES
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrivacyScreen(
    me: MeDto,
    profileRepository: ProfileRepository,
    sessionManager: SessionManager,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val people = LocalPeopleHost.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var settings by remember(me.settings) { mutableStateOf(me.settings) }
    var isUpdating by rememberSaveable { mutableStateOf(false) }
    var activePicker by rememberSaveable { mutableStateOf<AudienceField?>(null) }

    fun applyPatch(optimistic: SettingsDto, patch: UpdateSettingsRequestDto) {
        if (isUpdating) return
        val previous = settings
        settings = optimistic
        scope.launch {
            isUpdating = true
            when (val result = profileRepository.updateSettings(patch)) {
                is ApiResult.Success -> {
                    settings = result.data
                    sessionManager.updateCachedMe(me.copy(settings = result.data))
                }
                is ApiResult.Failure -> {
                    settings = previous
                    onShowMessage(result.error.resolveMessage(context))
                }
            }
            isUpdating = false
        }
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
            title = stringResource(R.string.privacy_title),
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
            // Profile Privacy
            SettingsSectionHeader(stringResource(R.string.privacy_section_profile))
            SettingsCardGroup {
                SettingsToggleRow(
                    icon = ZolieIcons.Lock,
                    title = stringResource(R.string.edit_profile_private),
                    subtitle = stringResource(R.string.edit_profile_private_sub),
                    checked = settings.isPrivate,
                    enabled = !isUpdating,
                    onCheckedChange = { next ->
                        applyPatch(settings.copy(isPrivate = next), UpdateSettingsRequestDto(isPrivate = next))
                    }
                )
                SettingsDivider()
                SettingsToggleRow(
                    icon = Icons.Outlined.Visibility,
                    title = stringResource(R.string.privacy_online),
                    subtitle = stringResource(R.string.privacy_online_sub),
                    checked = settings.showOnlineStatus,
                    enabled = !isUpdating,
                    onCheckedChange = { next ->
                        applyPatch(settings.copy(showOnlineStatus = next), UpdateSettingsRequestDto(showOnlineStatus = next))
                    }
                )
                SettingsDivider()
                SettingsToggleRow(
                    icon = Icons.Outlined.DoneAll,
                    title = stringResource(R.string.privacy_read_receipts),
                    checked = settings.readReceipts,
                    enabled = !isUpdating,
                    onCheckedChange = { next ->
                        applyPatch(settings.copy(readReceipts = next), UpdateSettingsRequestDto(readReceipts = next))
                    }
                )
            }

            // Interactions
            SettingsSectionHeader(stringResource(R.string.privacy_section_interactions))
            SettingsCardGroup {
                SettingsNavRow(
                    icon = Icons.Outlined.MailOutline,
                    title = stringResource(R.string.privacy_who_message),
                    valueText = audienceLabel(settings.whoCanMessage),
                    onClick = { activePicker = AudienceField.MESSAGE }
                )
                SettingsDivider()
                SettingsNavRow(
                    icon = Icons.Outlined.AlternateEmail,
                    title = stringResource(R.string.privacy_who_mention),
                    valueText = audienceLabel(settings.whoCanMention),
                    onClick = { activePicker = AudienceField.MENTION }
                )
                SettingsDivider()
                SettingsNavRow(
                    icon = ZolieIcons.ChatBubble,
                    title = stringResource(R.string.privacy_story_replies),
                    valueText = audienceLabel(settings.storyRepliesFrom),
                    onClick = { activePicker = AudienceField.STORY_REPLIES }
                )
            }

            // People and words
            SettingsSectionHeader(stringResource(R.string.people_safety_section))
            SettingsCardGroup {
                SettingsNavRow(
                    icon = Icons.AutoMirrored.Outlined.VolumeOff,
                    title = stringResource(R.string.people_muted_title),
                    onClick = { people.openSetting(PeopleRoutes.MUTED) }
                )
                SettingsDivider()
                SettingsNavRow(
                    icon = Icons.Outlined.PersonOff,
                    title = stringResource(R.string.people_restricted_title),
                    onClick = { people.openSetting(PeopleRoutes.RESTRICTED) }
                )
                SettingsDivider()
                SettingsNavRow(
                    icon = Icons.Outlined.FilterAlt,
                    title = stringResource(R.string.people_hidden_words),
                    subtitle = stringResource(R.string.people_hidden_words_sub),
                    onClick = { people.openSetting(PeopleRoutes.HIDDEN_WORDS) }
                )
            }

            // Sneh Privacy
            SettingsSectionHeader(stringResource(R.string.settings_section_sneh))
            SettingsCardGroup {
                SettingsToggleRow(
                    icon = ZolieIcons.Favorite,
                    title = stringResource(R.string.privacy_hide_sneh),
                    subtitle = stringResource(R.string.privacy_hide_sneh_sub),
                    checked = settings.hideDatingFromFollowing,
                    enabled = !isUpdating,
                    onCheckedChange = { next ->
                        applyPatch(
                            settings.copy(hideDatingFromFollowing = next),
                            UpdateSettingsRequestDto(hideDatingFromFollowing = next)
                        )
                    }
                )
                SettingsDivider()
                SettingsNavRow(
                    icon = ZolieIcons.LocationOn,
                    title = stringResource(R.string.privacy_approx_location),
                    subtitle = stringResource(R.string.privacy_approx_location_sub),
                    showChevron = false
                )
            }
        }
    }

    val field = activePicker
    if (field != null) {
        val currentValue = when (field) {
            AudienceField.MESSAGE -> settings.whoCanMessage
            AudienceField.MENTION -> settings.whoCanMention
            AudienceField.STORY_REPLIES -> settings.storyRepliesFrom
        }
        val title = when (field) {
            AudienceField.MESSAGE -> stringResource(R.string.privacy_who_message)
            AudienceField.MENTION -> stringResource(R.string.privacy_who_mention)
            AudienceField.STORY_REPLIES -> stringResource(R.string.privacy_story_replies)
        }
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

        ZolieModalBottomSheet(
            onDismissRequest = { activePicker = null },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = ZolieRadius.sheet, topEnd = ZolieRadius.sheet),
            containerColor = colors.surfaceBackground
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = ZolieSpacing.xxl)
                    .padding(bottom = ZolieSpacing.xxl)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = colors.textPrimary
                )
                Spacer(modifier = Modifier.height(ZolieSpacing.lg))

                listOf("everyone", "followers", "nobody").forEach { option ->
                    fun selectOption() {
                        if (isUpdating) return
                        activePicker = null
                        when (field) {
                            AudienceField.MESSAGE -> applyPatch(
                                settings.copy(whoCanMessage = option),
                                UpdateSettingsRequestDto(whoCanMessage = option)
                            )
                            AudienceField.MENTION -> applyPatch(
                                settings.copy(whoCanMention = option),
                                UpdateSettingsRequestDto(whoCanMention = option)
                            )
                            AudienceField.STORY_REPLIES -> applyPatch(
                                settings.copy(storyRepliesFrom = option),
                                UpdateSettingsRequestDto(storyRepliesFrom = option)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(ZolieRadius.md))
                            .clickable(enabled = !isUpdating) { selectOption() }
                            .padding(vertical = ZolieSpacing.md, horizontal = ZolieSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = currentValue.equals(option, ignoreCase = true),
                            enabled = !isUpdating,
                            onClick = ::selectOption
                        )
                        Spacer(modifier = Modifier.width(ZolieSpacing.sm))
                        Text(
                            text = audienceLabel(option),
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun audienceLabel(raw: String): String = when (raw.lowercase()) {
    "everyone" -> stringResource(R.string.audience_everyone)
    "nobody" -> stringResource(R.string.audience_nobody)
    else -> stringResource(R.string.audience_followers)
}