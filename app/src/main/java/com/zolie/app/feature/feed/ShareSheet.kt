package com.zolie.app.feature.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.ChatIcon
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.components.ZolieButton
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.ConversationDto
import com.zolie.app.core.network.dto.ConversationFolderValues
import com.zolie.app.core.network.dto.ConversationTypeValues
import com.zolie.app.core.network.dto.MessageTypeValues
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.SendMessageRequestDto
import com.zolie.app.core.network.safeApiCall
import java.util.UUID
import kotlinx.coroutines.launch

object ShareRules {
    const val MAX_TARGETS = 5

    fun toggle(selected: List<String>, id: String): List<String> = when {
        id in selected -> selected - id
        selected.size >= MAX_TARGETS -> selected
        else -> selected + id
    }

    fun request(postId: String, clientId: String) = SendMessageRequestDto(
        clientMessageId = clientId,
        type = MessageTypeValues.SHARED_POST,
        sharedPostId = postId
    )
}

@Composable
fun ShareSheet(post: PostDto, ui: PostUi) {
    val env = ui.env
    val colors = ZolieTheme.colors
    val scope = rememberCoroutineScope()
    var chats by remember { mutableStateOf<List<ConversationDto>>(emptyList()) }
    var selected by remember { mutableStateOf<List<String>>(emptyList()) }
    var sending by remember { mutableStateOf(false) }

    LaunchedEffect(env.me?.id) {
        if (env.me == null) return@LaunchedEffect
        val result = safeApiCall(env.container.json) {
            env.container.chatApi.listConversations(folder = ConversationFolderValues.INBOX, limit = 12)
        }
        if (result is ApiResult.Success) chats = result.data.items.filterNot { it.isRequest }
    }

    fun send() {
        if (sending || selected.isEmpty()) return
        sending = true
        scope.launch {
            var failed = false
            selected.forEach { id ->
                val result = safeApiCall(env.container.json) {
                    env.container.chatApi.sendMessage(id, ShareRules.request(post.id, UUID.randomUUID().toString()))
                }
                if (result is ApiResult.Failure) failed = true
            }
            sending = false
            ui.actions.recordShare(post.id)
            ui.actions.show(FeedMessage.Text(if (failed) R.string.feed_share_send_failed else R.string.feed_share_sent))
            ui.dismiss()
        }
    }

    FeedSheet(env.snackbar, ui::dismiss) {
        Text(
            stringResource(R.string.feed_share_title),
            style = MaterialTheme.typography.titleMedium,
            color = colors.textPrimary,
            modifier = Modifier.padding(horizontal = ZolieSpacing.lg)
        )
        if (chats.isNotEmpty()) {
            Spacer(Modifier.height(ZolieSpacing.md))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = ZolieSpacing.lg)) {
                ChatIcon(unread = false, contentDescription = null, tint = colors.brandPrimary, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(ZolieSpacing.xs))
                Text(stringResource(R.string.feed_share_in_chat), style = MaterialTheme.typography.labelLarge, color = colors.textSecondary)
            }
            Spacer(Modifier.height(ZolieSpacing.sm))
            LazyRow(
                contentPadding = PaddingValues(horizontal = ZolieSpacing.lg),
                horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.md)
            ) {
                items(chats, key = { it.id }) { chat ->
                    val name = if (chat.type == ConversationTypeValues.GROUP) chat.title.orEmpty() else chat.otherUser?.displayName.orEmpty()
                    val avatar = if (chat.type == ConversationTypeValues.GROUP) chat.avatarUrl else chat.otherUser?.avatarUrl
                    val checked = chat.id in selected
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .width(68.dp)
                            .clip(CircleShape)
                            .clickable { selected = ShareRules.toggle(selected, chat.id) }
                    ) {
                        Box {
                            Box(
                                Modifier
                                    .border(2.dp, if (checked) Brush.linearGradient(listOf(colors.brandAccent, colors.brandPrimary)) else Brush.linearGradient(listOf(colors.borderSubtle, colors.borderSubtle)), CircleShape)
                                    .padding(3.dp)
                            ) { UserAvatarCircle(avatarUrl = avatar, displayName = name, size = 52.dp) }
                            if (checked) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.align(Alignment.BottomEnd).size(20.dp).clip(CircleShape).background(colors.brandPrimary)
                                ) { Icon(ZolieIcons.Check, contentDescription = null, tint = colors.brandOnPrimary, modifier = Modifier.size(14.dp)) }
                            }
                        }
                        Text(name, style = MaterialTheme.typography.labelSmall, color = colors.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (selected.isNotEmpty()) {
                ZolieButton(
                    text = stringResource(R.string.feed_share_send),
                    onClick = ::send,
                    loading = sending,
                    enabled = !sending,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm)
                )
            }
        }
        Spacer(Modifier.height(ZolieSpacing.md))
        Row(
            horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.xl),
            modifier = Modifier.padding(horizontal = ZolieSpacing.lg)
        ) {
            ShareAction(ZolieIcons.Link, stringResource(R.string.feed_share_copy)) {
                ui.copyLink(post.id)
                ui.dismiss()
            }
            ShareAction(Icons.Outlined.IosShare, stringResource(R.string.feed_share_more)) {
                ui.dismiss()
                ui.shareExternally(post)
            }
        }
        Spacer(Modifier.height(ZolieSpacing.lg))
    }
}

@Composable
private fun ShareAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    val colors = ZolieTheme.colors
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.width(72.dp).clip(CircleShape).clickable(onClick = onClick).padding(vertical = ZolieSpacing.xs)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(52.dp).clip(CircleShape).background(colors.brandPrimaryContainer)
        ) { Icon(icon, contentDescription = null, tint = colors.brandPrimary) }
        Spacer(Modifier.height(ZolieSpacing.xs))
        Text(label, style = MaterialTheme.typography.labelSmall, color = colors.textSecondary, maxLines = 1)
    }
}
