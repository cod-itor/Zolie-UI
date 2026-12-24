package com.zolie.app.core.network.api

import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.PlaceDetailDto
import com.zolie.app.core.network.dto.PlaceDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.SaveResponseDto
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface PlacesApi {
    @GET("places")
    suspend fun search(@Query("q") query: String? = null): List<PlaceDto>

    @GET("places/popular")
    suspend fun listPopular(): List<PlaceDto>

    @GET("places/{id}")
    suspend fun getPlace(@Path("id") id: String): PlaceDetailDto

    @GET("places/{id}/posts")
    suspend fun listPosts(
        @Path("id") id: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<PostDto>

    @PUT("places/{id}/save")
    suspend fun savePlace(@Path("id") id: String): SaveResponseDto

    @DELETE("places/{id}/save")
    suspend fun unsavePlace(@Path("id") id: String): SaveResponseDto

    @GET("me/places")
    suspend fun listSaved(): List<PlaceDto>
}
