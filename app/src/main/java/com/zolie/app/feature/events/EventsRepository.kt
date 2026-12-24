package com.zolie.app.feature.events

import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.api.EventsApi
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.EventDto
import com.zolie.app.core.network.dto.EventRequestDto
import com.zolie.app.core.network.dto.RsvpRequestDto
import com.zolie.app.core.network.dto.UpdateEventRequestDto
import com.zolie.app.core.network.dto.UserSummaryDto
import com.zolie.app.core.network.safeApiCall
import com.zolie.app.core.network.safeEmptyApiCall
import kotlinx.serialization.json.Json

class EventsRepository(private val api: EventsApi, private val json: Json) {
    suspend fun list(
        range: EventRange = EventRange(),
        category: String? = null,
        placeId: String? = null,
        cursor: String? = null,
        limit: Int = 20
    ): ApiResult<CursorPageDto<EventDto>> =
        safeApiCall(json) { api.listUpcoming(range.from, range.to, placeId, category, cursor, limit) }

    suspend fun get(id: String): ApiResult<EventDto> = safeApiCall(json) { api.getEvent(id) }

    suspend fun create(request: EventRequestDto): ApiResult<EventDto> = safeApiCall(json) { api.createEvent(request) }

    suspend fun update(id: String, request: UpdateEventRequestDto): ApiResult<EventDto> =
        safeApiCall(json) { api.updateEvent(id, request) }

    suspend fun cancel(id: String): ApiResult<Unit> = safeEmptyApiCall(json) { api.cancelEvent(id) }

    suspend fun setRsvp(id: String, status: String?): ApiResult<EventDto> =
        safeApiCall(json) { if (status == null) api.removeRsvp(id) else api.rsvp(id, RsvpRequestDto(status)) }

    suspend fun attendees(id: String, status: String, cursor: String?): ApiResult<CursorPageDto<UserSummaryDto>> =
        safeApiCall(json) { api.listAttendees(id, status, cursor, 30) }
}
