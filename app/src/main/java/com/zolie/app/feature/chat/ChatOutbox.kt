package com.zolie.app.feature.chat

import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.dto.MessageDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

interface DeliveryProgress {
    /** 0..1, from any thread. */
    fun uploading(progress: Float)
    fun uploaded(mediaId: String)
}

typealias Deliver = suspend (ChatMessage, DeliveryProgress) -> ApiResult<MessageDto>

/** Photos, voice notes and videos on their way. They go on uploading after the chat is closed. */
class ChatOutbox(private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)) {
    private class Running(val deliver: Deliver) {
        var job: Job? = null
    }

    private val running = HashMap<String, Running>()
    private val _entries = MutableStateFlow<List<ChatMessage>>(emptyList())
    private val _progress = MutableStateFlow<Map<String, Float>>(emptyMap())
    private val _delivered = MutableSharedFlow<ChatMessage>(extraBufferCapacity = 64)

    /** Messages being sent, and those that failed. */
    val entries: StateFlow<List<ChatMessage>> = _entries.asStateFlow()

    /** Upload progress by client message id. Kept apart from [entries] so the chat isn't rebuilt for every percent. */
    val progress: StateFlow<Map<String, Float>> = _progress.asStateFlow()
    val delivered: SharedFlow<ChatMessage> = _delivered.asSharedFlow()

    fun send(message: ChatMessage, deliver: Deliver) {
        val id = message.dto.clientMessageId ?: return
        if (id in running) return
        running[id] = Running(deliver)
        _entries.update { it + message.copy(sendState = SendState.SENDING, error = null) }
        run(id)
    }

    fun retry(id: String) {
        if (find(id)?.sendState != SendState.FAILED) return
        change(id) { it.copy(sendState = SendState.SENDING, error = null) }
        run(id)
    }

    /** Stops an upload or forgets a failed message. */
    fun remove(id: String) {
        running.remove(id)?.job?.cancel()
        _entries.update { list -> list.filterNot { it.dto.clientMessageId == id } }
        _progress.update { it - id }
    }

    /** Signing out must not send one person's messages as another. */
    fun clear() = running.keys.toList().forEach(::remove)

    private fun run(id: String) {
        val entry = running[id] ?: return
        val message = find(id) ?: return
        val report = object : DeliveryProgress {
            override fun uploading(progress: Float) =
                _progress.update { if (id in it) it + (id to progress.coerceIn(0f, 1f)) else it }

            override fun uploaded(mediaId: String) = change(id) { it.copy(uploadedMediaId = mediaId) }
        }
        _progress.update { it + (id to if (message.uploadedMediaId == null) 0f else 1f) }
        entry.job = scope.launch {
            when (val result = entry.deliver(message, report)) {
                is ApiResult.Success -> {
                    _delivered.tryEmit(ChatMessage(result.data, localImageUri = message.localImageUri, local = message.local))
                    remove(id)
                }
                is ApiResult.Failure -> {
                    _progress.update { it - id }
                    change(id) { it.copy(sendState = SendState.FAILED, error = result.error) }
                }
            }
        }
    }

    private fun find(id: String) = _entries.value.firstOrNull { it.dto.clientMessageId == id }

    private fun change(id: String, transform: (ChatMessage) -> ChatMessage) =
        _entries.update { list -> list.map { if (it.dto.clientMessageId == id) transform(it) else it } }
}
