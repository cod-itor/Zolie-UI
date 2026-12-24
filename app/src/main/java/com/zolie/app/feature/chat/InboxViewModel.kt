package com.zolie.app.feature.chat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.ConversationDto
import com.zolie.app.core.network.dto.ConversationFolderValues
import com.zolie.app.core.network.dto.MessageDto
import com.zolie.app.core.network.dto.NoteDto
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.core.ui.CursorPager
import com.zolie.app.core.ui.UiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class InboxFolder(val apiValue: String) {
    INBOX(ConversationFolderValues.INBOX),
    REQUESTS(ConversationFolderValues.REQUESTS)
}

data class InboxSearchResults(
    val conversations: List<ConversationDto> = emptyList(),
    val messages: List<MessageDto> = emptyList()
)

class InboxViewModel(
    private val repository: ChatRepository,
    private val realtime: ChatRealtime,
    private val myId: String?
) : ViewModel() {

    var folder by mutableStateOf(InboxFolder.INBOX)
        private set

    val pager = CursorPager<ConversationDto, String>(viewModelScope, key = { it.id }) { cursor ->
        repository.conversations(folder.apiValue, cursor = cursor)
    }

    var notes by mutableStateOf<List<NoteDto>>(emptyList())
        private set
    var notesError by mutableStateOf<AppError?>(null)
        private set
    var savingNote by mutableStateOf(false)
        private set

    var query by mutableStateOf("")
        private set
    var search by mutableStateOf<UiState<InboxSearchResults>?>(null)
        private set

    var requestCount by mutableStateOf(0)
        private set

    var notice by mutableStateOf<AppError?>(null)
        private set

    private var searchJob: Job? = null
    private val busy = mutableSetOf<String>()

    init {
        pager.refresh()
        loadNotes()
        loadRequestCount()
        viewModelScope.launch { realtime.events.collect(::onEvent) }
    }

    val conversations: List<ConversationDto> get() = ChatRules.sortInbox(pager.items)

    fun selectFolder(next: InboxFolder) {
        if (next == folder) return
        folder = next
        pager.update { emptyList() }
        pager.refresh(showLoading = true)
    }

    fun refresh() {
        pager.refresh(showLoading = false)
        loadNotes()
        loadRequestCount()
    }

    fun onQueryChange(value: String) {
        query = value
        searchJob?.cancel()
        val trimmed = value.trim()
        if (trimmed.isEmpty()) {
            search = null
            return
        }
        search = UiState.Loading
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            val chats = repository.conversations(null, query = trimmed)
            val messages = repository.searchAllMessages(trimmed)
            search = when {
                chats is ApiResult.Failure -> UiState.Error(chats.error)
                messages is ApiResult.Failure -> UiState.Error(messages.error)
                else -> {
                    val found = InboxSearchResults(
                        conversations = (chats as ApiResult.Success).data.items,
                        messages = (messages as ApiResult.Success).data.items
                    )
                    if (found.conversations.isEmpty() && found.messages.isEmpty()) UiState.Empty else UiState.Content(found)
                }
            }
        }
    }

    fun retrySearch() = onQueryChange(query)

    fun consumeNotice() {
        notice = null
    }

    fun loadNotes() {
        viewModelScope.launch {
            when (val result = repository.notes()) {
                is ApiResult.Success -> {
                    notes = result.data.sortedByDescending { it.isMine }
                    notesError = null
                }
                is ApiResult.Failure -> notesError = result.error
            }
        }
    }

    val myNote: NoteDto? get() = notes.firstOrNull { it.isMine }

    fun saveNote(text: String, onDone: () -> Unit) {
        val trimmed = text.trim()
        if (trimmed.isEmpty() || trimmed.length > ChatRepository.NOTE_MAX_LENGTH || savingNote) return
        savingNote = true
        viewModelScope.launch {
            when (val result = repository.setNote(trimmed)) {
                is ApiResult.Success -> {
                    notes = listOf(result.data) + notes.filterNot { it.isMine }
                    onDone()
                }
                is ApiResult.Failure -> notice = result.error
            }
            savingNote = false
        }
    }

    fun clearNote(onDone: () -> Unit) {
        if (savingNote) return
        savingNote = true
        viewModelScope.launch {
            when (val result = repository.clearNote()) {
                is ApiResult.Success -> {
                    notes = notes.filterNot { it.isMine }
                    onDone()
                }
                is ApiResult.Failure -> notice = result.error
            }
            savingNote = false
        }
    }

    fun togglePin(conversation: ConversationDto) = optimistic(
        conversation,
        transform = { it.copy(pinned = !conversation.pinned) },
        request = { repository.setPinned(conversation.id, !conversation.pinned) }
    )

    fun toggleMute(conversation: ConversationDto) = optimistic(
        conversation,
        transform = { it.copy(muted = !conversation.muted) },
        request = { repository.setMuted(conversation.id, !conversation.muted) }
    )

    fun markOpened(conversationId: String) {
        pager.replace(conversationId) { it.copy(unreadCount = 0) }
    }

    fun delete(conversation: ConversationDto) {
        if (!busy.add(conversation.id)) return
        val snapshot = pager.items
        pager.remove(conversation.id)
        viewModelScope.launch {
            val result = repository.delete(conversation.id)
            if (result is ApiResult.Failure) {
                pager.update { snapshot }
                notice = result.error
            }
            busy.remove(conversation.id)
        }
    }

    fun accept(conversation: ConversationDto, onAccepted: (String) -> Unit) {
        if (!busy.add(conversation.id)) return
        viewModelScope.launch {
            when (val result = repository.accept(conversation.id)) {
                is ApiResult.Success -> {
                    pager.remove(conversation.id)
                    requestCount = (requestCount - 1).coerceAtLeast(0)
                    onAccepted(conversation.id)
                }
                is ApiResult.Failure -> notice = result.error
            }
            busy.remove(conversation.id)
        }
    }

    fun decline(conversation: ConversationDto) {
        delete(conversation)
        requestCount = (requestCount - 1).coerceAtLeast(0)
    }

    private fun optimistic(
        conversation: ConversationDto,
        transform: (ConversationDto) -> ConversationDto,
        request: suspend () -> ApiResult<Unit>
    ) {
        if (!busy.add(conversation.id)) return
        pager.replace(conversation.id, transform)
        viewModelScope.launch {
            val result = request()
            if (result is ApiResult.Failure) {
                pager.replace(conversation.id) { conversation }
                notice = result.error
            }
            busy.remove(conversation.id)
        }
    }

    private fun loadRequestCount() {
        if (folder == InboxFolder.REQUESTS) return
        viewModelScope.launch {
            when (val result = repository.conversations(InboxFolder.REQUESTS.apiValue)) {
                is ApiResult.Success -> requestCount = result.data.items.size
                is ApiResult.Failure -> requestCount = 0
            }
        }
    }

    private fun onEvent(event: RealtimeEvent) {
        when (event) {
            is RealtimeEvent.NewMessage -> onNewMessage(event.message)
            is RealtimeEvent.MessageUpdated -> {
                val message = event.message
                pager.replace(message.conversationId) { conversation ->
                    if (conversation.lastMessage?.id == message.id) conversation.copy(lastMessage = message) else conversation
                }
            }
            is RealtimeEvent.MessageRemoved -> {
                pager.replace(event.conversationId) { conversation ->
                    val last = conversation.lastMessage
                    if (last?.id == event.messageId && event.forEveryone) conversation.copy(lastMessage = last.copy(removed = true, text = null)) else conversation
                }
            }
            is RealtimeEvent.ConversationChanged -> onConversationChanged(event.conversationId, event.change)
            is RealtimeEvent.ReadReceipt -> if (event.readerId == myId) markOpened(event.conversationId)
            is RealtimeEvent.Presence -> pager.update { list ->
                list.map { conversation ->
                    if (conversation.otherUser?.id == event.userId) {
                        conversation.copy(otherUserOnline = event.online, otherUserLastActiveAt = event.lastActiveAt ?: conversation.otherUserLastActiveAt)
                    } else {
                        conversation
                    }
                }
            }
            else -> Unit
        }
    }

    private fun onNewMessage(message: MessageDto) {
        val existing = pager.items.firstOrNull { it.id == message.conversationId }
        if (existing != null) {
            pager.replace(message.conversationId) { ChatRules.applyIncoming(it, message, myId, openConversationId) }
        } else {
            fetchConversation(message.conversationId)
        }
    }

    var openConversationId: String? = null

    private fun onConversationChanged(conversationId: String, change: String) {
        when (change) {
            CHANGE_REMOVED -> pager.remove(conversationId)
            CHANGE_PINNED -> pager.replace(conversationId) { it.copy(pinned = true) }
            CHANGE_UNPINNED -> pager.replace(conversationId) { it.copy(pinned = false) }
            else -> fetchConversation(conversationId)
        }
    }

    private fun fetchConversation(conversationId: String) {
        viewModelScope.launch {
            when (val result = repository.conversation(conversationId)) {
                is ApiResult.Success -> {
                    val conversation = result.data
                    val belongsHere = if (folder == InboxFolder.REQUESTS) conversation.isRequest else !conversation.isRequest
                    when {
                        belongsHere && pager.items.any { it.id == conversationId } -> pager.replace(conversationId) { conversation }
                        belongsHere -> pager.prepend(conversation)
                        else -> {
                            pager.remove(conversationId)
                            if (conversation.isRequest) loadRequestCount()
                        }
                    }
                }
                is ApiResult.Failure -> if (result.error.let { it is AppError.Api && it.status == 404 }) pager.remove(conversationId)
            }
        }
    }

    private companion object {
        const val SEARCH_DEBOUNCE_MS = 300L
        const val CHANGE_REMOVED = "removed"
        const val CHANGE_PINNED = "pinned"
        const val CHANGE_UNPINNED = "unpinned"
    }
}
