package com.zolie.app.core.network.api

import com.zolie.app.core.network.dto.AddMembersRequestDto
import com.zolie.app.core.network.dto.ConversationDto
import com.zolie.app.core.network.dto.CountDto
import com.zolie.app.core.network.dto.CreateGroupRequestDto
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.EditMessageRequestDto
import com.zolie.app.core.network.dto.ForwardMessageRequestDto
import com.zolie.app.core.network.dto.GroupMemberDto
import com.zolie.app.core.network.dto.MemberRoleRequestDto
import com.zolie.app.core.network.dto.MessageDto
import com.zolie.app.core.network.dto.MessageReactionRequestDto
import com.zolie.app.core.network.dto.OpenConversationRequestDto
import com.zolie.app.core.network.dto.ReadReceiptDto
import com.zolie.app.core.network.dto.ReadRequestDto
import com.zolie.app.core.network.dto.SendMessageRequestDto
import com.zolie.app.core.network.dto.UpdateGroupRequestDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface ChatApi {
    @GET("conversations")
    suspend fun listConversations(
        @Query("folder") folder: String? = null,
        @Query("q") query: String? = null,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<ConversationDto>

    @POST("conversations")
    suspend fun openConversation(@Body body: OpenConversationRequestDto): ConversationDto

    @GET("conversations/{id}")
    suspend fun getConversation(@Path("id") conversationId: String): ConversationDto

    @DELETE("conversations/{id}")
    suspend fun deleteConversation(@Path("id") conversationId: String): Response<Unit>

    @POST("conversations/{id}/accept")
    suspend fun acceptMessageRequest(@Path("id") conversationId: String): Response<Unit>

    @PUT("conversations/{id}/mute")
    suspend fun muteConversation(@Path("id") conversationId: String): Response<Unit>

    @DELETE("conversations/{id}/mute")
    suspend fun unmuteConversation(@Path("id") conversationId: String): Response<Unit>

    @PUT("conversations/{id}/pin")
    suspend fun pinConversation(@Path("id") conversationId: String): Response<Unit>

    @DELETE("conversations/{id}/pin")
    suspend fun unpinConversation(@Path("id") conversationId: String): Response<Unit>

    @GET("conversations/{id}/media")
    suspend fun listConversationMedia(
        @Path("id") conversationId: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<MessageDto>

    @GET("conversations/unread-count")
    suspend fun unreadConversationCount(): CountDto

    @GET("conversations/{id}/messages")
    suspend fun listMessages(
        @Path("id") conversationId: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<MessageDto>

    @POST("conversations/{id}/messages")
    suspend fun sendMessage(
        @Path("id") conversationId: String,
        @Body body: SendMessageRequestDto
    ): MessageDto

    @POST("conversations/{id}/read")
    suspend fun markRead(
        @Path("id") conversationId: String,
        @Body body: ReadRequestDto
    ): ReadReceiptDto

    @PUT("messages/{id}/reaction")
    suspend fun react(
        @Path("id") messageId: String,
        @Body body: MessageReactionRequestDto
    ): MessageDto

    @DELETE("messages/{id}/reaction")
    suspend fun removeReaction(@Path("id") messageId: String): MessageDto

    @PATCH("messages/{id}")
    suspend fun editMessage(
        @Path("id") messageId: String,
        @Body body: EditMessageRequestDto
    ): MessageDto

    @DELETE("messages/{id}")
    suspend fun deleteMessage(
        @Path("id") messageId: String,
        @Query("for") scope: String? = null
    ): Response<Unit>

    @POST("messages/{id}/forward")
    suspend fun forwardMessage(
        @Path("id") messageId: String,
        @Body body: ForwardMessageRequestDto
    ): List<MessageDto>

    @GET("conversations/{id}/messages/search")
    suspend fun searchConversationMessages(
        @Path("id") conversationId: String,
        @Query("q") query: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<MessageDto>

    @GET("messages/search")
    suspend fun searchMessages(
        @Query("q") query: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<MessageDto>

    @POST("conversations/groups")
    suspend fun createGroup(@Body body: CreateGroupRequestDto): ConversationDto

    @PATCH("conversations/{id}")
    suspend fun updateGroup(
        @Path("id") conversationId: String,
        @Body body: UpdateGroupRequestDto
    ): ConversationDto

    @GET("conversations/{id}/members")
    suspend fun listMembers(@Path("id") conversationId: String): List<GroupMemberDto>

    @POST("conversations/{id}/members")
    suspend fun addMembers(
        @Path("id") conversationId: String,
        @Body body: AddMembersRequestDto
    ): List<GroupMemberDto>

    @DELETE("conversations/{id}/members/{userId}")
    suspend fun removeMember(
        @Path("id") conversationId: String,
        @Path("userId") userId: String
    ): Response<Unit>

    @PUT("conversations/{id}/members/{userId}/role")
    suspend fun setMemberRole(
        @Path("id") conversationId: String,
        @Path("userId") userId: String,
        @Body body: MemberRoleRequestDto
    ): List<GroupMemberDto>

    @POST("conversations/{id}/leave")
    suspend fun leaveGroup(@Path("id") conversationId: String): Response<Unit>
}
