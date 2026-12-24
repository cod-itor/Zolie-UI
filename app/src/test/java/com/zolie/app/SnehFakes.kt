package com.zolie.app

import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.network.api.DatingApi
import com.zolie.app.core.network.api.InterestsApi
import com.zolie.app.core.network.dto.CountDto
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.DatingActionRequestDto
import com.zolie.app.core.network.dto.DatingCardDto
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
import com.zolie.app.core.network.dto.PromptAnswersRequestDto
import com.zolie.app.core.network.dto.ReceivedLikeDto
import com.zolie.app.core.network.dto.UpdateInterestsRequestDto
import com.zolie.app.feature.sneh.SnehPhotoUploader
import com.zolie.app.feature.sneh.SnehRepository
import java.io.IOException
import retrofit2.Response

class FakeDatingApi : DatingApi {
    var eligibilityHandler: suspend () -> EligibilityDto = { EligibilityDto(eligible = true) }
    var profileHandler: suspend () -> DatingProfileDto = { snehProfile() }
    var saveProfileHandler: suspend (DatingProfileRequestDto) -> DatingProfileDto = { snehProfile(gender = it.gender) }
    var statusHandler: suspend (String) -> DatingProfileDto = { snehProfile(status = if (it == "on") "active" else it) }
    var discoveryHandler: suspend () -> DiscoveryDto = { DiscoveryDto(picksLeft = 5) }
    var likeHandler: suspend (String) -> DatingLikeDto = { DatingLikeDto() }
    var passHandler: suspend (String) -> Response<Unit> = { Response.success(Unit) }
    var introHandler: suspend (DatingIntroRequestDto) -> DatingLikeDto = { DatingLikeDto() }
    var likesHandler: suspend (String?) -> CursorPageDto<ReceivedLikeDto> = { CursorPageDto(emptyList(), null) }
    var introsHandler: suspend (String?) -> CursorPageDto<ReceivedLikeDto> = { CursorPageDto(emptyList(), null) }
    var matchesHandler: suspend (String?) -> CursorPageDto<DatingMatchDto> = { CursorPageDto(emptyList(), null) }
    var unmatchHandler: suspend (String) -> Response<Unit> = { Response.success(Unit) }
    var countHandler: suspend () -> CountDto = { CountDto(0) }
    var preferencesHandler: suspend () -> DatingPreferencesDto = {
        DatingPreferencesDto(listOf("woman", "man", "nonbinary"), 18, 99, 25)
    }
    var setPreferencesHandler: suspend (DatingPreferencesRequestDto) -> DatingPreferencesDto = {
        DatingPreferencesDto(it.genders.orEmpty(), it.minAge ?: 18, it.maxAge ?: 99, it.maxDistanceKm ?: 25)
    }
    var locationHandler: suspend () -> Response<Unit> = { Response.success(Unit) }
    var promptsHandler: suspend () -> List<DatingPromptDto> = {
        (1..4).map { DatingPromptDto(it, "Prompt $it", "សំណួរ $it") }
    }
    var photosHandler: suspend (List<String>) -> DatingProfileDto = { snehProfile() }

    val calls = mutableListOf<String>()
    val intros = mutableListOf<DatingIntroRequestDto>()
    val savedProfiles = mutableListOf<DatingProfileRequestDto>()
    val savedPhotos = mutableListOf<List<String>>()
    val savedAnswers = mutableListOf<PromptAnswersRequestDto>()
    val savedPreferences = mutableListOf<DatingPreferencesRequestDto>()
    val savedLocations = mutableListOf<DatingLocationRequestDto>()

    fun count(call: String): Int = calls.count { it == call }

    override suspend fun getEligibility(): EligibilityDto {
        calls += "eligibility"
        return eligibilityHandler()
    }

    override suspend fun getProfile(): DatingProfileDto {
        calls += "profile"
        return profileHandler()
    }

    override suspend fun saveProfile(body: DatingProfileRequestDto): DatingProfileDto {
        savedProfiles += body
        return saveProfileHandler(body)
    }

    override suspend fun setPhotos(body: DatingPhotosRequestDto): DatingProfileDto {
        savedPhotos += body.mediaIds
        return photosHandler(body.mediaIds)
    }

    override suspend fun listPrompts(): List<DatingPromptDto> = promptsHandler()

    override suspend fun setPromptAnswers(body: PromptAnswersRequestDto): DatingProfileDto {
        savedAnswers += body
        return snehProfile()
    }

    override suspend fun getPreferences(): DatingPreferencesDto = preferencesHandler()

    override suspend fun setPreferences(body: DatingPreferencesRequestDto): DatingPreferencesDto {
        savedPreferences += body
        return setPreferencesHandler(body)
    }

    override suspend fun saveLocation(body: DatingLocationRequestDto): Response<Unit> {
        savedLocations += body
        return locationHandler()
    }

    override suspend fun setStatus(body: DatingStatusRequestDto): DatingProfileDto {
        calls += "status:${body.status}"
        return statusHandler(body.status)
    }

    override suspend fun discovery(limit: Int?): DiscoveryDto {
        calls += "discovery"
        return discoveryHandler()
    }

    override suspend fun like(body: DatingActionRequestDto): DatingLikeDto {
        calls += "like:${body.toUserId}"
        return likeHandler(body.toUserId)
    }

    override suspend fun pass(body: DatingActionRequestDto): Response<Unit> {
        calls += "pass:${body.toUserId}"
        return passHandler(body.toUserId)
    }

    override suspend fun sendIntro(body: DatingIntroRequestDto): DatingLikeDto {
        intros += body
        return introHandler(body)
    }

    override suspend fun listReceivedLikes(cursor: String?, limit: Int?): CursorPageDto<ReceivedLikeDto> {
        calls += "likes"
        return likesHandler(cursor)
    }

    override suspend fun receivedLikeCount(): CountDto {
        calls += "count"
        return countHandler()
    }

    override suspend fun listReceivedIntros(cursor: String?, limit: Int?): CursorPageDto<ReceivedLikeDto> {
        calls += "intros"
        return introsHandler(cursor)
    }

    override suspend fun listMatches(cursor: String?, limit: Int?): CursorPageDto<DatingMatchDto> {
        calls += "matches"
        return matchesHandler(cursor)
    }

    override suspend fun unmatch(matchId: String): Response<Unit> {
        calls += "unmatch:$matchId"
        return unmatchHandler(matchId)
    }
}

class FakeSnehInterestsApi(private val items: List<InterestDto>) : InterestsApi {
    override suspend fun listAll(): List<InterestDto> = items
    override suspend fun listMine(): List<InterestDto> = emptyList()
    override suspend fun replaceMine(body: UpdateInterestsRequestDto): List<InterestDto> = emptyList()
}

class FakeSnehPhotoUploader : SnehPhotoUploader {
    var handler: suspend (String) -> ApiResult<MediaResponseDto> = { uploadedMedia("media-$it") }
    val uploaded = mutableListOf<String>()

    override suspend fun upload(uri: String): ApiResult<MediaResponseDto> {
        uploaded += uri
        return handler(uri)
    }
}

fun uploadedMedia(id: String): ApiResult<MediaResponseDto> =
    ApiResult.Success(MediaResponseDto(id = id, kind = "image", purpose = "dating", status = "ready"))

fun snehRepository(api: DatingApi, interests: InterestsApi = StubInterestsApi()): SnehRepository =
    SnehRepository(api, interests, NetworkClient.createJson())

fun snehProfile(
    status: String = "active",
    gender: String = "woman",
    hasLocation: Boolean = true
) = DatingProfileDto(
    userId = "me",
    status = status,
    displayName = "Me",
    age = 25,
    gender = gender,
    hasLocation = hasLocation
)

fun snehCard(id: String) = DatingCardDto(userId = id, displayName = "Name $id", age = 24)

fun snehReceived(id: String, type: String = "like") =
    ReceivedLikeDto(profile = snehCard(id), type = type, createdAt = "2026-12-24T03:00:00Z")

fun snehMatch(id: String, conversationId: String? = "chat-$id") =
    DatingMatchDto(id = id, conversationId = conversationId, profile = snehCard("user-$id"), createdAt = "2026-12-24T03:00:00Z")

fun offline(): Nothing = throw IOException("offline")
