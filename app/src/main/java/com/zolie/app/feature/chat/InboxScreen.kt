package com.zolie.app.feature.chat

import com.zolie.app.core.designsystem.components.ZolieIcons
import com.zolie.app.core.ui.ZoliePullRefresh
import androidx.compose.foundation.LocalIndication
import com.zolie.app.core.ui.pressScale
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.MarkChatRead
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.components.ZolieTopBar
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.dto.ConversationDto
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.dto.MessageDto
import com.zolie.app.core.network.dto.NoteDto
import com.zolie.app.core.network.resolveMessage
import com.zolie.app.core.ui.EmptySpec
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.ZolieStateContent
import kotlinx.coroutines.flow.distinctUntilChanged

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InboxScreen(
    viewModel: InboxViewModel,
    me: MeDto?,
    onBack: () -> Unit,
    onOpenConversation: (String) -> Unit,
    onNewMessage: () -> Unit,
    onMessageUser: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    var noteEditorOpen by rememberSaveable { mutableStateOf(false) }
    var viewingNote by remember { mutableStateOf<NoteDto?>(null) }
    var actionsFor by remember { mutableStateOf<ConversationDto?>(null) }
    var confirmDelete by remember { mutableStateOf<ConversationDto?>(null) }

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
    ) {
        ZolieTopBar(
            title = stringResource(R.string.chat_inbox_title),
            onBack = onBack,
            actions = {
                IconButton(onClick = onNewMessage) {
                    Icon(Icons.Outlined.EditNote, contentDescription = stringResource(R.string.chat_new_message), tint = colors.iconDefault)
                }
            }
        )
        ZolieTextField(
            value = viewModel.query,
            onValueChange = viewModel::onQueryChange,
            placeholder = stringResource(R.string.chat_search_hint),
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null, tint = colors.iconInactive) },
            trailingIcon = if (viewModel.query.isNotEmpty()) {
                {
                    IconButton(onClick = { viewModel.onQueryChange("") }) {
                        Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.chat_search_clear), tint = colors.iconInactive)
                    }
                }
            } else {
                null
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ZolieSpacing.lg)
        )
        Spacer(Modifier.height(ZolieSpacing.sm))

        val search = viewModel.search
        if (search != null) {
            SearchResults(
                state = search,
                myId = me?.id,
                onRetry = viewModel::retrySearch,
                onOpenConversation = onOpenConversation
            )
            return@Column
        }

        FolderTabs(
            selected = viewModel.folder,
            requestCount = viewModel.requestCount,
            onSelect = viewModel::selectFolder
        )

        val listState = rememberLazyListState()
        val nearEnd by remember {
            derivedStateOf {
                val info = listState.layoutInfo
                val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
                info.totalItemsCount > 0 && last >= info.totalItemsCount - 5
            }
        }
        LaunchedEffect(listState) {
            snapshotFlow { nearEnd }.distinctUntilChanged().collect { if (it) viewModel.pager.loadMore() }
        }

        ZoliePullRefresh(
            isRefreshing = viewModel.pager.isRefreshing,
            failed = viewModel.pager.refreshFailed,
            onRefresh = viewModel::refresh,
            modifier = Modifier.fillMaxSize()
        ) {
            val requests = viewModel.folder == InboxFolder.REQUESTS
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = ZolieSpacing.xxxl)
            ) {
                if (!requests) {
                    item(key = "notes") {
                        NotesRow(
                            me = me,
                            notes = viewModel.notes,
                            onEditMine = { noteEditorOpen = true },
                            onOpenNote = { viewingNote = it }
                        )
                    }
                }
                inboxBody(
                    viewModel = viewModel,
                    myId = me?.id,
                    requests = requests,
                    onOpen = { conversation ->
                        viewModel.markOpened(conversation.id)
                        onOpenConversation(conversation.id)
                    },
                    onLongPress = { actionsFor = it },
                    onAccept = { conversation -> viewModel.accept(conversation) { onOpenConversation(it) } },
                    onDecline = { confirmDelete = it },
                    onNewMessage = onNewMessage
                )
            }
        }
    }

    if (noteEditorOpen) {
        NoteEditorDialog(
            current = viewModel.myNote?.text.orEmpty(),
            hasNote = viewModel.myNote != null,
            saving = viewModel.savingNote,
            onSave = { text -> viewModel.saveNote(text) { noteEditorOpen = false } },
            onClear = { viewModel.clearNote { noteEditorOpen = false } },
            onDismiss = { noteEditorOpen = false }
        )
    }

    viewingNote?.let { note ->
        AlertDialog(
            onDismissRequest = { viewingNote = null },
            icon = { UserAvatarCircle(avatarUrl = note.user.avatarUrl, displayName = note.user.displayName, size = 56.dp) },
            title = { Text(note.user.displayName, textAlign = TextAlign.Center) },
            text = {
                Text(
                    note.text,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewingNote = null
                    onMessageUser(note.user.id)
                }) { Text(stringResource(R.string.chat_note_reply)) }
            },
            dismissButton = {
                TextButton(onClick = { viewingNote = null }) { Text(stringResource(R.string.chat_action_close)) }
            }
        )
    }

    actionsFor?.let { conversation ->
        ModalBottomSheet(onDismissRequest = { actionsFor = null }, containerColor = colors.surfaceDefault) {
            Column(modifier = Modifier.navigationBarsPadding().padding(bottom = ZolieSpacing.lg)) {
                Text(
                    ChatFormat.title(context, conversation),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(horizontal = ZolieSpacing.xl, vertical = ZolieSpacing.sm)
                )
                SheetAction(
                    icon = Icons.Outlined.PushPin,
                    label = stringResource(if (conversation.pinned) R.string.chat_action_unpin else R.string.chat_action_pin)
                ) {
                    actionsFor = null
                    viewModel.togglePin(conversation)
                }
                SheetAction(
                    icon = if (conversation.muted) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsOff,
                    label = stringResource(if (conversation.muted) R.string.chat_action_unmute else R.string.chat_action_mute)
                ) {
                    actionsFor = null
                    viewModel.toggleMute(conversation)
                }
                if (conversation.unreadCount > 0) {
                    SheetAction(icon = Icons.Outlined.MarkChatRead, label = stringResource(R.string.chat_action_open)) {
                        actionsFor = null
                        viewModel.markOpened(conversation.id)
                        onOpenConversation(conversation.id)
                    }
                }
                SheetAction(
                    icon = Icons.Outlined.Delete,
                    label = stringResource(R.string.chat_action_delete_chat),
                    destructive = true
                ) {
                    actionsFor = null
                    confirmDelete = conversation
                }
            }
        }
    }

    confirmDelete?.let { conversation ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text(stringResource(if (conversation.isRequest) R.string.chat_request_decline_title else R.string.chat_delete_title)) },
            text = { Text(stringResource(if (conversation.isRequest) R.string.chat_request_decline_body else R.string.chat_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = null
                    if (conversation.isRequest) viewModel.decline(conversation) else viewModel.delete(conversation)
                }) { Text(stringResource(R.string.chat_action_delete), color = colors.statusError) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text(stringResource(R.string.chat_action_cancel)) }
            }
        )
    }
}

private fun LazyListScope.inboxBody(
    viewModel: InboxViewModel,
    myId: String?,
    requests: Boolean,
    onOpen: (ConversationDto) -> Unit,
    onLongPress: (ConversationDto) -> Unit,
    onAccept: (ConversationDto) -> Unit,
    onDecline: (ConversationDto) -> Unit,
    onNewMessage: () -> Unit
) {
    when (val state = viewModel.pager.state) {
        UiState.Loading -> items(8, key = { "skeleton$it" }) { ConversationSkeleton() }
        is UiState.Content, UiState.Empty, is UiState.Error -> {
            if (state !is UiState.Content) {
                item(key = "state") {
                    Box(Modifier.fillMaxWidth().height(420.dp)) {
                        ZolieStateContent(
                            state = state,
                            onRetry = { viewModel.pager.refresh() },
                            empty = if (requests) {
                                EmptySpec(
                                    icon = ZolieIcons.Chat,
                                    title = stringResource(R.string.chat_requests_empty_title),
                                    subtitle = stringResource(R.string.chat_requests_empty_body)
                                )
                            } else {
                                EmptySpec(
                                    icon = ZolieIcons.Chat,
                                    title = stringResource(R.string.chat_inbox_empty_title),
                                    subtitle = stringResource(R.string.chat_inbox_empty_body),
                                    actionLabel = stringResource(R.string.chat_new_message),
                                    onAction = onNewMessage
                                )
                            },
                            loading = {}
                        ) {}
                    }
                }
                return
            }
            if (requests) {
                item(key = "requests-hint") {
                    Text(
                        stringResource(R.string.chat_requests_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = ZolieTheme.colors.textSecondary,
                        modifier = Modifier.padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm)
                    )
                }
            }
            items(viewModel.conversations, key = { it.id }) { conversation ->
                ConversationRow(
                    conversation = conversation,
                    myId = myId,
                    onClick = { onOpen(conversation) },
                    onLongPress = { onLongPress(conversation) },
                    requestActions = if (requests) {
                        { RequestActions(onAccept = { onAccept(conversation) }, onDecline = { onDecline(conversation) }) }
                    } else {
                        null
                    },
                    modifier = Modifier.animateItem()
                )
            }
            if (viewModel.pager.isLoadingMore) item(key = "more") { ConversationSkeleton() }
            viewModel.pager.loadMoreError?.let {
                item(key = "more-error") {
                    TextButton(
                        onClick = {
                            viewModel.pager.consumeLoadMoreError()
                            viewModel.pager.loadMore()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(R.string.chat_load_more_retry)) }
                }
            }
        }
    }
}

@Composable
private fun FolderTabs(selected: InboxFolder, requestCount: Int, onSelect: (InboxFolder) -> Unit) {
    val colors = ZolieTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.xs),
        horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
    ) {
        InboxFolder.entries.forEach { folder ->
            val active = folder == selected
            val label = when (folder) {
                InboxFolder.INBOX -> stringResource(R.string.chat_tab_chats)
                InboxFolder.REQUESTS -> if (requestCount > 0) {
                    stringResource(R.string.chat_tab_requests_count, requestCount)
                } else {
                    stringResource(R.string.chat_tab_requests)
                }
            }
            Surface(
                shape = CircleShape,
                color = if (active) colors.brandPrimary else colors.surfaceContainer,
                onClick = { onSelect(folder) }
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (active) colors.brandOnPrimary else colors.textPrimary,
                    modifier = Modifier.padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm)
                )
            }
        }
    }
}

@Composable
private fun NotesRow(
    me: MeDto?,
    notes: List<NoteDto>,
    onEditMine: () -> Unit,
    onOpenNote: (NoteDto) -> Unit
) {
    val mine = notes.firstOrNull { it.isMine }
    val others = notes.filterNot { it.isMine }
    LazyRow(
        contentPadding = PaddingValues(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm),
        horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.lg)
    ) {
        item(key = "mine") {
            NoteBubble(
                avatarUrl = me?.avatarUrl,
                name = stringResource(R.string.chat_note_yours),
                displayName = me?.displayName.orEmpty(),
                text = mine?.text,
                placeholder = stringResource(R.string.chat_note_add),
                showAdd = mine == null,
                onClick = onEditMine
            )
        }
        items(others, key = { it.user.id }) { note ->
            NoteBubble(
                avatarUrl = note.user.avatarUrl,
                name = note.user.displayName,
                displayName = note.user.displayName,
                text = note.text,
                placeholder = null,
                showAdd = false,
                onClick = { onOpenNote(note) }
            )
        }
    }
}

@Composable
private fun NoteBubble(
    avatarUrl: String?,
    name: String,
    displayName: String,
    text: String?,
    placeholder: String?,
    showAdd: Boolean,
    onClick: () -> Unit
) {
    val colors = ZolieTheme.colors
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(76.dp)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.TopCenter) {
            Box(modifier = Modifier.padding(top = 30.dp)) {
                UserAvatarCircle(avatarUrl = avatarUrl, displayName = displayName, size = 60.dp)
                if (showAdd) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .size(20.dp)
                            .background(colors.brandPrimary, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, tint = colors.brandOnPrimary, modifier = Modifier.size(14.dp))
                    }
                }
            }
            val bubbleText = text ?: placeholder
            if (bubbleText != null) {
                Surface(
                    shape = RoundedCornerShape(ZolieRadius.md),
                    color = colors.surfaceDefault,
                    shadowElevation = 2.dp,
                    modifier = Modifier.widthIn(max = 76.dp)
                ) {
                    Text(
                        bubbleText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (text == null) colors.textTertiary else colors.textPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(ZolieSpacing.xs))
        Text(
            name,
            style = MaterialTheme.typography.labelSmall,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ConversationRow(
    conversation: ConversationDto,
    myId: String?,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)?,
    modifier: Modifier = Modifier,
    requestActions: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val unread = conversation.unreadCount > 0 && !conversation.muted
    val title = ChatFormat.title(context, conversation)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(remember { MutableInteractionSource() }.let { source ->
                Modifier
                    .pressScale(source, 0.98f)
                    .combinedClickable(interactionSource = source, indication = LocalIndication.current, onClick = onClick, onLongClick = onLongPress)
            })
            .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PresenceAvatar(
                avatarUrl = ChatRules.avatarUrl(conversation),
                name = title,
                size = 56.dp,
                online = conversation.otherUserOnline && !ChatRules.isGroup(conversation)
            )
            Spacer(Modifier.width(ZolieSpacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (unread) FontWeight.Bold else FontWeight.SemiBold,
                        color = colors.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (conversation.pinned) {
                        Spacer(Modifier.width(ZolieSpacing.xs))
                        Icon(Icons.Rounded.PushPin, contentDescription = stringResource(R.string.chat_pinned), tint = colors.iconInactive, modifier = Modifier.size(14.dp))
                    }
                    if (conversation.muted) {
                        Spacer(Modifier.width(ZolieSpacing.xs))
                        Icon(Icons.Outlined.NotificationsOff, contentDescription = stringResource(R.string.chat_muted), tint = colors.iconInactive, modifier = Modifier.size(14.dp))
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        ChatFormat.preview(context, conversation.lastMessage, myId, ChatRules.isGroup(conversation)),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (unread) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (unread) colors.textPrimary else colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    val time = ChatFormat.shortTime(context, conversation.lastMessageAt)
                    if (time.isNotEmpty()) {
                        Text(
                            " · $time",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textTertiary,
                            maxLines = 1
                        )
                    }
                }
            }
            if (trailing != null) {
                trailing()
            } else if (conversation.unreadCount > 0) {
                Spacer(Modifier.width(ZolieSpacing.sm))
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .background(if (conversation.muted) colors.iconInactive else colors.brandPrimary, CircleShape)
                )
            }
        }
        if (requestActions != null) {
            Spacer(Modifier.height(ZolieSpacing.sm))
            Box(Modifier.padding(start = 68.dp)) { requestActions() }
        }
    }
}

@Composable
private fun RequestActions(onAccept: () -> Unit, onDecline: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
        ZolieButton(text = stringResource(R.string.chat_request_accept), onClick = onAccept, size = ZolieButtonSize.Small)
        ZolieButton(text = stringResource(R.string.chat_request_decline), onClick = onDecline, size = ZolieButtonSize.Small, style = ZolieButtonStyle.Tonal)
    }
}

@Composable
internal fun ConversationSkeleton() {
    val colors = ZolieTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(56.dp).background(colors.surfaceContainer, CircleShape))
        Spacer(Modifier.width(ZolieSpacing.md))
        Column(verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
            Box(Modifier.width(140.dp).height(12.dp).background(colors.surfaceContainer, CircleShape))
            Box(Modifier.width(200.dp).height(10.dp).background(colors.surfaceContainer, CircleShape))
        }
    }
}

@Composable
internal fun SheetAction(icon: ImageVector, label: String, destructive: Boolean = false, onClick: () -> Unit) {
    val colors = ZolieTheme.colors
    val tint = if (destructive) colors.statusError else colors.textPrimary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = ZolieSpacing.xl, vertical = ZolieSpacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint)
        Spacer(Modifier.width(ZolieSpacing.lg))
        Text(label, style = MaterialTheme.typography.bodyLarge, color = tint)
    }
}

@Composable
private fun SearchResults(
    state: UiState<InboxSearchResults>,
    myId: String?,
    onRetry: () -> Unit,
    onOpenConversation: (String) -> Unit
) {
    ZolieStateContent(
        state = state,
        onRetry = onRetry,
        empty = EmptySpec(
            icon = Icons.Outlined.Search,
            title = stringResource(R.string.chat_search_empty_title),
            subtitle = stringResource(R.string.chat_search_empty_body)
        ),
        loading = { Column { repeat(4) { ConversationSkeleton() } } },
        modifier = Modifier.fillMaxSize()
    ) { results ->
        LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = ZolieSpacing.xxxl)) {
            if (results.conversations.isNotEmpty()) {
                item(key = "chats-header") { SectionHeader(stringResource(R.string.chat_search_section_chats)) }
                items(results.conversations, key = { "c" + it.id }) { conversation ->
                    ConversationRow(
                        conversation = conversation,
                        myId = myId,
                        onClick = { onOpenConversation(conversation.id) },
                        onLongPress = null
                    )
                }
            }
            if (results.messages.isNotEmpty()) {
                item(key = "messages-header") { SectionHeader(stringResource(R.string.chat_search_section_messages)) }
                items(results.messages, key = { "m" + it.id }) { message ->
                    MessageSearchRow(message = message, onClick = { onOpenConversation(message.conversationId) })
                }
            }
        }
    }
}

@Composable
internal fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = ZolieTheme.colors.textSecondary,
        modifier = Modifier.padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm)
    )
}

@Composable
internal fun MessageSearchRow(message: MessageDto, onClick: () -> Unit) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val name = message.sender?.displayName.orEmpty()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        UserAvatarCircle(avatarUrl = message.sender?.avatarUrl, displayName = name, size = 44.dp)
        Spacer(Modifier.width(ZolieSpacing.md))
        Column(modifier = Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                ChatFormat.body(context, message),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(ZolieSpacing.sm))
        Text(ChatFormat.shortTime(context, message.createdAt), style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
    }
}

@Composable
private fun NoteEditorDialog(
    current: String,
    hasNote: Boolean,
    saving: Boolean,
    onSave: (String) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    var text by rememberSaveable { mutableStateOf(current) }
    val tooLong = text.trim().length > ChatRepository.NOTE_MAX_LENGTH
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.chat_note_title)) },
        text = {
            Column {
                Text(
                    stringResource(R.string.chat_note_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ZolieTheme.colors.textSecondary
                )
                Spacer(Modifier.height(ZolieSpacing.md))
                ZolieTextField(
                    value = text,
                    onValueChange = { text = it.take(ChatRepository.NOTE_MAX_LENGTH + 10) },
                    placeholder = stringResource(R.string.chat_note_placeholder),
                    helperText = stringResource(R.string.chat_note_counter, text.trim().length, ChatRepository.NOTE_MAX_LENGTH),
                    errorText = if (tooLong) stringResource(R.string.chat_note_too_long, ChatRepository.NOTE_MAX_LENGTH) else null
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(text) }, enabled = !saving && text.isNotBlank() && !tooLong) {
                Text(stringResource(R.string.chat_note_share))
            }
        },
        dismissButton = {
            Row {
                if (hasNote) {
                    TextButton(onClick = onClear, enabled = !saving) {
                        Text(stringResource(R.string.chat_note_clear), color = ZolieTheme.colors.statusError)
                    }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.chat_action_cancel)) }
            }
        }
    )
}
