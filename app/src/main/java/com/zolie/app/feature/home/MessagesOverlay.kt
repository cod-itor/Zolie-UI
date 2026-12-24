package com.zolie.app.feature.home

import androidx.compose.foundation.Image
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.zolie.app.R
import com.zolie.app.core.demo.DemoContentStore
import com.zolie.app.core.demo.DemoConversation
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.components.ZolieEmptyState
import com.zolie.app.core.designsystem.components.ZolieTextField
import com.zolie.app.core.designsystem.components.ZolieTopBar
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme

private enum class MessagesFilter { ALL, UNREAD, SNEH, REQUESTS }

@Composable
fun MessagesScreen(
    // DEMO: replaced by Chat+Notifications+Sneh
    demoStore: DemoContentStore,
    initialConversationId: String? = null,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    val demoState by demoStore.state.collectAsStateWithLifecycle()
    var activeFilter by rememberSaveable { mutableStateOf(MessagesFilter.ALL) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var openConversationId by rememberSaveable { mutableStateOf(initialConversationId) }

    val activeConversation = openConversationId?.let { id ->
        demoState.conversations.firstOrNull { it.id == id }
    }

    BackHandler(enabled = activeConversation != null && initialConversationId == null) {
        openConversationId = null
    }

    if (activeConversation != null) {
        ChatThreadScreen(
            conversation = activeConversation,
            onBack = {
                if (initialConversationId != null) onBack() else openConversationId = null
            },
            onSend = { demoStore.sendChatMessage(activeConversation.id, it) },
            onOpened = { demoStore.markConversationRead(activeConversation.id) },
            modifier = modifier
        )
        return
    }

    val unreadCount = demoState.conversations.count { it.unreadCount > 0 }
    val filtered = remember(demoState.conversations, activeFilter, searchQuery) {
        val q = searchQuery.trim().lowercase()
        demoState.conversations
            .filter { conv ->
                when (activeFilter) {
                    MessagesFilter.ALL -> true
                    MessagesFilter.UNREAD -> conv.unreadCount > 0
                    MessagesFilter.SNEH -> conv.isSneh
                    MessagesFilter.REQUESTS -> false
                }
            }
            .filter { conv ->
                q.isEmpty() || conv.peerName.lowercase().contains(q) ||
                    conv.messages.any { it.text.lowercase().contains(q) }
            }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        ZolieTopBar(
            title = stringResource(R.string.messages_title),
            onBack = onBack
        )

        // Search Bar (Messages v2)
        Box(modifier = Modifier.padding(horizontal = ZolieSpacing.lg)) {
            ZolieTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = stringResource(R.string.messages_search_hint),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = colors.textTertiary
                    )
                }
            )
        }

        Spacer(modifier = Modifier.height(ZolieSpacing.md))

        // Active Now Strip (Messages v2)
        LazyRow(
            contentPadding = PaddingValues(horizontal = ZolieSpacing.lg),
            horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.md)
        ) {
            item(key = "your_note") {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.width(64.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(colors.brandPrimaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("☀️", style = MaterialTheme.typography.titleMedium)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.messages_your_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            items(demoState.conversations, key = { "active_${it.id}" }) { conv ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(64.dp)
                        .clickable { openConversationId = conv.id }
                ) {
                    Box {
                        if (conv.avatarRes != null) {
                            Image(
                                painter = painterResource(id = conv.avatarRes),
                                contentDescription = conv.peerName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(18.dp))
                            )
                        } else {
                            UserAvatarCircle(null, conv.peerName, size = 56.dp)
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(colors.statusSuccess)
                                .border(2.dp, colors.surfaceBackground, CircleShape)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = conv.peerName.substringBefore(" "),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(ZolieSpacing.md))

        // Filter Pills (Messages v2: All | Unread | Sneh | Requests)
        val filterPills = listOf(
            MessagesFilter.ALL to stringResource(R.string.messages_filter_all),
            MessagesFilter.UNREAD to if (unreadCount > 0) "${stringResource(R.string.messages_filter_unread)} $unreadCount" else stringResource(R.string.messages_filter_unread),
            MessagesFilter.SNEH to stringResource(R.string.messages_tab_sneh),
            MessagesFilter.REQUESTS to stringResource(R.string.messages_filter_requests)
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = ZolieSpacing.lg),
            horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
        ) {
            items(filterPills, key = { it.first.name }) { (filter, label) ->
                val selected = activeFilter == filter
                val activeBg = if (filter == MessagesFilter.SNEH) colors.brandAccent else colors.brandPrimary
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (selected) activeBg else colors.surfaceContainer)
                        .clickable { activeFilter = filter }
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = if (selected) colors.brandOnPrimary else colors.textSecondary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(ZolieSpacing.md))

        if (filtered.isEmpty()) {
            ZolieEmptyState(
                icon = if (activeFilter == MessagesFilter.SNEH) Icons.Outlined.FavoriteBorder else Icons.Outlined.Forum,
                iconTint = if (activeFilter == MessagesFilter.SNEH) colors.brandAccent else colors.brandPrimary,
                title = stringResource(R.string.messages_empty),
                subtitle = "",
                modifier = Modifier.weight(1f)
            )
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
            ) {
                items(filtered, key = { it.id }) { conv ->
                    val lastMsg = conv.messages.lastOrNull()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(ZolieRadius.lg))
                            .background(colors.surfaceDefault)
                            .border(1.dp, colors.borderSubtle, RoundedCornerShape(ZolieRadius.lg))
                            .clickable { openConversationId = conv.id }
                            .padding(ZolieSpacing.md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (conv.avatarRes != null) {
                            Image(
                                painter = painterResource(id = conv.avatarRes),
                                contentDescription = conv.peerName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                            )
                        } else {
                            UserAvatarCircle(null, conv.peerName, 48.dp)
                        }
                        Spacer(modifier = Modifier.width(ZolieSpacing.md))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = conv.peerName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = colors.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = lastMsg?.timeLabel.orEmpty(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textTertiary
                                )
                            }
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = lastMsg?.text.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (conv.unreadCount > 0) {
                            Spacer(modifier = Modifier.width(ZolieSpacing.sm))
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(if (conv.isSneh) colors.brandAccent else colors.brandPrimary)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatThreadScreen(
    conversation: DemoConversation,
    onBack: () -> Unit,
    onSend: (String) -> Unit,
    onOpened: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    var draft by rememberSaveable(conversation.id) { mutableStateOf("") }

    LaunchedEffect(conversation.id) { onOpened() }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.surfaceBackground)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
    ) {
        ZolieTopBar(
            title = conversation.peerName,
            onBack = onBack
        )
        HorizontalDivider(color = colors.borderSubtle)

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(ZolieSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
        ) {
            items(conversation.messages, key = { it.id }) { msg ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (msg.fromMe) Arrangement.End else Arrangement.Start
                ) {
                    val bubbleBg = when {
                        msg.fromMe && conversation.isSneh -> colors.brandAccent
                        msg.fromMe -> colors.brandPrimary
                        else -> colors.surfaceContainer
                    }
                    val bubbleText = if (msg.fromMe) colors.brandOnPrimary else colors.textPrimary
                    Surface(
                        shape = RoundedCornerShape(ZolieRadius.lg),
                        color = bubbleBg
                    ) {
                        Column(modifier = Modifier.padding(horizontal = ZolieSpacing.md, vertical = 10.dp)) {
                            Text(
                                text = msg.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = bubbleText
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = msg.timeLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = bubbleText.copy(alpha = 0.72f)
                            )
                        }
                    }
                }
            }
        }

        HorizontalDivider(color = colors.borderSubtle)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ZolieTextField(
                value = draft,
                onValueChange = { draft = it },
                placeholder = stringResource(R.string.messages_input_hint),
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(ZolieSpacing.sm))
            IconButton(
                onClick = {
                    if (draft.isNotBlank()) {
                        onSend(draft)
                        draft = ""
                    }
                },
                enabled = draft.isNotBlank()
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Send,
                    contentDescription = stringResource(R.string.comments_send),
                    tint = if (draft.isNotBlank()) colors.brandPrimary else colors.textTertiary
                )
            }
        }
    }
}
