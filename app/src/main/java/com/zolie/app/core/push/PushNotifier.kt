package com.zolie.app.core.push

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
        val sender = Person.Builder().setName(title).build()
        val style = findActive(TAG_CHAT, notificationId)
            ?.let { NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(it) }
            ?: NotificationCompat.MessagingStyle(self)
        style.addMessage(body, System.currentTimeMillis(), sender)
        val notification = baseBuilder(CHANNEL_MESSAGES, payload, notificationId)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(style)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        post(TAG_CHAT, notificationId, notification)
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
            .build()
        post(TAG_ACTIVITY, notificationId, notification)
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
    }
}
