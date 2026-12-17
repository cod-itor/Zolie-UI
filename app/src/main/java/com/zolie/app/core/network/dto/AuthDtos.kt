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
data class SyncRequestDto(
    val username: String,
    val displayName: String,
    val dateOfBirth: String,
    val termsAccepted: Boolean
)

object EmailCodePurpose {
    const val LOGIN = "login"
    const val RESET_PASSWORD = "reset_password"
}

@Serializable
data class EmailCodeRequestDto(
    val identifier: String,
    val purpose: String
)

@Serializable
data class EmailCodeSentDto(
    val expiresInSeconds: Int = 600,
    val resendAfterSeconds: Int = 60
)

@Serializable
data class EmailCodeLoginRequestDto(
    val identifier: String,
    val code: String
)

@Serializable
data class PasswordLoginRequestDto(
    val identifier: String,
    val password: String
)

@Serializable
data class CustomTokenResponseDto(
    val customToken: String
)

@Serializable
data class PasswordResetRequestDto(
    val identifier: String,
    val code: String,
    val newPassword: String
)

@Serializable
data class EmailVerificationConfirmRequestDto(
    val code: String
)