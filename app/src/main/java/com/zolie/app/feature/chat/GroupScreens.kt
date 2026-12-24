package com.zolie.app.feature.chat

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ExitToApp
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Mail
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.PersonRemove
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.components.ZolieTopBar
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.navigation.ZolieRoute
import com.zolie.app.core.network.dto.GroupMemberDto
import com.zolie.app.core.network.dto.GroupRoleValues
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.core.network.resolveMessage
import com.zolie.app.core.ui.EmptySpec
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.ZolieStateContent

@Composable
internal fun PeoplePickerScreen(
    viewModel: PeoplePickerViewModel,
    addMode: Boolean,
    onBack: () -> Unit,
    onOpenConversation: (String) -> Unit,
    onAddPeople: (List<String>) -> Unit,
    onShowMessage: (String) -> Unit,
    adding: Boolean = false,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    LaunchedEffect(viewModel.notice) {
        viewModel.notice?.let {
            onShowMessage(it.resolveMessage(context))
            viewModel.consumeNotice()
        }
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceBackground)
            .statusBarsPadding()
            .imePadding()
    ) {
        ZolieTopBar(
            title = stringResource(if (addMode) R.string.chat_group_add_title else R.string.chat_new_title),
            onBack = onBack
        )
        ZolieTextField(
            value = viewModel.query,
            onValueChange = viewModel::onQueryChange,
            placeholder = stringResource(R.string.chat_new_search_hint),
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = colors.iconInactive) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ZolieSpacing.lg)
        )
        if (viewModel.selected.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm),
                horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
            ) {
                items(viewModel.selected, key = { it.id }) { user ->
                    Surface(shape = CircleShape, color = colors.brandPrimaryContainer, onClick = { viewModel.toggle(user) }) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 4.dp, end = ZolieSpacing.sm, top = 4.dp, bottom = 4.dp)) {
                            UserAvatarCircle(avatarUrl = user.avatarUrl, displayName = user.displayName, size = 24.dp)
                            Spacer(Modifier.width(6.dp))
                            Text(user.displayName, style = MaterialTheme.typography.labelLarge, color = colors.brandOnPrimaryContainer, maxLines = 1)
                            Spacer(Modifier.width(4.dp))
                            Icon(
                                Icons.Outlined.Close,
                                contentDescription = stringResource(R.string.chat_new_remove, user.displayName),
                                tint = colors.brandOnPrimaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
        if (!addMode && viewModel.selected.size > 1) {
            ZolieTextField(
                value = viewModel.groupName,
                onValueChange = viewModel::onGroupNameChange,
                placeholder = stringResource(R.string.chat_new_group_name_hint),
                errorText = if (viewModel.nameMissing) stringResource(R.string.chat_new_group_name_required) else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = ZolieSpacing.lg)
            )
        }

        val searching = viewModel.results
        val state = searching ?: viewModel.suggestions
        Box(Modifier.weight(1f)) {
            ZolieStateContent(
                state = state,
                onRetry = { if (searching != null) viewModel.retrySearch() else viewModel.loadSuggestions() },
                empty = EmptySpec(
                    icon = Icons.Outlined.PersonOutline,
                    title = stringResource(R.string.chat_new_empty_title),
                    subtitle = stringResource(R.string.chat_new_empty_body)
                ),
                loading = { Column { repeat(6) { ConversationSkeleton() } } }
            ) { people ->
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = ZolieSpacing.xxl)) {
                    item(key = "header") {
                        SectionHeader(stringResource(if (searching != null) R.string.chat_new_results else R.string.chat_new_suggested))
                    }
                    items(people, key = { it.id }) { user ->
                        PersonRow(user = user, checked = viewModel.isSelected(user), onClick = { viewModel.toggle(user) })
                    }
                }
            }
        }
        if (viewModel.selected.isNotEmpty()) {
            ZolieButton(
                text = when {
                    addMode -> stringResource(R.string.chat_group_add_confirm)
                    viewModel.selected.size > 1 -> stringResource(R.string.chat_new_create_group)
                    else -> stringResource(R.string.chat_new_chat)
                },
                onClick = {
                    if (addMode) onAddPeople(viewModel.selected.map { it.id }) else viewModel.start(onOpenConversation)
                },
                loading = viewModel.submitting || adding,
                enabled = !viewModel.submitting && !adding,
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(ZolieSpacing.lg)
            )
        }
    }
}

@Composable
private fun PersonRow(user: UserSummaryDto, checked: Boolean, onClick: () -> Unit) {
    val colors = ZolieTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm)
    ) {
        UserAvatarCircle(avatarUrl = user.avatarUrl, displayName = user.displayName, size = 48.dp)
        Spacer(Modifier.width(ZolieSpacing.md))
        Column(Modifier.weight(1f)) {
            Text(user.displayName, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("@${user.username}", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 1)
        }
        Checkbox(checked = checked, onCheckedChange = null)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GroupInfoScreen(
    viewModel: GroupInfoViewModel,
    myId: String?,
    onBack: () -> Unit,
    onLeft: () -> Unit,
    onAddPeople: () -> Unit,
    onMessageUser: (String) -> Unit,
    onOpenRoute: (ZolieRoute) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val resources = LocalResources.current
    var renaming by rememberSaveable { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    var memberActions by remember { mutableStateOf<GroupMemberDto?>(null) }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.setPhoto(uri.toString())
    }

    LaunchedEffect(viewModel.notice) {
        viewModel.notice?.let {
            onShowMessage(it.resolveMessage(context))
            viewModel.consumeNotice()
        }
    }
    LaunchedEffect(viewModel.updated) {
        if (viewModel.updated) {
            onShowMessage(resources.getString(R.string.chat_group_updated))
            viewModel.consumeUpdated()
        }
    }
    LaunchedEffect(viewModel.left) {
        if (viewModel.left) onLeft()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceBackground)
            .statusBarsPadding()
    ) {
        ZolieTopBar(title = stringResource(R.string.chat_group_title), onBack = onBack)
        ZolieStateContent(
            state = viewModel.conversation,
            onRetry = viewModel::load,
            loading = { Column { repeat(5) { ConversationSkeleton() } } },
            modifier = Modifier.weight(1f)
        ) { conversation ->
            val admin = viewModel.isAdmin
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = ZolieSpacing.xxxl)) {
                item(key = "head") {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(ZolieSpacing.lg)
                    ) {
                        val title = ChatFormat.title(context, conversation)
                        UserAvatarCircle(avatarUrl = conversation.avatarUrl, displayName = title, size = 96.dp)
                        Spacer(Modifier.height(ZolieSpacing.md))
                        Text(title, style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                        Text(
                            context.resources.getQuantityString(R.plurals.chat_group_members, conversation.memberCount.toInt(), conversation.memberCount.toInt()),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textSecondary
                        )
                    }
                }
                if (admin) {
                    item(key = "photo") {
                        SheetAction(Icons.Outlined.PhotoCamera, stringResource(R.string.chat_group_change_photo)) {
                            pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }
                    }
                    item(key = "rename") { SheetAction(Icons.Outlined.Edit, stringResource(R.string.chat_group_rename)) { renaming = true } }
                    item(key = "add") { SheetAction(Icons.Outlined.PersonAdd, stringResource(R.string.chat_group_add_people), onClick = onAddPeople) }
                }
                item(key = "bubble") { com.zolie.app.feature.bubbles.BubbleChatToggle(conversation.id) }
                item(key = "divider") { HorizontalDivider(color = colors.borderSubtle, modifier = Modifier.padding(vertical = ZolieSpacing.sm)) }
                item(key = "members-header") { SectionHeader(stringResource(R.string.chat_group_members_header)) }
                when (val members = viewModel.members) {
                    UiState.Loading -> items(4, key = { "m-skeleton$it" }) { ConversationSkeleton() }
                    is UiState.Error, UiState.Empty -> item(key = "members-error") {
                        Box(Modifier.fillMaxWidth().height(220.dp)) {
                            ZolieStateContent(state = members, onRetry = viewModel::load, loading = {}) {}
                        }
                    }
                    is UiState.Content -> items(members.data, key = { it.user.id }) { member ->
                        MemberRow(
                            member = member,
                            isMe = member.user.id == myId,
                            onClick = { if (member.user.id != myId) memberActions = member }
                        )
                    }
                }
                item(key = "leave") {
                    HorizontalDivider(color = colors.borderSubtle, modifier = Modifier.padding(vertical = ZolieSpacing.sm))
                    SheetAction(Icons.AutoMirrored.Outlined.ExitToApp, stringResource(R.string.chat_group_leave), destructive = true) { confirmLeave = true }
                }
            }
        }
    }

    if (renaming) {
        val current = (viewModel.conversation as? UiState.Content)?.data?.title.orEmpty()
        var text by rememberSaveable { mutableStateOf(current) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text(stringResource(R.string.chat_group_rename)) },
            text = {
                ZolieTextField(
                    value = text,
                    onValueChange = { text = it.take(PeoplePickerViewModel.GROUP_NAME_MAX) },
                    placeholder = stringResource(R.string.chat_new_group_name_hint)
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.rename(text) { renaming = false } }, enabled = text.isNotBlank() && !viewModel.busy) {
                    Text(stringResource(R.string.chat_action_save))
                }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text(stringResource(R.string.chat_action_cancel)) } }
        )
    }

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text(stringResource(R.string.chat_group_leave_title)) },
            text = { Text(stringResource(R.string.chat_group_leave_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmLeave = false
                    viewModel.leave()
                }) { Text(stringResource(R.string.chat_group_leave), color = colors.statusError) }
            },
            dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text(stringResource(R.string.chat_action_cancel)) } }
        )
    }

    memberActions?.let { member ->
        val admin = viewModel.isAdmin
        ModalBottomSheet(onDismissRequest = { memberActions = null }, containerColor = colors.surfaceDefault) {
            Column(Modifier.navigationBarsPadding().padding(bottom = ZolieSpacing.lg)) {
                Text(
                    member.user.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(horizontal = ZolieSpacing.xl, vertical = ZolieSpacing.sm)
                )
                SheetAction(Icons.Outlined.Mail, stringResource(R.string.chat_group_message_member)) {
                    memberActions = null
                    onMessageUser(member.user.id)
                }
                SheetAction(Icons.Outlined.PersonOutline, stringResource(R.string.chat_group_view_profile)) {
                    memberActions = null
                    onOpenRoute(ZolieRoute.Profile(userId = member.user.id, username = member.user.username))
                }
                if (admin) {
                    val isAdmin = member.role == GroupRoleValues.ADMIN
                    SheetAction(Icons.Outlined.AdminPanelSettings, stringResource(if (isAdmin) R.string.chat_group_remove_admin else R.string.chat_group_make_admin)) {
                        memberActions = null
                        viewModel.setRole(member, !isAdmin)
                    }
                    SheetAction(Icons.Outlined.PersonRemove, stringResource(R.string.chat_group_remove_member), destructive = true) {
                        memberActions = null
                        viewModel.remove(member)
                    }
                }
            }
        }
    }
}

@Composable
private fun MemberRow(member: GroupMemberDto, isMe: Boolean, onClick: () -> Unit) {
    val colors = ZolieTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !isMe, onClick = onClick)
            .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm)
    ) {
        UserAvatarCircle(avatarUrl = member.user.avatarUrl, displayName = member.user.displayName, size = 48.dp)
        Spacer(Modifier.width(ZolieSpacing.md))
        Column(Modifier.weight(1f)) {
            Text(
                if (isMe) stringResource(R.string.chat_group_you) else member.user.displayName,
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text("@${member.user.username}", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 1)
        }
        val badge = when {
            member.role == GroupRoleValues.ADMIN -> stringResource(R.string.chat_group_admin)
            member.isRequest -> stringResource(R.string.chat_group_pending)
            else -> null
        }
        if (badge != null) {
            Text(badge, style = MaterialTheme.typography.labelMedium, color = colors.brandPrimary)
        }
    }
}
