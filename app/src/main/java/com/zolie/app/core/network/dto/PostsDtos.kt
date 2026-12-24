package com.zolie.app.core.network.dto

import kotlinx.serialization.Serializable

object PostTypeValues {
    const val TEXT = "text"
    const val PHOTO = "photo"
    const val CAROUSEL = "carousel"
    const val VIDEO = "video"
    const val POLL = "poll"
    const val AUDIO = "audio"
}

object VisibilityValues {
    const val PUBLIC = "public"
    const val FOLLOWERS = "followers"
    const val CLOSE_FRIENDS = "close_friends"
    const val PRIVATE = "private"
}

object CommentSortValues {
    const val NEWEST = "newest"
    const val TOP = "top"
}

object CommentReviewStatusValues {
    const val PENDING_APPROVAL = "pending_approval"
    const val HIDDEN = "hidden"
}

object HomeFeedTabValues {
    const val FOR_YOU = "for_you"
    const val FOLLOWING = "following"
    const val NEARBY = "nearby"
}

object SavedTypeValues {
    const val POST = "post"
    const val REEL = "reel"
}

@Serializable
data class UpdatePostRequestDto(
    val caption: String? = null,
    val taggedUserIds: List<String>? = null,
    val visibility: String? = null,
    val placeId: String? = null,
    val commentsEnabled: Boolean? = null,
    val hideLikeCount: Boolean? = null,
    val pinned: Boolean? = null,
    val altTexts: Map<String, String>? = null
)

@Serializable
data class ShareResponseDto(
    val shareCount: Int = 0
)

@Serializable
data class ReactionCountDto(
    val reaction: String,
    val count: Long = 0
)

@Serializable
data class ReactorDto(
    val user: UserSummaryDto,
    val reaction: String? = null
)

@Serializable
data class ReactionsPageDto(
    val items: List<ReactorDto> = emptyList(),
    val nextCursor: String? = null,
    val counts: List<ReactionCountDto> = emptyList()
)

@Serializable
data class PostViewsRequestDto(
    val postIds: List<String>
)

@Serializable
data class UpdateCommentRequestDto(
    val text: String
)

@Serializable
data class PinCommentRequestDto(
    val commentId: String
)
