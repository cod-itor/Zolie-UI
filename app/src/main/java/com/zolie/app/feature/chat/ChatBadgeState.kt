package com.zolie.app.feature.chat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.realtime.RealtimeConnectionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filter

@Composable
fun rememberChatUnreadCount(container: AppContainer, myId: String?): State<Long> {
    val context = LocalContext.current
    val badge = remember(container, myId) {
        if (myId == null) {
            null
        } else {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
            val repository = chatRepository(container, context.applicationContext.contentResolver)
            ChatBadge(
                loadCount = repository::unreadCount,
                events = container.realtime.events,
                myId = { myId },
                scope = scope
            ) to scope
        }
    }
    DisposableEffect(badge) {
        badge?.first?.refresh()
        onDispose { badge?.second?.cancel() }
    }
    LaunchedEffect(badge) {
        val current = badge?.first ?: return@LaunchedEffect
        container.realtime.state
            .filter { it == RealtimeConnectionState.CONNECTED }
            .collect { current.refresh() }
    }
    val fallback = remember { MutableStateFlow(0L) }
    return (badge?.first?.unreadCount ?: fallback).collectAsState()
}
