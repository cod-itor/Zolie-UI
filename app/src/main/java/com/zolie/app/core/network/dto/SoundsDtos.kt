package com.zolie.app.core.network.dto

import kotlinx.serialization.Serializable

@Serializable
data class CreateSoundRequestDto(
    val title: String,
    val artistName: String? = null,
    val audioMediaId: String
)
