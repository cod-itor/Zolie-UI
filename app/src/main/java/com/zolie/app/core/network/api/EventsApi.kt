package com.zolie.app.core.network.api

import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.EventDto
import com.zolie.app.core.network.dto.EventRequestDto
import com.zolie.app.core.network.dto.RsvpRequestDto
import com.zolie.app.core.network.dto.UpdateEventRequestDto
import com.zolie.app.core.network.dto.UserSummaryDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

interface EventsApi {
    @GET("events")
    suspend fun listUpcoming(
        @Query("from") from: String? = null,
        @Query("to") to: String? = null,
        @Query("placeId") placeId: String? = null,
        @Query("category") category: String? = null,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<EventDto>

    @POST("events")
    suspend fun createEvent(@Body body: EventRequestDto): EventDto

    @GET("events/{id}")
    suspend fun getEvent(@Path("id") id: String): EventDto

    @PATCH("events/{id}")
    suspend fun updateEvent(
        @Path("id") id: String,
        @Body body: UpdateEventRequestDto
    ): EventDto

    @DELETE("events/{id}")
    suspend fun cancelEvent(@Path("id") id: String): Response<Unit>

    @PUT("events/{id}/rsvp")
    suspend fun rsvp(
        @Path("id") id: String,
        @Body body: RsvpRequestDto
    ): EventDto

    @DELETE("events/{id}/rsvp")
    suspend fun removeRsvp(@Path("id") id: String): EventDto

    @GET("events/{id}/attendees")
    suspend fun listAttendees(
        @Path("id") id: String,
        @Query("status") status: String? = null,
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null
    ): CursorPageDto<UserSummaryDto>
}
