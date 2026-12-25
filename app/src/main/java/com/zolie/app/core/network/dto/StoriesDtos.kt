package com.zolie.app.core.network.dto

import kotlinx.serialization.Serializable

object StoryAudienceValues {
    const val EVERYONE = "everyone"
    const val CLOSE_FRIENDS = "close_friends"
}

object StickerTypeValues {
    const val QUESTION = "question"
    const val EMOJI_SLIDER = "emoji_slider"
    const val COUNTDOWN = "countdown"
    const val POLL = "poll"
    const val QUIZ = "quiz"
    const val LINK = "link"
    const val MENTION = "mention"
}

@Serializable
data class StickerOptionDto(
    val index: Int,
    val text: String,
    val voteCount: Int? = null,
    val percent: Int? = null
)

@Serializable
data class StickerDto(
    val id: String,
    val type: String,
    val prompt: String? = null,
    val emoji: String? = null,
    val endsAt: String? = null,
    val x: Float = 0f,
    val y: Float = 0f,
    val scale: Float = 1f,
    val rotation: Float = 0f,
    val answered: Boolean = false,
    val reminderSet: Boolean = false,
    val responseCount: Int? = null,
    val options: List<StickerOptionDto> = emptyList(),
    val myOption: Int? = null,
    val correctOption: Int? = null,
    val isCorrect: Boolean? = null,
    val url: String? = null,
    val mentionedUser: UserSummaryDto? = null
)

@Serializable
data class StoryDto(
    val id: String,
    val author: UserSummaryDto,
    val media: MediaItemDto? = null,
    val text: String? = null,
    val textBackground: String? = null,
    val sharedPost: PostDto? = null,
    val audience: String,
    val seen: Boolean = false,
    val isMine: Boolean = false,
    val viewCount: Int? = null,
    val stickers: List<StickerDto> = emptyList(),
    val createdAt: String,
    val expiresAt: String,
    val sharedReel: ReelDto? = null,
    val myReaction: String? = null
)

@Serializable
data class StoryRingDto(
    val user: UserSummaryDto,
    val hasUnseen: Boolean = false,
    val isCloseFriends: Boolean = false,
    val storyCount: Int = 0,
    val preview: StoryPreviewDto? = null
)

@Serializable
data class StoryPreviewDto(
    val storyId: String? = null,
    val kind: String? = null,
    val thumbnailUrl: String? = null,
    val textBackground: String? = null,
    val text: String? = null,
    val createdAt: String? = null
)

@Serializable
data class StickerRequestDto(
    val type: String,
    val prompt: String? = null,
    val emoji: String? = null,
    val endsAt: String? = null,
    val x: Float? = null,
    val y: Float? = null,
    val scale: Float? = null,
    val rotation: Float? = null,
    val options: List<String>? = null,
    val correctOption: Int? = null,
    val url: String? = null,
    val userId: String? = null
)

@Serializable
data class CreateStoryRequestDto(
    val mediaId: String? = null,
    val text: String? = null,
    val textBackground: String? = null,
    val sharedPostId: String? = null,
    val audience: String? = null,
    val stickers: List<StickerRequestDto>? = null,
    val sharedReelId: String? = null
)

@Serializable
data class StoryReplyRequestDto(
    val text: String
)

@Serializable
data class StickerVoteRequestDto(
    val option: Int
)

@Serializable
data class StickerAnswerRequestDto(
    val text: String? = null,
    val value: Int? = null
)

@Serializable
data class StickerAnswerDto(
    val user: UserSummaryDto,
    val text: String? = null,
    val value: Int? = null,
    val createdAt: String,
    val option: Int? = null
)

@Serializable
data class StickerAnswersPageDto(
    val items: List<StickerAnswerDto> = emptyList(),
    val nextCursor: String? = null,
    val responseCount: Int = 0,
    val sliderAverage: Double? = null
)

@Serializable
data class HighlightDto(
    val id: String,
    val title: String? = null,
    val cover: MediaItemDto? = null,
    val storyCount: Int = 0,
    val createdAt: String? = null,
    val updatedAt: String? = null
)

@Serializable
data class HighlightDetailDto(
    val id: String,
    val title: String? = null,
    val owner: UserSummaryDto? = null,
    val cover: MediaItemDto? = null,
    val stories: List<StoryDto> = emptyList(),
    val createdAt: String? = null,
    val updatedAt: String? = null
)

@Serializable
data class HighlightRequestDto(
    val title: String? = null,
    val coverMediaId: String? = null,
    val coverStoryId: String? = null,
    val storyIds: List<String>? = null
)
