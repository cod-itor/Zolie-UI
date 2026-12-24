package com.zolie.app.core.network.dto

import kotlinx.serialization.Serializable

object ExploreItemTypeValues {
    const val POST = "post"
    const val REEL = "reel"
}

object SuggestionReasonValues {
    const val INTEREST = "interest"
    const val NEARBY = "nearby"
    const val MUTUAL = "mutual"
    const val FOLLOWS_YOU = "follows_you"
    const val POPULAR = "popular"
}

@Serializable
data class ExploreItemDto(
    val type: String,
    val post: PostDto? = null,
    val reel: ReelDto? = null
)

@Serializable
data class InterestChipDto(
    val id: Int,
    val nameEn: String? = null,
    val nameKm: String? = null,
    val count: Long = 0,
    val isMine: Boolean = false
)

@Serializable
data class SuggestionItemDto(
    val user: UserSummaryDto,
    val reason: String? = null,
    val reasonLabel: String? = null,
    val mutualName: String? = null,
    val mutualCount: Long? = null
)

@Serializable
data class SuggestionsDto(
    val items: List<SuggestionItemDto> = emptyList()
)

@Serializable
data class SuggestionGroupDto(
    val interest: InterestDto? = null,
    val title: String? = null,
    val titleKm: String? = null,
    val items: List<SuggestionItemDto> = emptyList()
)

@Serializable
data class OnboardingSuggestionsDto(
    val groups: List<SuggestionGroupDto> = emptyList()
)

@Serializable
data class BulkFollowRequestDto(
    val userIds: List<String>
)

@Serializable
data class BulkFollowItemDto(
    val userId: String,
    val followStatus: String
)

@Serializable
data class BulkFollowResponseDto(
    val results: List<BulkFollowItemDto> = emptyList(),
    val following: Int = 0,
    val requested: Int = 0
)
