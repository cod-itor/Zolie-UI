package com.zolie.app.core.network.dto

import kotlinx.serialization.Serializable

@Serializable
data class PlaceDetailDto(
    val id: String,
    val type: String? = null,
    val nameEn: String? = null,
    val nameKm: String? = null,
    val popular: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val postCount: Long = 0,
    val saveCount: Long = 0,
    val savedByMe: Boolean = false
)
