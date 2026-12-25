package com.zolie.app.feature.notifications

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.zolie.app.R
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.navigation.ZolieRoute
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.ConversationDto
import com.zolie.app.core.network.dto.MessageDto
import com.zolie.app.core.network.dto.NotificationDto
import com.zolie.app.core.network.dto.NotificationTargetValues
import com.zolie.app.core.network.safeApiCall
import com.zolie.app.core.ui.InAppBannerHost
import com.zolie.app.core.ui.InAppBannerState
import com.zolie.app.feature.chat.ChatFormat
import com.zolie.app.feature.chat.ChatRules
import com.zolie.app.feature.media.previewUrl

/** The chat thread on top of the chat screens, or null. Set by ChatHost. */
object OpenChat {
    var conversationId by mutableStateOf<String?>(null)
}

/** In-app banners for the signed-in person. Put it on top of everything in the shell. */
@Composable
fun InAppNotificationsHost(
    container: AppContainer,
    myId: String,
    screen: BannerScreen,
    blocked: Boolean,
    onOpenRoute: (ZolieRoute) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val currentContext by rememberUpdatedState(context)
    val currentScreen by rememberUpdatedState(screen)
    val state = remember(myId) { InAppBannerState<BannerTarget>() }
    LaunchedEffect(container, myId) {
        InAppNotifications(
            myId = myId,
            source = ServerNotificationSource(container),
            text = LocalizedNotificationText(myId) { currentContext },
            screen = { currentScreen },
            show = state::add,
            clock = SystemClock::elapsedRealtime
        ).start(this, container.realtime.events)
    }
    LaunchedEffect(screen) {
        state.remove { banner ->
            (screen.openConversationId != null && banner.target.conversationId == screen.openConversationId) ||
                (screen.notificationsOpen && !banner.isMessage)
        }
    }
    InAppBannerHost(state, blocked, onOpen = { onOpenRoute(InAppNotificationRules.route(it)) }, modifier = modifier)
}

private class ServerNotificationSource(private val container: AppContainer) : InAppNotificationSource {
    override suspend fun preferences() = safeApiCall(container.json) { container.notificationsApi.getPreferences() }

    override suspend fun conversation(id: String) = safeApiCall(container.json) { container.chatApi.getConversation(id) }

    override suspend fun thumbnail(notification: NotificationDto): String? {
        val postId = notification.postId ?: notification.targetId.takeIf { notification.targetType == NotificationTargetValues.POST }
        val reelId = notification.reelId ?: notification.targetId.takeIf { notification.targetType == NotificationTargetValues.REEL }
        // Only decoration: without it the banner simply has no picture.
        val result = when {
            postId != null -> safeApiCall(container.json) { container.postsApi.getPost(postId).media.firstOrNull()?.previewUrl.orEmpty() }
            reelId != null -> safeApiCall(container.json) { container.reelsApi.getReel(reelId).thumbnailUrl.orEmpty() }
            else -> return null
        }
        return (result as? ApiResult.Success)?.data?.takeIf { it.isNotBlank() }
    }
}

private class LocalizedNotificationText(private val myId: String, private val context: () -> Context) : InAppNotificationText {
    override fun messageTitle(message: MessageDto, conversation: ConversationDto): String =
        if (ChatRules.isGroup(conversation)) ChatFormat.title(context(), conversation)
        else message.sender?.displayName?.ifBlank { null } ?: ChatFormat.title(context(), conversation)

    override fun messageBody(message: MessageDto, conversation: ConversationDto): String =
        ChatFormat.preview(context(), message, myId, group = ChatRules.isGroup(conversation))

    override fun messageAvatar(message: MessageDto, conversation: ConversationDto): String? =
        if (ChatRules.isGroup(conversation)) conversation.avatarUrl else message.sender?.avatarUrl ?: ChatRules.avatarUrl(conversation)

    override fun requestBody(): String = context().getString(R.string.notification_request_body)

    override fun activity(notification: NotificationDto) = activityBannerText(context().resources, notification)
}
