package com.zolie.app.feature.people

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.PersonOff
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ChatIcon
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieEmptyState
import com.zolie.app.core.designsystem.components.ZolieSwitch
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.network.ApiErrorCode
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.MuteStateDto
import com.zolie.app.core.network.dto.ProfileDto
import com.zolie.app.core.network.dto.ReportReasonValues
import com.zolie.app.core.network.dto.ReportTargetTypeValues
import com.zolie.app.core.network.resolveMessage
import com.zolie.app.core.ui.EmptySpec
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.ZoliePullRefresh
import com.zolie.app.core.ui.ZolieStateContent
import com.zolie.app.core.ui.callingName
import com.zolie.app.core.ui.dataOrNull
import kotlinx.coroutines.launch

internal enum class ProfileTab { POSTS, CLIPS }

private enum class ProfileDialog { MENU, MUTE, RESTRICT, BLOCK, REPORT }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UserProfileScreen(
    username: String,
    container: AppContainer,
    onEditProfile: () -> Unit,
    onBack: () -> Unit
) {
    val host = LocalPeopleHost.current
    val viewModel = viewModel {
        UserProfileViewModel(
            username, container.peopleRepository(), container.profileContentRepository(), host.follows, container.realtime.events
        )
    }
    MessageEffect(viewModel)
    PagerErrorEffect(viewModel.posts)
    PagerErrorEffect(viewModel.clips)

    var dialog by rememberSaveable { mutableStateOf<ProfileDialog?>(null) }
    val profile = viewModel.state.dataOrNull()

    if (profile != null) {
        ProfileContent(profile, viewModel, onEditProfile, onBack = onBack, onMenu = { dialog = ProfileDialog.MENU })
    } else PeopleScaffold(
        title = username,
        onBack = onBack,
        actions = {
            if (profile != null && !profile.isMe) {
                IconButton(onClick = { dialog = ProfileDialog.MENU }) {
                    Icon(
                        ZolieIcons.MoreHoriz,
                        contentDescription = stringResource(R.string.people_more_options),
                        tint = ZolieTheme.colors.iconDefault
                    )
                }
            }
        }
    ) {
        val state = viewModel.state
        if (state is UiState.Error && (state.error as? AppError.Api)?.let { it.status == 404 || it.code == ApiErrorCode.NOT_FOUND } == true) {
            ZolieEmptyState(
                icon = Icons.Outlined.PersonOff,
                title = stringResource(R.string.people_unavailable_title),
                subtitle = stringResource(R.string.people_unavailable_body)
            )
        } else {
            ZolieStateContent(state = state, onRetry = viewModel::load, loading = { ProfileSkeleton() }) { }
        }
    }

    if (profile != null) ProfileDialogs(profile, dialog, viewModel, container, onChange = { dialog = it })
}

@Composable
private fun ProfileContent(
    profile: ProfileDto,
    viewModel: UserProfileViewModel,
    onEditProfile: () -> Unit,
    onBack: () -> Unit,
    onMenu: () -> Unit
) {
    val host = LocalPeopleHost.current
    val context = LocalContext.current
    var pull by remember { mutableFloatStateOf(0f) }
    var tab by rememberSaveable { mutableStateOf(ProfileTab.POSTS) }
    val followStatus = host.follows.status(profile.id, profile.followStatus)
    LaunchedEffect(followStatus) { viewModel.onFollowStatus(followStatus) }

    val visible = profile.canView && !profile.isBlockedByMe
    val pager = if (tab == ProfileTab.POSTS) viewModel.posts else viewModel.clips
    val gridState = rememberLazyGridState()
    LoadMoreEffect(gridState, pager)
    val emptyPosts = emptySpec(ZolieIcons.GridOn, R.string.people_no_posts_title, R.string.people_no_posts_body)
    val emptyClips = emptySpec(ZolieIcons.VideoLibrary, R.string.people_no_clips_title, R.string.people_no_clips_body)

    val tabs = listOf(ProfileTab.POSTS to stringResource(R.string.profile_posts), ProfileTab.CLIPS to stringResource(R.string.tab_clips))
    val shareText = stringResource(R.string.profile_share_text, profile.username)
    Box(Modifier.fillMaxSize().background(ZolieTheme.colors.surfaceBackground)) {
    ZoliePullRefresh(isRefreshing = viewModel.isRefreshing, onRefresh = viewModel::load, onPullOffset = { pull = it }) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        state = gridState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = ZolieSpacing.xxl),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        fullWidthItem("header") {
            ProfileHero(
                data = profile.toHeader(followStatus),
                pullPx = pull,
                onFollowers = if (visible) ({ host.openFollows(profile.id, profile.username, false) }) else null,
                onFollowing = if (visible) ({ host.openFollows(profile.id, profile.username, true) }) else null,
                highlights = { if (visible) host.highlightsContent?.invoke(profile.id, profile.isMe) }
            ) {
                if (profile.isMe) {
                    ZolieButton(
                        text = stringResource(R.string.profile_edit), onClick = onEditProfile,
                        style = ZolieButtonStyle.Tonal, size = ZolieButtonSize.Small
                    )
                } else if (!profile.isBlockedByMe) {
                    FollowButton(profile.toSummary(), followsMe = profile.followsMe, isPrivate = profile.isPrivate)
                    host.openChatAction?.let { openChat ->
                        ZolieButton(
                            text = stringResource(R.string.people_message),
                            leadingIcon = { ChatIcon(unread = false, contentDescription = null, modifier = Modifier.size(18.dp)) },
                            onClick = { host.ifSignedIn { openChat(profile) } },
                            style = ZolieButtonStyle.Tonal, size = ZolieButtonSize.Small
                        )
                    }
                }
            }
        }
        when {
            profile.isBlockedByMe -> fullWidthItem("blocked") {
                InlineEmpty(
                    EmptySpec(
                        icon = ZolieIcons.Block,
                        title = stringResource(R.string.people_you_blocked, callingName(profile.displayName)),
                        subtitle = stringResource(R.string.people_you_blocked_body),
                        actionLabel = stringResource(R.string.people_unblock),
                        onAction = { viewModel.setBlocked(false) }
                    )
                )
            }
            !profile.canView -> fullWidthItem("private") {
                InlineEmpty(emptySpec(ZolieIcons.Lock, R.string.people_private_title, R.string.people_private_body))
            }
            else -> {
                fullWidthItem("tabs") { ProfileTabs(tabs, tab, { tab = it }) }
                if (tab == ProfileTab.POSTS) {
                    mediaGrid(viewModel.posts, tall = false, empty = emptyPosts, toTile = { it.toTile() }, isHidden = host::isDeleted)
                } else {
                    mediaGrid(viewModel.clips, tall = true, empty = emptyClips, toTile = { it.toTile() }, isHidden = host::isDeleted)
                }
            }
        }
    }
    }
    val progress by rememberHeroProgress(gridState)
    val pinned by rememberTabsPinned(gridState, "tabs")
    Column(Modifier.fillMaxWidth()) {
        ProfileTopBar(
            progress = progress,
            title = profile.displayName,
            avatarUrl = profile.avatarUrl,
            onBack = onBack,
            actions = {
                ProfileBarButton(ZolieIcons.Share, stringResource(R.string.profile_share), progress) { context.shareText(shareText) }
                if (!profile.isMe) ProfileBarButton(ZolieIcons.MoreHoriz, stringResource(R.string.people_more_options), progress, onMenu)
            }
        )
        if (pinned && visible) ProfileTabs(tabs, tab, { tab = it })
    }
    }
}

@Composable
fun emptySpec(
    icon: ImageVector,
    title: Int,
    body: Int
) = EmptySpec(icon, stringResource(title), stringResource(body))

@Composable
private fun ProfileDialogs(
    profile: ProfileDto,
    dialog: ProfileDialog?,
    viewModel: UserProfileViewModel,
    container: AppContainer,
    onChange: (ProfileDialog?) -> Unit
) {
    val host = LocalPeopleHost.current
    val context = LocalContext.current
    val resources = LocalResources.current
    val name = callingName(profile.displayName)
    val muted = profile.isMutedByMe == true
    val restricted = profile.isRestrictedByMe == true
    val close = { onChange(null) }
    fun next(target: ProfileDialog) {
        if (host.isGuest) {
            close()
            host.requireAuth()
        } else {
            onChange(target)
        }
    }

    when (dialog) {
        null -> Unit
        ProfileDialog.MENU -> PeopleSheet(onDismiss = close) {
            SheetAction(ZolieIcons.Share, stringResource(R.string.profile_share)) {
                close()
                context.shareText(resources.getString(R.string.profile_share_text, profile.username))
            }
            if (!profile.isBlockedByMe) {
                SheetAction(
                    Icons.Outlined.StarBorder,
                    stringResource(if (profile.isCloseFriend) R.string.people_close_remove else R.string.people_close_add)
                ) {
                    close()
                    host.ifSignedIn { viewModel.toggleCloseFriend() }
                }
                SheetAction(
                    Icons.AutoMirrored.Outlined.VolumeOff,
                    stringResource(if (muted) R.string.people_mute_edit else R.string.people_mute)
                ) { next(ProfileDialog.MUTE) }
                SheetAction(
                    Icons.Outlined.Shield,
                    stringResource(if (restricted) R.string.people_unrestrict else R.string.people_restrict)
                ) { next(ProfileDialog.RESTRICT) }
            }
            SheetAction(
                ZolieIcons.Block,
                stringResource(if (profile.isBlockedByMe) R.string.people_unblock else R.string.people_block),
                destructive = !profile.isBlockedByMe
            ) {
                if (profile.isBlockedByMe) {
                    close()
                    viewModel.setBlocked(false)
                } else {
                    next(ProfileDialog.BLOCK)
                }
            }
            SheetAction(Icons.Outlined.Flag, stringResource(R.string.people_report), destructive = true) {
                next(ProfileDialog.REPORT)
            }
        }
        ProfileDialog.MUTE -> MuteSheet(name, profile.mute.takeIf { muted }, onSave = viewModel::setMute, onDismiss = close)
        ProfileDialog.RESTRICT -> ConfirmDialog(
            title = stringResource(if (restricted) R.string.people_unrestrict_title else R.string.people_restrict_title, name),
            body = if (restricted) {
                stringResource(R.string.people_unrestrict_body, name)
            } else {
                stringResource(R.string.people_restrict_body, name)
            },
            confirmLabel = stringResource(if (restricted) R.string.people_unrestrict else R.string.people_restrict),
            onConfirm = viewModel::toggleRestricted,
            onDismiss = close,
            destructive = false
        )
        ProfileDialog.BLOCK -> ConfirmDialog(
            title = stringResource(R.string.people_block_title, name),
            body = stringResource(R.string.people_block_body),
            confirmLabel = stringResource(R.string.people_block),
            onConfirm = { viewModel.setBlocked(true) },
            onDismiss = close
        )
        ProfileDialog.REPORT -> ReportSheet(
            targetType = ReportTargetTypeValues.USER,
            targetId = profile.id,
            repository = remember { container.peopleRepository() },
            onDismiss = close
        )
    }
}

@Composable
private fun MuteSheet(name: String, current: MuteStateDto?, onSave: (MuteStateDto) -> Unit, onDismiss: () -> Unit) {
    val colors = ZolieTheme.colors
    var posts by rememberSaveable { mutableStateOf(current?.posts ?: true) }
    var stories by rememberSaveable { mutableStateOf(current?.stories ?: true) }
    var notes by rememberSaveable { mutableStateOf(current?.notes ?: true) }
    PeopleSheet(onDismiss = onDismiss, title = stringResource(R.string.people_mute_title, name)) {
        Column(Modifier.padding(horizontal = ZolieSpacing.xl)) {
            Text(
                stringResource(R.string.people_mute_body, name),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
            Spacer(Modifier.height(ZolieSpacing.sm))
            MuteRow(stringResource(R.string.people_mute_posts), posts) { posts = it }
            MuteRow(stringResource(R.string.people_mute_stories), stories) { stories = it }
            MuteRow(stringResource(R.string.people_mute_notes), notes) { notes = it }
            Spacer(Modifier.height(ZolieSpacing.md))
            ZolieButton(
                text = stringResource(if (posts || stories || notes) R.string.action_save else R.string.people_unmute),
                onClick = {
                    onDismiss()
                    onSave(MuteStateDto(posts, stories, notes))
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun MuteRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.titleSmall, color = ZolieTheme.colors.textPrimary, modifier = Modifier.weight(1f))
        ZolieSwitch(checked = checked, onCheckedChange = null)
    }
}

private val REPORT_REASONS = listOf(
    ReportReasonValues.SPAM to R.string.people_reason_spam,
    ReportReasonValues.HARASSMENT to R.string.people_reason_harassment,
    ReportReasonValues.NUDITY to R.string.people_reason_nudity,
    ReportReasonValues.VIOLENCE to R.string.people_reason_violence,
    ReportReasonValues.HATE to R.string.people_reason_hate,
    ReportReasonValues.UNDERAGE to R.string.people_reason_underage,
    ReportReasonValues.SCAM to R.string.people_reason_scam,
    ReportReasonValues.FAKE_PROFILE to R.string.people_reason_fake,
    ReportReasonValues.FALSE_INFO to R.string.people_reason_false_info,
    ReportReasonValues.ILLEGAL_GOODS to R.string.people_reason_illegal,
    ReportReasonValues.OTHER to R.string.people_reason_other
)

/** Reports a person, a clip or a comment. Errors stay in the sheet so nothing typed is lost. */
@Composable
fun ReportSheet(targetType: String, targetId: String, repository: PeopleRepository, onDismiss: () -> Unit) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val resources = LocalResources.current
    val host = LocalPeopleHost.current
    val scope = rememberCoroutineScope()
    var reason by rememberSaveable { mutableStateOf<String?>(null) }
    var details by rememberSaveable { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<AppError?>(null) }

    PeopleSheet(onDismiss = onDismiss, title = stringResource(R.string.people_report_title)) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = ZolieSpacing.xl)
        ) {
            REPORT_REASONS.forEach { (value, label) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .selectable(selected = reason == value, role = Role.RadioButton) { reason = value },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = reason == value, onClick = null)
                    Text(
                        stringResource(label),
                        style = MaterialTheme.typography.bodyLarge,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(start = ZolieSpacing.md)
                    )
                }
            }
            Spacer(Modifier.height(ZolieSpacing.sm))
            ZolieTextField(
                value = details,
                onValueChange = { details = it.take(500) },
                placeholder = stringResource(R.string.people_report_details),
                singleLine = false,
                errorText = error?.resolveMessage(context)
            )
            Spacer(Modifier.height(ZolieSpacing.md))
            ZolieButton(
                text = stringResource(R.string.people_report_send),
                enabled = reason != null,
                loading = sending,
                onClick = {
                    val chosen = reason ?: return@ZolieButton
                    scope.launch {
                        sending = true
                        error = null
                        when (val result = repository.report(targetType, targetId, chosen, details)) {
                            is ApiResult.Success -> {
                                host.showMessage(resources.getString(R.string.people_report_sent))
                                onDismiss()
                            }
                            is ApiResult.Failure -> error = result.error
                        }
                        sending = false
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
