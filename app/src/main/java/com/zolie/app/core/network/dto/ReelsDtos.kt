package com.zolie.app.core.network.dto

import kotlinx.serialization.Serializable

object ReelFeedTabValues {
    const val FOR_YOU = "for_you"
    const val FOLLOWING = "following"
}

@Serializable
data class ReelDto(
    val id: String,
    val caption: String? = null,
    val status: String? = null,
    val visibility: String? = null,
    val author: UserSummaryDto,
    val videoUrl: String? = null,
    val thumbnailUrl: String? = null,
    val durationMs: Int = 0,
    val place: PlaceDto? = null,
    val sound: SoundDto? = null,
    val likeCount: Int = 0,
    val commentCount: Int = 0,
    val shareCount: Int = 0,
    val viewCount: Long = 0,
    val likedByMe: Boolean = false,
    val myReaction: String? = null,
    val savedByMe: Boolean = false,
    val isMine: Boolean = false,
    val commentsEnabled: Boolean = true,
    val createdAt: String? = null
)

@Serializable
data class CreateReelRequestDto(
    val videoMediaId: String,
    val caption: String? = null,
    val visibility: String? = null,
    val placeId: String? = null,
    val soundId: String? = null,
    val commentsEnabled: Boolean? = null,
    val taggedUserIds: List<String>? = null,
    val trimStartMs: Int? = null,
    val trimEndMs: Int? = null,
    val coverTimeMs: Int? = null
)

@Serializable
data class ReelViewDto(
    val reelId: String,
    val watchedMs: Long
)

@Serializable
data class ReelViewsRequestDto(
    val views: List<ReelViewDto>
)
