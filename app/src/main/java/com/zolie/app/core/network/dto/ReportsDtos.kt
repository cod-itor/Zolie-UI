package com.zolie.app.core.network.dto

import kotlinx.serialization.Serializable

object ReportTargetTypeValues {
    const val USER = "user"
    const val POST = "post"
    const val REEL = "reel"
    const val COMMENT = "comment"
    const val STORY = "story"
    const val MESSAGE = "message"
}

object ReportReasonValues {
    const val SPAM = "spam"
    const val HARASSMENT = "harassment"
    const val NUDITY = "nudity"
    const val VIOLENCE = "violence"
    const val HATE = "hate"
    const val UNDERAGE = "underage"
    const val SCAM = "scam"
    const val FAKE_PROFILE = "fake_profile"
    const val FALSE_INFO = "false_info"
    const val ILLEGAL_GOODS = "illegal_goods"
    const val OTHER = "other"
}

@Serializable
data class CreateReportRequestDto(
    val targetType: String,
    val targetId: String,
    val reason: String,
    val details: String? = null
)

@Serializable
data class ReportDto(
    val id: String,
    val targetType: String,
    val targetId: String,
    val reason: String,
    val details: String? = null,
    val status: String,
    val resolutionNote: String? = null,
    val createdAt: String,
    val reviewedAt: String? = null
)
