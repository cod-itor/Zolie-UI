package com.zolie.app.feature.notifications

import android.content.res.Resources
import com.zolie.app.R
import com.zolie.app.core.navigation.ZolieRoute
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.ConversationDto
import com.zolie.app.core.network.dto.MessageDto
import com.zolie.app.core.network.dto.MessageTypeValues
import com.zolie.app.core.network.dto.NotificationDto
import com.zolie.app.core.network.dto.NotificationPreferencesDto
import com.zolie.app.core.network.dto.NotificationTargetValues
import com.zolie.app.core.network.dto.NotificationTypeValues
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.core.ui.BannerGroup
import com.zolie.app.core.ui.InAppBanner
import com.zolie.app.feature.home.RelativeTimeFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** What the person is looking at, as far as banners care. */
data class BannerScreen(val openConversationId: String? = null, val notificationsOpen: Boolean = false)

data class BannerTarget(val route: ZolieRoute, val conversationId: String? = null)

/** Muting a person hides their posts, stories and notes, not their messages; only a muted chat is silent. */
object InAppNotificationRules {
    fun isPaused(preferences: NotificationPreferencesDto, now: Long): Boolean =
        (preferences.pausedUntil?.let(RelativeTimeFormatter::parseIsoMillis) ?: 0L) > now

    /** The same switches as Settings > Notifications. Notices about the account itself have no switch. */
    fun wants(preferences: NotificationPreferencesDto, type: String): Boolean = when (type) {
        NotificationTypeValues.FOLLOW,
        NotificationTypeValues.FOLLOW_REQUEST,
        NotificationTypeValues.FOLLOW_ACCEPTED -> preferences.follows
        NotificationTypeValues.POST_LIKE,
        NotificationTypeValues.REEL_LIKE,
        NotificationTypeValues.COMMENT_LIKE -> preferences.likes
        NotificationTypeValues.COMMENT -> preferences.comments
        NotificationTypeValues.MENTION -> preferences.mentions
        NotificationTypeValues.MATCH,
        NotificationTypeValues.DATING_INTRO -> preferences.matches
        NotificationTypeValues.MESSAGE -> preferences.messages
        NotificationTypeValues.STORY_REPLY,
        NotificationTypeValues.STICKER_RESPONSE,
        NotificationTypeValues.COUNTDOWN_ENDED -> preferences.storyInteractions
        NotificationTypeValues.EVENT_REMINDER -> preferences.events
        else -> true
    }

    fun showsMessage(
        message: MessageDto,
        conversation: ConversationDto,
        myId: String,
        preferences: NotificationPreferencesDto,
        screen: BannerScreen,
        now: Long
    ): Boolean = isFromSomeoneElse(message, myId) &&
        message.conversationId != screen.openConversationId &&
        !conversation.muted &&
        preferences.messages &&
        !isPaused(preferences, now)

    fun isFromSomeoneElse(message: MessageDto, myId: String): Boolean =
        message.senderId != null && message.senderId != myId && message.type != MessageTypeValues.SYSTEM && !message.removed

    fun showsActivity(
        notification: NotificationDto,
        preferences: NotificationPreferencesDto,
        screen: BannerScreen,
        now: Long
    ): Boolean = !notification.read &&
        // The message itself already brings a banner.
        notification.type != NotificationTypeValues.MESSAGE &&
        !screen.notificationsOpen &&
        !(notification.targetType == NotificationTargetValues.CONVERSATION && notification.targetId != null && notification.targetId == screen.openConversationId) &&
        wants(preferences, notification.type) &&
        !isPaused(preferences, now)

    /** A story reply arrives both as a message and as a notification; one key makes them one banner. */
    fun messageKey(message: MessageDto): String =
        if (message.type == MessageTypeValues.STORY_REPLY) storyKey(message.senderId) else "chat:${message.conversationId}"

    fun activityKey(notification: NotificationDto): String =
        if (notification.type == NotificationTypeValues.STORY_REPLY && notification.actor != null) storyKey(notification.actor.id)
        else "activity:${notification.id}"

    /** Where a tap goes. Several at once open the one chat they share, the inbox, or the notification list. */
    fun route(group: BannerGroup<BannerTarget>): ZolieRoute =
        group.single?.target?.route ?: if (group.allMessages) ZolieRoute.Inbox else ZolieRoute.Notifications

    private fun storyKey(senderId: String?) = "story:$senderId"
}

/** What the banners need to look up. Each call is only made when a banner may really be shown. */
interface InAppNotificationSource {
    suspend fun preferences(): ApiResult<NotificationPreferencesDto>
    suspend fun conversation(id: String): ApiResult<ConversationDto>
    suspend fun thumbnail(notification: NotificationDto): String?
}

/**
 * Turns realtime events into in-app banners while the app is open (the server sends no push then).
 * If the settings can't be loaded the banner is left out rather than shown against someone's wishes;
 * the unread badges still count it.
 */
class InAppNotifications(
    private val myId: String,
    private val source: InAppNotificationSource,
    private val text: InAppNotificationText,
    private val screen: () -> BannerScreen,
    private val show: (InAppBanner<BannerTarget>, arrivedAt: Long) -> Unit,
    private val clock: () -> Long,
    private val wallClock: () -> Long = System::currentTimeMillis
) {
    private val preferences = Fresh(clock) { source.preferences() }
    private val seen = LinkedHashSet<String>()
    private var arrivals = 0L

    fun start(scope: CoroutineScope, events: Flow<RealtimeEvent>) {
        scope.launch {
            events.collect { event ->
                when (event) {
                    is RealtimeEvent.NewMessage -> if (isNew(event.message.id)) {
                        val order = ++arrivals
                        launch { onMessage(event.message, order) }
                    }
                    is RealtimeEvent.Notification -> if (isNew(event.notification.id)) launch { onActivity(event.notification) }
                    else -> Unit
                }
            }
        }
    }

    private suspend fun onMessage(message: MessageDto, order: Long) {
        val arrivedAt = clock()
        if (!InAppNotificationRules.isFromSomeoneElse(message, myId) || message.conversationId == screen().openConversationId) return
        val prefs = preferences.get() ?: return
        // Asked every time: the chat may just have been muted, or a request accepted.
        val conversation = (source.conversation(message.conversationId) as? ApiResult.Success)?.data ?: return
        if (!InAppNotificationRules.showsMessage(message, conversation, myId, prefs, screen(), wallClock())) return
        show(
            InAppBanner(
                key = InAppNotificationRules.messageKey(message),
                isMessage = true,
                title = text.messageTitle(message, conversation),
                // A stranger's words stay hidden until the request is opened.
                body = if (conversation.isRequest) text.requestBody() else text.messageBody(message, conversation),
                avatarUrl = text.messageAvatar(message, conversation),
                target = BannerTarget(ZolieRoute.Conversation(message.conversationId), message.conversationId),
                order = order
            ),
            arrivedAt
        )
    }

    private suspend fun onActivity(notification: NotificationDto) {
        val arrivedAt = clock()
        val prefs = preferences.get() ?: return
        if (!InAppNotificationRules.showsActivity(notification, prefs, screen(), wallClock())) return
        val thumbnail = withTimeoutOrNull(THUMBNAIL_WAIT_MS) { source.thumbnail(notification) }
        if (screen().notificationsOpen) return
        val (title, body) = text.activity(notification)
        show(
            InAppBanner(
                key = InAppNotificationRules.activityKey(notification),
                isMessage = false,
                title = title,
                body = body,
                avatarUrl = notification.actor?.avatarUrl,
                thumbnailUrl = thumbnail,
                target = BannerTarget(
                    notification.route(),
                    notification.targetId.takeIf { notification.targetType == NotificationTargetValues.CONVERSATION }
                )
            ),
            arrivedAt
        )
    }

    private fun isNew(id: String): Boolean {
        if (!seen.add(id)) return false
        if (seen.size > MAX_SEEN) seen.remove(seen.first())
        return true
    }

    private companion object {
        const val THUMBNAIL_WAIT_MS = 1_200L
        const val MAX_SEEN = 100
    }
}

/** Keeps a loaded value for a short while, so a burst of events asks the server once. */
private class Fresh<T>(private val clock: () -> Long, private val load: suspend () -> ApiResult<T>) {
    private val mutex = Mutex()
    private var value: T? = null
    private var loadedAt = 0L

    suspend fun get(): T? = mutex.withLock {
        if (value == null || clock() - loadedAt > FRESH_MS) {
            (load() as? ApiResult.Success)?.let {
                value = it.data
                loadedAt = clock()
            }
        }
        value
    }

    private companion object {
        const val FRESH_MS = 20_000L
    }
}

interface InAppNotificationText {
    fun messageTitle(message: MessageDto, conversation: ConversationDto): String
    fun messageBody(message: MessageDto, conversation: ConversationDto): String
    fun messageAvatar(message: MessageDto, conversation: ConversationDto): String?
    fun requestBody(): String

    /** Title and body. Together they read like the row in the notification list. */
    fun activity(notification: NotificationDto): Pair<String, String>
}

/** The notification list's sentence, with the name moved into the title when the sentence starts with it. */
fun activityBannerText(resources: Resources, notification: NotificationDto): Pair<String, String> {
    val appName = resources.getString(R.string.app_name)
    val sentence = notificationSentence(notification.type, notification.targetType)
    if (!sentence.namesActor) return appName to resources.getString(sentence.textRes)
    val who = when (val who = notificationWho(notification)) {
        NotificationWho.Someone -> resources.getString(R.string.notif_someone)
        is NotificationWho.One -> who.name
        is NotificationWho.Two -> resources.getString(R.string.notif_who_two, who.first, who.second)
        is NotificationWho.Many -> resources.getQuantityString(R.plurals.notif_who_others, who.others, who.first, who.others)
    }
    return splitActivityText(who, resources.getString(sentence.textRes, who))
}

fun splitActivityText(who: String, sentence: String): Pair<String, String> =
    who to if (sentence.startsWith(who)) sentence.removePrefix(who).trim() else sentence
