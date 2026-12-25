package com.zolie.app.core.push

import java.util.Locale

enum class PushKind {
    MESSAGE,
    MESSAGE_REQUEST,
    ACTIVITY,
    REEL
}

data class PushPayload(
    val type: String,
    val title: String? = null,
    val body: String? = null,
    val conversationId: String? = null,
    val messageId: String? = null,
    val notificationId: String? = null,
    val targetType: String? = null,
    val targetId: String? = null,
    val reelId: String? = null,
    val senderId: String? = null,
    val senderAvatarUrl: String? = null,
    val groupAvatarUrl: String? = null
) {
    /** The picture for this chat: the group's for groups, otherwise the sender's. */
    val avatarUrl: String?
        get() = groupAvatarUrl?.takeIf { it.isNotBlank() } ?: senderAvatarUrl?.takeIf { it.isNotBlank() }

    val kind: PushKind
        get() = when (type) {
            TYPE_NEW_MESSAGE, TYPE_MESSAGES_SUMMARY -> PushKind.MESSAGE
            TYPE_MESSAGE_REQUEST -> PushKind.MESSAGE_REQUEST
            TYPE_REEL_READY, TYPE_UPLOAD_FAILED -> PushKind.REEL
            else -> PushKind.ACTIVITY
        }

    fun toData(): Map<String, String> = buildMap {
        put(KEY_TYPE, type)
        title?.let { put(KEY_TITLE, it) }
        body?.let { put(KEY_BODY, it) }
        conversationId?.let { put(KEY_CONVERSATION_ID, it) }
        messageId?.let { put(KEY_MESSAGE_ID, it) }
        notificationId?.let { put(KEY_NOTIFICATION_ID, it) }
        targetType?.let { put(KEY_TARGET_TYPE, it) }
        targetId?.let { put(KEY_TARGET_ID, it) }
        reelId?.let { put(KEY_REEL_ID, it) }
        senderId?.let { put(KEY_SENDER_ID, it) }
        senderAvatarUrl?.let { put(KEY_SENDER_AVATAR, it) }
        groupAvatarUrl?.let { put(KEY_GROUP_AVATAR, it) }
    }

    companion object {
        /**
         * Whether a push becomes a phone notification. While Zolie is on screen (foreground importance, 100 or
         * lower) the in-app banner shows it instead.
         */
        fun showWhileImportance(importance: Int): Boolean = importance > FOREGROUND_IMPORTANCE

        private const val FOREGROUND_IMPORTANCE = 100

        const val TYPE_NEW_MESSAGE = "new_message"
        const val TYPE_MESSAGE_REQUEST = "message_request"
        const val TYPE_MESSAGES_SUMMARY = "zolie_messages_summary"
        const val TYPE_ACTIVITY_SUMMARY = "zolie_activity_summary"
        const val TYPE_REEL_READY = "reel_ready"
        const val TYPE_UPLOAD_FAILED = "upload_failed"

        const val KEY_TYPE = "type"
        const val KEY_TITLE = "title"
        const val KEY_BODY = "body"
        const val KEY_CONVERSATION_ID = "conversationId"
        const val KEY_MESSAGE_ID = "messageId"
        const val KEY_NOTIFICATION_ID = "notificationId"
        const val KEY_TARGET_TYPE = "targetType"
        const val KEY_TARGET_ID = "targetId"
        const val KEY_REEL_ID = "reelId"
        const val KEY_SENDER_ID = "senderId"
        const val KEY_SENDER_AVATAR = "senderAvatarUrl"
        const val KEY_GROUP_AVATAR = "groupAvatarUrl"

        fun fromData(data: Map<String, String>): PushPayload? {
            fun value(key: String): String? = data[key]?.trim()?.takeIf { it.isNotEmpty() }
            val type = value(KEY_TYPE)?.lowercase(Locale.US) ?: return null
            return PushPayload(
                type = type,
                title = value(KEY_TITLE),
                body = value(KEY_BODY),
                conversationId = value(KEY_CONVERSATION_ID),
                messageId = value(KEY_MESSAGE_ID),
                notificationId = value(KEY_NOTIFICATION_ID),
                targetType = value(KEY_TARGET_TYPE),
                targetId = value(KEY_TARGET_ID),
                reelId = value(KEY_REEL_ID),
                senderId = value(KEY_SENDER_ID),
                senderAvatarUrl = value(KEY_SENDER_AVATAR),
                groupAvatarUrl = value(KEY_GROUP_AVATAR)
            )
        }
    }
}
