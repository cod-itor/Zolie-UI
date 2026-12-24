package com.zolie.app.core.network.dto

import kotlinx.serialization.Serializable

object ConversationTypeValues {
    const val REGULAR = "regular"
    const val DATING = "dating"
    const val GROUP = "group"
}

object ConversationFolderValues {
    const val INBOX = "inbox"
    const val UNREAD = "unread"
    const val REQUESTS = "requests"
    const val DATING = "dating"
}

object MessageTypeValues {
    const val TEXT = "text"
    const val IMAGE = "image"
    const val VOICE = "voice"
    const val VIDEO = "video"
    const val SHARED_POST = "shared_post"
    const val SHARED_REEL = "shared_reel"
    const val INTRO = "intro"
    const val STORY_REPLY = "story_reply"
    const val SYSTEM = "system"
}

object MessageReactionValues {
    const val PRAY = "🙏"
    const val PURPLE_HEART = "💜"
    const val JOY = "😂"
    const val FIRE = "🔥"
    const val CLAP = "👏"
    const val HEART_EYES = "😍"
    const val WOW = "😮"
}

object DeleteMessageScopeValues {
    const val ME = "me"
    const val EVERYONE = "everyone"
}

object GroupRoleValues {
    const val ADMIN = "admin"
    const val MEMBER = "member"
}

@Serializable
data class ConversationDto(
    val id: String,
    val type: String,
    val otherUser: UserSummaryDto? = null,
    val otherUserOnline: Boolean = false,
    val title: String? = null,
    val avatarUrl: String? = null,
    val memberCount: Long = 0,
    val myRole: String? = null,
    val lastMessage: MessageDto? = null,
    val unreadCount: Long = 0,
    val isRequest: Boolean = false,
    val muted: Boolean = false,
    val matchId: String? = null,
    val lastMessageAt: String? = null,
    val createdAt: String,
    val pinned: Boolean = false,
    val otherUserLastActiveAt: String? = null,
    val readStates: List<ReadStateDto> = emptyList()
)

@Serializable
data class MessageDto(
    val id: String,
    val conversationId: String,
    val senderId: String? = null,
    val sender: UserSummaryDto? = null,
    val clientMessageId: String? = null,
    val type: String,
    val text: String? = null,
    val media: MediaItemDto? = null,
    val storyId: String? = null,
    val sharedPostId: String? = null,
    val sharedReelId: String? = null,
    val reactions: List<MessageReactionDto> = emptyList(),
    val createdAt: String,
    val replyTo: ReplyPreviewDto? = null,
    val forwarded: Boolean = false,
    val edited: Boolean = false,
    val editedAt: String? = null,
    val removed: Boolean = false,
    val linkPreview: LinkPreviewDto? = null,
    val storyReaction: String? = null
)

@Serializable
data class MessageReactionDto(
    val userId: String,
    val emoji: String
)

@Serializable
data class ReplyPreviewDto(
    val id: String,
    val senderId: String? = null,
    val senderName: String? = null,
    val type: String? = null,
    val text: String? = null,
    val unavailable: Boolean = false
)

@Serializable
data class LinkPreviewDto(
    val url: String,
    val title: String? = null,
    val description: String? = null,
    val imageUrl: String? = null
)

@Serializable
data class ReadStateDto(
    val userId: String,
    val lastReadMessageId: String? = null,
    val lastReadAt: String? = null,
    val deliveredAt: String? = null
)

@Serializable
data class OpenConversationRequestDto(
    val userId: String
)

@Serializable
data class SendMessageRequestDto(
    val clientMessageId: String,
    val type: String,
    val text: String? = null,
    val mediaId: String? = null,
    val sharedPostId: String? = null,
    val sharedReelId: String? = null,
    val replyToMessageId: String? = null
)

@Serializable
data class ReadRequestDto(
    val lastReadMessageId: String? = null
)

@Serializable
data class ReadReceiptDto(
    val conversationId: String,
    val readerId: String,
    val readUpTo: String? = null,
    val type: String? = null
)

@Serializable
data class MessageReactionRequestDto(
    val reaction: String
)

@Serializable
data class EditMessageRequestDto(
    val text: String
)

@Serializable
data class ForwardMessageRequestDto(
    val conversationIds: List<String>
)

@Serializable
data class CreateGroupRequestDto(
    val title: String,
    val memberIds: List<String>,
    val avatarMediaId: String? = null
)

@Serializable
data class UpdateGroupRequestDto(
    val title: String? = null,
    val avatarMediaId: String? = null
)

@Serializable
data class GroupMemberDto(
    val user: UserSummaryDto,
    val role: String,
    val isRequest: Boolean = false,
    val joinedAt: String? = null
)

@Serializable
data class AddMembersRequestDto(
    val userIds: List<String>
)

@Serializable
data class MemberRoleRequestDto(
    val role: String
)

@Serializable
data class CountDto(
    val count: Long = 0
)
