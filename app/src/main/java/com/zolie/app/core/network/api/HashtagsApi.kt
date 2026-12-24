package com.zolie.app.core.network.api

import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.HashtagDto
import com.zolie.app.core.network.dto.HashtagFollowDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.ReelDto
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface HashtagsApi {
    @GET("hashtags/trending")
    suspend fun trending(): List<HashtagDto>

    @GET("hashtags")
    suspend fun search(@Query("q") query: String? = null): List<HashtagDto>

    @GET("hashtags/{tag}/posts")
    suspend fun listPosts(
        @Path("tag") tag: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<PostDto>

    @GET("hashtags/{tag}/reels")
    suspend fun listReels(
        @Path("tag") tag: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<ReelDto>

    @PUT("hashtags/{tag}/follow")
    suspend fun follow(@Path("tag") tag: String): HashtagFollowDto

    @DELETE("hashtags/{tag}/follow")
    suspend fun unfollow(@Path("tag") tag: String): HashtagFollowDto

    @GET("me/hashtags")
    suspend fun listFollowed(): List<HashtagDto>
}
