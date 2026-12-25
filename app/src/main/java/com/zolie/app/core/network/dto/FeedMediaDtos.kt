package com.zolie.app.core.network.dto

import kotlinx.serialization.Serializable

@Serializable
data class UserSummaryDto(
    val id: String,
    val username: String,
    val displayName: String,
    val avatarUrl: String? = null,
    val verified: Boolean = false,
    val followStatus: String? = null,
    val isMe: Boolean? = null,
    val hasActiveStory: Boolean? = null,
    val hasUnseenStory: Boolean? = null
)

@Serializable
data class MediaItemDto(
    val id: String,
    val kind: String,
    val url: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val durationMs: Int? = null,
    val altText: String? = null,
    val posterUrl: String? = null
)

@Serializable
data class PollOptionDto(
    val id: String,
    val text: String,
    val voteCount: Int = 0,
    val percent: Int = 0
)

@Serializable
data class PollDto(
    val options: List<PollOptionDto> = emptyList(),
    val totalVotes: Int = 0,
    val endsAt: String? = null,
    val ended: Boolean = false,
    val allowMultiple: Boolean = false,
    val resultsHidden: Boolean = false,
    val votedOptionIds: List<String> = emptyList()
)

@Serializable
data class SoundDto(
    val id: String,
    val title: String,
    val artistName: String? = null,
    val audioUrl: String? = null,
    val durationMs: Int? = null,
    val isLibrary: Boolean = false,
    val useCount: Int = 0
)

@Serializable
data class PostDto(
    val id: String,
    val type: String,
    val caption: String? = null,
    val visibility: String,
    val author: UserSummaryDto,
    val media: List<MediaItemDto> = emptyList(),
    val poll: PollDto? = null,
    val place: PlaceDto? = null,
    val sound: SoundDto? = null,
    val textBackground: String? = null,
    val textStyle: String? = null,
    val likeCount: Int = 0,
    val commentCount: Int = 0,
    val shareCount: Int = 0,
    val reachCount: Long? = null,
    val likedByMe: Boolean = false,
    val myReaction: String? = null,
    val topReactions: List<String> = emptyList(),
    val savedByMe: Boolean = false,
    val isMine: Boolean = false,
    val isPinned: Boolean = false,
    val commentsEnabled: Boolean = true,
    val hideLikeCount: Boolean = false,
    val createdAt: String,
    val updatedAt: String? = null,
    val friendsWhoReacted: List<UserSummaryDto> = emptyList(),
    val topComment: CommentPreviewDto? = null
)

@Serializable
data class CommentPreviewDto(
    val id: String,
    val author: UserSummaryDto,
    val text: String,
    val likeCount: Int = 0,
    val createdAt: String? = null
)

@Serializable
data class UploadUrlRequestDto(
    val kind: String,
    val mimeType: String,
    val sizeBytes: Long,
    val purpose: String,
    val durationMs: Int? = null,
    val width: Int? = null,
    val height: Int? = null
)

@Serializable
data class UploadUrlResponseDto(
    val mediaId: String,
    val uploadUrl: String,
    val expiresAt: String
)

@Serializable
data class MediaResponseDto(
    val id: String,
    val kind: String,
    val purpose: String,
    val status: String,
    val url: String? = null
)

@Serializable
data class EligibilityDto(
    val eligible: Boolean,
    val reason: String? = null
)

@Serializable
data class PollRequestDto(
    val options: List<String>,
    val allowMultiple: Boolean = false,
    val showResultsBeforeVoting: Boolean = false,
    val endsAt: String? = null
)

@Serializable
data class CreatePostRequestDto(
    val type: String,
    val caption: String? = null,
    val mediaIds: List<String>? = null,
    val poll: PollRequestDto? = null,
    val visibility: String = "public",
    val placeId: String? = null,
    val taggedUserIds: List<String>? = null,
    val soundId: String? = null,
    val textBackground: String? = null,
    val textStyle: String? = null,
    val commentsEnabled: Boolean? = null,
    val altTexts: Map<String, String>? = null
)

@Serializable
data class ReactionRequestDto(
    val reaction: String? = null
)

@Serializable
data class LikeResponseDto(
    val liked: Boolean = false,
    val reaction: String? = null,
    val likeCount: Int = 0
)

@Serializable
data class SaveResponseDto(
    val saved: Boolean = false
)

@Serializable
data class CommentDto(
    val id: String,
    val author: UserSummaryDto,
    val text: String,
    val parentId: String? = null,
    val replyCount: Int = 0,
    val likeCount: Int = 0,
    val likedByMe: Boolean = false,
    val isMine: Boolean = false,
    val isAuthor: Boolean = false,
    val createdAt: String,
    val edited: Boolean = false,
    val editedAt: String? = null,
    val isPinned: Boolean = false,
    val reviewStatus: String? = null
)

@Serializable
data class CreateCommentRequestDto(
    val text: String,
    val parentId: String? = null
)

@Serializable
data class PollVoteRequestDto(
    val optionId: String
)

@Serializable
data class SavedItemDto(
    val type: String,
    val post: PostDto? = null,
    val addedAt: String? = null,
    val reel: ReelDto? = null
)