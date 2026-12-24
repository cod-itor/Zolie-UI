package com.zolie.app.feature.events

import com.zolie.app.core.network.dto.EventCategoryValues
import com.zolie.app.core.network.dto.EventDto
import com.zolie.app.core.network.dto.RsvpStatusValues
import com.zolie.app.feature.feed.isoUtc
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Events are always shown in Cambodian time, wherever the phone is. */
val PHNOM_PENH: TimeZone get() = TimeZone.getTimeZone("Asia/Phnom_Penh")

val EVENT_CATEGORIES = listOf(
    EventCategoryValues.FESTIVAL,
    EventCategoryValues.MUSIC,
    EventCategoryValues.FOOD,
    EventCategoryValues.SPORTS,
    EventCategoryValues.MARKET,
    EventCategoryValues.COMMUNITY,
    EventCategoryValues.OTHER
)

fun categoryEmoji(category: String?): String = when (category) {
    EventCategoryValues.FESTIVAL -> "🎉"
    EventCategoryValues.MUSIC -> "🎵"
    EventCategoryValues.FOOD -> "🍜"
    EventCategoryValues.SPORTS -> "🏸"
    EventCategoryValues.MARKET -> "🛍️"
    EventCategoryValues.COMMUNITY -> "🤝"
    else -> "✨"
}

/** Tapping the active answer takes it back. */
fun nextRsvp(current: String?, tapped: String): String? = tapped.takeIf { it != current }

fun EventDto.withRsvp(next: String?): EventDto {
    fun change(status: String) = (if (next == status) 1 else 0) - (if (myRsvp == status) 1 else 0)
    return copy(
        myRsvp = next,
        goingCount = (goingCount + change(RsvpStatusValues.GOING)).coerceAtLeast(0),
        interestedCount = (interestedCount + change(RsvpStatusValues.INTERESTED)).coerceAtLeast(0)
    )
}

enum class EventWhen { UPCOMING, TODAY, WEEKEND, WEEK, MONTH }

data class EventRange(val from: String? = null, val to: String? = null)

private const val DAY_MS = 86_400_000L

fun eventRange(filter: EventWhen, nowMillis: Long): EventRange {
    val calendar = Calendar.getInstance(PHNOM_PENH).apply {
        timeInMillis = nowMillis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val today = calendar.timeInMillis
    return when (filter) {
        EventWhen.UPCOMING -> EventRange()
        EventWhen.TODAY -> EventRange(to = isoUtc(today + DAY_MS))
        EventWhen.WEEK -> EventRange(to = isoUtc(today + 7 * DAY_MS))
        EventWhen.MONTH -> EventRange(to = isoUtc(today + 30 * DAY_MS))
        EventWhen.WEEKEND -> {
            val day = calendar.get(Calendar.DAY_OF_WEEK)
            val saturday = if (day == Calendar.SUNDAY) today - DAY_MS else today + (Calendar.SATURDAY - day) * DAY_MS
            EventRange(
                from = saturday.takeIf { it > nowMillis }?.let(::isoUtc),
                to = isoUtc(saturday + 2 * DAY_MS)
            )
        }
    }
}

fun formatPhnomPenh(millis: Long, pattern: String, locale: Locale): String =
    SimpleDateFormat(pattern, locale).apply { timeZone = PHNOM_PENH }.format(Date(millis))

/** Date pickers work in UTC days; the event starts at that day and time in Phnom Penh. */
fun phnomPenhMillis(utcDayMillis: Long, hour: Int, minute: Int): Long {
    val day = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcDayMillis }
    return Calendar.getInstance(PHNOM_PENH).apply {
        clear()
        set(day.get(Calendar.YEAR), day.get(Calendar.MONTH), day.get(Calendar.DAY_OF_MONTH), hour, minute)
    }.timeInMillis
}

/** The UTC midnight a date picker needs to show the Phnom Penh day of [millis]. */
fun pickerDayMillis(millis: Long): Long {
    val local = Calendar.getInstance(PHNOM_PENH).apply { timeInMillis = millis }
    return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis
}
