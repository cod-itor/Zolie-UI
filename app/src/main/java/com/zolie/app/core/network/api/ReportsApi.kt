package com.zolie.app.core.network.api

import com.zolie.app.core.network.dto.CreateReportRequestDto
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.ReportDto
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query

interface ReportsApi {
    @POST("reports")
    suspend fun createReport(@Body body: CreateReportRequestDto): ReportDto

    @GET("me/reports")
    suspend fun listMine(
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<ReportDto>
}
