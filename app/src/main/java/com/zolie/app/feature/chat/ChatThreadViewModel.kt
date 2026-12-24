package com.zolie.app.feature.chat

import android.graphics.Bitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.ConversationDto
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.MessageDto
import com.zolie.app.core.network.dto.MessageReactionDto
import com.zolie.app.core.network.dto.MessageTypeValues
import com.zolie.app.core.network.dto.ReadStateDto
import com.zolie.app.core.network.dto.ReplyPreviewDto
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.core.ui.CursorPager
import com.zolie.app.core.ui.UiState
import com.zolie.app.feature.media.PickedVideo
import java.util.UUID
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

enum class ChatInfo { FORWARDED, REQUEST_ACCEPTED }

class ChatThreadViewModel(
    val conversationId: String,
    private val repository: ChatRepository,
    private val realtime: ChatRealtime,
    val myId: String?,
    private val clock: () -> Long = System::currentTimeMillis,
    private val newClientId: () -> String = { UUID.randomUUID().toString() }
) : ViewModel() {

    var conversation by mutableStateOf<UiState<ConversationDto>>(UiState.Loading)
        private set
    var readStates by mutableStateOf<List<ReadStateDto>>(emptyList())
        private set
    var otherOnline by mutableStateOf(false)
        private set
    var otherLastActiveAt by mutableStateOf<String?>(null)
        private set
    var typingUserIds by mutableStateOf<Set<String>>(emptySet())
        private set

    var composer by mutableStateOf("")
        private set
    var replyTo by mutableStateOf<ChatMessage?>(null)
        private set
    var editing by mutableStateOf<ChatMessage?>(null)
        private set

    var firstUnreadId by mutableStateOf<String?>(null)
        private set
    var newMessagesWhileAway by mutableStateOf(0)
        private set
    var closed by mutableStateOf(false)
        private set

    var notice by mutableStateOf<AppError?>(null)
        private set
    var info by mutableStateOf<ChatInfo?>(null)
        private set

    var searchQuery by mutableStateOf("")
        private set
    var searchResults by mutableStateOf<UiState<List<MessageDto>>?>(null)
        private set

    var forwardTargets by mutableStateOf<UiState<List<ConversationDto>>>(UiState.Loading)
        private set
    var forwarding by mutableStateOf(false)
        private set

    val messages = CursorPager<ChatMessage, String>(viewModelScope, key = { it.dto.clientMessageId ?: it.id }) { cursor ->
        repository.messages(conversationId, cursor).mapPage(first = cursor == null)
    }

    private val outbox = repository.media.outbox
    val uploadProgress: StateFlow<Map<String, Float>> get() = outbox.progress

    val recorder = VoiceRecorder(repository.media.newVoiceEngine(), viewModelScope, repository.media.forget, onReady = ::sendVoice)
    val voicePlayer = VoicePlayer(repository.media.newVoiceOutput, repository.media.voiceNotes, viewModelScope)

    private var mediaPager: CursorPager<MessageDto, String>? = null
    private var atBottom = true
    private var visible = true
    private var unreadCountAtOpen = 0L
    private var lastTypingSentAt = 0L
    private var typingSent = false
    private var searchJob: Job? = null
    private val typingJobs = mutableMapOf<String, Job>()
    private val inFlight = mutableSetOf<String>()

    init {
        loadConversation()
        messages.refresh()
        viewModelScope.launch { realtime.events.collect(::onEvent) }
        viewModelScope.launch {
            outbox.entries.collect { all ->
                val pending = all.filter { it.dto.conversationId == conversationId }
                // The first page adds them itself.
                if (pending.isNotEmpty() && messages.state !is UiState.Loading) messages.update { ChatRules.mergePending(it, pending) }
                // It did arrive: only the answer to it got lost.
                val arrived = messages.items.filter { !it.isLocal }.mapNotNull { it.dto.clientMessageId }.toSet()
                pending.filter { it.sendState == SendState.FAILED && it.dto.clientMessageId in arrived }
                    .forEach { outbox.remove(it.dto.clientMessageId.orEmpty()) }
            }
        }
        viewModelScope.launch {
            outbox.delivered.collect { sent ->
                if (sent.dto.conversationId == conversationId) messages.update { ChatRules.upsert(it, sent) }
            }
        }
    }

    val isGroup: Boolean get() = (conversation as? UiState.Content)?.data?.let(ChatRules::isGroup) == true

    fun threadItems(): List<ThreadItem> =
        ChatRules.buildThreadItems(messages.items, myId, readStates, firstUnreadId)

    fun media(): CursorPager<MessageDto, String> =
        mediaPager ?: CursorPager<MessageDto, String>(viewModelScope, key = { it.id }) { cursor ->
            repository.sharedMedia(conversationId, cursor)
        }.also {
            mediaPager = it
            it.refresh()
        }

    fun retryLoad() {
        loadConversation()
        messages.refresh()
    }

    fun loadConversation() {
        viewModelScope.launch {
            when (val result = repository.conversation(conversationId)) {
                is ApiResult.Success -> applyConversation(result.data)
                is ApiResult.Failure -> if (conversation !is UiState.Content) conversation = UiState.Error(result.error) else notice = result.error
            }
        }
    }

    private fun applyConversation(data: ConversationDto) {
        val first = conversation !is UiState.Content
        conversation = UiState.Content(data)
        readStates = data.readStates
        otherOnline = data.otherUserOnline
        otherLastActiveAt = data.otherUserLastActiveAt
        if (first) {
            unreadCountAtOpen = data.unreadCount
            resolveUnreadDivider()
        }
    }

    private fun resolveUnreadDivider() {
        if (firstUnreadId != null || unreadCountAtOpen <= 0 || messages.items.isEmpty()) return
        firstUnreadId = ChatRules.firstUnreadId(messages.items, myId, unreadCountAtOpen)
    }

    fun onMessagesLoaded() {
        resolveUnreadDivider()
        markSeen()
    }

    fun setVisible(value: Boolean) {
        visible = value
        if (value) markSeen()
    }

    fun setAtBottom(value: Boolean) {
        atBottom = value
        if (value) newMessagesWhileAway = 0
    }

    fun consumeNotice() {
        notice = null
    }

    fun consumeInfo() {
        info = null
    }

    fun onComposerChange(value: String) {
        composer = value
        val now = clock()
        if (value.isBlank()) {
            stopTyping()
        } else if (!typingSent || now - lastTypingSentAt >= ChatRules.TYPING_THROTTLE_MS) {
            realtime.sendTyping(conversationId, true)
            typingSent = true
            lastTypingSentAt = now
        }
    }

    private fun stopTyping() {
        if (!typingSent) return
        realtime.sendTyping(conversationId, false)
        typingSent = false
    }

    fun startReply(message: ChatMessage) {
        editing = null
        replyTo = message
    }

    fun cancelReply() {
        replyTo = null
    }

    fun startEdit(message: ChatMessage) {
        if (!ChatRules.canEdit(message, myId, clock())) return
        replyTo = null
        editing = message
        composer = message.dto.text.orEmpty()
    }

    fun cancelEdit() {
        editing = null
        composer = ""
    }

    fun send() {
        val text = composer.trim()
        if (text.isEmpty()) return
        val target = editing
        if (target != null) {
            saveEdit(target, text)
            return
        }
        val reply = replyTo
        val local = localMessage(type = MessageTypeValues.TEXT, text = text, reply = reply)
        messages.update { ChatRules.upsert(it, ChatMessage(local, SendState.SENDING)) }
        composer = ""
        replyTo = null
        stopTyping()
        firstUnreadId = null
        dispatch(ChatMessage(local, SendState.SENDING))
    }

    fun sendPhoto(uri: String) = sendMedia(MessageTypeValues.IMAGE, imageUri = uri, local = null)

    fun sendVideo(uri: String, video: PickedVideo) =
        sendMedia(MessageTypeValues.VIDEO, imageUri = null, local = LocalMedia(uri, video.durationMs, video.width, video.height))

    private fun sendVoice(recording: LocalMedia) = sendMedia(MessageTypeValues.VOICE, imageUri = null, local = recording)

    private fun sendMedia(type: String, imageUri: String?, local: LocalMedia?) {
        val pending = ChatMessage(localMessage(type, text = null, reply = replyTo), SendState.SENDING, localImageUri = imageUri, local = local)
        messages.update { ChatRules.upsert(it, pending) }
        replyTo = null
        firstUnreadId = null
        outbox.send(pending, repository::deliverMedia)
    }

    suspend fun inspectVideo(uri: String): PickedVideo? = repository.media.readVideo(uri)

    suspend fun videoFrame(uri: String): Bitmap? = repository.media.videoFrame(uri)

    fun forgetFile(uri: String) = repository.media.forget(uri)

    fun retry(message: ChatMessage) {
        if (!ChatRules.canRetry(message)) return
        if (ChatRules.isMedia(message)) {
            outbox.retry(message.dto.clientMessageId.orEmpty())
            return
        }
        val pending = message.copy(sendState = SendState.SENDING)
        messages.update { ChatRules.upsert(it, pending) }
        dispatch(pending)
    }

    fun discard(message: ChatMessage) {
        if (message.sendState == SendState.FAILED) dropLocal(message)
    }

    fun cancelUpload(message: ChatMessage) {
        val clientId = message.dto.clientMessageId ?: return
        val current = outbox.entries.value.firstOrNull { it.dto.clientMessageId == clientId } ?: return
        if (ChatRules.canCancelUpload(current)) dropLocal(message)
    }

    private fun dropLocal(message: ChatMessage) {
        val clientId = message.dto.clientMessageId ?: return
        outbox.remove(clientId)
        if (voicePlayer.currentKey == clientId) voicePlayer.stop()
        message.local?.let { forgetFile(it.uri) }
        message.localImageUri?.let(::forgetFile)
        messages.update { list -> list.filterNot { it.dto.clientMessageId == clientId && it.isLocal } }
    }

    private fun localMessage(type: String, text: String?, reply: ChatMessage?): MessageDto {
        val clientId = newClientId()
        return MessageDto(
            id = ChatRules.LOCAL_ID_PREFIX + clientId,
            conversationId = conversationId,
            senderId = myId,
            clientMessageId = clientId,
            type = type,
            text = text,
            createdAt = ChatRules.formatIso(clock()),
            replyTo = reply?.let {
                ReplyPreviewDto(
                    id = it.id,
                    senderId = it.dto.senderId,
                    senderName = it.dto.sender?.displayName,
                    type = it.dto.type,
                    text = it.dto.text
                )
            }
        )
    }

    private fun dispatch(pending: ChatMessage) {
        val dto = pending.dto
        val clientId = dto.clientMessageId ?: return
        val replyId = dto.replyTo?.id
        viewModelScope.launch {
            when (val result = repository.sendText(conversationId, clientId, dto.text.orEmpty(), replyId)) {
                is ApiResult.Success -> messages.update { ChatRules.upsert(it, ChatMessage(result.data)) }
                is ApiResult.Failure -> messages.update { list ->
                    list.map { if (it.isLocal && it.dto.clientMessageId == clientId) it.copy(sendState = SendState.FAILED) else it }
                }
            }
        }
    }

    private fun saveEdit(target: ChatMessage, text: String) {
        if (!ChatRules.canEdit(target, myId, clock())) {
            cancelEdit()
            return
        }
        editing = null
        composer = ""
        if (text == target.dto.text) return
        mutate(target, { it.copy(text = text, edited = true) }) { repository.edit(target.id, text) }
    }

    fun react(message: ChatMessage, emoji: String) {
        if (!ChatRules.canReact(message) || myId == null) return
        val mine = message.dto.reactions.firstOrNull { it.userId == myId }?.emoji
        val removing = mine == emoji
        val reactions = message.dto.reactions.filterNot { it.userId == myId } + if (removing) emptyList() else listOf(MessageReactionDto(myId, emoji))
        mutate(message, { it.copy(reactions = reactions) }) {
            if (removing) repository.removeReaction(message.id) else repository.react(message.id, emoji)
        }
    }

    fun unsend(message: ChatMessage) {
        if (!ChatRules.canUnsend(message, myId, clock())) return
        if (!inFlight.add(message.id)) return
        val before = message
        messages.replace(keyOf(message)) { it.copy(dto = it.dto.copy(removed = true, text = null, media = null, linkPreview = null, reactions = emptyList())) }
        viewModelScope.launch {
            val result = repository.unsend(message.id)
            if (result is ApiResult.Failure) {
                messages.replace(keyOf(message)) { before }
                notice = result.error
            }
            inFlight.remove(message.id)
        }
    }

    fun deleteForMe(message: ChatMessage) {
        if (message.isLocal) {
            if (message.sendState == SendState.FAILED) discard(message) else cancelUpload(message)
            return
        }
        if (!inFlight.add(message.id)) return
        val snapshot = messages.items
        messages.remove(keyOf(message))
        viewModelScope.launch {
            val result = repository.deleteForMe(message.id)
            if (result is ApiResult.Failure) {
                messages.update { snapshot }
                notice = result.error
            }
            inFlight.remove(message.id)
        }
    }

    private fun mutate(
        message: ChatMessage,
        transform: (MessageDto) -> MessageDto,
        request: suspend () -> ApiResult<MessageDto>
    ) {
        if (!inFlight.add(message.id)) return
        val before = message
        messages.replace(keyOf(message)) { it.copy(dto = transform(it.dto)) }
        viewModelScope.launch {
            when (val result = request()) {
                is ApiResult.Success -> messages.replace(keyOf(message)) { it.copy(dto = result.data) }
                is ApiResult.Failure -> {
                    messages.replace(keyOf(message)) { before }
                    notice = result.error
                }
            }
            inFlight.remove(message.id)
        }
    }

    fun loadForwardTargets() {
        forwardTargets = UiState.Loading
        viewModelScope.launch {
            forwardTargets = when (val result = repository.conversations(InboxFolder.INBOX.apiValue)) {
                is ApiResult.Success -> {
                    val list = ChatRules.sortInbox(result.data.items)
                    if (list.isEmpty()) UiState.Empty else UiState.Content(list)
                }
                is ApiResult.Failure -> UiState.Error(result.error)
            }
        }
    }

    fun forward(message: ChatMessage, conversationIds: List<String>, onDone: () -> Unit) {
        if (conversationIds.isEmpty() || forwarding || !ChatRules.canForward(message)) return
        forwarding = true
        viewModelScope.launch {
            when (val result = repository.forward(message.id, conversationIds.distinct().take(ChatRepository.MAX_FORWARD))) {
                is ApiResult.Success -> {
                    result.data.filter { it.conversationId == conversationId }.forEach { forwarded ->
                        messages.update { ChatRules.upsert(it, ChatMessage(forwarded)) }
                    }
                    info = ChatInfo.FORWARDED
                    onDone()
                }
                is ApiResult.Failure -> notice = result.error
            }
            forwarding = false
        }
    }

    fun onSearchChange(value: String) {
        searchQuery = value
        searchJob?.cancel()
        val trimmed = value.trim()
        if (trimmed.isEmpty()) {
            searchResults = null
            return
        }
        searchResults = UiState.Loading
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            searchResults = when (val result = repository.searchInChat(conversationId, trimmed)) {
                is ApiResult.Success -> if (result.data.items.isEmpty()) UiState.Empty else UiState.Content(result.data.items)
                is ApiResult.Failure -> UiState.Error(result.error)
            }
        }
    }

    fun closeSearch() {
        searchJob?.cancel()
        searchQuery = ""
        searchResults = null
    }

    fun acceptRequest() {
        val current = (conversation as? UiState.Content)?.data ?: return
        if (!inFlight.add(REQUEST_KEY)) return
        viewModelScope.launch {
            when (val result = repository.accept(conversationId)) {
                is ApiResult.Success -> {
                    conversation = UiState.Content(current.copy(isRequest = false))
                    info = ChatInfo.REQUEST_ACCEPTED
                }
                is ApiResult.Failure -> notice = result.error
            }
            inFlight.remove(REQUEST_KEY)
        }
    }

    fun declineRequest() {
        if (!inFlight.add(REQUEST_KEY)) return
        viewModelScope.launch {
            when (val result = repository.delete(conversationId)) {
                is ApiResult.Success -> closed = true
                is ApiResult.Failure -> notice = result.error
            }
            inFlight.remove(REQUEST_KEY)
        }
    }

    private fun markSeen() {
        if (!visible) return
        val latestIncoming = messages.items.firstOrNull { !it.isLocal && it.dto.senderId != myId } ?: return
        if (!realtime.markRead(conversationId, latestIncoming.id)) {
            viewModelScope.launch {
                val result = repository.markRead(conversationId, latestIncoming.id)
                if (result is ApiResult.Failure && result.error !is AppError.Network) notice = result.error
            }
        }
    }

    private fun onEvent(event: RealtimeEvent) {
        when (event) {
            is RealtimeEvent.NewMessage -> if (event.message.conversationId == conversationId) onIncoming(event.message)
            is RealtimeEvent.MessageUpdated -> if (event.message.conversationId == conversationId) {
                val incoming = event.message
                messages.update { list -> list.map { if (it.id == incoming.id) it.copy(dto = incoming) else it } }
            }
            is RealtimeEvent.MessageRemoved -> if (event.conversationId == conversationId) {
                if (event.forEveryone) {
                    messages.update { list ->
                        list.map { if (it.id == event.messageId) it.copy(dto = it.dto.copy(removed = true, text = null, media = null, linkPreview = null, reactions = emptyList())) else it }
                    }
                } else {
                    messages.update { list -> list.filterNot { it.id == event.messageId } }
                }
            }
            is RealtimeEvent.MessageAck -> {
                val clientId = event.clientMessageId ?: return
                messages.update { list ->
                    list.map {
                        if (it.isLocal && it.dto.clientMessageId == clientId) {
                            it.copy(dto = it.dto.copy(id = event.messageId, createdAt = event.createdAt ?: it.dto.createdAt), sendState = SendState.SENT)
                        } else {
                            it
                        }
                    }
                }
            }
            is RealtimeEvent.ReadReceipt -> if (event.conversationId == conversationId) {
                readStates = ChatRules.applyReadReceipt(readStates, event.readerId, event.readUpTo)
            }
            is RealtimeEvent.DeliveryReceipt -> if (event.conversationId == conversationId) {
                readStates = ChatRules.applyDeliveryReceipt(readStates, event.userId, event.deliveredUpTo)
            }
            is RealtimeEvent.MessageReaction -> if (event.conversationId == conversationId) {
                messages.update { list ->
                    list.map { message ->
                        if (message.id != event.messageId) {
                            message
                        } else {
                            val others = message.dto.reactions.filterNot { it.userId == event.userId }
                            val next = event.emoji?.let { others + MessageReactionDto(event.userId, it) } ?: others
                            message.copy(dto = message.dto.copy(reactions = next))
                        }
                    }
                }
            }
            is RealtimeEvent.Typing -> if (event.conversationId == conversationId && event.userId != myId) onTyping(event.userId, event.typing)
            is RealtimeEvent.Presence -> {
                val other = (conversation as? UiState.Content)?.data?.otherUser?.id
                if (other != null && event.userId == other) {
                    otherOnline = event.online
                    otherLastActiveAt = event.lastActiveAt ?: otherLastActiveAt
                }
            }
            is RealtimeEvent.ConversationChanged -> if (event.conversationId == conversationId) {
                if (event.change == CHANGE_REMOVED) closed = true else loadConversation()
            }
            else -> Unit
        }
    }

    private fun onIncoming(message: MessageDto) {
        val alreadyKnown = messages.items.any { it.id == message.id }
        messages.update { ChatRules.upsert(it, ChatMessage(message)) }
        val sender = message.senderId
        if (sender == null || sender == myId) return
        onTyping(sender, false)
        if (alreadyKnown) return
        realtime.markDelivered(conversationId, message.id)
        if (atBottom && visible) markSeen() else newMessagesWhileAway += 1
    }

    private fun onTyping(userId: String, typing: Boolean) {
        typingJobs.remove(userId)?.cancel()
        if (!typing) {
            typingUserIds = typingUserIds - userId
            return
        }
        typingUserIds = typingUserIds + userId
        typingJobs[userId] = viewModelScope.launch {
            delay(ChatRules.TYPING_TIMEOUT_MS)
            typingUserIds = typingUserIds - userId
            typingJobs.remove(userId)
        }
    }

    override fun onCleared() {
        if (typingSent) realtime.sendTyping(conversationId, false)
        recorder.close()
        voicePlayer.release()
        super.onCleared()
    }

    private fun keyOf(message: ChatMessage): String = message.dto.clientMessageId ?: message.id

    private fun ApiResult<CursorPageDto<MessageDto>>.mapPage(first: Boolean): ApiResult<CursorPageDto<ChatMessage>> = when (this) {
        is ApiResult.Success -> {
            val loaded = data.items.map { ChatMessage(it) }
            val pending = if (first) outbox.entries.value.filter { it.dto.conversationId == conversationId } else emptyList()
            ApiResult.Success(CursorPageDto(ChatRules.mergePending(loaded, pending), data.nextCursor))
        }
        is ApiResult.Failure -> this
    }

    private companion object {
        const val SEARCH_DEBOUNCE_MS = 300L
        const val CHANGE_REMOVED = "removed"
        const val REQUEST_KEY = "request"
    }
}
