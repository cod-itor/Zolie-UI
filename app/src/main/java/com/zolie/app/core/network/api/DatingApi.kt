package com.zolie.app.core.network.api

import com.zolie.app.core.network.dto.CountDto
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.DatingActionRequestDto
import com.zolie.app.core.network.dto.DatingIntroRequestDto
import com.zolie.app.core.network.dto.DatingLikeDto
import com.zolie.app.core.network.dto.DatingLocationRequestDto
import com.zolie.app.core.network.dto.DatingMatchDto
import com.zolie.app.core.network.dto.DatingPhotosRequestDto
import com.zolie.app.core.network.dto.DatingPreferencesDto
import com.zolie.app.core.network.dto.DatingPreferencesRequestDto
import com.zolie.app.core.network.dto.DatingProfileDto
import com.zolie.app.core.network.dto.DatingProfileRequestDto
import com.zolie.app.core.network.dto.DatingPromptDto
import com.zolie.app.core.network.dto.DatingStatusRequestDto
import com.zolie.app.core.network.dto.DiscoveryDto
import com.zolie.app.core.network.dto.EligibilityDto
import com.zolie.app.core.network.dto.PromptAnswersRequestDto
import com.zolie.app.core.network.dto.ReceivedLikeDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface DatingApi {
    @GET("dating/eligibility")
    suspend fun getEligibility(): EligibilityDto

    @GET("dating/profile")
    suspend fun getProfile(): DatingProfileDto

    @PUT("dating/profile")
    suspend fun saveProfile(@Body body: DatingProfileRequestDto): DatingProfileDto

    @PUT("dating/profile/photos")
    suspend fun setPhotos(@Body body: DatingPhotosRequestDto): DatingProfileDto

    @GET("dating/prompts")
    suspend fun listPrompts(): List<DatingPromptDto>

    @PUT("dating/profile/prompts")
    suspend fun setPromptAnswers(@Body body: PromptAnswersRequestDto): DatingProfileDto

    @GET("dating/preferences")
    suspend fun getPreferences(): DatingPreferencesDto

    @PUT("dating/preferences")
    suspend fun setPreferences(@Body body: DatingPreferencesRequestDto): DatingPreferencesDto

    @PUT("dating/location")
    suspend fun saveLocation(@Body body: DatingLocationRequestDto): Response<Unit>

    @PATCH("dating/profile/status")
    suspend fun setStatus(@Body body: DatingStatusRequestDto): DatingProfileDto

    @GET("dating/discovery")
    suspend fun discovery(@Query("limit") limit: Int? = null): DiscoveryDto

    @POST("dating/likes")
    suspend fun like(@Body body: DatingActionRequestDto): DatingLikeDto

    @POST("dating/passes")
    suspend fun pass(@Body body: DatingActionRequestDto): Response<Unit>

    @POST("dating/intros")
    suspend fun sendIntro(@Body body: DatingIntroRequestDto): DatingLikeDto

    @GET("dating/likes/received")
    suspend fun listReceivedLikes(
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<ReceivedLikeDto>

    @GET("dating/likes/received/count")
    suspend fun receivedLikeCount(): CountDto

    @GET("dating/intros/received")
    suspend fun listReceivedIntros(
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<ReceivedLikeDto>

    @GET("dating/matches")
    suspend fun listMatches(
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<DatingMatchDto>

    @DELETE("dating/matches/{id}")
    suspend fun unmatch(@Path("id") matchId: String): Response<Unit>
}
