package com.zolie.app.feature.chat

import com.zolie.app.core.network.dto.UserSummaryDto
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Animatable
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Shortcut
import androidx.compose.material.icons.outlined.Undo
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Schedule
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
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.LifecycleResumeEffect
import coil.compose.AsyncImage
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.components.ZolieButtonSize
import com.zolie.app.core.designsystem.components.ZolieButtonStyle
import com.zolie.app.core.designsystem.components.ZolieCircleBackButton
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.navigation.ZolieRoute
import com.zolie.app.core.network.dto.ConversationDto
import com.zolie.app.core.network.dto.MessageDto
import com.zolie.app.core.network.dto.MessageReactionValues
import com.zolie.app.core.network.dto.MessageTypeValues
import com.zolie.app.core.network.resolveMessage
import com.zolie.app.core.ui.EmptySpec
import com.zolie.app.core.ui.UiState
import com.zolie.app.core.ui.ZolieStateContent
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private val REACTIONS = listOf(
    MessageReactionValues.PURPLE_HEART,
    MessageReactionValues.JOY,
    MessageReactionValues.WOW,
    MessageReactionValues.HEART_EYES,
    MessageReactionValues.FIRE,
    MessageReactionValues.CLAP,
    MessageReactionValues.PRAY
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChatThreadScreen(
    viewModel: ChatThreadViewModel,
    onBack: () -> Unit,
    onOpenGroupInfo: () -> Unit,
    onOpenRoute: (ZolieRoute) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboard.current
    val haptic = LocalHapticFeedback.current
    val listState = rememberLazyListState()

    var menuFor by remember { mutableStateOf<ChatMessage?>(null) }
    var forwardFor by remember { mutableStateOf<ChatMessage?>(null) }
    var confirmUnsend by remember { mutableStateOf<ChatMessage?>(null) }
    var viewerUrl by remember { mutableStateOf<String?>(null) }
    var showMedia by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }

    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.sendPhoto(uri.toString())
    }

    LifecycleResumeEffect(viewModel) {
        viewModel.setVisible(true)
        onPauseOrDispose { viewModel.setVisible(false) }
    }

    LaunchedEffect(viewModel.notice) {
        viewModel.notice?.let {
            onShowMessage(it.resolveMessage(context))
            viewModel.consumeNotice()
        }
    }
    LaunchedEffect(viewModel.info) {
        when (viewModel.info) {
            ChatInfo.FORWARDED -> onShowMessage(resources.getString(R.string.chat_forward_done))
            ChatInfo.REQUEST_ACCEPTED -> onShowMessage(resources.getString(R.string.chat_request_accepted))
            null -> return@LaunchedEffect
        }
        viewModel.consumeInfo()
    }
    LaunchedEffect(viewModel.closed) {
        if (viewModel.closed) onBack()
    }
    LaunchedEffect(viewModel.messages.state) {
        if (viewModel.messages.state is UiState.Content) viewModel.onMessagesLoaded()
    }

    val atBottom by remember { derivedStateOf { listState.firstVisibleItemIndex <= 1 } }
    LaunchedEffect(listState) {
        snapshotFlow { atBottom }.distinctUntilChanged().collect { viewModel.setAtBottom(it) }
    }
    val nearTop by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val last = info.visibleItemsInfo.lastOrNull()?.index ?: 0
            info.totalItemsCount > 0 && last >= info.totalItemsCount - 6
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow { nearTop }.distinctUntilChanged().collect { if (it) viewModel.messages.loadMore() }
    }
    val newestKey = viewModel.messages.items.firstOrNull()?.let { it.dto.clientMessageId ?: it.id }
    LaunchedEffect(newestKey) {
        val newest = viewModel.messages.items.firstOrNull() ?: return@LaunchedEffect
        if (newest.dto.senderId == viewModel.myId || listState.firstVisibleItemIndex <= 2) listState.animateScrollToItem(0)
    }

    val conversation = (viewModel.conversation as? UiState.Content)?.data

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceBackground)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .imePadding()
        ) {
            if (searching) {
                ChatSearchBar(
                    query = viewModel.searchQuery,
                    onQueryChange = viewModel::onSearchChange,
                    onClose = {
                        searching = false
                        viewModel.closeSearch()
                    }
                )
            } else {
                ThreadHeader(
                    conversation = conversation,
                    online = viewModel.otherOnline,
                    lastActiveAt = viewModel.otherLastActiveAt,
                    typing = viewModel.typingUserIds.isNotEmpty(),
                    onBack = onBack,
                    onOpenDetails = {
                        when {
                            conversation == null -> Unit
                            ChatRules.isGroup(conversation) -> onOpenGroupInfo()
                            else -> conversation.otherUser?.let { onOpenRoute(ZolieRoute.Profile(userId = it.id, username = it.username)) }
                        }
                    },
                    onSearch = { searching = true },
                    onInfo = { if (conversation != null && ChatRules.isGroup(conversation)) onOpenGroupInfo() else showMedia = true }
                )
            }
            HorizontalDivider(color = colors.borderSubtle)

            val results = viewModel.searchResults
            if (searching && results != null) {
                ZolieStateContent(
                    state = results,
                    onRetry = { viewModel.onSearchChange(viewModel.searchQuery) },
                    empty = EmptySpec(
                        icon = Icons.Outlined.Search,
                        title = stringResource(R.string.chat_search_empty_title),
                        subtitle = stringResource(R.string.chat_search_in_chat_empty)
                    ),
                    loading = { Column { repeat(4) { ConversationSkeleton() } } },
                    modifier = Modifier.weight(1f)
                ) { found ->
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(found, key = { it.id }) { message ->
                            MessageSearchRow(message = message, onClick = {
                                searching = false
                                viewModel.closeSearch()
                            })
                        }
                    }
                }
                return@Column
            }

            Box(modifier = Modifier.weight(1f)) {
                when (val state = viewModel.messages.state) {
                    UiState.Loading -> ThreadSkeleton()
                    is UiState.Error -> ZolieStateContent(state = state, onRetry = viewModel::retryLoad, loading = {}) {}
                    UiState.Empty, is UiState.Content -> {
                        val items = remember(viewModel.messages.items, viewModel.readStates, viewModel.firstUnreadId) { viewModel.threadItems() }
                        if (items.isEmpty()) {
                            EmptyThread(conversation)
                        }
                        LazyColumn(
                            state = listState,
                            reverseLayout = true,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = ZolieSpacing.md, vertical = ZolieSpacing.sm)
                        ) {
                            if (viewModel.typingUserIds.isNotEmpty()) {
                                item(key = "typing") { TypingBubble(Modifier.animateItem()) }
                            }
                            items(items, key = { it.key }, contentType = { it::class }) { item ->
                                when (item) {
                                    is ThreadItem.Bubble -> MessageBubble(
                                        item = item,
                                        group = viewModel.isGroup,
                                        myId = viewModel.myId,
                                        onLongPress = { menuFor = item.message },
                                        onRetry = { viewModel.retry(item.message) },
                                        onDiscard = { viewModel.discard(item.message) },
                                        onOpenImage = { viewerUrl = it },
                                        onReact = { emoji -> viewModel.react(item.message, emoji) },
                                        onOpenLink = { url ->
                                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                                        },
                                        onOpenRoute = onOpenRoute,
                                        onSwipeReply = if (!item.message.isLocal && !item.message.dto.removed) ({ viewModel.startReply(item.message) }) else null,
                                        seenAvatar = conversation?.otherUser?.takeIf { !viewModel.isGroup },
                                        modifier = Modifier.animateItem()
                                    )
                                    is ThreadItem.DayHeader -> DayHeader(ChatFormat.dayLabel(context, item.dayStartMillis))
                                    ThreadItem.UnreadDivider -> UnreadDivider()
                                }
                            }
                            if (viewModel.messages.isLoadingMore) {
                                item(key = "older") {
                                    Box(Modifier.fillMaxWidth().padding(ZolieSpacing.md), contentAlignment = Alignment.Center) {
                                        Text(stringResource(R.string.chat_loading_older), style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
                                    }
                                }
                            }
                            viewModel.messages.loadMoreError?.let {
                                item(key = "older-error") {
                                    TextButton(onClick = {
                                        viewModel.messages.consumeLoadMoreError()
                                        viewModel.messages.loadMore()
                                    }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.chat_load_more_retry)) }
                                }
                            }
                        }
                    }
                }

                val pill = viewModel.newMessagesWhileAway
                androidx.compose.animation.AnimatedVisibility(
                    visible = !atBottom,
                    enter = fadeIn() + scaleIn(),
                    exit = fadeOut() + scaleOut(),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = ZolieSpacing.md)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = if (pill > 0) colors.brandPrimary else colors.surfaceDefault,
                        shadowElevation = 4.dp,
                        onClick = { scope.launch { listState.animateScrollToItem(0) } }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = if (pill > 0) ZolieSpacing.lg else ZolieSpacing.sm, vertical = ZolieSpacing.sm)
                        ) {
                            Icon(
                                Icons.Rounded.KeyboardArrowDown,
                                contentDescription = stringResource(R.string.chat_scroll_bottom),
                                tint = if (pill > 0) colors.brandOnPrimary else colors.iconDefault
                            )
                            if (pill > 0) {
                                Spacer(Modifier.width(ZolieSpacing.xs))
                                Text(
                                    context.resources.getQuantityString(R.plurals.chat_new_messages_pill, pill, pill),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.brandOnPrimary
                                )
                            }
                        }
                    }
                }
            }

            if (conversation?.isRequest == true && conversation.lastMessage?.senderId != viewModel.myId) {
                RequestBar(
                    name = ChatFormat.title(context, conversation),
                    onAccept = viewModel::acceptRequest,
                    onDecline = viewModel::declineRequest
                )
            } else {
                Composer(
                    text = viewModel.composer,
                    onTextChange = viewModel::onComposerChange,
                    replyTo = viewModel.replyTo,
                    editing = viewModel.editing,
                    onCancelReply = viewModel::cancelReply,
                    onCancelEdit = viewModel::cancelEdit,
                    onPickPhoto = { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    onSend = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        viewModel.send()
                    }
                )
            }
        }
    }

    menuFor?.let { message ->
        val now = System.currentTimeMillis()
        val myId = viewModel.myId
        ModalBottomSheet(
            onDismissRequest = { menuFor = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = colors.surfaceDefault
        ) {
            Column(Modifier.navigationBarsPadding().padding(bottom = ZolieSpacing.lg)) {
                if (ChatRules.canReact(message)) {
                    val mine = message.dto.reactions.firstOrNull { it.userId == myId }?.emoji
                    Row(
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm)
                    ) {
                        REACTIONS.forEach { emoji ->
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(if (emoji == mine) colors.brandPrimaryContainer else Color.Transparent)
                                    .clickable {
                                        menuFor = null
                                        viewModel.react(message, emoji)
                                    }
                            ) { Text(emoji, style = MaterialTheme.typography.headlineSmall) }
                        }
                    }
                    HorizontalDivider(color = colors.borderSubtle)
                }
                if (!message.isLocal && !message.dto.removed) {
                    SheetAction(Icons.AutoMirrored.Outlined.Reply, stringResource(R.string.chat_action_reply)) {
                        menuFor = null
                        viewModel.startReply(message)
                    }
                }
                if (ChatRules.canCopy(message)) {
                    SheetAction(Icons.Outlined.ContentCopy, stringResource(R.string.chat_action_copy)) {
                        menuFor = null
                        scope.launch { clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("message", message.dto.text.orEmpty()))) }
                        onShowMessage(resources.getString(R.string.chat_copied))
                    }
                }
                if (ChatRules.canForward(message)) {
                    SheetAction(Icons.Outlined.Shortcut, stringResource(R.string.chat_action_forward)) {
                        menuFor = null
                        forwardFor = message
                        viewModel.loadForwardTargets()
                    }
                }
                if (ChatRules.canEdit(message, myId, now)) {
                    SheetAction(Icons.Outlined.Edit, stringResource(R.string.chat_action_edit)) {
                        menuFor = null
                        viewModel.startEdit(message)
                    }
                }
                if (ChatRules.canUnsend(message, myId, now)) {
                    SheetAction(Icons.Outlined.Undo, stringResource(R.string.chat_action_unsend), destructive = true) {
                        menuFor = null
                        confirmUnsend = message
                    }
                }
                SheetAction(Icons.Outlined.Delete, stringResource(R.string.chat_action_delete_for_me), destructive = true) {
                    menuFor = null
                    viewModel.deleteForMe(message)
                }
            }
        }
    }

    confirmUnsend?.let { message ->
        AlertDialog(
            onDismissRequest = { confirmUnsend = null },
            title = { Text(stringResource(R.string.chat_unsend_title)) },
            text = { Text(stringResource(R.string.chat_unsend_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmUnsend = null
                    viewModel.unsend(message)
                }) { Text(stringResource(R.string.chat_action_unsend), color = colors.statusError) }
            },
            dismissButton = { TextButton(onClick = { confirmUnsend = null }) { Text(stringResource(R.string.chat_action_cancel)) } }
        )
    }

    forwardFor?.let { message ->
        ForwardSheet(
            state = viewModel.forwardTargets,
            myId = viewModel.myId,
            sending = viewModel.forwarding,
            onRetry = viewModel::loadForwardTargets,
            onSend = { ids -> viewModel.forward(message, ids) { forwardFor = null } },
            onDismiss = { forwardFor = null }
        )
    }

    if (showMedia) {
        MediaSheet(viewModel = viewModel, onOpen = { viewerUrl = it }, onDismiss = { showMedia = false })
    }

    viewerUrl?.let { url -> ImageViewer(url = url, onDismiss = { viewerUrl = null }) }
}

@Composable
private fun ThreadHeader(
    conversation: ConversationDto?,
    online: Boolean,
    lastActiveAt: String?,
    typing: Boolean,
    onBack: () -> Unit,
    onOpenDetails: () -> Unit,
    onSearch: () -> Unit,
    onInfo: () -> Unit
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ZolieSpacing.sm, vertical = ZolieSpacing.xs)
    ) {
        ZolieCircleBackButton(onClick = onBack)
        Spacer(Modifier.width(ZolieSpacing.sm))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(ZolieRadius.md))
                .clickable(enabled = conversation != null, onClick = onOpenDetails)
                .padding(vertical = ZolieSpacing.xs)
        ) {
            if (conversation != null) {
                val title = ChatFormat.title(context, conversation)
                val group = ChatRules.isGroup(conversation)
                PresenceAvatar(avatarUrl = ChatRules.avatarUrl(conversation), name = title, size = 40.dp, online = online && !group)
                Spacer(Modifier.width(ZolieSpacing.sm))
                Column {
                    Text(title, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val subtitle = when {
                        typing -> stringResource(R.string.chat_typing)
                        group -> context.resources.getQuantityString(R.plurals.chat_group_members, conversation.memberCount.toInt(), conversation.memberCount.toInt())
                        else -> ChatFormat.activeLabel(context, online, lastActiveAt)
                    }
                    if (subtitle != null) {
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (typing || online) colors.brandPrimary else colors.textSecondary,
                            maxLines = 1
                        )
                    }
                }
            } else {
                Box(Modifier.size(40.dp).background(colors.surfaceContainer, CircleShape))
            }
        }
        IconButton(onClick = onSearch) { Icon(Icons.Outlined.Search, contentDescription = stringResource(R.string.chat_search_in_chat), tint = colors.iconDefault) }
        IconButton(onClick = onInfo) { Icon(Icons.Outlined.Info, contentDescription = stringResource(R.string.chat_details), tint = colors.iconDefault) }
    }
}

@Composable
private fun ChatSearchBar(query: String, onQueryChange: (String) -> Unit, onClose: () -> Unit) {
    val colors = ZolieTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = ZolieSpacing.sm, vertical = ZolieSpacing.xs)
    ) {
        IconButton(onClick = onClose) { Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.chat_action_close), tint = colors.iconDefault) }
        TextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text(stringResource(R.string.chat_search_in_chat_hint)) },
            singleLine = true,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = colors.surfaceContainer,
                unfocusedContainerColor = colors.surfaceContainer,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent
            ),
            shape = CircleShape,
            modifier = Modifier.weight(1f)
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
    item: ThreadItem.Bubble,
    group: Boolean,
    myId: String?,
    onLongPress: () -> Unit,
    onRetry: () -> Unit,
    onDiscard: () -> Unit,
    onOpenImage: (String) -> Unit,
    onReact: (String) -> Unit,
    onOpenLink: (String) -> Unit,
    onOpenRoute: (ZolieRoute) -> Unit,
    onSwipeReply: (() -> Unit)? = null,
    seenAvatar: UserSummaryDto? = null,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    val resources = LocalResources.current
    val haptic = LocalHapticFeedback.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val swipe = remember { Animatable(0f) }
    val swipeScope = rememberCoroutineScope()
    val replyAt = with(density) { SWIPE_REPLY.toPx() }
    val message = item.message
    val dto = message.dto
    val mine = item.mine

    if (dto.type == MessageTypeValues.SYSTEM) {
        Text(
            dto.text.orEmpty(),
            style = MaterialTheme.typography.labelSmall,
            color = colors.textTertiary,
            modifier = modifier
                .fillMaxWidth()
                .padding(vertical = ZolieSpacing.sm),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        return
    }

    val big = 20.dp
    val small = 6.dp
    val shape = if (mine) {
        RoundedCornerShape(topStart = big, bottomStart = big, topEnd = if (item.firstInGroup) big else small, bottomEnd = if (item.lastInGroup) big else small)
    } else {
        RoundedCornerShape(topEnd = big, bottomEnd = big, topStart = if (item.firstInGroup) big else small, bottomStart = if (item.lastInGroup) big else small)
    }
    val bubbleColor = if (mine) colors.brandPrimary else colors.surfaceContainer
    val bubbleBrush = if (mine) Brush.linearGradient(listOf(colors.brandAccent, colors.brandPrimary)) else androidx.compose.ui.graphics.SolidColor(colors.surfaceContainer)
    val textColor = if (mine) colors.brandOnPrimary else colors.textPrimary

    Box(modifier.fillMaxWidth()) {
    if (swipe.value > 1f) {
        Icon(
            Icons.AutoMirrored.Outlined.Reply,
            contentDescription = null,
            tint = colors.brandPrimary,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = ZolieSpacing.sm)
                .graphicsLayer {
                    val p = (swipe.value / replyAt).coerceIn(0f, 1f)
                    alpha = p
                    scaleX = 0.6f + 0.4f * p
                    scaleY = 0.6f + 0.4f * p
                }
        )
    }
    Column(
        horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
        modifier = Modifier
            .graphicsLayer { translationX = swipe.value }
            .then(
                if (onSwipeReply == null) Modifier else Modifier.pointerInput(onSwipeReply) {
                    var armed = false
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            if (armed) onSwipeReply()
                            armed = false
                            swipeScope.launch { swipe.animateTo(0f, spring(dampingRatio = 0.7f)) }
                        },
                        onDragCancel = { swipeScope.launch { swipe.animateTo(0f, spring()) } }
                    ) { change, delta ->
                        val next = (swipe.value + delta * 0.6f).coerceIn(0f, replyAt * 1.4f)
                        if (next >= replyAt && !armed) {
                            armed = true
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        } else if (next < replyAt) {
                            armed = false
                        }
                        swipeScope.launch { swipe.snapTo(next) }
                        change.consume()
                    }
                }
            )
            .fillMaxWidth()
            .padding(top = if (item.firstInGroup) ZolieSpacing.sm else 2.dp)
    ) {
        if (group && !mine && item.firstInGroup) {
            Text(
                dto.sender?.displayName.orEmpty(),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textSecondary,
                modifier = Modifier.padding(start = 44.dp, bottom = 2.dp)
            )
        }
        if (dto.forwarded && !dto.removed) {
            Text(
                stringResource(R.string.chat_forwarded),
                style = MaterialTheme.typography.labelSmall,
                color = colors.textTertiary,
                modifier = Modifier.padding(start = if (mine) 0.dp else 44.dp, bottom = 2.dp)
            )
        }
        Row(verticalAlignment = Alignment.Bottom) {
            if (!mine) {
                Box(Modifier.width(36.dp)) {
                    if (item.lastInGroup) UserAvatarCircle(avatarUrl = dto.sender?.avatarUrl, displayName = dto.sender?.displayName.orEmpty(), size = 28.dp)
                }
                Spacer(Modifier.width(ZolieSpacing.sm))
            }
            Column(
                horizontalAlignment = if (mine) Alignment.End else Alignment.Start,
                modifier = Modifier.widthIn(max = 280.dp)
            ) {
                dto.replyTo?.let { reply ->
                    Surface(
                        shape = RoundedCornerShape(ZolieRadius.md),
                        color = colors.surfaceContainerTint,
                        modifier = Modifier.padding(bottom = 2.dp)
                    ) {
                        Column(Modifier.padding(horizontal = ZolieSpacing.md, vertical = ZolieSpacing.xs)) {
                            Text(
                                stringResource(R.string.chat_replying_to, reply.senderName ?: stringResource(R.string.chat_someone)),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textSecondary
                            )
                            Text(
                                if (reply.unavailable) stringResource(R.string.chat_reply_unavailable) else reply.text ?: stringResource(R.string.chat_preview_photo),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                val bubbleModifier = Modifier
                    .clip(shape)
                    .combinedClickable(
                        onClick = { if (message.sendState == SendState.FAILED) onRetry() },
                        onLongClick = if (dto.removed) null else onLongPress
                    )
                when {
                    dto.removed -> Box(
                        modifier = bubbleModifier
                            .border(1.dp, colors.borderDefault, shape)
                            .padding(horizontal = ZolieSpacing.md, vertical = ZolieSpacing.sm)
                    ) {
                        Text(stringResource(R.string.chat_message_unsent), style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic, color = colors.textTertiary)
                    }
                    dto.type == MessageTypeValues.IMAGE -> {
                        val url = dto.media?.url ?: message.localImageUri
                        Column(modifier = bubbleModifier.background(bubbleBrush)) {
                            AsyncImage(
                                model = url,
                                contentDescription = stringResource(R.string.chat_preview_photo),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .width(220.dp)
                                    .aspectRatio(imageRatio(dto))
                                    .background(colors.surfaceContainer)
                                    .clickable(enabled = url != null) { url?.let(onOpenImage) }
                            )
                            if (!dto.text.isNullOrBlank()) {
                                Text(dto.text, style = MaterialTheme.typography.bodyLarge, color = textColor, modifier = Modifier.padding(horizontal = ZolieSpacing.md, vertical = ZolieSpacing.sm))
                            }
                        }
                    }
                    dto.type == MessageTypeValues.SHARED_POST || dto.type == MessageTypeValues.SHARED_REEL -> {
                        Surface(
                            shape = shape,
                            color = colors.surfaceDefault,
                            modifier = Modifier
                                .border(1.dp, colors.borderSubtle, shape)
                                .combinedClickable(
                                    onClick = {
                                        dto.sharedPostId?.let { onOpenRoute(ZolieRoute.PostDetail(it)) }
                                            ?: dto.sharedReelId?.let { onOpenRoute(ZolieRoute.Clip(it)) }
                                    },
                                    onLongClick = onLongPress
                                )
                        ) {
                            Column(Modifier.padding(ZolieSpacing.md)) {
                                Text(ChatFormat.body(context, dto), style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
                                if (!dto.text.isNullOrBlank()) Text(dto.text, style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
                                Text(stringResource(R.string.chat_tap_to_view), style = MaterialTheme.typography.labelSmall, color = colors.textLink)
                            }
                        }
                    }
                    else -> Column(modifier = bubbleModifier.background(bubbleBrush)) {
                        if (dto.type == MessageTypeValues.STORY_REPLY) {
                            Text(
                                stringResource(R.string.chat_preview_story),
                                style = MaterialTheme.typography.labelSmall,
                                color = textColor.copy(alpha = 0.75f),
                                modifier = Modifier.padding(start = ZolieSpacing.md, end = ZolieSpacing.md, top = ZolieSpacing.sm)
                            )
                        }
                        val body = if (dto.type == MessageTypeValues.STORY_REPLY) dto.text ?: dto.storyReaction.orEmpty() else ChatFormat.body(context, dto)
                        Text(
                            body,
                            style = MaterialTheme.typography.bodyLarge,
                            color = textColor,
                            modifier = Modifier.padding(horizontal = ZolieSpacing.md, vertical = ZolieSpacing.sm)
                        )
                        dto.linkPreview?.let { preview ->
                            Column(
                                modifier = Modifier
                                    .width(260.dp)
                                    .background(colors.surfaceDefault)
                                    .clickable { onOpenLink(preview.url) }
                            ) {
                                if (preview.imageUrl != null) {
                                    AsyncImage(
                                        model = preview.imageUrl,
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxWidth().height(130.dp)
                                    )
                                }
                                Column(Modifier.padding(ZolieSpacing.sm)) {
                                    preview.title?.let { Text(it, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                                    preview.description?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                                    Text(Uri.parse(preview.url).host ?: preview.url, style = MaterialTheme.typography.labelSmall, color = colors.textTertiary, maxLines = 1)
                                }
                            }
                        }
                    }
                }
                if (dto.reactions.isNotEmpty()) {
                    ReactionChips(dto = dto, myId = myId, onReact = onReact)
                }
            }
        }
        val showMeta = item.lastInGroup || item.tick != null || dto.edited
        if (message.sendState == SendState.FAILED) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = colors.statusError, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(
                    stringResource(R.string.chat_send_failed),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.statusError,
                    modifier = Modifier.clickable(onClick = onRetry)
                )
                Spacer(Modifier.width(ZolieSpacing.sm))
                Text(
                    stringResource(R.string.chat_action_discard),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    modifier = Modifier.clickable(onClick = onDiscard)
                )
            }
        } else if (showMeta) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 2.dp, start = if (mine) 0.dp else 44.dp)
            ) {
                if (dto.edited && !dto.removed) {
                    Text(stringResource(R.string.chat_edited), style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
                    Spacer(Modifier.width(4.dp))
                }
                if (item.lastInGroup) {
                    Text(ChatFormat.clock(context, dto.createdAt), style = MaterialTheme.typography.labelSmall, color = colors.textTertiary)
                }
                item.tick?.let { tick ->
                    Spacer(Modifier.width(4.dp))
                    if (tick == Tick.SEEN && seenAvatar != null) {
                        UserAvatarCircle(avatarUrl = seenAvatar.avatarUrl, displayName = seenAvatar.displayName, size = 14.dp, modifier = Modifier.semantics { contentDescription = resources.getString(R.string.chat_tick_seen) })
                    } else {
                        TickIcon(tick)
                    }
                }
            }
        }
    }
    }
}

private fun imageRatio(dto: MessageDto): Float {
    val w = dto.media?.width ?: return 0.8f
    val h = dto.media.height ?: return 0.8f
    if (w <= 0 || h <= 0) return 0.8f
    return (w.toFloat() / h).coerceIn(0.6f, 1.6f)
}

@Composable
private fun TickIcon(tick: Tick) {
    val colors = ZolieTheme.colors
    val (icon, tint, label) = when (tick) {
        Tick.SENDING -> Triple(Icons.Rounded.Schedule, colors.textTertiary, R.string.chat_tick_sending)
        Tick.FAILED -> Triple(Icons.Outlined.ErrorOutline, colors.statusError, R.string.chat_send_failed)
        Tick.SENT -> Triple(Icons.Rounded.Check, colors.textTertiary, R.string.chat_tick_sent)
        Tick.DELIVERED -> Triple(Icons.Rounded.DoneAll, colors.textTertiary, R.string.chat_tick_delivered)
        Tick.SEEN -> Triple(Icons.Rounded.DoneAll, colors.brandPrimary, R.string.chat_tick_seen)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
        if (tick == Tick.SEEN || tick == Tick.DELIVERED) {
            Spacer(Modifier.width(2.dp))
            Text(stringResource(label), style = MaterialTheme.typography.labelSmall, color = tint)
        }
    }
}

@Composable
private fun ReactionChips(dto: MessageDto, myId: String?, onReact: (String) -> Unit) {
    val colors = ZolieTheme.colors
    val grouped = dto.reactions.groupBy { it.emoji }
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier.padding(top = 2.dp)
    ) {
        grouped.forEach { (emoji, list) ->
            val mineReacted = list.any { it.userId == myId }
            Surface(
                shape = CircleShape,
                color = if (mineReacted) colors.brandPrimaryContainer else colors.surfaceDefault,
                border = androidx.compose.foundation.BorderStroke(1.dp, colors.borderSubtle),
                onClick = { onReact(emoji) }
            ) {
                Text(
                    if (list.size > 1) "$emoji ${list.size}" else emoji,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textPrimary,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun DayHeader(label: String) {
    Text(
        label,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = ZolieTheme.colors.textTertiary,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = ZolieSpacing.md)
    )
}

@Composable
private fun UnreadDivider() {
    val colors = ZolieTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = ZolieSpacing.sm)
    ) {
        HorizontalDivider(modifier = Modifier.weight(1f), color = colors.brandPrimary.copy(alpha = 0.4f))
        Text(
            stringResource(R.string.chat_unread_divider),
            style = MaterialTheme.typography.labelSmall,
            color = colors.brandPrimary,
            modifier = Modifier.padding(horizontal = ZolieSpacing.sm)
        )
        HorizontalDivider(modifier = Modifier.weight(1f), color = colors.brandPrimary.copy(alpha = 0.4f))
    }
}

@Composable
private fun TypingBubble(modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    val transition = rememberInfiniteTransition(label = "typing")
    val phase by transition.animateFloat(0f, 3f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "typingPhase")
    val label = stringResource(R.string.chat_typing)
    Row(modifier = modifier.padding(start = 44.dp, top = ZolieSpacing.sm).semantics { contentDescription = label }) {
        Surface(shape = RoundedCornerShape(20.dp), color = colors.surfaceContainer) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = ZolieSpacing.lg, vertical = 14.dp)
            ) {
                repeat(3) { i ->
                    val local = ((phase - i + 3f) % 3f)
                    val lift = if (local < 1f) kotlin.math.sin(local * Math.PI).toFloat() else 0f
                    Box(
                        Modifier
                            .size(7.dp)
                            .graphicsLayer {
                                translationY = -lift * 5.dp.toPx()
                                alpha = 0.45f + 0.55f * lift
                            }
                            .background(colors.brandPrimary, CircleShape)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyThread(conversation: ConversationDto?) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .fillMaxSize()
            .padding(ZolieSpacing.xxl)
    ) {
        if (conversation != null) {
            val title = ChatFormat.title(context, conversation)
            UserAvatarCircle(avatarUrl = ChatRules.avatarUrl(conversation), displayName = title, size = 88.dp)
            Spacer(Modifier.height(ZolieSpacing.md))
            Text(title, style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
            conversation.otherUser?.let { Text("@${it.username}", style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary) }
        }
        Spacer(Modifier.height(ZolieSpacing.sm))
        Text(stringResource(R.string.chat_thread_empty), style = MaterialTheme.typography.bodyMedium, color = colors.textTertiary)
    }
}

@Composable
private fun ThreadSkeleton() {
    val colors = ZolieTheme.colors
    Column(
        verticalArrangement = Arrangement.spacedBy(ZolieSpacing.md, Alignment.Bottom),
        modifier = Modifier
            .fillMaxSize()
            .padding(ZolieSpacing.lg)
    ) {
        listOf(false to 180, true to 140, false to 220, true to 120, true to 200).forEach { (mine, width) ->
            Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
                Box(Modifier.width(width.dp).height(36.dp).background(colors.surfaceContainer, RoundedCornerShape(18.dp)))
            }
        }
    }
}

@Composable
private fun RequestBar(name: String, onAccept: () -> Unit, onDecline: () -> Unit) {
    val colors = ZolieTheme.colors
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceDefault)
            .navigationBarsPadding()
            .padding(ZolieSpacing.lg)
    ) {
        Text(stringResource(R.string.chat_request_banner, name), style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
        Text(stringResource(R.string.chat_request_banner_body), style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        Spacer(Modifier.height(ZolieSpacing.md))
        Row(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
            ZolieButton(text = stringResource(R.string.chat_request_decline), onClick = onDecline, style = ZolieButtonStyle.Tonal, size = ZolieButtonSize.Small)
            ZolieButton(text = stringResource(R.string.chat_request_accept), onClick = onAccept, size = ZolieButtonSize.Small)
        }
    }
}

@Composable
private fun Composer(
    text: String,
    onTextChange: (String) -> Unit,
    replyTo: ChatMessage?,
    editing: ChatMessage?,
    onCancelReply: () -> Unit,
    onCancelEdit: () -> Unit,
    onPickPhoto: () -> Unit,
    onSend: () -> Unit
) {
    val colors = ZolieTheme.colors
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceBackground)
            .navigationBarsPadding()
    ) {
        AnimatedVisibility(
            visible = replyTo != null || editing != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut()
        ) {
            val target = editing ?: replyTo
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceContainer)
                    .padding(start = ZolieSpacing.lg, end = ZolieSpacing.xs, top = ZolieSpacing.xs, bottom = ZolieSpacing.xs)
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (editing != null) {
                            stringResource(R.string.chat_editing)
                        } else {
                            stringResource(R.string.chat_replying_to, target?.dto?.sender?.displayName ?: stringResource(R.string.chat_someone))
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.brandPrimary
                    )
                    target?.let {
                        Text(ChatFormat.body(context, it.dto), style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                IconButton(onClick = if (editing != null) onCancelEdit else onCancelReply) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.chat_action_cancel), tint = colors.iconDefault)
                }
            }
        }
        Row(
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ZolieSpacing.sm, vertical = ZolieSpacing.sm)
        ) {
            if (editing == null) {
                IconButton(onClick = onPickPhoto) {
                    Icon(Icons.Outlined.Image, contentDescription = stringResource(R.string.chat_send_photo), tint = colors.brandPrimary)
                }
            }
            TextField(
                value = text,
                onValueChange = onTextChange,
                placeholder = { Text(stringResource(R.string.chat_composer_hint)) },
                maxLines = 5,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = colors.surfaceContainer,
                    unfocusedContainerColor = colors.surfaceContainer,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent
                ),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
            )
            Spacer(Modifier.width(ZolieSpacing.xs))
            val canSend = text.isNotBlank()
            IconButton(onClick = onSend, enabled = canSend) {
                Icon(
                    if (editing != null) Icons.Rounded.Check else Icons.AutoMirrored.Rounded.Send,
                    contentDescription = stringResource(if (editing != null) R.string.chat_save_edit else R.string.chat_send),
                    tint = if (canSend) colors.brandPrimary else colors.iconInactive
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ForwardSheet(
    state: UiState<List<ConversationDto>>,
    myId: String?,
    sending: Boolean,
    onRetry: () -> Unit,
    onSend: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = ZolieTheme.colors
    var selected by remember { mutableStateOf<List<String>>(emptyList()) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.surfaceDefault) {
        Column(Modifier.navigationBarsPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = ZolieSpacing.lg)) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.chat_forward_title), style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                    Text(
                        stringResource(R.string.chat_forward_limit, selected.size, ChatRepository.MAX_FORWARD),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
                ZolieButton(
                    text = stringResource(R.string.chat_send),
                    onClick = { onSend(selected) },
                    enabled = selected.isNotEmpty() && !sending,
                    loading = sending,
                    size = ZolieButtonSize.Small
                )
            }
            Box(Modifier.heightIn(min = 240.dp, max = 520.dp)) {
                ZolieStateContent(
                    state = state,
                    onRetry = onRetry,
                    loading = { Column { repeat(4) { ConversationSkeleton() } } }
                ) { list ->
                    LazyColumn {
                        items(list, key = { it.id }) { conversation ->
                            val checked = conversation.id in selected
                            ConversationRow(
                                conversation = conversation.copy(unreadCount = 0),
                                myId = myId,
                                onClick = {
                                    selected = when {
                                        checked -> selected - conversation.id
                                        selected.size < ChatRepository.MAX_FORWARD -> selected + conversation.id
                                        else -> selected
                                    }
                                },
                                onLongPress = null,
                                trailing = {
                                    Checkbox(
                                        checked = checked,
                                        enabled = checked || selected.size < ChatRepository.MAX_FORWARD,
                                        onCheckedChange = null
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MediaSheet(viewModel: ChatThreadViewModel, onOpen: (String) -> Unit, onDismiss: () -> Unit) {
    val colors = ZolieTheme.colors
    val pager = viewModel.media()
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.surfaceDefault) {
        Column(Modifier.navigationBarsPadding()) {
            com.zolie.app.feature.bubbles.BubbleChatToggle(viewModel.conversationId)
            Text(
                stringResource(R.string.chat_media_title),
                style = MaterialTheme.typography.titleMedium,
                color = colors.textPrimary,
                modifier = Modifier.padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm)
            )
            Box(Modifier.heightIn(min = 240.dp, max = 560.dp)) {
                ZolieStateContent(
                    state = pager.state,
                    onRetry = { pager.refresh() },
                    empty = EmptySpec(
                        icon = Icons.Outlined.PhotoLibrary,
                        title = stringResource(R.string.chat_media_empty_title),
                        subtitle = stringResource(R.string.chat_media_empty_body)
                    ),
                    loading = { Box(Modifier.fillMaxWidth().height(240.dp)) }
                ) { list ->
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(3),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        items(list, key = { it.id }) { message ->
                            val url = message.media?.url
                            AsyncImage(
                                model = url,
                                contentDescription = stringResource(R.string.chat_preview_photo),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .aspectRatio(1f)
                                    .background(colors.surfaceContainer)
                                    .clickable(enabled = url != null) { url?.let(onOpen) }
                            )
                        }
                        if (!pager.endReached) {
                            item {
                                LaunchedEffect(list.size) { pager.loadMore() }
                                Box(Modifier.aspectRatio(1f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImageViewer(url: String, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(onClick = onDismiss),
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxWidth())
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(ZolieSpacing.sm)
            ) {
                Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.chat_action_close), tint = Color.White)
            }
        }
    }
}

private val SWIPE_REPLY = 64.dp
