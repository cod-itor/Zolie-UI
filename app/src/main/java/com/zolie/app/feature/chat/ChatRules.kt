package com.zolie.app.feature.chat

import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.ConversationDto
import com.zolie.app.core.network.dto.ConversationTypeValues
import com.zolie.app.core.network.dto.MessageDto
import com.zolie.app.core.network.dto.MessageTypeValues
import com.zolie.app.core.network.dto.ReadStateDto
import com.zolie.app.feature.media.isVideoRefused
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

enum class SendState { SENT, SENDING, FAILED }

enum class Tick { SENDING, FAILED, SENT, DELIVERED, SEEN }

data class ChatMessage(
    val dto: MessageDto,
    val sendState: SendState = SendState.SENT,
    val localImageUri: String? = null,
    /** The recorded voice note or video on this phone, for messages sent from here. */
    val local: LocalMedia? = null,
    /** Set once the file is on the server, so another try only sends the message. */
    val uploadedMediaId: String? = null,
    val error: AppError? = null
) {
    val id: String get() = dto.id
    val isLocal: Boolean get() = sendState != SendState.SENT
}

sealed interface ThreadItem {
    val key: String

    data class DayHeader(val dayStartMillis: Long) : ThreadItem {
        override val key: String get() = "day:$dayStartMillis"
    }

    data object UnreadDivider : ThreadItem {
        override val key: String get() = "unread"
    }

    data class Bubble(
        val message: ChatMessage,
        val mine: Boolean,
        val firstInGroup: Boolean,
        val lastInGroup: Boolean,
        val tick: Tick?
    ) : ThreadItem {
        override val key: String get() = message.dto.clientMessageId ?: message.id
    }
}

object ChatRules {
    const val EDIT_WINDOW_MS = 15 * 60 * 1000L
    const val UNSEND_WINDOW_MS = 60 * 60 * 1000L
    const val GROUP_GAP_MS = 5 * 60 * 1000L
    const val TYPING_TIMEOUT_MS = 5_000L
    const val TYPING_THROTTLE_MS = 3_000L
    const val LOCAL_ID_PREFIX = "local:"

    private val UNSENDABLE_TYPES = setOf(MessageTypeValues.TEXT, MessageTypeValues.IMAGE, MessageTypeValues.VOICE, MessageTypeValues.VIDEO)
    private val MEDIA_TYPES = setOf(MessageTypeValues.IMAGE, MessageTypeValues.VOICE, MessageTypeValues.VIDEO)
    private val FRACTION = Regex("""\.(\d+)""")

    fun parseMillis(raw: String?): Long? {
        if (raw.isNullOrBlank()) return null
        var value = raw.trim()
        if (value.endsWith("+00:00")) value = value.dropLast(6) + "Z"
        value = FRACTION.replace(value) { match -> "." + match.groupValues[1].padEnd(3, '0').take(3) }
        val pattern = if (value.contains('.')) "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'" else "yyyy-MM-dd'T'HH:mm:ss'Z'"
        val format = SimpleDateFormat(pattern, Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
            isLenient = false
        }
        return runCatching { format.parse(value)?.time }.getOrNull()
    }

    fun formatIso(millis: Long): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
            .format(millis)

    fun canEdit(message: ChatMessage, myId: String?, now: Long): Boolean {
        val dto = message.dto
        if (message.isLocal || myId == null || dto.senderId != myId || dto.removed) return false
        if (dto.type != MessageTypeValues.TEXT) return false
        val created = parseMillis(dto.createdAt) ?: return false
        return now - created <= EDIT_WINDOW_MS
    }

    fun canUnsend(message: ChatMessage, myId: String?, now: Long): Boolean {
        val dto = message.dto
        if (message.isLocal || myId == null || dto.senderId != myId || dto.removed) return false
        if (dto.type !in UNSENDABLE_TYPES) return false
        val created = parseMillis(dto.createdAt) ?: return false
        return now - created <= UNSEND_WINDOW_MS
    }

    fun canCopy(message: ChatMessage): Boolean = !message.dto.removed && !message.dto.text.isNullOrBlank()

    fun canForward(message: ChatMessage): Boolean =
        !message.isLocal && !message.dto.removed && message.dto.type != MessageTypeValues.SYSTEM

    fun canReact(message: ChatMessage): Boolean =
        !message.isLocal && !message.dto.removed && message.dto.type != MessageTypeValues.SYSTEM

    fun tickFor(message: ChatMessage, myId: String?, readStates: List<ReadStateDto>): Tick? {
        if (myId == null || message.dto.senderId != myId) return null
        when (message.sendState) {
            SendState.SENDING -> return Tick.SENDING
            SendState.FAILED -> return Tick.FAILED
            SendState.SENT -> Unit
        }
        val created = parseMillis(message.dto.createdAt) ?: return Tick.SENT
        val others = readStates.filter { it.userId != myId }
        if (others.isEmpty()) return Tick.SENT
        if (others.any { state -> (parseMillis(state.lastReadAt) ?: Long.MIN_VALUE) >= created }) return Tick.SEEN
        if (others.any { state -> (parseMillis(state.deliveredAt) ?: Long.MIN_VALUE) >= created }) return Tick.DELIVERED
        return Tick.SENT
    }

    fun applyReadReceipt(states: List<ReadStateDto>, userId: String, readUpTo: String?): List<ReadStateDto> {
        val at = readUpTo ?: return states
        val existing = states.firstOrNull { it.userId == userId }
        val updated = (existing ?: ReadStateDto(userId)).let { state ->
            if ((parseMillis(state.lastReadAt) ?: Long.MIN_VALUE) >= (parseMillis(at) ?: Long.MIN_VALUE)) state
            else state.copy(lastReadAt = at, deliveredAt = maxIso(state.deliveredAt, at))
        }
        return states.filterNot { it.userId == userId } + updated
    }

    fun applyDeliveryReceipt(states: List<ReadStateDto>, userId: String, deliveredUpTo: String?): List<ReadStateDto> {
        val at = deliveredUpTo ?: return states
        val existing = states.firstOrNull { it.userId == userId } ?: ReadStateDto(userId)
        return states.filterNot { it.userId == userId } + existing.copy(deliveredAt = maxIso(existing.deliveredAt, at))
    }

    private fun maxIso(a: String?, b: String): String {
        val am = parseMillis(a) ?: return b
        val bm = parseMillis(b) ?: return a ?: b
        return if (am >= bm) a ?: b else b
    }

    fun dayStart(millis: Long, zone: TimeZone = TimeZone.getDefault()): Long =
        Calendar.getInstance(zone).apply {
            timeInMillis = millis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    fun buildThreadItems(
        newestFirst: List<ChatMessage>,
        myId: String?,
        readStates: List<ReadStateDto>,
        firstUnreadId: String?,
        zone: TimeZone = TimeZone.getDefault()
    ): List<ThreadItem> {
        if (newestFirst.isEmpty()) return emptyList()
        val lastMineSentId = newestFirst.firstOrNull { it.dto.senderId == myId && it.sendState == SendState.SENT }?.id
        val result = ArrayList<ThreadItem>(newestFirst.size + 8)
        newestFirst.forEachIndexed { index, message ->
            val newer = newestFirst.getOrNull(index - 1)
            val older = newestFirst.getOrNull(index + 1)
            val time = parseMillis(message.dto.createdAt) ?: 0L
            val mine = myId != null && message.dto.senderId == myId
            val tick = when {
                !mine -> null
                message.isLocal -> tickFor(message, myId, readStates)
                message.id == lastMineSentId -> tickFor(message, myId, readStates)
                else -> null
            }
            result += ThreadItem.Bubble(
                message = message,
                mine = mine,
                firstInGroup = older == null || !sameGroup(older, message, zone),
                lastInGroup = newer == null || !sameGroup(message, newer, zone),
                tick = tick
            )
            if (firstUnreadId != null && message.id == firstUnreadId) result += ThreadItem.UnreadDivider
            val olderDay = older?.let { dayStart(parseMillis(it.dto.createdAt) ?: 0L, zone) }
            val day = dayStart(time, zone)
            if (olderDay == null || olderDay != day) result += ThreadItem.DayHeader(day)
        }
        return result
    }

    private fun sameGroup(older: ChatMessage, newer: ChatMessage, zone: TimeZone): Boolean {
        if (older.dto.senderId != newer.dto.senderId) return false
        if (older.dto.type == MessageTypeValues.SYSTEM || newer.dto.type == MessageTypeValues.SYSTEM) return false
        val a = parseMillis(older.dto.createdAt) ?: return false
        val b = parseMillis(newer.dto.createdAt) ?: return false
        return b - a <= GROUP_GAP_MS && dayStart(a, zone) == dayStart(b, zone)
    }

    fun firstUnreadId(newestFirst: List<ChatMessage>, myId: String?, unreadCount: Long): String? {
        if (unreadCount <= 0) return null
        val incoming = newestFirst.filter { it.dto.senderId != myId && it.dto.type != MessageTypeValues.SYSTEM }
        return incoming.getOrNull((unreadCount - 1).toInt().coerceAtMost(incoming.lastIndex))?.id
    }

    fun upsert(list: List<ChatMessage>, incoming: ChatMessage): List<ChatMessage> {
        val clientId = incoming.dto.clientMessageId
        val index = list.indexOfFirst { it.id == incoming.id || (clientId != null && it.dto.clientMessageId == clientId) }
        if (index < 0) return sortNewestFirst(list + incoming)
        val current = list[index]
        val merged = incoming.copy(localImageUri = incoming.localImageUri ?: current.localImageUri, local = incoming.local ?: current.local)
        return list.toMutableList().also { it[index] = merged }
    }

    /** Adds what is still being sent. A message the server already has is never turned back into a pending one. */
    fun mergePending(list: List<ChatMessage>, pending: List<ChatMessage>): List<ChatMessage> =
        pending.fold(list) { merged, message ->
            val clientId = message.dto.clientMessageId
            if (merged.any { !it.isLocal && it.dto.clientMessageId == clientId }) merged else upsert(merged, message)
        }

    fun isMedia(message: ChatMessage): Boolean = message.dto.type in MEDIA_TYPES

    /** A video that breaks a limit stays refused however often it is sent. */
    fun canRetry(message: ChatMessage): Boolean = message.sendState == SendState.FAILED && message.error?.isVideoRefused != true

    /** Once the file is uploaded the message itself is on its way and can't be held back. */
    fun canCancelUpload(message: ChatMessage): Boolean =
        message.sendState == SendState.SENDING && isMedia(message) && message.uploadedMediaId == null

    fun sortNewestFirst(list: List<ChatMessage>): List<ChatMessage> =
        list.sortedWith(compareByDescending<ChatMessage> { it.isLocal }.thenByDescending { parseMillis(it.dto.createdAt) ?: Long.MAX_VALUE })

    fun displayName(conversation: ConversationDto): String = when {
        conversation.type == ConversationTypeValues.GROUP -> conversation.title?.takeIf { it.isNotBlank() }.orEmpty()
        else -> conversation.otherUser?.displayName ?: conversation.title.orEmpty()
    }

    fun avatarUrl(conversation: ConversationDto): String? =
        if (conversation.type == ConversationTypeValues.GROUP) conversation.avatarUrl else conversation.otherUser?.avatarUrl ?: conversation.avatarUrl

    fun isGroup(conversation: ConversationDto): Boolean = conversation.type == ConversationTypeValues.GROUP

    fun sortInbox(list: List<ConversationDto>): List<ConversationDto> =
        list.sortedWith(
            compareByDescending<ConversationDto> { it.pinned }
                .thenByDescending { parseMillis(it.lastMessageAt ?: it.createdAt) ?: 0L }
        )

    /** The inbox rows to mark read when the open chat changes: the one being opened and the one just left. */
    fun rowsToClear(previous: String?, current: String?): List<String> = listOfNotNull(current, previous).distinct()

    fun applyIncoming(conversation: ConversationDto, message: MessageDto, myId: String?, openConversationId: String?): ConversationDto {
        val fromOther = message.senderId != null && message.senderId != myId
        val bump = fromOther && openConversationId != conversation.id
        return conversation.copy(
            lastMessage = message,
            lastMessageAt = message.createdAt,
            unreadCount = if (bump) conversation.unreadCount + 1 else conversation.unreadCount
        )
    }
}
