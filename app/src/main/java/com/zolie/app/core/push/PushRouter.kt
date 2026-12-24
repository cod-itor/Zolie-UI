package com.zolie.app.core.push

import android.content.Intent
import com.zolie.app.core.navigation.ZolieRoute
import com.zolie.app.core.network.dto.NotificationTargetValues
import com.zolie.app.core.network.dto.NotificationTypeValues
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface PushDestination {
    data class Conversation(val conversationId: String) : PushDestination
    data class Activity(
        val notificationId: String?,
        val targetType: String?,
        val targetId: String?,
        val type: String? = null
    ) : PushDestination
    data class Reel(val reelId: String) : PushDestination
    data object Home : PushDestination

    companion object {
        fun from(payload: PushPayload): PushDestination = when (payload.kind) {
            PushKind.MESSAGE -> payload.conversationId?.let(::Conversation) ?: Home
            PushKind.REEL -> payload.reelId?.let(::Reel) ?: Home
            PushKind.ACTIVITY -> Activity(
                notificationId = payload.notificationId,
                targetType = payload.targetType,
                targetId = payload.targetId,
                type = payload.type
            )
        }
    }
}

fun PushDestination.toRoute(): ZolieRoute = when (this) {
    is PushDestination.Conversation -> ZolieRoute.Conversation(conversationId)
    is PushDestination.Activity -> notificationRoute(type = type, targetType = targetType, targetId = targetId)
    is PushDestination.Reel -> ZolieRoute.Clip(reelId)
    PushDestination.Home -> ZolieRoute.Home
}

fun notificationRoute(
    type: String?,
    targetType: String?,
    targetId: String?,
    actorId: String? = null,
    actorUsername: String? = null,
    postId: String? = null,
    reelId: String? = null,
    storyId: String? = null
): ZolieRoute {
    val id = targetId?.trim()?.takeIf { it.isNotEmpty() }
    val parentPost = postId?.trim()?.takeIf { it.isNotEmpty() }
    val parentReel = reelId?.trim()?.takeIf { it.isNotEmpty() }
    val parentStory = storyId?.trim()?.takeIf { it.isNotEmpty() }
    val route = when (targetType) {
        NotificationTargetValues.CONVERSATION -> id?.let { ZolieRoute.Conversation(it) } ?: ZolieRoute.Inbox
        NotificationTargetValues.POST -> id?.let { ZolieRoute.PostDetail(it) }
        NotificationTargetValues.REEL -> id?.let { ZolieRoute.Clip(it) }
        NotificationTargetValues.STORY -> id?.let { ZolieRoute.Story(it) }
        NotificationTargetValues.EVENT -> id?.let { ZolieRoute.Event(it) }
        NotificationTargetValues.COMMENT -> when {
            parentPost != null -> ZolieRoute.PostDetail(parentPost, commentId = id)
            parentReel != null -> ZolieRoute.Clip(parentReel)
            else -> null
        }
        NotificationTargetValues.STORY_STICKER -> parentStory?.let { ZolieRoute.Story(it) }
        NotificationTargetValues.MATCH -> ZolieRoute.Sneh
        NotificationTargetValues.USER -> id?.let { userId ->
            ZolieRoute.Profile(userId = userId, username = actorUsername.takeIf { userId == actorId })
        }
        else -> null
    }
    return when {
        route is ZolieRoute.Conversation -> route
        type == NotificationTypeValues.MATCH || type == NotificationTypeValues.DATING_INTRO -> ZolieRoute.Sneh
        route != null -> route
        type == NotificationTypeValues.MESSAGE -> ZolieRoute.Inbox
        actorId != null -> ZolieRoute.Profile(userId = actorId, username = actorUsername)
        else -> ZolieRoute.Notifications
    }
}

class PushRouter {
    private val _pending = MutableStateFlow<PushDestination?>(null)
    val pending: StateFlow<PushDestination?> = _pending.asStateFlow()

    fun open(payload: PushPayload) {
        _pending.value = PushDestination.from(payload)
    }

    fun consume() {
        _pending.value = null
    }
}

object PushIntents {
    private const val EXTRA_PREFIX = "com.zolie.app.push."
    private const val EXTRA_FROM_PUSH = "${EXTRA_PREFIX}from_push"

    fun write(intent: Intent, payload: PushPayload) {
        intent.putExtra(EXTRA_FROM_PUSH, true)
        payload.toData().forEach { (key, value) -> intent.putExtra(EXTRA_PREFIX + key, value) }
    }

    fun read(intent: Intent?): PushPayload? {
        val extras = intent?.extras ?: return null
        if (!extras.getBoolean(EXTRA_FROM_PUSH, false)) return null
        val data = extras.keySet()
            .filter { it.startsWith(EXTRA_PREFIX) && it != EXTRA_FROM_PUSH }
            .mapNotNull { key -> extras.getString(key)?.let { key.removePrefix(EXTRA_PREFIX) to it } }
            .toMap()
        return PushPayload.fromData(data)
    }

    fun clear(intent: Intent) {
        intent.removeExtra(EXTRA_FROM_PUSH)
    }
}
