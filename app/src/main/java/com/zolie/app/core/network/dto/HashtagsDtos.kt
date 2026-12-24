package com.zolie.app.core.network.dto

import kotlinx.serialization.Serializable

@Serializable
data class HashtagDto(
    val tag: String,
    val postCount: Long = 0
)

@Serializable
data class HashtagFollowDto(
    val tag: String,
    val following: Boolean = false
)
