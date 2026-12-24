package com.zolie.app.feature.chat

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.designsystem.components.UserAvatarCircle
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.network.dto.ConversationDto
import com.zolie.app.core.network.dto.MessageDto
import com.zolie.app.core.network.dto.MessageTypeValues
import com.zolie.app.core.network.dto.ReplyPreviewDto
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PresenceAvatar(
    avatarUrl: String?,
    name: String,
    size: Dp,
    online: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = ZolieTheme.colors
    Box(modifier = modifier) {
        UserAvatarCircle(avatarUrl = avatarUrl, displayName = name, size = size)
        if (online) {
            val dot = (size.value * 0.28f).coerceIn(10f, 16f).dp
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .offset(x = 1.dp, y = 1.dp)
                    .size(dot)
                    .border(2.dp, colors.surfaceBackground, CircleShape)
                    .background(colors.statusSuccess, CircleShape)
            )
        }
    }
}

object ChatFormat {
    private const val MINUTE = 60_000L
    private const val HOUR = 60 * MINUTE
    private const val DAY = 24 * HOUR
    private const val WEEK = 7 * DAY

    fun shortTime(context: Context, iso: String?, now: Long = System.currentTimeMillis()): String {
        val millis = ChatRules.parseMillis(iso) ?: return ""
        val diff = (now - millis).coerceAtLeast(0)
        return when {
            diff < MINUTE -> context.getString(R.string.chat_time_now)
            diff < HOUR -> context.getString(R.string.chat_time_minutes, diff / MINUTE)
            diff < DAY -> context.getString(R.string.chat_time_hours, diff / HOUR)
            diff < WEEK -> context.getString(R.string.chat_time_days, diff / DAY)
            else -> SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(millis))
        }
    }

    fun clock(context: Context, iso: String?): String {
        val millis = ChatRules.parseMillis(iso) ?: return ""
        return DateFormat.getTimeFormat(context).format(Date(millis))
    }

    fun dayLabel(context: Context, dayStart: Long, now: Long = System.currentTimeMillis()): String {
        val today = ChatRules.dayStart(now)
        return when (dayStart) {
            today -> context.getString(R.string.chat_day_today)
            today - DAY -> context.getString(R.string.chat_day_yesterday)
            else -> {
                val pattern = if (now - dayStart < WEEK) "EEEE" else "EEE, d MMM yyyy"
                SimpleDateFormat(pattern, Locale.getDefault()).format(Date(dayStart))
            }
        }
    }

    fun activeLabel(context: Context, online: Boolean, lastActiveAt: String?, now: Long = System.currentTimeMillis()): String? {
        if (online) return context.getString(R.string.chat_active_now)
        val millis = ChatRules.parseMillis(lastActiveAt) ?: return null
        val diff = (now - millis).coerceAtLeast(0)
        return when {
            diff < MINUTE -> context.getString(R.string.chat_active_now)
            diff < HOUR -> context.getString(R.string.chat_active_minutes, diff / MINUTE)
            diff < DAY -> context.getString(R.string.chat_active_hours, diff / HOUR)
            diff < WEEK -> context.getString(R.string.chat_active_days, diff / DAY)
            else -> null
        }
    }

    fun preview(context: Context, message: MessageDto?, myId: String?, group: Boolean): String {
        if (message == null) return context.getString(R.string.chat_preview_start)
        val body = body(context, message)
        return when {
            message.type == MessageTypeValues.SYSTEM -> body
            message.senderId != null && message.senderId == myId -> context.getString(R.string.chat_preview_you, body)
            group && message.sender != null -> context.getString(R.string.chat_preview_named, message.sender.displayName, body)
            else -> body
        }
    }

    fun body(context: Context, message: MessageDto): String = when {
        message.removed -> context.getString(R.string.chat_message_unsent)
        message.type == MessageTypeValues.IMAGE -> message.text?.takeIf { it.isNotBlank() } ?: context.getString(R.string.chat_preview_photo)
        message.type == MessageTypeValues.VOICE -> context.getString(R.string.chat_preview_voice)
        message.type == MessageTypeValues.VIDEO -> message.text?.takeIf { it.isNotBlank() } ?: context.getString(R.string.chat_preview_video)
        message.type == MessageTypeValues.SHARED_POST -> context.getString(R.string.chat_preview_post)
        message.type == MessageTypeValues.SHARED_REEL -> context.getString(R.string.chat_preview_clip)
        message.type == MessageTypeValues.STORY_REPLY ->
            message.text?.takeIf { it.isNotBlank() }?.let { context.getString(R.string.chat_preview_story_reply, it) }
                ?: message.storyReaction ?: context.getString(R.string.chat_preview_story)
        else -> message.text.orEmpty()
    }

    fun replyBody(context: Context, reply: ReplyPreviewDto): String = when {
        reply.unavailable -> context.getString(R.string.chat_reply_unavailable)
        !reply.text.isNullOrBlank() -> reply.text
        reply.type == MessageTypeValues.VOICE -> context.getString(R.string.chat_preview_voice)
        reply.type == MessageTypeValues.VIDEO -> context.getString(R.string.chat_preview_video)
        else -> context.getString(R.string.chat_preview_photo)
    }

    fun title(context: Context, conversation: ConversationDto): String =
        ChatRules.displayName(conversation).ifBlank { context.getString(R.string.chat_group_untitled) }
}
