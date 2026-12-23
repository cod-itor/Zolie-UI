package com.zolie.app.core.network.api

import com.zolie.app.core.network.SKIP_AUTH_HEADER
import com.zolie.app.core.network.dto.AvailabilityResponseDto
import com.zolie.app.core.network.dto.CommentDto
import com.zolie.app.core.network.dto.CreateCommentRequestDto
import com.zolie.app.core.network.dto.CreatePostRequestDto
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.CustomTokenResponseDto
import com.zolie.app.core.network.dto.DeletionRequestDto
import com.zolie.app.core.network.dto.DeletionResponseDto
import com.zolie.app.core.network.dto.DeviceDto
import com.zolie.app.core.network.dto.DeviceRegistrationDto
import com.zolie.app.core.network.dto.EmailCodeLoginRequestDto
import com.zolie.app.core.network.dto.EmailCodeRequestDto
import com.zolie.app.core.network.dto.EmailCodeSentDto
import com.zolie.app.core.network.dto.EmailVerificationConfirmRequestDto
import com.zolie.app.core.network.dto.InterestDto
import com.zolie.app.core.network.dto.LikeResponseDto
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.dto.MediaResponseDto
import com.zolie.app.core.network.dto.PasswordLoginRequestDto
import com.zolie.app.core.network.dto.PasswordResetRequestDto
import com.zolie.app.core.network.dto.PlaceDto
import com.zolie.app.core.network.dto.PollDto
import com.zolie.app.core.network.dto.PollVoteRequestDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.ReactionRequestDto
import com.zolie.app.core.network.dto.SaveResponseDto
import com.zolie.app.core.network.dto.SavedItemDto
import com.zolie.app.core.network.dto.SettingsDto
import com.zolie.app.core.network.dto.SyncRequestDto
import com.zolie.app.core.network.dto.UpdateInterestsRequestDto
import com.zolie.app.core.network.dto.UpdateProfileRequestDto
import com.zolie.app.core.network.dto.UpdateSettingsRequestDto
import com.zolie.app.core.network.dto.UploadUrlRequestDto
import com.zolie.app.core.network.dto.UploadUrlResponseDto
import com.zolie.app.core.network.dto.UserSummaryDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface AuthApi {
    @GET("usernames/{username}/availability")
    suspend fun checkUsername(@Path("username") username: String): AvailabilityResponseDto

    @Headers(SKIP_AUTH_HEADER)
    @POST("auth/password-login")
    suspend fun loginWithPassword(@Body body: PasswordLoginRequestDto): CustomTokenResponseDto

    @Headers(SKIP_AUTH_HEADER)
    @POST("auth/email-codes")
    suspend fun requestEmailCode(@Body body: EmailCodeRequestDto): EmailCodeSentDto

    @Headers(SKIP_AUTH_HEADER)
    @POST("auth/email-codes/login")
    suspend fun loginWithEmailCode(@Body body: EmailCodeLoginRequestDto): CustomTokenResponseDto

    @Headers(SKIP_AUTH_HEADER)
    @POST("auth/password-reset/check")
    suspend fun checkPasswordResetCode(@Body body: EmailCodeLoginRequestDto): Response<Unit>

    @Headers(SKIP_AUTH_HEADER)
    @POST("auth/password-reset")
    suspend fun resetPassword(@Body body: PasswordResetRequestDto): Response<Unit>
}

interface AccountApi {
    @POST("me/sync")
    suspend fun sync(@Body body: SyncRequestDto): MeDto

    @GET("me")
    suspend fun getMe(): MeDto

    @PATCH("me")
    suspend fun updateProfile(@Body body: UpdateProfileRequestDto): MeDto

    @POST("me/deletion-request")
    suspend fun requestDeletion(@Body body: DeletionRequestDto): DeletionResponseDto

    @DELETE("me/deletion-request")
    suspend fun cancelDeletion(): Response<Unit>

    @POST("me/sessions/revoke")
    suspend fun revokeOtherSessions(): Response<Unit>

    @DELETE("me")
    suspend fun deleteAccountNow(): Response<Unit>

    @GET("me/settings")
    suspend fun getSettings(): SettingsDto

    @PATCH("me/settings")
    suspend fun updateSettings(@Body body: UpdateSettingsRequestDto): SettingsDto

    @GET("me/devices")
    suspend fun listDevices(): List<DeviceDto>

    @POST("me/devices")
    suspend fun registerDevice(@Body body: DeviceRegistrationDto): Response<Unit>

    @DELETE("me/devices/{token}")
    suspend fun removeDevice(@Path("token") token: String): Response<Unit>

    @POST("me/email-verification")
    suspend fun requestEmailVerification(): EmailCodeSentDto

    @POST("me/email-verification/confirm")
    suspend fun confirmEmailVerification(@Body body: EmailVerificationConfirmRequestDto): Response<Unit>
}

interface InterestsApi {
    @GET("interests")
    suspend fun listAll(): List<InterestDto>

    @GET("me/interests")
    suspend fun listMine(): List<InterestDto>

    @PUT("me/interests")
    suspend fun replaceMine(@Body body: UpdateInterestsRequestDto): List<InterestDto>
}

interface FeedApi {
    @GET("feed/home")
    suspend fun home(
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<PostDto>

    @GET("feed/public")
    suspend fun publicFeed(
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<PostDto>
}

interface MediaApi {
    @POST("media/upload-url")
    suspend fun createUploadUrl(@Body body: UploadUrlRequestDto): UploadUrlResponseDto

    @POST("media/{id}/complete")
    suspend fun completeUpload(@Path("id") mediaId: String): MediaResponseDto
}

interface PlacesApi {
    @GET("places")
    suspend fun search(@Query("q") query: String? = null): List<PlaceDto>

    @GET("places/popular")
    suspend fun listPopular(): List<PlaceDto>
}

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
}

interface SearchApi {
    @GET("search")
    suspend fun searchUsers(
        @Query("q") query: String,
        @Query("type") type: String = "users",
        @Query("limit") limit: Int = 20
    ): CursorPageDto<UserSummaryDto>

    @GET("search")
    suspend fun searchPosts(
        @Query("q") query: String,
        @Query("type") type: String = "posts",
        @Query("limit") limit: Int = 20
    ): CursorPageDto<PostDto>

    @GET("search")
    suspend fun searchPlaces(
        @Query("q") query: String,
        @Query("type") type: String = "places",
        @Query("limit") limit: Int = 20
    ): CursorPageDto<PlaceDto>
}