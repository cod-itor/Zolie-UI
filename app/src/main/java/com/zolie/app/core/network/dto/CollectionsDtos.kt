package com.zolie.app.core.network.dto

import kotlinx.serialization.Serializable

@Serializable
data class CollectionDto(
    val id: String,
    val name: String,
    val itemCount: Long = 0,
    val createdAt: String? = null
)

@Serializable
data class CollectionRequestDto(
    val name: String
)

@Serializable
data class CollectionItemRequestDto(
    val postId: String? = null,
    val reelId: String? = null
)
