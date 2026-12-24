package com.zolie.app.core.network.dto

import kotlinx.serialization.Serializable

object NotificationTypeValues {
    const val FOLLOW = "follow"
    const val FOLLOW_REQUEST = "follow_request"
    const val FOLLOW_ACCEPTED = "follow_accepted"
    const val POST_LIKE = "post_like"
    const val REEL_LIKE = "reel_like"
    const val COMMENT = "comment"
    const val COMMENT_LIKE = "comment_like"
    const val MENTION = "mention"
    const val MATCH = "match"
    const val DATING_INTRO = "dating_intro"
    const val MESSAGE = "message"
    const val STORY_REPLY = "story_reply"
    const val STICKER_RESPONSE = "sticker_response"
    const val COUNTDOWN_ENDED = "countdown_ended"
    const val EVENT_REMINDER = "event_reminder"
    const val REPORT_RESOLVED = "report_resolved"
    const val MODERATION_NOTICE = "moderation_notice"
    const val LOGIN_ALERT = "login_alert"
    const val DATA_EXPORT_READY = "data_export_ready"
    const val ACCOUNT_VERIFIED = "account_verified"
    const val ACCOUNT_RESTORED = "account_restored"
}

object NotificationTargetValues {
    const val USER = "user"
    const val POST = "post"
    const val REEL = "reel"
    const val COMMENT = "comment"
    const val STORY = "story"
    const val STORY_STICKER = "story_sticker"
    const val MATCH = "match"
    const val CONVERSATION = "conversation"
    const val REPORT = "report"
    const val EVENT = "event"
    const val LOGIN = "login"
    const val DATA_EXPORT = "data_export"
}

@Serializable
data class NotificationDto(
    val id: String,
    val type: String,
    val actor: UserSummaryDto? = null,
    val actors: List<UserSummaryDto> = emptyList(),
    val actorCount: Long? = null,
    val targetType: String? = null,
    val targetId: String? = null,
    val postId: String? = null,
    val reelId: String? = null,
    val storyId: String? = null,
    val read: Boolean = false,
    val createdAt: String
)

@Serializable
data class NotificationUnreadCountDto(
    val unreadCount: Long = 0
)

@Serializable
data class MarkNotificationsReadRequestDto(
    val upToId: String? = null
)

@Serializable
data class NotificationPreferencesDto(
    val follows: Boolean,
    val likes: Boolean,
    val comments: Boolean,
    val mentions: Boolean,
    val matches: Boolean,
    val messages: Boolean,
    val storyInteractions: Boolean,
    val events: Boolean,
    val pausedUntil: String? = null
)

@Serializable
data class UpdateNotificationPreferencesRequestDto(
    val follows: Boolean? = null,
    val likes: Boolean? = null,
    val comments: Boolean? = null,
    val mentions: Boolean? = null,
    val matches: Boolean? = null,
    val messages: Boolean? = null,
    val storyInteractions: Boolean? = null,
    val events: Boolean? = null,
    val pausedUntil: String? = null
)
