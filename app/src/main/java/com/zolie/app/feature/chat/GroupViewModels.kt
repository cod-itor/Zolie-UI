package com.zolie.app.feature.chat

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.ConversationDto
import com.zolie.app.core.network.dto.GroupMemberDto
import com.zolie.app.core.network.dto.GroupRoleValues
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.core.ui.UiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class PeoplePickerViewModel(
    private val repository: ChatRepository,
    private val myId: String?,
    private val excludedIds: Set<String> = emptySet()
) : ViewModel() {

    var suggestions by mutableStateOf<UiState<List<UserSummaryDto>>>(UiState.Loading)
        private set
    var query by mutableStateOf("")
        private set
    var results by mutableStateOf<UiState<List<UserSummaryDto>>?>(null)
        private set
    var selected by mutableStateOf<List<UserSummaryDto>>(emptyList())
        private set
    var groupName by mutableStateOf("")
        private set
    var submitting by mutableStateOf(false)
        private set
    var notice by mutableStateOf<AppError?>(null)
        private set
    var nameMissing by mutableStateOf(false)
        private set

    private var searchJob: Job? = null

    init {
        loadSuggestions()
    }

    fun loadSuggestions() {
        suggestions = UiState.Loading
        viewModelScope.launch {
            suggestions = when (val result = repository.suggestedPeople(myId)) {
                is ApiResult.Success -> filter(result.data).let { if (it.isEmpty()) UiState.Empty else UiState.Content(it) }
                is ApiResult.Failure -> UiState.Error(result.error)
            }
        }
    }

    fun onQueryChange(value: String) {
        query = value
        searchJob?.cancel()
        val trimmed = value.trim()
        if (trimmed.isEmpty()) {
            results = null
            return
        }
        results = UiState.Loading
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            results = when (val result = repository.searchPeople(trimmed)) {
                is ApiResult.Success -> filter(result.data).let { if (it.isEmpty()) UiState.Empty else UiState.Content(it) }
                is ApiResult.Failure -> UiState.Error(result.error)
            }
        }
    }

    fun retrySearch() = onQueryChange(query)

    fun toggle(user: UserSummaryDto) {
        selected = if (selected.any { it.id == user.id }) selected.filterNot { it.id == user.id } else selected + user
        if (selected.size < 2) nameMissing = false
    }

    fun isSelected(user: UserSummaryDto): Boolean = selected.any { it.id == user.id }

    fun onGroupNameChange(value: String) {
        groupName = value.take(GROUP_NAME_MAX)
        if (value.isNotBlank()) nameMissing = false
    }

    fun consumeNotice() {
        notice = null
    }

    fun start(onOpen: (String) -> Unit) {
        if (submitting || selected.isEmpty()) return
        if (selected.size > 1 && groupName.isBlank()) {
            nameMissing = true
            return
        }
        submitting = true
        viewModelScope.launch {
            val result = if (selected.size == 1) {
                repository.openWith(selected.first().id)
            } else {
                repository.createGroup(groupName, selected.map { it.id }, null)
            }
            when (result) {
                is ApiResult.Success -> onOpen(result.data.id)
                is ApiResult.Failure -> notice = result.error
            }
            submitting = false
        }
    }

    fun openWith(userId: String, onOpen: (String) -> Unit) {
        if (submitting) return
        submitting = true
        viewModelScope.launch {
            when (val result = repository.openWith(userId)) {
                is ApiResult.Success -> onOpen(result.data.id)
                is ApiResult.Failure -> notice = result.error
            }
            submitting = false
        }
    }

    private fun filter(list: List<UserSummaryDto>): List<UserSummaryDto> =
        list.filter { it.id != myId && it.isMe != true && it.id !in excludedIds }.distinctBy { it.id }

    companion object {
        const val GROUP_NAME_MAX = 60
        private const val SEARCH_DEBOUNCE_MS = 300L
    }
}

class GroupInfoViewModel(
    val conversationId: String,
    private val repository: ChatRepository,
    private val realtime: ChatRealtime,
    private val myId: String?
) : ViewModel() {

    var conversation by mutableStateOf<UiState<ConversationDto>>(UiState.Loading)
        private set
    var members by mutableStateOf<UiState<List<GroupMemberDto>>>(UiState.Loading)
        private set
    var busy by mutableStateOf(false)
        private set
    var notice by mutableStateOf<AppError?>(null)
        private set
    var updated by mutableStateOf(false)
        private set
    var left by mutableStateOf(false)
        private set

    init {
        load()
        viewModelScope.launch {
            realtime.events.collect { event ->
                if (event is RealtimeEvent.ConversationChanged && event.conversationId == conversationId) {
                    if (event.change == "removed") left = true else load()
                }
            }
        }
    }

    val isAdmin: Boolean get() = (conversation as? UiState.Content)?.data?.myRole == GroupRoleValues.ADMIN

    val memberIds: Set<String> get() = (members as? UiState.Content)?.data?.map { it.user.id }?.toSet().orEmpty()

    fun load() {
        viewModelScope.launch {
            when (val result = repository.conversation(conversationId)) {
                is ApiResult.Success -> conversation = UiState.Content(result.data)
                is ApiResult.Failure -> if (conversation is UiState.Content) notice = result.error else conversation = UiState.Error(result.error)
            }
        }
        viewModelScope.launch {
            members = when (val result = repository.members(conversationId)) {
                is ApiResult.Success -> UiState.Content(sortMembers(result.data))
                is ApiResult.Failure -> UiState.Error(result.error)
            }
        }
    }

    private fun sortMembers(list: List<GroupMemberDto>): List<GroupMemberDto> =
        list.sortedWith(
            compareByDescending<GroupMemberDto> { it.user.id == myId }
                .thenByDescending { it.role == GroupRoleValues.ADMIN }
                .thenBy { it.user.displayName.lowercase() }
        )

    fun consumeNotice() {
        notice = null
    }

    fun consumeUpdated() {
        updated = false
    }

    fun rename(title: String, onDone: () -> Unit) {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return
        run({ repository.renameGroup(conversationId, trimmed) }) { data ->
            conversation = UiState.Content(data)
            onDone()
        }
    }

    fun setPhoto(uri: String) {
        run({ repository.setGroupPhoto(conversationId, uri) }) { data -> conversation = UiState.Content(data) }
    }

    fun addMembers(userIds: List<String>, onDone: () -> Unit) {
        if (userIds.isEmpty()) return
        run({ repository.addMembers(conversationId, userIds) }) { data ->
            members = UiState.Content(sortMembers(data))
            onDone()
        }
    }

    fun setRole(member: GroupMemberDto, admin: Boolean) {
        val role = if (admin) GroupRoleValues.ADMIN else GroupRoleValues.MEMBER
        run({ repository.setRole(conversationId, member.user.id, role) }) { data -> members = UiState.Content(sortMembers(data)) }
    }

    fun remove(member: GroupMemberDto) {
        run({ repository.removeMember(conversationId, member.user.id) }) {
            val current = (members as? UiState.Content)?.data.orEmpty()
            members = UiState.Content(current.filterNot { it.user.id == member.user.id })
        }
    }

    fun leave() {
        run({ repository.leave(conversationId) }) { left = true }
    }

    private fun <T> run(request: suspend () -> ApiResult<T>, onSuccess: (T) -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            when (val result = request()) {
                is ApiResult.Success -> {
                    onSuccess(result.data)
                    updated = true
                }
                is ApiResult.Failure -> notice = result.error
            }
            busy = false
        }
    }
}
