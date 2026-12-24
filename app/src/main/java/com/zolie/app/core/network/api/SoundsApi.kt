package com.zolie.app.core.network.api

import com.zolie.app.core.network.dto.CreateSoundRequestDto
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.ReelDto
import com.zolie.app.core.network.dto.SoundDto
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query

interface SoundsApi {
    @GET("sounds")
    suspend fun search(@Query("q") query: String? = null): List<SoundDto>

    @POST("sounds")
    suspend fun createSound(@Body body: CreateSoundRequestDto): SoundDto

    @GET("sounds/{id}")
    suspend fun getSound(@Path("id") id: String): SoundDto

    @GET("sounds/{id}/reels")
    suspend fun listReels(
        @Path("id") id: String,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<ReelDto>
}
