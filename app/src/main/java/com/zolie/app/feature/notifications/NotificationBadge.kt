package com.zolie.app.feature.notifications

import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.api.NotificationsApi
import com.zolie.app.core.network.dto.MarkNotificationsReadRequestDto
import com.zolie.app.core.network.safeApiCall
import com.zolie.app.core.network.safeEmptyApiCall
import com.zolie.app.core.realtime.RealtimeClient
import com.zolie.app.core.realtime.RealtimeConnectionState
import com.zolie.app.core.realtime.RealtimeEvent
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

object NotificationReadEvents {
    private val _changes = MutableSharedFlow<Unit>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val changes: SharedFlow<Unit> = _changes.asSharedFlow()

    fun notifyChanged() {
        _changes.tryEmit(Unit)
    }
}

class NotificationBadge internal constructor(
    private val api: NotificationsApi,
    private val json: Json,
    private val scope: CoroutineScope,
    events: Flow<RealtimeEvent>,
    connection: Flow<RealtimeConnectionState>,
    readChanges: Flow<Unit>
) {
    constructor(
        api: NotificationsApi,
        realtime: RealtimeClient,
        json: Json,
        scope: CoroutineScope
    ) : this(api, json, scope, realtime.events, realtime.state, NotificationReadEvents.changes)

    private val _unreadCount = MutableStateFlow(0L)
    val unreadCount: StateFlow<Long> = _unreadCount.asStateFlow()

    private val _error = MutableStateFlow<AppError?>(null)
    val error: StateFlow<AppError?> = _error.asStateFlow()

    private val requests = SupervisorJob(scope.coroutineContext[Job])
    private val loadMutex = Mutex()
    private val version = AtomicLong()

    init {
        scope.launch {
            events.filterIsInstance<RealtimeEvent.Notification>().collect { event ->
                version.incrementAndGet()
                _unreadCount.value = event.unreadCount
            }
        }
        scope.launch {
            connection.filter { it == RealtimeConnectionState.CONNECTED }.collect { refresh() }
        }
        scope.launch {
            readChanges.collect { refresh() }
        }
    }

    fun refresh() {
        scope.launch(requests) { load() }
    }

    fun markAllSeen() {
        val previous = _unreadCount.value
        val marked = version.incrementAndGet()
        _unreadCount.value = 0L
        scope.launch(requests) {
            when (val result = safeEmptyApiCall(json) { api.markRead(MarkNotificationsReadRequestDto()) }) {
                is ApiResult.Success -> load()
                is ApiResult.Failure -> {
                    if (version.get() == marked) _unreadCount.value = previous
                    _error.value = result.error
                }
            }
        }
    }

    fun clear() {
        requests.cancelChildren()
        version.incrementAndGet()
        _unreadCount.value = 0L
        _error.value = null
    }

    private suspend fun load() = loadMutex.withLock {
        do {
            val started = version.get()
            val result = safeApiCall(json) { api.unreadCount().unreadCount }
            val settled = version.get() == started
            if (settled) {
                when (result) {
                    is ApiResult.Success -> {
                        _unreadCount.value = result.data
                        _error.value = null
                    }
                    is ApiResult.Failure -> _error.value = result.error
                }
            }
        } while (!settled)
    }
}
