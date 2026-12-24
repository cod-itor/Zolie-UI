package com.zolie.app.core.network.api

import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.MarkNotificationsReadRequestDto
import com.zolie.app.core.network.dto.NotificationDto
import com.zolie.app.core.network.dto.NotificationPreferencesDto
import com.zolie.app.core.network.dto.NotificationUnreadCountDto
import com.zolie.app.core.network.dto.UpdateNotificationPreferencesRequestDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Query

interface NotificationsApi {
    @GET("notifications")
    suspend fun listNotifications(
        @Query("cursor") cursor: String? = null,
        @Query("limit") limit: Int? = null,
        @Query("grouped") grouped: Boolean? = null
    ): CursorPageDto<NotificationDto>

    @GET("notifications/unread-count")
    suspend fun unreadCount(): NotificationUnreadCountDto

    @POST("notifications/read")
    suspend fun markRead(@Body body: MarkNotificationsReadRequestDto): Response<Unit>

    @GET("me/notification-preferences")
    suspend fun getPreferences(): NotificationPreferencesDto

    @PUT("me/notification-preferences")
    suspend fun updatePreferences(@Body body: UpdateNotificationPreferencesRequestDto): NotificationPreferencesDto
}
