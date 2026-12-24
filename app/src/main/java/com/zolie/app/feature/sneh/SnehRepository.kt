package com.zolie.app.feature.sneh

import android.content.ContentResolver
import android.net.Uri
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.api.DatingApi
import com.zolie.app.core.network.api.InterestsApi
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
import com.zolie.app.core.network.dto.InterestDto
import com.zolie.app.core.network.dto.MediaResponseDto
import com.zolie.app.core.network.dto.PromptAnswerRequestDto
import com.zolie.app.core.network.dto.PromptAnswersRequestDto
import com.zolie.app.core.network.dto.ReceivedLikeDto
import com.zolie.app.core.network.safeApiCall
import com.zolie.app.core.network.safeEmptyApiCall
import com.zolie.app.feature.profile.ProfileRepository
import kotlinx.serialization.json.Json

class SnehRepository(
    private val datingApi: DatingApi,
    private val interestsApi: InterestsApi,
    private val json: Json
) {
    suspend fun eligibility(): ApiResult<EligibilityDto> = safeApiCall(json) { datingApi.getEligibility() }

    suspend fun profile(): ApiResult<DatingProfileDto> = safeApiCall(json) { datingApi.getProfile() }

    suspend fun saveProfile(request: DatingProfileRequestDto): ApiResult<DatingProfileDto> =
        safeApiCall(json) { datingApi.saveProfile(request) }

    suspend fun setPhotos(mediaIds: List<String>): ApiResult<DatingProfileDto> =
        safeApiCall(json) { datingApi.setPhotos(DatingPhotosRequestDto(mediaIds)) }

    suspend fun prompts(): ApiResult<List<DatingPromptDto>> = safeApiCall(json) { datingApi.listPrompts() }

    suspend fun setPromptAnswers(answers: List<PromptAnswerRequestDto>): ApiResult<DatingProfileDto> =
        safeApiCall(json) { datingApi.setPromptAnswers(PromptAnswersRequestDto(answers)) }

    suspend fun interests(): ApiResult<List<InterestDto>> = safeApiCall(json) { interestsApi.listAll() }

    suspend fun preferences(): ApiResult<DatingPreferencesDto> = safeApiCall(json) { datingApi.getPreferences() }

    suspend fun setPreferences(request: DatingPreferencesRequestDto): ApiResult<DatingPreferencesDto> =
        safeApiCall(json) { datingApi.setPreferences(request) }

    suspend fun saveLocation(lat: Double, lng: Double): ApiResult<Unit> =
        safeEmptyApiCall(json) { datingApi.saveLocation(DatingLocationRequestDto(lat, lng)) }

    suspend fun setStatus(status: SnehStatus): ApiResult<DatingProfileDto> =
        safeApiCall(json) { datingApi.setStatus(DatingStatusRequestDto(status.requestValue)) }

    suspend fun discovery(limit: Int): ApiResult<DiscoveryDto> = safeApiCall(json) { datingApi.discovery(limit) }

    suspend fun like(userId: String): ApiResult<DatingLikeDto> =
        safeApiCall(json) { datingApi.like(DatingActionRequestDto(userId)) }

    suspend fun pass(userId: String): ApiResult<Unit> =
        safeEmptyApiCall(json) { datingApi.pass(DatingActionRequestDto(userId)) }

    suspend fun sendIntro(userId: String, message: String, promptAnswerId: String?): ApiResult<DatingLikeDto> =
        safeApiCall(json) { datingApi.sendIntro(DatingIntroRequestDto(userId, message, promptAnswerId)) }

    suspend fun receivedLikes(cursor: String?): ApiResult<CursorPageDto<ReceivedLikeDto>> =
        safeApiCall(json) { datingApi.listReceivedLikes(cursor, PAGE_SIZE) }

    suspend fun receivedIntros(cursor: String?): ApiResult<CursorPageDto<ReceivedLikeDto>> =
        safeApiCall(json) { datingApi.listReceivedIntros(cursor, PAGE_SIZE) }

    suspend fun receivedLikeCount(): ApiResult<CountDto> = safeApiCall(json) { datingApi.receivedLikeCount() }

    suspend fun matches(cursor: String?): ApiResult<CursorPageDto<DatingMatchDto>> =
        safeApiCall(json) { datingApi.listMatches(cursor, PAGE_SIZE) }

    suspend fun unmatch(matchId: String): ApiResult<Unit> = safeEmptyApiCall(json) { datingApi.unmatch(matchId) }

    private companion object {
        const val PAGE_SIZE = 20
    }
}

fun interface SnehPhotoUploader {
    suspend fun upload(uri: String): ApiResult<MediaResponseDto>
}

class ProfileSnehPhotoUploader(
    private val profileRepository: ProfileRepository,
    private val contentResolver: ContentResolver
) : SnehPhotoUploader {
    override suspend fun upload(uri: String): ApiResult<MediaResponseDto> =
        profileRepository.uploadProfileImage(contentResolver, Uri.parse(uri), PURPOSE_DATING)

    private companion object {
        const val PURPOSE_DATING = "dating"
    }
}
