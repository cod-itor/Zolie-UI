package com.zolie.app.feature.bubbles

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import androidx.core.content.LocusIdCompat
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.IconCompat
import androidx.core.graphics.drawable.toBitmap
import com.zolie.app.R

/** Builds Android's native chat bubbles for message notifications. */
object ChatBubbles {
    private const val ICON_PX = 192

    fun bubblesAllowedBySystem(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || !BubbleRules.supported(Build.VERSION.SDK_INT)) return false
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            manager.bubblePreference != NotificationManager.BUBBLE_PREFERENCE_NONE
        } else {
            @Suppress("DEPRECATION")
            manager.areBubblesAllowed()
        }
    }

    fun systemSettingsIntent(context: Context): Intent =
        Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_BUBBLE_SETTINGS)
            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)

    /** Adds the shortcut, person and bubble metadata to a message notification. */
    fun apply(
        context: Context,
        builder: NotificationCompat.Builder,
        settings: BubbleSettings,
        conversationId: String,
        title: String,
        style: NotificationCompat.MessagingStyle,
        avatar: Bitmap? = null
    ): NotificationCompat.Builder {
        val icon = IconCompat.createWithAdaptiveBitmap(icon(context, title, settings, avatar))
        val person = Person.Builder().setName(title).setIcon(icon).setKey(conversationId).setImportant(true).build()
        val shortcutId = shortcutId(conversationId)
        val launch = BubbleActivity.intent(context, conversationId, title).setAction(Intent.ACTION_VIEW)
        val shortcut = ShortcutInfoCompat.Builder(context, shortcutId)
            .setLongLived(true)
            .setShortLabel(title)
            .setIcon(icon)
            .setPerson(person)
            .setIntent(launch)
            .setLocusId(LocusIdCompat(shortcutId))
            .setCategories(setOf("com.zolie.app.category.CHAT"))
            .build()
        runCatching { ShortcutManagerCompat.pushDynamicShortcut(context, shortcut) }

        val bubbleIntent = PendingIntent.getActivity(
            context,
            shortcutId.hashCode(),
            BubbleActivity.intent(context, conversationId, title),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        )
        val metadata = NotificationCompat.BubbleMetadata.Builder(bubbleIntent, icon)
            .setDesiredHeight(560)
            .setAutoExpandBubble(false)
            .setSuppressNotification(!settings.unreadDot)
            .build()
        return builder
            .setShortcutId(shortcutId)
            .setLocusId(LocusIdCompat(shortcutId))
            .setBubbleMetadata(metadata)
            .addPerson(person)
            .setStyle(style)
    }

    fun shortcutId(conversationId: String) = "chat_$conversationId"

    /** Adaptive icon: initials on the brand gradient, with the chosen ring and optional logo badge. */
    fun icon(context: Context, name: String, settings: BubbleSettings, avatar: Bitmap? = null): Bitmap {
        val size = ICON_PX
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        val center = size / 2f
        val safe = size * 0.33f
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        if (avatar != null) {
            canvas.drawBitmap(avatar, centerCropSource(avatar), android.graphics.RectF(0f, 0f, size.toFloat(), size.toFloat()), Paint(Paint.FILTER_BITMAP_FLAG))
        } else {
            paint.shader = LinearGradient(0f, 0f, size.toFloat(), size.toFloat(), 0xFFB78CFF.toInt(), 0xFF7B2FF2.toInt(), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, size.toFloat(), size.toFloat(), paint)
            paint.shader = null
        }
        if (settings.style != BubbleIconStyle.PLAIN) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = size * 0.035f
            paint.color = settings.accentColor
            canvas.drawCircle(center, center, safe + size * 0.04f, paint)
            paint.color = 0xFFFFFFFF.toInt()
            paint.strokeWidth = size * 0.015f
            canvas.drawCircle(center, center, safe - size * 0.005f, paint)
            paint.style = Paint.Style.FILL
        }
        if (avatar == null) {
            paint.color = 0xFFFFFFFF.toInt()
            paint.textAlign = Paint.Align.CENTER
            paint.typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            paint.textSize = size * 0.22f
            val text = BubbleRules.initials(name)
            canvas.drawText(text, center, center - (paint.descent() + paint.ascent()) / 2f, paint)
        }
        if (settings.style == BubbleIconStyle.RING_LOGO) {
            val logo = ContextCompat.getDrawable(context, R.drawable.ic_zolie_logo)?.toBitmap(48, 48)
            if (logo != null) {
                val badge = size * 0.13f
                val bx = center + safe * 0.62f
                val by = center + safe * 0.62f
                paint.color = 0xFFFFFFFF.toInt()
                canvas.drawCircle(bx, by, badge + 3f, paint)
                canvas.drawBitmap(logo, null, android.graphics.RectF(bx - badge, by - badge, bx + badge, by + badge), null)
            }
        }
        return bitmap
    }

    /** A round copy for the notification's large icon and the sender's Person icon. */
    fun circle(source: Bitmap, sizePx: Int = 128): Bitmap {
        val out = createBitmap(sizePx, sizePx)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawCircle(sizePx / 2f, sizePx / 2f, sizePx / 2f, paint)
        paint.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(source, centerCropSource(source), android.graphics.RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat()), paint)
        return out
    }

    private fun centerCropSource(source: Bitmap): android.graphics.Rect {
        val side = minOf(source.width, source.height)
        val left = (source.width - side) / 2
        val top = (source.height - side) / 2
        return android.graphics.Rect(left, top, left + side, top + side)
    }

    fun previewMessageStyle(context: Context): NotificationCompat.MessagingStyle {
        val me = Person.Builder().setName(context.getString(R.string.notification_you)).build()
        val friend = Person.Builder().setName(context.getString(R.string.bubbles_preview_name)).build()
        return NotificationCompat.MessagingStyle(me)
            .addMessage(context.getString(R.string.bubbles_preview_message), System.currentTimeMillis(), friend)
    }
}
