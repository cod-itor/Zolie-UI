package com.zolie.app.core.network.api

import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.HashtagDto
import com.zolie.app.core.network.dto.PlaceDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.ReelDto
import com.zolie.app.core.network.dto.UserSummaryDto
import retrofit2.http.GET
import retrofit2.http.Query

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

    @GET("search")
    suspend fun searchUsersPage(
        @Query("q") query: String,
        @Query("type") type: String = "users",
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<UserSummaryDto>

    @GET("search")
    suspend fun searchPostsPage(
        @Query("q") query: String,
        @Query("type") type: String = "posts",
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<PostDto>

    @GET("search")
    suspend fun searchReels(
        @Query("q") query: String,
        @Query("type") type: String = "reels",
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<ReelDto>

    @GET("search")
    suspend fun searchHashtags(
        @Query("q") query: String,
        @Query("type") type: String = "hashtags",
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<HashtagDto>
}
