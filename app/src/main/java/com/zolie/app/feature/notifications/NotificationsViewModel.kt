package com.zolie.app.feature.notifications

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zolie.app.core.navigation.ZolieRoute
import com.zolie.app.core.network.ApiErrorCode
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.NotificationDto
import com.zolie.app.core.network.dto.NotificationTypeValues
import com.zolie.app.core.realtime.RealtimeConnectionState
import com.zolie.app.core.realtime.RealtimeEvent
import com.zolie.app.core.ui.CursorPager
import com.zolie.app.core.ui.OptimisticToggles
import com.zolie.app.core.ui.UiState
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class FollowRequestState { PENDING, ACCEPTED, DECLINED }

class NotificationsViewModel(
    private val repository: NotificationsRepository,
    events: Flow<RealtimeEvent>,
    connection: Flow<RealtimeConnectionState>,
    private val onReadChanged: () -> Unit
) : ViewModel() {
    var actionError by mutableStateOf<AppError?>(null)
        private set
    var followRequests by mutableStateOf<Map<String, FollowRequestState>>(emptyMap())
        private set

    private val requestToggles = OptimisticToggles<String>(viewModelScope)
    private val liveSinceRefresh = mutableListOf<NotificationDto>()
    private var followRequestsLoaded = false
    private var onFirstPage = true
    private var confirmedReadUpTo = Long.MIN_VALUE

    val pager = CursorPager(viewModelScope, NotificationDto::id, ::loadPage)

    val hasUnread: Boolean get() = pager.items.any { !it.read }

    init {
        viewModelScope.launch {
            events.filterIsInstance<RealtimeEvent.Notification>().collect { onLiveNotification(it.notification) }
        }
        viewModelScope.launch {
            connection.drop(1).filter { it == RealtimeConnectionState.CONNECTED }.collect {
                if (onFirstPage) pager.refresh()
            }
        }
        pager.refresh()
    }

    fun refresh() {
        pager.refresh()
    }

    fun open(notification: NotificationDto): ZolieRoute {
        if (!notification.read) markReadUpTo(notification)
        return notification.route()
    }

    fun markAllRead() {
        if (!hasUnread) return
        val newest = pager.items.maxByOrNull { it.createdAtMillis() ?: Long.MIN_VALUE } ?: return
        markReadUpTo(newest)
    }

    fun followRequestState(notification: NotificationDto): FollowRequestState? {
        if (notification.type != NotificationTypeValues.FOLLOW_REQUEST) return null
        val requesterId = notification.actor?.id ?: return null
        val newest = pager.items.firstOrNull {
            it.type == NotificationTypeValues.FOLLOW_REQUEST && it.actor?.id == requesterId
        }
        return if (newest?.id == notification.id) followRequests[requesterId] else null
    }

    fun respondToFollowRequest(userId: String, accept: Boolean) {
        if (followRequests[userId] != FollowRequestState.PENDING) return
        requestToggles.toggle(
            key = userId,
            current = FollowRequestState.PENDING,
            optimistic = if (accept) FollowRequestState.ACCEPTED else FollowRequestState.DECLINED,
            apply = { state -> followRequests = followRequests + (userId to state) },
            request = {
                withContext(NonCancellable) {
                    if (accept) repository.acceptFollowRequest(userId) else repository.declineFollowRequest(userId)
                }
            },
            onError = { error ->
                if ((error as? AppError.Api)?.code == ApiErrorCode.NOT_FOUND) {
                    followRequests = followRequests - userId
                }
                actionError = error
            }
        )
    }

    fun consumeActionError() {
        actionError = null
    }

    private suspend fun loadPage(cursor: String?): ApiResult<CursorPageDto<NotificationDto>> {
        val isRefresh = cursor == null
        if (isRefresh) liveSinceRefresh.clear()
        val result = repository.list(cursor)
        if (result !is ApiResult.Success) return result
        var items = result.data.items.map { if (it.isReadBy(confirmedReadUpTo)) it.copy(read = true) else it }
        if (isRefresh) items = liveSinceRefresh.fold(items, ::mergeLiveNotification)
        onFirstPage = isRefresh
        val hasRequests = items.any { it.type == NotificationTypeValues.FOLLOW_REQUEST }
        if (hasRequests && (isRefresh || !followRequestsLoaded)) {
            viewModelScope.launch { loadFollowRequests() }
        }
        return ApiResult.Success(result.data.copy(items = items))
    }

    private suspend fun loadFollowRequests() {
        followRequestsLoaded = true
        when (val result = repository.pendingFollowRequesterIds()) {
            is ApiResult.Success -> {
                val pending = result.data
                    .filterNot { requestToggles.isBusy(it) }
                    .associateWith { FollowRequestState.PENDING }
                followRequests = followRequests.filterValues { it != FollowRequestState.PENDING } + pending
            }
            is ApiResult.Failure -> {
                followRequestsLoaded = false
                actionError = result.error
            }
        }
    }

    private fun onLiveNotification(notification: NotificationDto) {
        liveSinceRefresh += notification
        if (notification.type == NotificationTypeValues.FOLLOW_REQUEST) {
            notification.actor?.let { followRequests = followRequests + (it.id to FollowRequestState.PENDING) }
        }
        if (pager.state is UiState.Content || pager.state is UiState.Empty) {
            pager.update { mergeLiveNotification(it, notification) }
        }
    }

    private fun markReadUpTo(notification: NotificationDto) {
        val upTo = notification.createdAtMillis() ?: Long.MIN_VALUE
        fun covers(item: NotificationDto) = item.id == notification.id || item.isReadBy(upTo)
        val marked = pager.items.filter { !it.read && covers(it) }.mapTo(mutableSetOf()) { it.id }
        setRead(read = true) { it.id in marked }
        viewModelScope.launch {
            withContext(NonCancellable) {
                when (val result = repository.markReadUpTo(notification.id)) {
                    is ApiResult.Success -> {
                        confirmedReadUpTo = maxOf(confirmedReadUpTo, upTo)
                        setRead(read = true, matches = ::covers)
                        onReadChanged()
                    }
                    is ApiResult.Failure -> {
                        setRead(read = false) { it.id in marked && !it.isReadBy(confirmedReadUpTo) }
                        actionError = result.error
                    }
                }
            }
        }
    }

    private fun setRead(read: Boolean, matches: (NotificationDto) -> Boolean) {
        if (pager.items.isEmpty()) return
        pager.update { items -> items.map { if (it.read != read && matches(it)) it.copy(read = read) else it } }
    }

    private fun NotificationDto.isReadBy(upTo: Long): Boolean {
        val time = createdAtMillis() ?: return false
        return time <= upTo
    }
}
