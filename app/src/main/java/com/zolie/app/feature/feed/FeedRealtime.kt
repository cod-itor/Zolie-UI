package com.zolie.app.feature.feed

import com.zolie.app.core.realtime.RealtimeClient
import com.zolie.app.core.realtime.RealtimeConnectionState
import com.zolie.app.core.realtime.RealtimeEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

interface FeedRealtime {
    val events: Flow<RealtimeEvent>
    val connected: Flow<Boolean>
    fun watchPosts(ids: List<String>): Boolean

    object None : FeedRealtime {
        override val events: Flow<RealtimeEvent> = emptyFlow()
        override val connected: Flow<Boolean> = emptyFlow()
        override fun watchPosts(ids: List<String>): Boolean = false
    }
}

private const val WATCH_OWNER = "feed"

class ClientFeedRealtime(private val client: RealtimeClient) : FeedRealtime {
    override val events: Flow<RealtimeEvent> = client.events
    override val connected: Flow<Boolean> =
        client.state.map { it == RealtimeConnectionState.CONNECTED }.distinctUntilChanged()

    override fun watchPosts(ids: List<String>): Boolean = client.watches.set(WATCH_OWNER, posts = ids)
}

/** Every watch message replaces the last one, so all open screens share one set. */
class PostWatchSet {
    private val byOwner = linkedMapOf<Any, List<String>>()

    fun set(owner: Any, ids: List<String>): Boolean {
        val before = union()
        if (ids.isEmpty()) byOwner.remove(owner) else byOwner[owner] = ids
        return union() != before
    }

    fun union(): List<String> = byOwner.values.reversed().flatten().distinct().take(MAX_WATCHED)

    companion object {
        const val MAX_WATCHED = 50
        val shared = PostWatchSet()
    }
}

class PostWatcher(
    private val scope: CoroutineScope,
    private val realtime: FeedRealtime,
    private val watchSet: PostWatchSet = PostWatchSet.shared
) {
    private var sendJob: Job? = null

    init {
        scope.launch {
            realtime.connected.collect { connected -> if (connected) realtime.watchPosts(watchSet.union()) }
        }
    }

    fun watch(ids: List<String>) {
        if (!watchSet.set(this, ids)) return
        sendJob?.cancel()
        sendJob = scope.launch {
            delay(SEND_DELAY_MS)
            realtime.watchPosts(watchSet.union())
        }
    }

    fun clear() {
        if (watchSet.set(this, emptyList())) realtime.watchPosts(watchSet.union())
    }

    private companion object {
        const val SEND_DELAY_MS = 400L
    }
}
