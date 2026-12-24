package com.zolie.app.core.network.api

import com.zolie.app.core.network.dto.BulkFollowRequestDto
import com.zolie.app.core.network.dto.BulkFollowResponseDto
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.ExploreItemDto
import com.zolie.app.core.network.dto.InterestChipDto
import com.zolie.app.core.network.dto.OnboardingSuggestionsDto
import com.zolie.app.core.network.dto.SuggestionsDto
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

interface ExploreApi {
    @GET("explore")
    suspend fun explore(
        @Query("interest") interest: Int? = null,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<ExploreItemDto>

    @GET("explore/interests")
    suspend fun listInterestChips(): List<InterestChipDto>

    @GET("users/suggested")
    suspend fun suggestedUsers(@Query("limit") limit: Int? = null): SuggestionsDto

    @GET("onboarding/suggested-follows")
    suspend fun onboardingSuggestions(): OnboardingSuggestionsDto

    @POST("me/follows/bulk")
    suspend fun followMany(@Body body: BulkFollowRequestDto): BulkFollowResponseDto
}
