package com.zolie.app.feature.chat

import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.realtime.RealtimeEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class ChatBadge(
    private val loadCount: suspend () -> ApiResult<Long>,
    events: Flow<RealtimeEvent>,
    private val myId: () -> String?,
    private val scope: CoroutineScope
) {
    private val _unread = MutableStateFlow(0L)
    val unreadCount: StateFlow<Long> = _unread.asStateFlow()

    private var pending: Job? = null

    init {
        scope.launch {
            events.collect { event ->
                when (event) {
                    is RealtimeEvent.NewMessage -> if (event.message.senderId != myId()) refreshSoon()
                    is RealtimeEvent.ReadReceipt -> if (event.readerId == myId()) refreshSoon()
                    is RealtimeEvent.ConversationChanged -> refreshSoon()
                    else -> Unit
                }
            }
        }
    }

    fun refresh() {
        pending?.cancel()
        pending = scope.launch { fetch() }
    }

    fun clear() {
        pending?.cancel()
        _unread.value = 0
    }

    private fun refreshSoon() {
        pending?.cancel()
        pending = scope.launch {
            delay(DEBOUNCE_MS)
            fetch()
        }
    }

    private suspend fun fetch() {
        val result = loadCount()
        if (result is ApiResult.Success) _unread.value = result.data.coerceAtLeast(0)
    }

    private companion object {
        const val DEBOUNCE_MS = 400L
    }
}
