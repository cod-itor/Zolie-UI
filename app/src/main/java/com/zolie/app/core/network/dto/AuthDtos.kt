package com.zolie.app.core.network.dto

import kotlinx.serialization.Serializable

@Serializable
data class CursorPageDto<T>(
    val items: List<T> = emptyList(),
    val nextCursor: String? = null
)

@Serializable
data class AvailabilityResponseDto(
    val username: String,
    val available: Boolean
)

@Serializable
data class ResolveLoginRequestDto(
    val username: String
)

@Serializable
data class ResolveLoginResponseDto(
    val email: String
)

@Serializable
data class SyncRequestDto(
    val username: String,
    val displayName: String,
    val dateOfBirth: String,
    val termsAccepted: Boolean
)