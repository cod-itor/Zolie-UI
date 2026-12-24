package com.zolie.app

import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.NetworkClient
import com.zolie.app.core.network.api.AccountApi
import com.zolie.app.core.network.api.MediaApi
import com.zolie.app.core.network.api.PlacesApi
import com.zolie.app.core.network.dto.CursorPageDto
import com.zolie.app.core.network.dto.DatingSummaryDto
import com.zolie.app.core.network.dto.DeletionRequestDto
import com.zolie.app.core.network.dto.DeletionResponseDto
import com.zolie.app.core.network.dto.DeviceDto
import com.zolie.app.core.network.dto.DeviceRegistrationDto
import com.zolie.app.core.network.dto.EmailCodeSentDto
import com.zolie.app.core.network.dto.EmailVerificationConfirmRequestDto
import com.zolie.app.core.network.dto.MeDto
import com.zolie.app.core.network.dto.MediaResponseDto
import com.zolie.app.core.network.dto.PlaceDetailDto
import com.zolie.app.core.network.dto.PlaceDto
import com.zolie.app.core.network.dto.PostDto
import com.zolie.app.core.network.dto.SaveResponseDto
import com.zolie.app.core.network.dto.SettingsDto
import com.zolie.app.core.network.dto.SyncRequestDto
import com.zolie.app.core.network.dto.UpdateProfileRequestDto
import com.zolie.app.core.network.dto.UpdateSettingsRequestDto
import com.zolie.app.core.network.dto.UploadUrlRequestDto
import com.zolie.app.core.network.dto.UploadUrlResponseDto
import com.zolie.app.feature.profile.ProfileRepository
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class ProfileRepositoryTest {
    private val json = NetworkClient.createJson()

    @Test
    fun updatesSettingsAndProfileFieldsCleanly() = runTest {
        var lastPatch: UpdateSettingsRequestDto? = null
        var lastProfilePatch: UpdateProfileRequestDto? = null

        val fakeAccountApi = object : AccountApi {
            private val baseSettings = SettingsDto(
                isPrivate = false,
                showOnlineStatus = true,
                readReceipts = true,
                dataSaver = false,
                hideDatingFromFollowing = false,
                whoCanMessage = "followers",
                whoCanMention = "everyone",
                storyRepliesFrom = "followers",
                theme = "light",
                locale = "en"
            )
            private val baseMe = MeDto(
                id = "u1",
                username = "sreypich.k",
                displayName = "Sreypich Kim",
                email = "sreypich@zolie.app",
                accountType = "public",
                role = "user",
                status = "active",
                ageGroup = "adult",
                settings = baseSettings,
                dating = DatingSummaryDto(eligible = true, status = null),
                createdAt = "2026-12-01T00:00:00Z"
            )

            override suspend fun sync(body: SyncRequestDto) = baseMe
            override suspend fun getMe() = baseMe
            override suspend fun updateProfile(body: UpdateProfileRequestDto): MeDto {
                lastProfilePatch = body
                return baseMe.copy(displayName = body.displayName ?: baseMe.displayName, khmerName = body.khmerName)
            }
            override suspend fun requestDeletion(body: DeletionRequestDto) = DeletionResponseDto("2027-01-01T00:00:00Z")
            override suspend fun cancelDeletion(): Response<Unit> = Response.success(Unit)
            override suspend fun revokeOtherSessions(): Response<Unit> = Response.success(Unit)
            override suspend fun deleteAccountNow(): Response<Unit> = Response.success(Unit)
            override suspend fun getSettings() = baseSettings
            override suspend fun updateSettings(body: UpdateSettingsRequestDto): SettingsDto {
                lastPatch = body
                return baseSettings.copy(dataSaver = body.dataSaver ?: baseSettings.dataSaver)
            }
            override suspend fun listDevices(): List<DeviceDto> = listOf(DeviceDto("d1", "Pixel", "android", null))
            override suspend fun registerDevice(body: DeviceRegistrationDto): Response<Unit> = Response.success(Unit)
            override suspend fun removeDevice(token: String): Response<Unit> = Response.success(Unit)
            override suspend fun requestEmailVerification(): EmailCodeSentDto = EmailCodeSentDto()
            override suspend fun confirmEmailVerification(body: EmailVerificationConfirmRequestDto): Response<Unit> =
                Response.success(Unit)
        }

        val fakeMediaApi = object : MediaApi {
            override suspend fun createUploadUrl(body: UploadUrlRequestDto) =
                UploadUrlResponseDto("m1", "https://fake-storage.zolie.local/u/p", "2026-12-03T10:00:00Z")
            override suspend fun completeUpload(mediaId: String) =
                MediaResponseDto(mediaId, "image", "profile", "ready", "https://example.com/a.jpg")
        }

        val fakePlacesApi = object : PlacesApi {
            override suspend fun getPlace(id: String): PlaceDetailDto = error("unused")
            override suspend fun listPosts(id: String, cursor: String?, limit: Int?): CursorPageDto<PostDto> =
                error("unused")
            override suspend fun savePlace(id: String): SaveResponseDto = error("unused")
            override suspend fun unsavePlace(id: String): SaveResponseDto = error("unused")
            override suspend fun listSaved(): List<PlaceDto> = error("unused")
            override suspend fun search(query: String?): List<PlaceDto> = emptyList()
            override suspend fun listPopular(): List<PlaceDto> =
                listOf(PlaceDto("p1", "city", "Phnom Penh", "ភ្នំពេញ", popular = true))
        }

        val repo = ProfileRepository(fakeAccountApi, fakeMediaApi, fakePlacesApi, OkHttpClient(), json)

        val settingsResult = repo.updateSettings(UpdateSettingsRequestDto(dataSaver = true))
        assertTrue(settingsResult is ApiResult.Success)
        assertEquals(true, (settingsResult as ApiResult.Success).data.dataSaver)
        assertEquals(true, lastPatch?.dataSaver)

        val profileResult = repo.updateProfile(UpdateProfileRequestDto(displayName = "Sreypich", khmerName = "ស្រីពេជ្រ"))
        assertTrue(profileResult is ApiResult.Success)
        assertEquals("ស្រីពេជ្រ", (profileResult as ApiResult.Success).data.khmerName)
        assertEquals("Sreypich", lastProfilePatch?.displayName)

        val places = repo.listPopularPlaces()
        assertTrue(places is ApiResult.Success)
        assertEquals(1, (places as ApiResult.Success).data.size)

        val devices = repo.listDevices()
        assertTrue(devices is ApiResult.Success)
        assertEquals(1, (devices as ApiResult.Success).data.size)
    }
}