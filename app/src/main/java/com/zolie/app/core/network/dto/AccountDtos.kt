package com.zolie.app.core.network.dto

import kotlinx.serialization.Serializable

@Serializable
data class DatingSummaryDto(
    val eligible: Boolean,
    val status: String? = null
)

@Serializable
data class PlaceDto(
    val id: String,
    val type: String,
    val nameEn: String,
    val nameKm: String = "",
    val popular: Boolean = false
)

@Serializable
data class SettingsDto(
    val isPrivate: Boolean,
    val showOnlineStatus: Boolean,
    val readReceipts: Boolean,
    val dataSaver: Boolean,
    val hideDatingFromFollowing: Boolean,
    val whoCanMessage: String,
    val whoCanMention: String,
    val storyRepliesFrom: String,
    val theme: String,
    val locale: String
)

@Serializable
data class UpdateSettingsRequestDto(
    val isPrivate: Boolean? = null,
    val showOnlineStatus: Boolean? = null,
    val readReceipts: Boolean? = null,
    val dataSaver: Boolean? = null,
    val hideDatingFromFollowing: Boolean? = null,
    val whoCanMessage: String? = null,
    val whoCanMention: String? = null,
    val storyRepliesFrom: String? = null,
    val theme: String? = null,
    val locale: String? = null
)

@Serializable
data class MeDto(
    val id: String,
    val username: String,
    val displayName: String,
    val khmerName: String? = null,
    val bio: String? = null,
    val websiteUrl: String? = null,
    val city: String? = null,
    val avatarUrl: String? = null,
    val coverUrl: String? = null,
    val email: String,
    val accountType: String,
    val role: String,
    val status: String,
    val suspendedUntil: String? = null,
    val ageGroup: String,
    val followerCount: Int = 0,
    val followingCount: Int = 0,
    val postCount: Int = 0,
    val favoritePlaces: List<PlaceDto> = emptyList(),
    val settings: SettingsDto,
    val dating: DatingSummaryDto,
    val deleteAfter: String? = null,
    val createdAt: String
)

@Serializable
data class UpdateProfileRequestDto(
    val username: String? = null,
    val displayName: String? = null,
    val khmerName: String? = null,
    val bio: String? = null,
    val websiteUrl: String? = null,
    val city: String? = null,
    val avatarMediaId: String? = null,
    val coverMediaId: String? = null,
    val favoritePlaceIds: List<String>? = null
)

@Serializable
data class DeletionRequestDto(
    val reason: String? = null
)

@Serializable
data class DeletionResponseDto(
    val deleteAfter: String
)

@Serializable
data class DeviceRegistrationDto(
    val token: String,
    val deviceName: String? = null
)

@Serializable
data class DeviceDto(
    val id: String,
    val deviceName: String? = null,
    val platform: String? = null,
    val lastSeenAt: String? = null
)

@Serializable
data class InterestDto(
    val id: Int,
    val nameEn: String,
    val nameKm: String = ""
)

@Serializable
data class UpdateInterestsRequestDto(
    val interestIds: List<Int>
)