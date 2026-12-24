package com.zolie.app.core.network.api

import com.zolie.app.core.network.dto.CommentDto
import com.zolie.app.core.network.dto.CreateCommentRequestDto
import com.zolie.app.core.network.dto.CreatePostRequestDto
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.LikeResponseDto
import com.zolie.app.core.network.dto.PinCommentRequestDto
import com.zolie.app.core.network.dto.PollDto
import com.zolie.app.core.network.dto.PollVoteRequestDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.PostViewsRequestDto
import com.zolie.app.core.network.dto.ReactionRequestDto
import com.zolie.app.core.network.dto.ReactionsPageDto
import com.zolie.app.core.network.dto.SaveResponseDto
import com.zolie.app.core.network.dto.SavedItemDto
import com.zolie.app.core.network.dto.ShareResponseDto
import com.zolie.app.core.network.dto.UpdateCommentRequestDto
import com.zolie.app.core.network.dto.UpdatePostRequestDto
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

interface PostsApi {
    @POST("posts")
    suspend fun createPost(@Body body: CreatePostRequestDto): PostDto

    @DELETE("posts/{id}")
    suspend fun deletePost(@Path("id") postId: String): Response<Unit>

    @PUT("posts/{id}/like")
    suspend fun likePost(
        @Path("id") postId: String,
        @Body body: ReactionRequestDto = ReactionRequestDto()
    ): LikeResponseDto

    @DELETE("posts/{id}/like")
    suspend fun unlikePost(@Path("id") postId: String): LikeResponseDto

    @PUT("posts/{id}/save")
    suspend fun savePost(@Path("id") postId: String): SaveResponseDto

    @DELETE("posts/{id}/save")
    suspend fun unsavePost(@Path("id") postId: String): SaveResponseDto

    @GET("posts/{id}/comments")
    suspend fun listComments(
        @Path("id") postId: String,
        @Query("limit") limit: Int = 30
    ): CursorPageDto<CommentDto>

    @POST("posts/{id}/comments")
    suspend fun addComment(
        @Path("id") postId: String,
        @Body body: CreateCommentRequestDto
    ): CommentDto

    @POST("posts/{id}/poll/votes")
    suspend fun votePoll(
        @Path("id") postId: String,
        @Body body: PollVoteRequestDto
    ): PollDto

    @GET("users/{id}/posts")
    suspend fun listUserPosts(
        @Path("id") userId: String,
        @Query("limit") limit: Int = 20
    ): CursorPageDto<PostDto>

    @GET("me/saved")
    suspend fun listSaved(@Query("limit") limit: Int = 30): CursorPageDto<SavedItemDto>

    @POST("posts")
    suspend fun createPostWithKey(
        @Header("Idempotency-Key") idempotencyKey: String,
        @Body body: CreatePostRequestDto
    ): PostDto

    @GET("posts/{id}")
    suspend fun getPost(@Path("id") id: String): PostDto

    @PATCH("posts/{id}")
    suspend fun updatePost(
        @Path("id") id: String,
        @Body body: UpdatePostRequestDto
    ): PostDto

    @GET("users/{id}/posts")
    suspend fun listUserPostsPage(
        @Path("id") id: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<PostDto>

    @GET("users/{id}/posts/pinned")
    suspend fun listPinnedPosts(@Path("id") id: String): List<PostDto>

    @GET("posts/{id}/likes")
    suspend fun listLikers(
        @Path("id") id: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<UserSummaryDto>

    @GET("posts/{id}/reactions")
    suspend fun listReactions(
        @Path("id") id: String,
        @Query("reaction") reaction: String? = null,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): ReactionsPageDto

    @GET("me/saved")
    suspend fun listSavedPage(
        @Query("type") type: String = "post",
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<SavedItemDto>

    @PUT("posts/{id}/hide")
    suspend fun hidePost(@Path("id") id: String): Response<Unit>

    @DELETE("posts/{id}/hide")
    suspend fun unhidePost(@Path("id") id: String): Response<Unit>

    @POST("posts/{id}/shares")
    suspend fun sharePost(@Path("id") id: String): ShareResponseDto

    @POST("posts/views")
    suspend fun recordViews(@Body body: PostViewsRequestDto): Response<Unit>

    @GET("posts/{id}/comments")
    suspend fun listCommentsPage(
        @Path("id") id: String,
        @Query("sort") sort: String? = null,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<CommentDto>

    @GET("posts/{id}/comments/hidden")
    suspend fun listHiddenComments(
        @Path("id") id: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<CommentDto>

    @PUT("posts/{id}/pinned-comment")
    suspend fun pinComment(
        @Path("id") id: String,
        @Body body: PinCommentRequestDto
    ): CommentDto

    @DELETE("posts/{id}/pinned-comment")
    suspend fun unpinComment(@Path("id") id: String): Response<Unit>

    @GET("comments/{id}/replies")
    suspend fun listReplies(
        @Path("id") id: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<CommentDto>

    @PATCH("comments/{id}")
    suspend fun updateComment(
        @Path("id") id: String,
        @Body body: UpdateCommentRequestDto
    ): CommentDto

    @DELETE("comments/{id}")
    suspend fun deleteComment(@Path("id") id: String): Response<Unit>

    @POST("comments/{id}/approve")
    suspend fun approveComment(@Path("id") id: String): CommentDto

    @PUT("comments/{id}/like")
    suspend fun likeComment(@Path("id") id: String): LikeResponseDto

    @DELETE("comments/{id}/like")
    suspend fun unlikeComment(@Path("id") id: String): LikeResponseDto
}
