package com.zolie.app.core.network.api

import com.zolie.app.core.network.SKIP_AUTH_HEADER
import com.zolie.app.core.network.dto.HelpArticleDto
import com.zolie.app.core.network.dto.InsightsDto
import retrofit2.http.GET
import retrofit2.http.Headers
import retrofit2.http.Query

interface InsightsApi {
    @GET("me/insights")
    suspend fun mine(@Query("days") days: Int? = null): InsightsDto
}

interface HelpApi {
    @Headers(SKIP_AUTH_HEADER)
    @GET("help/articles")
    suspend fun articles(@Query("topic") topic: String? = null): List<HelpArticleDto>
}
