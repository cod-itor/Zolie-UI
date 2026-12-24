package com.zolie.app.core.network.api

import com.zolie.app.core.network.dto.CommentDto
import com.zolie.app.core.network.dto.CreateCommentRequestDto
import com.zolie.app.core.network.dto.CreateReelRequestDto
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.LikeResponseDto
import com.zolie.app.core.network.dto.PinCommentRequestDto
import com.zolie.app.core.network.dto.ReactionRequestDto
import com.zolie.app.core.network.dto.ReelDto
import com.zolie.app.core.network.dto.ReelViewsRequestDto
import com.zolie.app.core.network.dto.SaveResponseDto
import com.zolie.app.core.network.dto.ShareResponseDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface ReelsApi {
    @POST("reels")
    suspend fun createReel(
        @Body body: CreateReelRequestDto,
        @Header("Idempotency-Key") idempotencyKey: String? = null
    ): ReelDto

    @GET("reels/feed")
    suspend fun feed(
        @Query("tab") tab: String? = null,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<ReelDto>

    @GET("reels/{id}")
    suspend fun getReel(@Path("id") id: String): ReelDto

    @DELETE("reels/{id}")
    suspend fun deleteReel(@Path("id") id: String): Response<Unit>

    @GET("users/{id}/reels")
    suspend fun listUserReels(
        @Path("id") id: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<ReelDto>

    @PUT("reels/{id}/like")
    suspend fun likeReel(
        @Path("id") id: String,
        @Body body: ReactionRequestDto = ReactionRequestDto()
    ): LikeResponseDto

    @DELETE("reels/{id}/like")
    suspend fun unlikeReel(@Path("id") id: String): LikeResponseDto

    @PUT("reels/{id}/save")
    suspend fun saveReel(@Path("id") id: String): SaveResponseDto

    @DELETE("reels/{id}/save")
    suspend fun unsaveReel(@Path("id") id: String): SaveResponseDto

    @POST("reels/views")
    suspend fun recordViews(@Body body: ReelViewsRequestDto): Response<Unit>

    @POST("reels/{id}/shares")
    suspend fun shareReel(@Path("id") id: String): ShareResponseDto

    @GET("reels/{id}/comments")
    suspend fun listComments(
        @Path("id") id: String,
        @Query("sort") sort: String? = null,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<CommentDto>

    @POST("reels/{id}/comments")
    suspend fun addComment(
        @Path("id") id: String,
        @Body body: CreateCommentRequestDto
    ): CommentDto

    @GET("reels/{id}/comments/hidden")
    suspend fun listHiddenComments(
        @Path("id") id: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<CommentDto>

    @PUT("reels/{id}/pinned-comment")
    suspend fun pinComment(
        @Path("id") id: String,
        @Body body: PinCommentRequestDto
    ): CommentDto

    @DELETE("reels/{id}/pinned-comment")
    suspend fun unpinComment(@Path("id") id: String): Response<Unit>
}
