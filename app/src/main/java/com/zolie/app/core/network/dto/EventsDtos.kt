package com.zolie.app.core.network.dto

import kotlinx.serialization.Serializable

object EventCategoryValues {
    const val FESTIVAL = "festival"
    const val MUSIC = "music"
    const val FOOD = "food"
    const val SPORTS = "sports"
    const val MARKET = "market"
    const val COMMUNITY = "community"
    const val OTHER = "other"
}

object EventVisibilityValues {
    const val PUBLIC = "public"
    const val FOLLOWERS = "followers"
}

object RsvpStatusValues {
    const val INTERESTED = "interested"
    const val GOING = "going"
}

@Serializable
data class EventDto(
    val id: String,
    val title: String,
    val description: String? = null,
    val category: String? = null,
    val coverUrl: String? = null,
    val startsAt: String,
    val endsAt: String? = null,
    val place: PlaceDto? = null,
    val venueName: String? = null,
    val isFree: Boolean = false,
    val priceNote: String? = null,
    val visibility: String? = null,
    val showGuestList: Boolean = false,
    val host: UserSummaryDto,
    val interestedCount: Int = 0,
    val goingCount: Int = 0,
    val myRsvp: String? = null,
    val friendsGoing: List<UserSummaryDto> = emptyList(),
    val friendsGoingCount: Int = 0,
    val isMine: Boolean = false,
    val createdAt: String? = null
)

@Serializable
data class EventRequestDto(
    val title: String,
    val description: String? = null,
    val category: String? = null,
    val coverMediaId: String? = null,
    val startsAt: String,
    val endsAt: String? = null,
    val placeId: String? = null,
    val venueName: String? = null,
    val isFree: Boolean? = null,
    val priceNote: String? = null,
    val visibility: String? = null,
    val showGuestList: Boolean? = null
)

@Serializable
data class UpdateEventRequestDto(
    val title: String? = null,
    val description: String? = null,
    val category: String? = null,
    val coverMediaId: String? = null,
    val startsAt: String? = null,
    val endsAt: String? = null,
    val placeId: String? = null,
    val venueName: String? = null,
    val isFree: Boolean? = null,
    val priceNote: String? = null,
    val visibility: String? = null,
    val showGuestList: Boolean? = null
)

@Serializable
data class RsvpRequestDto(
    val status: String
)
