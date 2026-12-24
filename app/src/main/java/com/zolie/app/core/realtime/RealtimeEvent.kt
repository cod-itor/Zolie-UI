package com.zolie.app.core.realtime

import com.zolie.app.core.network.ErrorResponseDto
import com.zolie.app.core.network.dto.MessageDto
import com.zolie.app.core.network.dto.NotificationDto
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

object RealtimeQueues {
    const val MESSAGES = "/user/queue/messages"
    const val ACKS = "/user/queue/acks"
    const val RECEIPTS = "/user/queue/receipts"
    const val REACTIONS = "/user/queue/reactions"
    const val CONVERSATIONS = "/user/queue/conversations"
    const val TYPING = "/user/queue/typing"
    const val NOTIFICATIONS = "/user/queue/notifications"
    const val ERRORS = "/user/queue/errors"
    const val FEED = "/user/queue/feed"
    const val STORIES = "/user/queue/stories"
    const val POSTS = "/user/queue/posts"
    const val MEDIA = "/user/queue/media"
    const val PRESENCE = "/user/queue/presence"

    val ALL = listOf(
        MESSAGES, ACKS, RECEIPTS, REACTIONS, CONVERSATIONS, TYPING, NOTIFICATIONS,
        ERRORS, FEED, STORIES, POSTS, MEDIA, PRESENCE
    )
}

object RealtimeDestinations {
    fun sendMessage(conversationId: String) = "/app/conversations/$conversationId/messages"
    fun typing(conversationId: String) = "/app/conversations/$conversationId/typing"
    fun read(conversationId: String) = "/app/conversations/$conversationId/read"
    fun delivered(conversationId: String) = "/app/conversations/$conversationId/delivered"
    const val WATCH = "/app/watch"
}

sealed interface RealtimeEvent {
    data class NewMessage(val message: MessageDto) : RealtimeEvent
    data class MessageUpdated(val message: MessageDto) : RealtimeEvent
    data class MessageRemoved(val conversationId: String, val messageId: String, val forEveryone: Boolean) : RealtimeEvent
    data class MessageAck(val clientMessageId: String?, val messageId: String, val createdAt: String?) : RealtimeEvent
    data class ReadReceipt(val conversationId: String, val readerId: String, val readUpTo: String?) : RealtimeEvent
    data class DeliveryReceipt(val conversationId: String, val userId: String, val deliveredUpTo: String?) : RealtimeEvent
    data class MessageReaction(val conversationId: String, val messageId: String, val userId: String, val emoji: String?) : RealtimeEvent
    data class ConversationChanged(val conversationId: String, val change: String) : RealtimeEvent
    data class Typing(val conversationId: String, val userId: String, val typing: Boolean) : RealtimeEvent
    data class Notification(val notification: NotificationDto, val unreadCount: Long) : RealtimeEvent
    data class NewPost(val postId: String, val authorId: String?, val createdAt: String?) : RealtimeEvent
    data class PostRemoved(val postId: String) : RealtimeEvent
    data class NewStory(val storyId: String, val authorId: String?) : RealtimeEvent
    data class StoryRemoved(val storyId: String, val authorId: String?) : RealtimeEvent
    data class Stats(
        val targetType: String,
        val id: String,
        val likeCount: Long,
        val commentCount: Long,
        val topReactions: List<String>
    ) : RealtimeEvent
    data class NewComment(val targetType: String, val id: String, val commentId: String, val parentId: String?) : RealtimeEvent
    data class PollUpdated(val postId: String, val totalVotes: Long, val options: List<PollOptionCount>) : RealtimeEvent
    data class ReelStatus(val reelId: String, val status: String) : RealtimeEvent
    data class Presence(val userId: String, val online: Boolean, val lastActiveAt: String?) : RealtimeEvent
    data class ServerError(val code: String, val message: String) : RealtimeEvent
    data class Unknown(val destination: String, val body: String) : RealtimeEvent
}

@Serializable
data class PollOptionCount(val id: String, val voteCount: Long = 0, val percent: Int = 0)

@Serializable
data class TypingRequest(val typing: Boolean)

@Serializable
data class ReadRequest(val lastReadMessageId: String?)

@Serializable
data class DeliveredRequest(val lastMessageId: String?)

@Serializable
data class WatchRequest(val posts: List<String> = emptyList(), val reels: List<String> = emptyList())

@Serializable
private data class AckBody(val clientMessageId: String? = null, val messageId: String, val createdAt: String? = null)

@Serializable
private data class ReceiptBody(
    val type: String? = null,
    val conversationId: String,
    val readerId: String? = null,
    val userId: String? = null,
    val readUpTo: String? = null,
    val deliveredUpTo: String? = null
)

@Serializable
private data class ReactionBody(val conversationId: String, val messageId: String, val userId: String, val emoji: String? = null)

@Serializable
private data class ConversationBody(val conversationId: String, val event: String)

@Serializable
private data class TypingBody(val conversationId: String, val userId: String, val typing: Boolean = false)

@Serializable
private data class RemovedBody(val conversationId: String, val messageId: String, val forEveryone: Boolean = false)

@Serializable
private data class FeedBody(val type: String, val postId: String, val authorId: String? = null, val createdAt: String? = null)

@Serializable
private data class StoryBody(val type: String, val storyId: String, val authorId: String? = null)

@Serializable
private data class StatsBody(
    val targetType: String,
    val id: String,
    val likeCount: Long = 0,
    val commentCount: Long = 0,
    val topReactions: List<String> = emptyList()
)

@Serializable
private data class CommentBody(val targetType: String, val id: String, val commentId: String, val parentId: String? = null)

@Serializable
private data class PollBody(val postId: String, val totalVotes: Long = 0, val options: List<PollOptionCount> = emptyList())

@Serializable
private data class ReelBody(val reelId: String, val status: String)

@Serializable
private data class PresenceBody(val userId: String, val online: Boolean = false, val lastActiveAt: String? = null)

class RealtimeEventMapper(private val json: Json) {

    fun map(destination: String, body: String): RealtimeEvent = runCatching { decode(destination, body) }
        .getOrNull() ?: RealtimeEvent.Unknown(destination, body)

    private fun decode(destination: String, body: String): RealtimeEvent? {
        val obj = json.parseToJsonElement(body).jsonObject
        return when (destination) {
            RealtimeQueues.MESSAGES -> when (obj.string("event")) {
                null -> RealtimeEvent.NewMessage(json.decodeFromJsonElement<MessageDto>(obj))
                "message_updated" -> obj["message"]?.jsonObject
                    ?.let { RealtimeEvent.MessageUpdated(json.decodeFromJsonElement<MessageDto>(it)) }
                "message_removed" -> json.decodeFromJsonElement<RemovedBody>(obj)
                    .let { RealtimeEvent.MessageRemoved(it.conversationId, it.messageId, it.forEveryone) }
                else -> null
            }
            RealtimeQueues.ACKS -> json.decodeFromJsonElement<AckBody>(obj)
                .let { RealtimeEvent.MessageAck(it.clientMessageId, it.messageId, it.createdAt) }
            RealtimeQueues.RECEIPTS -> json.decodeFromJsonElement<ReceiptBody>(obj).let { receipt ->
                when (receipt.type) {
                    "delivered" -> RealtimeEvent.DeliveryReceipt(
                        receipt.conversationId,
                        receipt.userId ?: return null,
                        receipt.deliveredUpTo
                    )
                    else -> RealtimeEvent.ReadReceipt(
                        receipt.conversationId,
                        receipt.readerId ?: return null,
                        receipt.readUpTo
                    )
                }
            }
            RealtimeQueues.REACTIONS -> json.decodeFromJsonElement<ReactionBody>(obj)
                .let { RealtimeEvent.MessageReaction(it.conversationId, it.messageId, it.userId, it.emoji) }
            RealtimeQueues.CONVERSATIONS -> json.decodeFromJsonElement<ConversationBody>(obj)
                .let { RealtimeEvent.ConversationChanged(it.conversationId, it.event) }
            RealtimeQueues.TYPING -> json.decodeFromJsonElement<TypingBody>(obj)
                .let { RealtimeEvent.Typing(it.conversationId, it.userId, it.typing) }
            RealtimeQueues.NOTIFICATIONS -> RealtimeEvent.Notification(
                notification = json.decodeFromJsonElement<NotificationDto>(obj["notification"]?.jsonObject ?: return null),
                unreadCount = obj.string("unreadCount")?.toLongOrNull() ?: 0L
            )
            RealtimeQueues.ERRORS -> json.decodeFromJsonElement<ErrorResponseDto>(obj)
                .let { RealtimeEvent.ServerError(it.code, it.message) }
            RealtimeQueues.FEED -> json.decodeFromJsonElement<FeedBody>(obj).let { feed ->
                when (feed.type) {
                    "new_post" -> RealtimeEvent.NewPost(feed.postId, feed.authorId, feed.createdAt)
                    "post_removed" -> RealtimeEvent.PostRemoved(feed.postId)
                    else -> null
                }
            }
            RealtimeQueues.STORIES -> json.decodeFromJsonElement<StoryBody>(obj).let { story ->
                when (story.type) {
                    "new_story" -> RealtimeEvent.NewStory(story.storyId, story.authorId)
                    "story_removed" -> RealtimeEvent.StoryRemoved(story.storyId, story.authorId)
                    else -> null
                }
            }
            RealtimeQueues.POSTS -> when (obj.string("type")) {
                "stats" -> json.decodeFromJsonElement<StatsBody>(obj).let {
                    RealtimeEvent.Stats(it.targetType, it.id, it.likeCount, it.commentCount, it.topReactions)
                }
                "new_comment" -> json.decodeFromJsonElement<CommentBody>(obj)
                    .let { RealtimeEvent.NewComment(it.targetType, it.id, it.commentId, it.parentId) }
                "poll" -> json.decodeFromJsonElement<PollBody>(obj)
                    .let { RealtimeEvent.PollUpdated(it.postId, it.totalVotes, it.options) }
                else -> null
            }
            RealtimeQueues.MEDIA -> json.decodeFromJsonElement<ReelBody>(obj)
                .let { RealtimeEvent.ReelStatus(it.reelId, it.status) }
            RealtimeQueues.PRESENCE -> json.decodeFromJsonElement<PresenceBody>(obj)
                .let { RealtimeEvent.Presence(it.userId, it.online, it.lastActiveAt) }
            else -> null
        }
    }

    private fun JsonObject.string(key: String): String? =
        runCatching { this[key]?.jsonPrimitive?.content }.getOrNull()
}
