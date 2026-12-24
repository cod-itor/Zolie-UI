package com.zolie.app.core.network.dto

import kotlinx.serialization.Serializable

object FollowStatusValues {
    const val NONE = "none"
    const val REQUESTED = "requested"
    const val FOLLOWING = "following"
}

@Serializable
data class ProfileDto(
    val id: String,
    val username: String,
    val displayName: String,
    val khmerName: String? = null,
    val bio: String? = null,
    val websiteUrl: String? = null,
    val city: String? = null,
    val avatarUrl: String? = null,
    val coverUrl: String? = null,
    val isPrivate: Boolean = false,
    val isMe: Boolean = false,
    val canView: Boolean = false,
    val followStatus: String? = null,
    val followsMe: Boolean = false,
    val isBlockedByMe: Boolean = false,
    val isOnline: Boolean = false,
    val followerCount: Int = 0,
    val followingCount: Int = 0,
    val postCount: Int = 0,
    val favoritePlaces: List<PlaceDto> = emptyList(),
    val mutualFollowers: List<UserSummaryDto> = emptyList(),
    val mutualFollowerCount: Long = 0,
    val joinedAt: String? = null,
    val verified: Boolean = false,
    val isCloseFriend: Boolean = false,
    val isMutedByMe: Boolean? = null,
    val isRestrictedByMe: Boolean? = null,
    val mute: MuteStateDto? = null
)

@Serializable
data class FollowResponseDto(
    val followStatus: String
)

@Serializable
data class MuteStateDto(
    val posts: Boolean = false,
    val stories: Boolean = false,
    val notes: Boolean = false
)

@Serializable
data class MuteRequestDto(
    val posts: Boolean? = null,
    val stories: Boolean? = null,
    val notes: Boolean? = null
)

@Serializable
data class MuteDto(
    val user: UserSummaryDto,
    val posts: Boolean = false,
    val stories: Boolean = false,
    val notes: Boolean = false,
    val mutedAt: String? = null
)
