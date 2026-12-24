package com.zolie.app.core.navigation

sealed interface ZolieRoute {
    data class Conversation(val conversationId: String) : ZolieRoute
    data object Inbox : ZolieRoute
    data object MessageRequests : ZolieRoute
    data class DirectMessage(val userId: String) : ZolieRoute
    data object Notifications : ZolieRoute
    data object Sneh : ZolieRoute
    data class PostDetail(val postId: String, val commentId: String? = null) : ZolieRoute
    data class Profile(val userId: String? = null, val username: String? = null) : ZolieRoute
    data class Clip(val reelId: String, val commentId: String? = null) : ZolieRoute
    data class Story(val storyId: String) : ZolieRoute
    data class Event(val eventId: String) : ZolieRoute
    data object Home : ZolieRoute
}
