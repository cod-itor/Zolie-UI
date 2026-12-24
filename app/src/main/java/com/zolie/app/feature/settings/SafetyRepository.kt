package com.zolie.app.feature.settings

import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.api.AccountExtrasApi
import com.zolie.app.core.network.api.NotificationsApi
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.DataExportDto
import com.zolie.app.core.network.dto.HiddenWordsDto
import com.zolie.app.core.network.dto.HiddenWordsRequestDto
import com.zolie.app.core.network.dto.LoginEventDto
import com.zolie.app.core.network.dto.NotMeDto
import com.zolie.app.core.network.dto.NotificationPreferencesDto
import com.zolie.app.core.network.dto.UpdateNotificationPreferencesRequestDto
import com.zolie.app.core.network.safeApiCall
import com.zolie.app.core.network.safeEmptyApiCall
import kotlinx.serialization.json.Json

/** Account safety and notification settings. */
class SafetyRepository(
    private val accountApi: AccountExtrasApi,
    private val notificationsApi: NotificationsApi,
    private val json: Json
) {
    suspend fun hiddenWords(): ApiResult<HiddenWordsDto> = safeApiCall(json) { accountApi.getHiddenWords() }
    suspend fun saveHiddenWords(value: HiddenWordsDto): ApiResult<HiddenWordsDto> =
        safeApiCall(json) { accountApi.setHiddenWords(HiddenWordsRequestDto(value.words, value.hideOffensive)) }

    suspend fun logins(cursor: String?): ApiResult<CursorPageDto<LoginEventDto>> =
        safeApiCall(json) { accountApi.listLoginActivity(cursor, 30) }
    suspend fun reportNotMe(id: String): ApiResult<NotMeDto> = safeApiCall(json) { accountApi.reportLoginNotMe(id) }

    suspend fun dataExport(): ApiResult<DataExportDto> = safeApiCall(json) { accountApi.getDataExport() }
    suspend fun requestDataExport(): ApiResult<DataExportDto> = safeApiCall(json) { accountApi.requestDataExport() }

    suspend fun deactivate(): ApiResult<Unit> = safeEmptyApiCall(json) { accountApi.deactivate() }

    suspend fun notificationPreferences(): ApiResult<NotificationPreferencesDto> =
        safeApiCall(json) { notificationsApi.getPreferences() }
    suspend fun updateNotificationPreferences(
        change: UpdateNotificationPreferencesRequestDto
    ): ApiResult<NotificationPreferencesDto> = safeApiCall(json) { notificationsApi.updatePreferences(change) }
}

fun AppContainer.safetyRepository() = SafetyRepository(accountExtrasApi, notificationsApi, json)
