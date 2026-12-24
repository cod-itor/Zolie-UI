package com.zolie.app.core.network.api

import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.FollowResponseDto
import com.zolie.app.core.network.dto.MuteDto
import com.zolie.app.core.network.dto.MuteRequestDto
import com.zolie.app.core.network.dto.ProfileDto
import com.zolie.app.core.network.dto.UserSummaryDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface ProfilesApi {
    @GET("users/{username}")
    suspend fun getProfile(@Path("username") username: String): ProfileDto

    @GET("users/{id}/followers")
    suspend fun listFollowers(
        @Path("id") userId: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<UserSummaryDto>

    @GET("users/{id}/following")
    suspend fun listFollowing(
        @Path("id") userId: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<UserSummaryDto>

    @PUT("users/{id}/follow")
    suspend fun follow(@Path("id") userId: String): FollowResponseDto

    @DELETE("users/{id}/follow")
    suspend fun unfollow(@Path("id") userId: String): FollowResponseDto

    @GET("me/follow-requests")
    suspend fun listFollowRequests(
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<UserSummaryDto>

    @POST("me/follow-requests/{userId}/accept")
    suspend fun acceptFollowRequest(@Path("userId") userId: String): Response<Unit>

    @DELETE("me/follow-requests/{userId}")
    suspend fun declineFollowRequest(@Path("userId") userId: String): Response<Unit>

    @DELETE("me/followers/{userId}")
    suspend fun removeFollower(@Path("userId") userId: String): Response<Unit>

    @PUT("users/{id}/block")
    suspend fun block(@Path("id") userId: String): Response<Unit>

    @DELETE("users/{id}/block")
    suspend fun unblock(@Path("id") userId: String): Response<Unit>

    @GET("me/blocks")
    suspend fun listBlocked(
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<UserSummaryDto>

    @PUT("users/{id}/mute")
    suspend fun mute(
        @Path("id") userId: String,
        @Body body: MuteRequestDto
    ): MuteDto

    @DELETE("users/{id}/mute")
    suspend fun unmute(@Path("id") userId: String): Response<Unit>

    @GET("me/muted")
    suspend fun listMuted(
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<MuteDto>

    @PUT("users/{id}/restrict")
    suspend fun restrict(@Path("id") userId: String): Response<Unit>

    @DELETE("users/{id}/restrict")
    suspend fun unrestrict(@Path("id") userId: String): Response<Unit>

    @GET("me/restricted")
    suspend fun listRestricted(
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<UserSummaryDto>

    @GET("me/close-friends")
    suspend fun listCloseFriends(
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<UserSummaryDto>

    @PUT("me/close-friends/{userId}")
    suspend fun addCloseFriend(@Path("userId") userId: String): Response<Unit>

    @DELETE("me/close-friends/{userId}")
    suspend fun removeCloseFriend(@Path("userId") userId: String): Response<Unit>
}
