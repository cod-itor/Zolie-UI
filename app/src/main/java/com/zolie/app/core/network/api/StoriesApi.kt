package com.zolie.app.core.network.api

import com.zolie.app.core.network.dto.CreateStoryRequestDto
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.HighlightDetailDto
import com.zolie.app.core.network.dto.HighlightDto
import com.zolie.app.core.network.dto.HighlightRequestDto
import com.zolie.app.core.network.dto.MessageDto
import com.zolie.app.core.network.dto.ReactionRequestDto
import com.zolie.app.core.network.dto.StickerAnswerRequestDto
import com.zolie.app.core.network.dto.StickerAnswersPageDto
import com.zolie.app.core.network.dto.StickerDto
import com.zolie.app.core.network.dto.StickerVoteRequestDto
import com.zolie.app.core.network.dto.StoryDto
import com.zolie.app.core.network.dto.StoryReplyRequestDto
import com.zolie.app.core.network.dto.StoryRingDto
import com.zolie.app.core.network.dto.UserSummaryDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface StoriesApi {
    @POST("stories")
    suspend fun createStory(
        @Body body: CreateStoryRequestDto,
        @Header("Idempotency-Key") idempotencyKey: String? = null
    ): StoryDto

    @GET("stories/feed")
    suspend fun listRings(): List<StoryRingDto>

    @GET("users/{id}/stories")
    suspend fun listUserStories(@Path("id") id: String): List<StoryDto>

    @GET("stories/{id}")
    suspend fun getStory(@Path("id") id: String): StoryDto

    @DELETE("stories/{id}")
    suspend fun deleteStory(@Path("id") id: String): Response<Unit>

    @POST("stories/{id}/views")
    suspend fun markSeen(@Path("id") id: String): Response<Unit>

    @GET("stories/{id}/viewers")
    suspend fun listViewers(
        @Path("id") id: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<UserSummaryDto>

    @POST("stories/{id}/replies")
    suspend fun reply(
        @Path("id") id: String,
        @Body body: StoryReplyRequestDto
    ): MessageDto

    @POST("stories/{id}/reactions")
    suspend fun react(
        @Path("id") id: String,
        @Body body: ReactionRequestDto
    ): MessageDto

    @DELETE("stories/{id}/reactions")
    suspend fun removeReaction(@Path("id") id: String): Response<Unit>

    @GET("me/stories/archive")
    suspend fun listArchive(
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<StoryDto>

    @POST("stories/{id}/stickers/{stickerId}/votes")
    suspend fun voteSticker(
        @Path("id") id: String,
        @Path("stickerId") stickerId: String,
        @Body body: StickerVoteRequestDto
    ): StickerDto

    @GET("stories/{id}/stickers/{stickerId}/responses")
    suspend fun listStickerAnswers(
        @Path("id") id: String,
        @Path("stickerId") stickerId: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): StickerAnswersPageDto

    @POST("stories/{id}/stickers/{stickerId}/responses")
    suspend fun answerSticker(
        @Path("id") id: String,
        @Path("stickerId") stickerId: String,
        @Body body: StickerAnswerRequestDto
    ): MessageDto

    @PUT("stories/{id}/stickers/{stickerId}/reminder")
    suspend fun setReminder(
        @Path("id") id: String,
        @Path("stickerId") stickerId: String
    ): Response<Unit>

    @DELETE("stories/{id}/stickers/{stickerId}/reminder")
    suspend fun removeReminder(
        @Path("id") id: String,
        @Path("stickerId") stickerId: String
    ): Response<Unit>

    @GET("users/{id}/highlights")
    suspend fun listUserHighlights(@Path("id") id: String): List<HighlightDto>

    @GET("highlights/{id}")
    suspend fun getHighlight(@Path("id") id: String): HighlightDetailDto

    @POST("me/highlights")
    suspend fun createHighlight(@Body body: HighlightRequestDto): HighlightDto

    @PATCH("me/highlights/{id}")
    suspend fun updateHighlight(
        @Path("id") id: String,
        @Body body: HighlightRequestDto
    ): HighlightDto

    @DELETE("me/highlights/{id}")
    suspend fun deleteHighlight(@Path("id") id: String): Response<Unit>

    @PUT("me/highlights/{id}/stories/{storyId}")
    suspend fun addHighlightStory(
        @Path("id") id: String,
        @Path("storyId") storyId: String
    ): Response<Unit>

    @DELETE("me/highlights/{id}/stories/{storyId}")
    suspend fun removeHighlightStory(
        @Path("id") id: String,
        @Path("storyId") storyId: String
    ): Response<Unit>
}
