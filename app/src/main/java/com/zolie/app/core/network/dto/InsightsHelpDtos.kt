package com.zolie.app.core.network.dto

import kotlinx.serialization.Serializable

@Serializable
data class InsightsDto(
    val days: Int = 7,
    val accountsReached: Long = 0,
    val profileVisits: Long = 0,
    val newFollowers: Long = 0,
    val daily: List<DailyInsightDto> = emptyList(),
    val topPosts: List<TopPostDto> = emptyList(),
    val audience: List<AudiencePlaceDto> = emptyList()
)

@Serializable
data class DailyInsightDto(
    val date: String,
    val reach: Long = 0,
    val profileVisits: Long = 0,
    val newFollowers: Long = 0
)

@Serializable
data class TopPostDto(
    val postId: String,
    val type: String? = null,
    val caption: String? = null,
    val reach: Long = 0,
    val likeCount: Int = 0,
    val commentCount: Int = 0
)

@Serializable
data class AudiencePlaceDto(
    val city: String? = null,
    val viewers: Long = 0
)

object HelpTopicValues {
    const val ACCOUNT = "account"
    const val PRIVACY = "privacy"
    const val DATING_SAFETY = "dating_safety"
    const val REPORTING = "reporting"
}

@Serializable
data class HelpArticleDto(
    val id: Int,
    val topic: String? = null,
    val titleEn: String = "",
    val titleKm: String = "",
    val bodyEn: String = "",
    val bodyKm: String = "",
    val popular: Boolean = false
)
