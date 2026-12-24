package com.zolie.app.feature.chat

import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.api.ChatApi
import com.zolie.app.core.network.api.ExploreApi
import com.zolie.app.core.network.api.NotesApi
import com.zolie.app.core.network.api.ProfilesApi
import com.zolie.app.core.network.api.SearchApi
import com.zolie.app.core.network.dto.AddMembersRequestDto
import com.zolie.app.core.network.dto.ConversationDto
import com.zolie.app.core.network.dto.CreateGroupRequestDto
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.DeleteMessageScopeValues
import com.zolie.app.core.network.dto.EditMessageRequestDto
import com.zolie.app.core.network.dto.ForwardMessageRequestDto
import com.zolie.app.core.network.dto.GroupMemberDto
import com.zolie.app.core.network.dto.MemberRoleRequestDto
import com.zolie.app.core.network.dto.MessageDto
import com.zolie.app.core.network.dto.MessageReactionRequestDto
import com.zolie.app.core.network.dto.MessageTypeValues
import com.zolie.app.core.network.dto.NoteDto
import com.zolie.app.core.network.dto.NoteRequestDto
import com.zolie.app.core.network.dto.OpenConversationRequestDto
import com.zolie.app.core.network.dto.ReadRequestDto
import com.zolie.app.core.network.dto.SendMessageRequestDto
import com.zolie.app.core.network.dto.UpdateGroupRequestDto
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.core.network.safeApiCall
import com.zolie.app.core.network.safeEmptyApiCall
import kotlinx.serialization.json.Json

fun interface ChatImageUploader {
    suspend fun upload(uri: String): ApiResult<String>
}

class ChatRepository(
    private val chatApi: ChatApi,
    private val notesApi: NotesApi,
    private val searchApi: SearchApi,
    private val exploreApi: ExploreApi,
    private val profilesApi: ProfilesApi,
    private val uploader: ChatImageUploader,
    private val json: Json,
    val media: ChatMediaServices
) {
    suspend fun conversations(folder: String?, query: String? = null, cursor: String? = null): ApiResult<CursorPageDto<ConversationDto>> =
        safeApiCall(json) { chatApi.listConversations(folder = folder, query = query?.takeIf { it.isNotBlank() }, cursor = cursor, limit = PAGE_SIZE) }

    suspend fun conversation(id: String): ApiResult<ConversationDto> = safeApiCall(json) { chatApi.getConversation(id) }

    suspend fun openWith(userId: String): ApiResult<ConversationDto> =
        safeApiCall(json) { chatApi.openConversation(OpenConversationRequestDto(userId)) }

    suspend fun unreadCount(): ApiResult<Long> = when (val r = safeApiCall(json) { chatApi.unreadConversationCount() }) {
        is ApiResult.Success -> ApiResult.Success(r.data.count)
        is ApiResult.Failure -> r
    }

    suspend fun accept(id: String) = safeEmptyApiCall(json) { chatApi.acceptMessageRequest(id) }
    suspend fun delete(id: String) = safeEmptyApiCall(json) { chatApi.deleteConversation(id) }
    suspend fun setMuted(id: String, muted: Boolean) =
        safeEmptyApiCall(json) { if (muted) chatApi.muteConversation(id) else chatApi.unmuteConversation(id) }
    suspend fun setPinned(id: String, pinned: Boolean) =
        safeEmptyApiCall(json) { if (pinned) chatApi.pinConversation(id) else chatApi.unpinConversation(id) }

    suspend fun messages(conversationId: String, cursor: String?): ApiResult<CursorPageDto<MessageDto>> =
        safeApiCall(json) { chatApi.listMessages(conversationId, cursor = cursor, limit = PAGE_SIZE) }

    suspend fun sharedMedia(conversationId: String, cursor: String?): ApiResult<CursorPageDto<MessageDto>> =
        safeApiCall(json) { chatApi.listConversationMedia(conversationId, cursor = cursor, limit = PAGE_SIZE) }

    suspend fun sendText(conversationId: String, clientId: String, text: String, replyTo: String?): ApiResult<MessageDto> =
        safeApiCall(json) {
            chatApi.sendMessage(
                conversationId,
                SendMessageRequestDto(clientMessageId = clientId, type = MessageTypeValues.TEXT, text = text, replyToMessageId = replyTo)
            )
        }

    /** Uploads the photo, voice note or video of [message], then sends it. */
    suspend fun deliverMedia(message: ChatMessage, progress: DeliveryProgress): ApiResult<MessageDto> {
        val dto = message.dto
        val uploaded = message.uploadedMediaId?.let { ApiResult.Success(it) } ?: media.uploader.upload(message, progress::uploading)
        val mediaId = when (uploaded) {
            is ApiResult.Success -> uploaded.data
            is ApiResult.Failure -> return ApiResult.Failure(ChatMediaRules.explain(dto.type, uploaded.error))
        }
        progress.uploaded(mediaId)
        val sent = safeApiCall(json) {
            chatApi.sendMessage(
                dto.conversationId,
                SendMessageRequestDto(
                    clientMessageId = dto.clientMessageId.orEmpty(),
                    type = dto.type,
                    text = dto.text?.takeIf { it.isNotBlank() },
                    mediaId = mediaId,
                    replyToMessageId = dto.replyTo?.id
                )
            )
        }
        return when (sent) {
            is ApiResult.Success -> sent.also { media.voiceNotes.saveWaveform(it.data.id, message.local?.waveform.orEmpty()) }
            is ApiResult.Failure -> ApiResult.Failure(ChatMediaRules.explain(dto.type, sent.error))
        }
    }

    suspend fun markRead(conversationId: String, lastMessageId: String?) =
        safeApiCall(json) { chatApi.markRead(conversationId, ReadRequestDto(lastMessageId)) }

    suspend fun react(messageId: String, emoji: String) =
        safeApiCall(json) { chatApi.react(messageId, MessageReactionRequestDto(emoji)) }

    suspend fun removeReaction(messageId: String) = safeApiCall(json) { chatApi.removeReaction(messageId) }

    suspend fun edit(messageId: String, text: String) =
        safeApiCall(json) { chatApi.editMessage(messageId, EditMessageRequestDto(text)) }

    suspend fun unsend(messageId: String) =
        safeEmptyApiCall(json) { chatApi.deleteMessage(messageId, DeleteMessageScopeValues.EVERYONE) }

    suspend fun deleteForMe(messageId: String) =
        safeEmptyApiCall(json) { chatApi.deleteMessage(messageId, DeleteMessageScopeValues.ME) }

    suspend fun forward(messageId: String, conversationIds: List<String>) =
        safeApiCall(json) { chatApi.forwardMessage(messageId, ForwardMessageRequestDto(conversationIds.take(MAX_FORWARD))) }

    suspend fun searchInChat(conversationId: String, query: String) =
        safeApiCall(json) { chatApi.searchConversationMessages(conversationId, query, limit = PAGE_SIZE) }

    suspend fun searchAllMessages(query: String) =
        safeApiCall(json) { chatApi.searchMessages(query, limit = PAGE_SIZE) }

    suspend fun createGroup(title: String, memberIds: List<String>, avatarMediaId: String?) =
        safeApiCall(json) { chatApi.createGroup(CreateGroupRequestDto(title.trim(), memberIds, avatarMediaId)) }

    suspend fun renameGroup(id: String, title: String) =
        safeApiCall(json) { chatApi.updateGroup(id, UpdateGroupRequestDto(title = title.trim())) }

    suspend fun setGroupPhoto(id: String, uri: String): ApiResult<ConversationDto> {
        val mediaId = when (val upload = uploader.upload(uri)) {
            is ApiResult.Success -> upload.data
            is ApiResult.Failure -> return upload
        }
        return safeApiCall(json) { chatApi.updateGroup(id, UpdateGroupRequestDto(avatarMediaId = mediaId)) }
    }

    suspend fun members(id: String): ApiResult<List<GroupMemberDto>> = safeApiCall(json) { chatApi.listMembers(id) }
    suspend fun addMembers(id: String, userIds: List<String>) = safeApiCall(json) { chatApi.addMembers(id, AddMembersRequestDto(userIds)) }
    suspend fun removeMember(id: String, userId: String) = safeEmptyApiCall(json) { chatApi.removeMember(id, userId) }
    suspend fun setRole(id: String, userId: String, role: String) =
        safeApiCall(json) { chatApi.setMemberRole(id, userId, MemberRoleRequestDto(role)) }
    suspend fun leave(id: String) = safeEmptyApiCall(json) { chatApi.leaveGroup(id) }

    suspend fun notes(): ApiResult<List<NoteDto>> = safeApiCall(json) { notesApi.listNotes() }
    suspend fun setNote(text: String) = safeApiCall(json) { notesApi.setNote(NoteRequestDto(text.trim())) }
    suspend fun clearNote() = safeEmptyApiCall(json) { notesApi.removeNote() }

    suspend fun searchPeople(query: String): ApiResult<List<UserSummaryDto>> =
        when (val r = safeApiCall(json) { searchApi.searchUsersPage(query.trim(), limit = PAGE_SIZE) }) {
            is ApiResult.Success -> ApiResult.Success(r.data.items)
            is ApiResult.Failure -> r
        }

    suspend fun suggestedPeople(myId: String?): ApiResult<List<UserSummaryDto>> {
        if (myId != null) {
            val following = safeApiCall(json) { profilesApi.listFollowing(myId, limit = PAGE_SIZE) }
            if (following is ApiResult.Success && following.data.items.isNotEmpty()) {
                return ApiResult.Success(following.data.items)
            }
        }
        return when (val r = safeApiCall(json) { exploreApi.suggestedUsers(limit = PAGE_SIZE) }) {
            is ApiResult.Success -> ApiResult.Success(r.data.items.map { it.user })
            is ApiResult.Failure -> r
        }
    }

    companion object {
        const val PAGE_SIZE = 30
        const val MAX_FORWARD = 5
        const val NOTE_MAX_LENGTH = 60
        const val MEDIA_PURPOSE = "chat"
    }
}
