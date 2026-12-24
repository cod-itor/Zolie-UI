package com.zolie.app.core.push

import androidx.core.graphics.drawable.toBitmap
import android.graphics.Bitmap
import androidx.core.graphics.drawable.IconCompat
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.runBlocking
import com.zolie.app.feature.bubbles.ChatBubbles
import com.zolie.app.feature.bubbles.BubbleSettingsStore
import com.zolie.app.feature.bubbles.BubbleSettings
import com.zolie.app.feature.bubbles.BubbleRules
import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import com.zolie.app.MainActivity
import com.zolie.app.R
import java.util.Locale

class PushNotifier(private val context: Context) {

    fun ensureChannels(localizedContext: Context = context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val messages = NotificationChannel(
            CHANNEL_MESSAGES,
            localizedContext.getString(R.string.notification_channel_messages),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = localizedContext.getString(R.string.notification_channel_messages_desc)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) setAllowBubbles(true)
        }
        val activity = NotificationChannel(
            CHANNEL_ACTIVITY,
            localizedContext.getString(R.string.notification_channel_activity),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = localizedContext.getString(R.string.notification_channel_activity_desc)
        }
        manager.createNotificationChannels(listOf(messages, activity))
    }

    fun show(payload: PushPayload, locale: Locale? = null) {
        val localized = localizedContext(locale)
        ensureChannels(localized)
        if (!canPostNotifications()) return
        when (payload.kind) {
            PushKind.MESSAGE -> showMessage(payload, localized)
            PushKind.MESSAGE_REQUEST -> showRequest(payload, localized)
            PushKind.ACTIVITY, PushKind.REEL -> showActivity(payload, localized)
        }
    }

    fun canPostNotifications(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return false
        }
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun showMessage(payload: PushPayload, localized: Context) {
        val conversationKey = payload.conversationId ?: payload.messageId ?: payload.type
        val notificationId = conversationKey.hashCode()
        val title = payload.title ?: localized.getString(R.string.app_name)
        val body = payload.body.orEmpty()
        val self = Person.Builder().setName(localized.getString(R.string.notification_you)).build()
        val avatar = payload.avatarUrl?.let(::loadAvatar)
        val round = avatar?.let { ChatBubbles.circle(it) }
        val sender = Person.Builder().setName(title).apply { round?.let { setIcon(IconCompat.createWithBitmap(it)) } }.build()
        val style = findActive(TAG_CHAT, notificationId)
            ?.let { NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(it) }
            ?: NotificationCompat.MessagingStyle(self)
        style.addMessage(body, System.currentTimeMillis(), sender)
        val builder = baseBuilder(CHANNEL_MESSAGES, payload, notificationId)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(style)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setGroup(GROUP_MESSAGES)
            .addExtras(conversationExtras(payload.conversationId))
        round?.let { builder.setLargeIcon(it) }
        val bubbles = bubbleSettings()
        val conversationId = payload.conversationId
        if (conversationId != null && BubbleRules.shouldBubble(bubbles, payload.kind, conversationId, Build.VERSION.SDK_INT)) {
            runCatching { ChatBubbles.apply(context, builder, bubbles, conversationId, title, style, avatar) }
        }
        val notification = builder.build()
        post(TAG_CHAT, notificationId, notification)
        refreshSummary(GROUP_MESSAGES, localized)
    }

    private fun showRequest(payload: PushPayload, localized: Context) {
        val key = "request:" + (payload.conversationId ?: payload.title ?: payload.type)
        val notificationId = key.hashCode()
        val title = payload.title ?: localized.getString(R.string.app_name)
        val body = payload.body ?: localized.getString(R.string.notification_request_body)
        val requester = payload.avatarUrl?.let(::loadAvatar)?.let { ChatBubbles.circle(it) }
        val notification = baseBuilder(CHANNEL_MESSAGES, payload, notificationId)
            .apply { requester?.let { setLargeIcon(it) } }
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setGroup(GROUP_MESSAGES)
            .addExtras(conversationExtras(payload.conversationId))
            .build()
        post(TAG_REQUEST, notificationId, notification)
        refreshSummary(GROUP_MESSAGES, localized)
    }

    private fun showActivity(payload: PushPayload, localized: Context) {
        val key = payload.notificationId
            ?: payload.reelId?.let { "reel:$it:${payload.type}" }
            ?: "${payload.type}:${System.currentTimeMillis()}"
        val notificationId = key.hashCode()
        // The server sends no words with these two, only the Clip's id.
        val (ownTitle, ownBody) = when (payload.type) {
            PushPayload.TYPE_REEL_READY -> R.string.people_clip_ready to R.string.people_clip_ready_body
            PushPayload.TYPE_UPLOAD_FAILED -> R.string.people_clip_process_failed to R.string.people_clip_process_failed_body
            else -> null to null
        }
        val title = payload.title ?: localized.getString(ownTitle ?: R.string.app_name)
        val body = payload.body ?: ownBody?.let(localized::getString).orEmpty()
        val notification = baseBuilder(CHANNEL_ACTIVITY, payload, notificationId)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_SOCIAL)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setGroup(GROUP_ACTIVITY)
            .build()
        post(TAG_ACTIVITY, notificationId, notification)
        refreshSummary(GROUP_ACTIVITY, localized)
    }

    /**
     * Our own group summary, so a bundled stack opens the right screen. Without it Android builds an
     * automatic summary that launches the app's home screen.
     */
    private fun refreshSummary(group: String, localized: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val children = runCatching {
            manager.activeNotifications.filter {
                it.notification.group == group && it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0
            }
        }.getOrDefault(emptyList())
        val summaryId = group.hashCode()
        if (children.size < 2) {
            NotificationManagerCompat.from(context).cancel(TAG_SUMMARY, summaryId)
            return
        }
        val messages = group == GROUP_MESSAGES
        val conversations = children.mapNotNull { PushIntents.conversationIdOf(it.notification) }.distinct()
        val payload = PushNotifierRules.summaryPayload(messages, conversations)
        val style = NotificationCompat.InboxStyle()
        children.take(MAX_SUMMARY_LINES).forEach { child ->
            val extras = child.notification.extras
            val title = extras.getCharSequence(Notification.EXTRA_TITLE)
            val text = extras.getCharSequence(Notification.EXTRA_TEXT)
            style.addLine(listOfNotNull(title, text).joinToString(": "))
        }
        val summaryTitle = localized.resources.getQuantityString(
            if (messages) R.plurals.notification_summary_chats else R.plurals.notification_summary_activity,
            children.size,
            children.size
        )
        val summary = baseBuilder(if (messages) CHANNEL_MESSAGES else CHANNEL_ACTIVITY, payload, summaryId)
            .setContentTitle(summaryTitle)
            .setStyle(style.setSummaryText(summaryTitle))
            .setGroup(group)
            .setGroupSummary(true)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .setSilent(true)
            .build()
        post(TAG_SUMMARY, summaryId, summary)
    }

    private fun baseBuilder(channelId: String, payload: PushPayload, requestCode: Int): NotificationCompat.Builder =
        NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_zolie)
            .setColor(ContextCompat.getColor(context, R.color.notification_accent))
            .setAutoCancel(true)
            .setContentIntent(openAppIntent(payload, requestCode))

    private fun openAppIntent(payload: PushPayload, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            PushIntents.write(this, payload)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private val bubbleStore by lazy { BubbleSettingsStore(context) }
    private val avatarCache = android.util.LruCache<String, Bitmap>(AVATAR_CACHE_SIZE)

    /** Downloads a chat picture for the notification; a short wait so a slow network never blocks the push. */
    private fun loadAvatar(url: String): Bitmap? {
        avatarCache.get(url)?.let { return it }
        val bitmap: Bitmap? = runCatching<Bitmap?> {
            runBlocking {
                withTimeoutOrNull(AVATAR_TIMEOUT_MS) {
                    val request = coil.request.ImageRequest.Builder(context)
                        .data(url)
                        .size(AVATAR_PX)
                        .allowHardware(false)
                        .build()
                    val result = coil.Coil.imageLoader(context).execute(request)
                    (result as? coil.request.SuccessResult)?.drawable?.toBitmap()
                }
            }
        }.getOrNull()
        if (bitmap != null) avatarCache.put(url, bitmap)
        return bitmap
    }

    private fun bubbleSettings(): BubbleSettings = runCatching {
        runBlocking { withTimeoutOrNull(BUBBLE_READ_TIMEOUT_MS) { bubbleStore.current() } }
    }.getOrNull() ?: BubbleSettings()

    /** Posts a sample bubble from a local, made-up conversation so people can see how bubbles look. */
    fun postBubblePreview(settings: BubbleSettings) {
        ensureChannels()
        if (!canPostNotifications() || !BubbleRules.supported(Build.VERSION.SDK_INT)) return
        val id = BubbleRules.PREVIEW_CONVERSATION
        val name = context.getString(R.string.bubbles_preview_name)
        val style = ChatBubbles.previewMessageStyle(context)
        val open = PendingIntent.getActivity(
            context,
            id.hashCode(),
            com.zolie.app.feature.bubbles.BubbleActivity.intent(context, id, name),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val builder = NotificationCompat.Builder(context, CHANNEL_MESSAGES)
            .setSmallIcon(R.drawable.ic_stat_zolie)
            .setColor(ContextCompat.getColor(context, R.color.notification_accent))
            .setContentTitle(name)
            .setContentText(context.getString(R.string.bubbles_preview_message))
            .setContentIntent(open)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
        ChatBubbles.apply(context, builder, settings.copy(enabled = true), id, name, style)
        post(TAG_PREVIEW, id.hashCode(), builder.build())
    }

    private fun conversationExtras(conversationId: String?): android.os.Bundle =
        android.os.Bundle().apply { conversationId?.let { putString(PushIntents.NOTIFICATION_CONVERSATION, it) } }

    private fun findActive(tag: String, id: Int): Notification? {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return null
        return runCatching {
            manager.activeNotifications.firstOrNull { it.tag == tag && it.id == id }?.notification
        }.getOrNull()
    }

    private fun post(tag: String, id: Int, notification: Notification) {
        if (!canPostNotifications()) return
        try {
            NotificationManagerCompat.from(context).notify(tag, id, notification)
        } catch (_: SecurityException) {
        }
    }

    private fun localizedContext(locale: Locale?): Context {
        if (locale == null) return context
        val configuration = Configuration(context.resources.configuration).apply { setLocale(locale) }
        return context.createConfigurationContext(configuration)
    }

    companion object {
        const val CHANNEL_MESSAGES = "messages"
        const val CHANNEL_ACTIVITY = "activity"
        private const val TAG_CHAT = "zolie_chat"
        private const val TAG_ACTIVITY = "zolie_activity"
        private const val TAG_REQUEST = "zolie_request"
        private const val TAG_SUMMARY = "zolie_summary"
        private const val TAG_PREVIEW = "zolie_bubble_preview"
        private const val BUBBLE_READ_TIMEOUT_MS = 800L
        private const val AVATAR_TIMEOUT_MS = 2_000L
        private const val AVATAR_PX = 256
        private const val AVATAR_CACHE_SIZE = 24
        const val GROUP_MESSAGES = "zolie_group_messages"
        const val GROUP_ACTIVITY = "zolie_group_activity"
        private const val MAX_SUMMARY_LINES = 5
    }
}

object PushNotifierRules {
    /** What tapping a bundled stack opens: the one chat when all are from it, otherwise the inbox or notifications. */
    fun summaryPayload(messages: Boolean, conversationIds: List<String>): PushPayload = when {
        !messages -> PushPayload(type = PushPayload.TYPE_ACTIVITY_SUMMARY)
        conversationIds.size == 1 -> PushPayload(type = PushPayload.TYPE_MESSAGES_SUMMARY, conversationId = conversationIds.first())
        else -> PushPayload(type = PushPayload.TYPE_MESSAGES_SUMMARY)
    }
}
