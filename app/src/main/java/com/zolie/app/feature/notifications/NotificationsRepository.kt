package com.zolie.app.feature.notifications

import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.api.NotificationsApi
import com.zolie.app.core.network.api.ProfilesApi
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.MarkNotificationsReadRequestDto
import com.zolie.app.core.network.dto.NotificationDto
import com.zolie.app.core.network.safeApiCall
import com.zolie.app.core.network.safeEmptyApiCall
import kotlinx.serialization.json.Json

class NotificationsRepository(
    private val api: NotificationsApi,
    private val profilesApi: ProfilesApi,
    private val json: Json
) {
    suspend fun list(cursor: String?): ApiResult<CursorPageDto<NotificationDto>> =
        safeApiCall(json) { api.listNotifications(cursor = cursor, limit = PAGE_SIZE, grouped = true) }

    suspend fun markReadUpTo(notificationId: String): ApiResult<Unit> =
        safeEmptyApiCall(json) { api.markRead(MarkNotificationsReadRequestDto(upToId = notificationId)) }

    suspend fun pendingFollowRequesterIds(): ApiResult<Set<String>> = safeApiCall(json) {
        val ids = mutableSetOf<String>()
        var cursor: String? = null
        var pages = 0
        do {
            val page = profilesApi.listFollowRequests(cursor = cursor, limit = REQUESTS_PAGE_SIZE)
            page.items.mapTo(ids) { it.id }
            cursor = page.nextCursor
            pages++
        } while (cursor != null && pages < MAX_REQUEST_PAGES)
        ids
    }

    suspend fun acceptFollowRequest(userId: String): ApiResult<Unit> =
        safeEmptyApiCall(json) { profilesApi.acceptFollowRequest(userId) }

    suspend fun declineFollowRequest(userId: String): ApiResult<Unit> =
        safeEmptyApiCall(json) { profilesApi.declineFollowRequest(userId) }

    companion object {
        const val PAGE_SIZE = 30
        private const val REQUESTS_PAGE_SIZE = 50
        private const val MAX_REQUEST_PAGES = 4
    }
}
