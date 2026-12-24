package com.zolie.app.core.network.api

import com.zolie.app.core.network.dto.CollectionDto
import com.zolie.app.core.network.dto.CollectionItemRequestDto
import com.zolie.app.core.network.dto.CollectionRequestDto
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.SavedItemDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface CollectionsApi {
    @GET("me/collections")
    suspend fun listCollections(): List<CollectionDto>

    @POST("me/collections")
    suspend fun createCollection(@Body body: CollectionRequestDto): CollectionDto

    @PATCH("me/collections/{id}")
    suspend fun renameCollection(
        @Path("id") id: String,
        @Body body: CollectionRequestDto
    ): CollectionDto

    @DELETE("me/collections/{id}")
    suspend fun deleteCollection(@Path("id") id: String): Response<Unit>

    @GET("me/collections/{id}/items")
    suspend fun listItems(
        @Path("id") id: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<SavedItemDto>

    @PUT("me/collections/{id}/items")
    suspend fun addItem(
        @Path("id") id: String,
        @Body body: CollectionItemRequestDto
    ): Response<Unit>

    @DELETE("me/collections/{id}/items")
    suspend fun removeItem(
        @Path("id") id: String,
        @Query("postId") postId: String? = null,
        @Query("reelId") reelId: String? = null
    ): Response<Unit>
}
