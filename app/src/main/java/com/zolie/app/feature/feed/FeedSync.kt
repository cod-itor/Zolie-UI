package com.zolie.app.feature.feed

import com.zolie.app.core.network.dto.EventDto
import com.zolie.app.core.network.dto.PostDto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

sealed interface FeedChange {
    data class Created(val post: PostDto) : FeedChange
    data class Updated(val postId: String, val transform: (PostDto) -> PostDto) : FeedChange
    data class Hidden(val postId: String, val hidden: Boolean) : FeedChange
    data class Removed(val postId: String) : FeedChange
    data class EventSaved(val event: EventDto) : FeedChange
    data class EventRemoved(val eventId: String) : FeedChange
    data class StorySeen(val userId: String, val hasUnseen: Boolean) : FeedChange
    data object StoriesChanged : FeedChange
}

/**
 * Keeps the same post, event or story in step on every open screen. Main thread only.
 * [scope] outlives single screens, so a like or a comment still reaches the server after going back.
 */
class FeedSync(
    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
) {
    private val listeners = linkedSetOf<(FeedChange) -> Unit>()
    private val _messages = MutableSharedFlow<FeedMessage>(extraBufferCapacity = 8)
    val messages: SharedFlow<FeedMessage> = _messages.asSharedFlow()

    fun register(listener: (FeedChange) -> Unit): () -> Unit {
        listeners += listener
        return { listeners -= listener }
    }

    fun publish(change: FeedChange) {
        listeners.toList().forEach { it(change) }
    }

    fun show(message: FeedMessage) {
        _messages.tryEmit(message)
    }

    companion object {
        val shared = FeedSync()
    }
}
