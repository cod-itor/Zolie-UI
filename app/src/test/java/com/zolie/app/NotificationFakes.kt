package com.zolie.app

import com.zolie.app.core.network.api.NotificationsApi
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.MarkNotificationsReadRequestDto
import com.zolie.app.core.network.dto.NotificationDto
import com.zolie.app.core.network.dto.NotificationPreferencesDto
import com.zolie.app.core.network.dto.NotificationUnreadCountDto
import com.zolie.app.core.network.dto.UpdateNotificationPreferencesRequestDto
import com.zolie.app.core.network.dto.UserSummaryDto
import retrofit2.Response

internal class FakeNotificationsApi : NotificationsApi {
    val pages = ArrayDeque<suspend () -> CursorPageDto<NotificationDto>>()
    val cursors = mutableListOf<String?>()
    val groupedFlags = mutableListOf<Boolean?>()
    val readRequests = mutableListOf<String?>()
    var markReadHandler: suspend (String?) -> Response<Unit> = { Response.success(Unit) }
    var unreadCountCalls = 0
    var unreadCountHandler: suspend () -> Long = { 0L }

    fun enqueue(vararg items: NotificationDto, next: String? = null) {
        pages.addLast { CursorPageDto(items = items.toList(), nextCursor = next) }
    }

    fun enqueueFailure(error: Throwable) {
        pages.addLast { throw error }
    }

    override suspend fun listNotifications(cursor: String?, limit: Int?, grouped: Boolean?): CursorPageDto<NotificationDto> {
        cursors += cursor
        groupedFlags += grouped
        return pages.removeFirst().invoke()
    }

    override suspend fun unreadCount(): NotificationUnreadCountDto {
        unreadCountCalls++
        return NotificationUnreadCountDto(unreadCountHandler())
    }

    override suspend fun markRead(body: MarkNotificationsReadRequestDto): Response<Unit> {
        readRequests += body.upToId
        return markReadHandler(body.upToId)
    }

    override suspend fun getPreferences(): NotificationPreferencesDto = error("Not configured")

    override suspend fun updatePreferences(body: UpdateNotificationPreferencesRequestDto): NotificationPreferencesDto =
        error("Not configured")
}

internal fun notificationUser(id: String, name: String = "User $id") =
    UserSummaryDto(id = id, username = "$id.name", displayName = name)

internal fun notification(
    id: String,
    type: String = "post_like",
    actors: List<UserSummaryDto> = listOf(notificationUser("u1")),
    actorCount: Long? = actors.size.toLong(),
    targetType: String? = "post",
    targetId: String? = "target-$id",
    read: Boolean = false,
    createdAt: String = "2026-12-24T10:00:00Z"
) = NotificationDto(
    id = id,
    type = type,
    actor = actors.firstOrNull(),
    actors = actors,
    actorCount = actorCount,
    targetType = targetType,
    targetId = targetId,
    read = read,
    createdAt = createdAt
)
