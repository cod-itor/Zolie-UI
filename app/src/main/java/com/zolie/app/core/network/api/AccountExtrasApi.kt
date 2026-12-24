package com.zolie.app.core.network.api

import com.zolie.app.core.network.SKIP_AUTH_HEADER
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.DataExportDto
import com.zolie.app.core.network.dto.HiddenWordsDto
import com.zolie.app.core.network.dto.HiddenWordsRequestDto
import com.zolie.app.core.network.dto.LoginEventDto
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.dto.NotMeDto
import com.zolie.app.core.network.dto.NotMeRequestDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface AccountExtrasApi {
    @GET("me/hidden-words")
    suspend fun getHiddenWords(): HiddenWordsDto

    @PUT("me/hidden-words")
    suspend fun setHiddenWords(@Body body: HiddenWordsRequestDto): HiddenWordsDto

    @GET("me/login-activity")
    suspend fun listLoginActivity(
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<LoginEventDto>

    @POST("me/login-activity/{id}/not-me")
    suspend fun reportLoginNotMe(@Path("id") loginId: String): NotMeDto

    @Headers(SKIP_AUTH_HEADER)
    @POST("auth/not-me")
    suspend fun reportNotMeWithToken(@Body body: NotMeRequestDto): NotMeDto

    @GET("me/data-export")
    suspend fun getDataExport(): DataExportDto

    @POST("me/data-export")
    suspend fun requestDataExport(): DataExportDto

    @POST("me/deactivate")
    suspend fun deactivate(): Response<Unit>

    @POST("me/reactivate")
    suspend fun reactivate(): MeDto
}
