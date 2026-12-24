package com.zolie.app.core.network.dto

import kotlinx.serialization.Serializable

object DatingStatusValues {
    const val ON = "on"
    const val PAUSED = "paused"
    const val OFF = "off"
}

object DatingGenderValues {
    const val WOMAN = "woman"
    const val MAN = "man"
    const val NONBINARY = "nonbinary"
    const val OTHER = "other"
}

object DatingLookingForValues {
    const val RELATIONSHIP = "relationship"
    const val CASUAL = "casual"
    const val FRIENDS = "friends"
    const val NOT_SURE = "not_sure"
}

object DatingEligibilityReasonValues {
    const val UNDER_18 = "under_18"
    const val NO_PROFILE = "no_profile"
    const val PAUSED = "paused"
    const val OFF = "off"
}

object DiscoveryReasonValues {
    const val LOCATION_REQUIRED = "location_required"
    const val NO_MATCHES_IN_RANGE = "no_matches_in_range"
    const val DAILY_LIMIT_REACHED = "daily_limit_reached"
}

@Serializable
data class DatingProfileDto(
    val userId: String,
    val status: String,
    val displayName: String,
    val age: Int,
    val bio: String? = null,
    val gender: String,
    val lookingFor: String? = null,
    val education: String? = null,
    val occupation: String? = null,
    val city: String? = null,
    val hasLocation: Boolean = false,
    val showAge: Boolean = false,
    val showCity: Boolean = false,
    val showEducation: Boolean = false,
    val showOccupation: Boolean = false,
    val showDistance: Boolean = false,
    val interests: List<InterestDto> = emptyList(),
    val photos: List<MediaItemDto> = emptyList(),
    val promptAnswers: List<PromptAnswerDto> = emptyList()
)

@Serializable
data class DatingProfileRequestDto(
    val bio: String? = null,
    val gender: String,
    val lookingFor: String? = null,
    val education: String? = null,
    val occupation: String? = null,
    val city: String? = null,
    val interestIds: List<Int>? = null,
    val showAge: Boolean? = null,
    val showCity: Boolean? = null,
    val showEducation: Boolean? = null,
    val showOccupation: Boolean? = null,
    val showDistance: Boolean? = null
)

@Serializable
data class DatingPhotosRequestDto(
    val mediaIds: List<String>
)

@Serializable
data class DatingPromptDto(
    val id: Int,
    val textEn: String,
    val textKm: String = ""
)

@Serializable
data class PromptAnswerDto(
    val id: String,
    val promptId: Int,
    val promptEn: String,
    val promptKm: String,
    val answer: String
)

@Serializable
data class PromptAnswerRequestDto(
    val promptId: Int,
    val answer: String
)

@Serializable
data class PromptAnswersRequestDto(
    val answers: List<PromptAnswerRequestDto>
)

@Serializable
data class DatingPreferencesDto(
    val genders: List<String> = emptyList(),
    val minAge: Int,
    val maxAge: Int,
    val maxDistanceKm: Int
)

@Serializable
data class DatingPreferencesRequestDto(
    val genders: List<String>? = null,
    val minAge: Int? = null,
    val maxAge: Int? = null,
    val maxDistanceKm: Int? = null
)

@Serializable
data class DatingLocationRequestDto(
    val lat: Double,
    val lng: Double
)

@Serializable
data class DatingStatusRequestDto(
    val status: String
)

@Serializable
data class DatingCardDto(
    val userId: String,
    val displayName: String,
    val age: Int? = null,
    val bio: String? = null,
    val gender: String? = null,
    val lookingFor: String? = null,
    val education: String? = null,
    val occupation: String? = null,
    val city: String? = null,
    val distanceBand: String? = null,
    val interests: List<InterestDto> = emptyList(),
    val sharedInterests: List<InterestDto> = emptyList(),
    val photos: List<MediaItemDto> = emptyList(),
    val promptAnswers: List<PromptAnswerDto> = emptyList()
)

@Serializable
data class DiscoveryDto(
    val items: List<DatingCardDto> = emptyList(),
    val reason: String? = null,
    val picksLeft: Int = 0,
    val nextPicksAt: String? = null
)

@Serializable
data class DatingActionRequestDto(
    val toUserId: String
)

@Serializable
data class DatingIntroRequestDto(
    val toUserId: String,
    val message: String,
    val promptAnswerId: String? = null
)

@Serializable
data class DatingLikeDto(
    val matched: Boolean = false,
    val matchId: String? = null,
    val conversationId: String? = null
)

@Serializable
data class ReceivedLikeDto(
    val profile: DatingCardDto,
    val type: String,
    val introMessage: String? = null,
    val promptAnswer: PromptAnswerDto? = null,
    val createdAt: String
)

@Serializable
data class DatingMatchDto(
    val id: String,
    val conversationId: String? = null,
    val profile: DatingCardDto,
    val createdAt: String
)
