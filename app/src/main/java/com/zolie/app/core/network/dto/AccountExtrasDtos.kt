package com.zolie.app.core.network.dto

import kotlinx.serialization.Serializable

object LoginMethodValues {
    const val PASSWORD = "password"
    const val EMAIL_CODE = "email_code"
    const val DEVICE = "device"
}

object LoginPlatformValues {
    const val ANDROID = "android"
    const val IOS = "ios"
    const val WEB = "web"
    const val UNKNOWN = "unknown"
}

object DataExportStatusValues {
    const val NONE = "none"
    const val QUEUED = "queued"
    const val RUNNING = "running"
    const val READY = "ready"
    const val FAILED = "failed"
    const val EXPIRED = "expired"
}

@Serializable
data class HiddenWordsDto(
    val words: List<String> = emptyList(),
    val hideOffensive: Boolean = false
)

@Serializable
data class HiddenWordsRequestDto(
    val words: List<String>? = null,
    val hideOffensive: Boolean? = null
)

@Serializable
data class LoginEventDto(
    val id: String,
    val method: String,
    val deviceName: String? = null,
    val platform: String? = null,
    val network: String? = null,
    val newDevice: Boolean = false,
    val disowned: Boolean = false,
    val createdAt: String,
    val current: Boolean = false
)

@Serializable
data class NotMeRequestDto(
    val token: String
)

@Serializable
data class NotMeDto(
    val sessionsRevoked: Boolean = false,
    val resetPasswordSuggested: Boolean = false,
    val message: String? = null
)

@Serializable
data class DataExportDto(
    val id: String? = null,
    val status: String,
    val requestedAt: String? = null,
    val completedAt: String? = null,
    val sizeBytes: Long? = null,
    val downloadUrl: String? = null,
    val expiresAt: String? = null,
    val nextAllowedAt: String? = null
)
