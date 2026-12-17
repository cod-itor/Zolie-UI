package com.zolie.app.core.push

import android.content.Intent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface PushDestination {
    data class Conversation(val conversationId: String) : PushDestination
    data class Activity(
        val notificationId: String?,
        val targetType: String?,
        val targetId: String?
    ) : PushDestination
    data class Reel(val reelId: String) : PushDestination
    data object Home : PushDestination

    companion object {
        fun from(payload: PushPayload): PushDestination = when (payload.kind) {
            PushKind.MESSAGE -> payload.conversationId?.let(::Conversation) ?: Home
            PushKind.REEL -> payload.reelId?.let(::Reel) ?: Home
            PushKind.ACTIVITY -> Activity(payload.notificationId, payload.targetType, payload.targetId)
        }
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
