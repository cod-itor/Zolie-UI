package com.zolie.app.feature.chat

import com.zolie.app.core.realtime.RealtimeClient
import com.zolie.app.core.realtime.RealtimeEvent
import kotlinx.coroutines.flow.Flow

interface ChatRealtime {
    val events: Flow<RealtimeEvent>
    fun sendTyping(conversationId: String, typing: Boolean): Boolean
    fun markRead(conversationId: String, lastMessageId: String?): Boolean
    fun markDelivered(conversationId: String, lastMessageId: String?): Boolean
}

class RealtimeChatBridge(private val client: RealtimeClient) : ChatRealtime {
    override val events: Flow<RealtimeEvent> get() = client.events
    override fun sendTyping(conversationId: String, typing: Boolean) = client.sendTyping(conversationId, typing)
    override fun markRead(conversationId: String, lastMessageId: String?) = client.markRead(conversationId, lastMessageId)
    override fun markDelivered(conversationId: String, lastMessageId: String?) = client.markDelivered(conversationId, lastMessageId)
}
