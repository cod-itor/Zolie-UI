package com.zolie.app.core.network.dto

import kotlinx.serialization.Serializable

@Serializable
data class NoteDto(
    val user: UserSummaryDto,
    val text: String,
    val isMine: Boolean = false,
    val createdAt: String,
    val expiresAt: String
)

@Serializable
data class NoteRequestDto(
    val text: String
)
