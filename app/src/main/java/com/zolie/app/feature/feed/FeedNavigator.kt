package com.zolie.app.feature.feed

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
sealed interface FeedRoute {
    @Serializable
    data class Post(val postId: String, val focusComments: Boolean = false, val commentId: String? = null) : FeedRoute

    @Serializable
    data class Place(val placeId: String) : FeedRoute

    @Serializable
    data object Events : FeedRoute

    @Serializable
    data class Event(val eventId: String) : FeedRoute

    @Serializable
    data class EventForm(val eventId: String? = null) : FeedRoute

    /** Plays [userIds] in order, starting with [startUserId] (and [storyId] when given). */
    @Serializable
    data class Stories(val userIds: List<String>, val startUserId: String, val storyId: String? = null) : FeedRoute

    @Serializable
    data class Highlights(val highlightIds: List<String>, val startId: String) : FeedRoute

    @Serializable
    data object CreateStory : FeedRoute

    @Serializable
    data object StoryArchive : FeedRoute

    val needsAccount: Boolean get() = this is EventForm || this is CreateStory || this is StoryArchive || this is Stories
    val isModal: Boolean get() = this is EventForm || this is CreateStory || this is Stories || this is Highlights
}

@Serializable
data class FeedEntry(val key: String, val route: FeedRoute)

/** Back stack of this area's full screens, drawn on top of the main shell. */
class FeedNavigator(initial: List<FeedEntry> = emptyList()) {
    private val _stack = mutableStateListOf<FeedEntry>().apply { addAll(initial) }
    val stack: List<FeedEntry> get() = _stack
    val current: FeedEntry? get() = _stack.lastOrNull()

    fun open(route: FeedRoute) {
        if (current?.route == route) return
        _stack += FeedEntry(UUID.randomUUID().toString(), route)
    }

    fun replace(route: FeedRoute) {
        back()
        open(route)
    }

    fun back() {
        if (_stack.isNotEmpty()) _stack.removeAt(_stack.lastIndex)
    }

    /** Ignores late calls from a screen that is already on its way out. */
    fun close(entry: FeedEntry) {
        if (current?.key == entry.key) back()
    }

    fun clear() = _stack.clear()

    companion object {
        val Saver = Saver<FeedNavigator, String>(
            save = { Json.encodeToString(it.stack.toList()) },
            restore = { FeedNavigator(Json.decodeFromString<List<FeedEntry>>(it)) }
        )
    }
}

@Composable
fun rememberFeedNavigator(): FeedNavigator = rememberSaveable(saver = FeedNavigator.Saver) { FeedNavigator() }
