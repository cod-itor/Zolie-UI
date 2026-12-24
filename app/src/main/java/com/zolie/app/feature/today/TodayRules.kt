package com.zolie.app.feature.today

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** The cards of the panel, in their default order. [id] is stored on the phone, so never change one. */
enum class TodayCard(val id: String) {
    ALERTS("alerts"),
    WEATHER("weather"),
    AIR("air"),
    EXCHANGE("exchange"),
    FUEL("fuel"),
    GOLD("gold"),
    CALENDAR("calendar")
}

data class TodaySettings(
    val enabled: Boolean = true,
    val provinceCode: String? = null,
    /** Follow the approximate location. [provinceCode] then holds the last province found. */
    val autoProvince: Boolean = false,
    val order: List<TodayCard> = TodayCard.entries,
    val hidden: Set<TodayCard> = emptySet(),
    val introSeen: Boolean = false
) {
    val visibleCards: List<TodayCard> get() = order.filterNot { it in hidden }
}

object TodaySettingsRules {
    /** Keeps the saved order, drops unknown and repeated cards, and adds cards from newer versions at the end. */
    fun parseOrder(raw: String?): List<TodayCard> {
        val saved = parse(raw)
        return saved + TodayCard.entries.filterNot { it in saved }
    }

    fun parseHidden(raw: String?): Set<TodayCard> = parse(raw).toSet()

    fun encode(cards: Collection<TodayCard>): String = cards.joinToString(",") { it.id }

    fun move(order: List<TodayCard>, from: Int, to: Int): List<TodayCard> {
        if (from !in order.indices || from == to) return order
        return order.toMutableList().apply { add(to.coerceIn(0, order.lastIndex), removeAt(from)) }
    }

    private fun parse(raw: String?): List<TodayCard> = raw.orEmpty().split(',')
        .mapNotNull { id -> TodayCard.entries.firstOrNull { it.id == id.trim() } }
        .distinct()
}

object ProvinceRules {
    const val DEFAULT_CODE = "12"
    private const val MAX_DISTANCE_KM = 150.0

    /** The province whose centre is closest, or null outside Cambodia. */
    fun nearest(lat: Double, lon: Double, provinces: List<ProvinceDto>): ProvinceDto? = provinces
        .mapNotNull { province ->
            if (province.lat == null || province.lon == null) null
            else province to distanceKm(lat, lon, province.lat, province.lon)
        }
        .minByOrNull { it.second }
        ?.takeIf { it.second <= MAX_DISTANCE_KM }
        ?.first

    fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val h = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * 6371.0 * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }
}

enum class WeatherKind { CLEAR, FAIR, PARTLY_CLOUDY, CLOUDY, FOG, LIGHT_RAIN, RAIN, HEAVY_RAIN, THUNDER, SNOW }

data class WeatherLook(val kind: WeatherKind, val night: Boolean)

/** Turns a MET Norway symbol code ("lightrainshowers_day") into one of the panel's looks. */
fun weatherLook(symbol: String?): WeatherLook? {
    val code = symbol?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null
    val base = code.substringBefore('_')
    val kind = when {
        "thunder" in base -> WeatherKind.THUNDER
        "snow" in base || "sleet" in base -> WeatherKind.SNOW
        "rain" in base -> when {
            base.startsWith("light") -> WeatherKind.LIGHT_RAIN
            base.startsWith("heavy") -> WeatherKind.HEAVY_RAIN
            else -> WeatherKind.RAIN
        }
        base == "clearsky" -> WeatherKind.CLEAR
        base == "fair" -> WeatherKind.FAIR
        base == "partlycloudy" -> WeatherKind.PARTLY_CLOUDY
        base == "cloudy" -> WeatherKind.CLOUDY
        base == "fog" -> WeatherKind.FOG
        else -> return null
    }
    return WeatherLook(kind, night = code.endsWith("_night"))
}

enum class AirLevel(val apiValue: String, val fromAqi: Int) {
    GOOD("good", 0),
    MODERATE("moderate", 51),
    SENSITIVE("unhealthy_sensitive", 101),
    UNHEALTHY("unhealthy", 151),
    VERY_UNHEALTHY("very_unhealthy", 201),
    HAZARDOUS("hazardous", 301);

    companion object {
        /** Null for a level this version doesn't know; the card then stays neutral. */
        fun of(level: String?): AirLevel? = entries.firstOrNull { it.apiValue == level?.trim()?.lowercase() }
    }
}

enum class AlertLevel(val apiValue: String) {
    INFO("info"),
    WATCH("watch"),
    WARNING("warning"),
    EMERGENCY("emergency");

    companion object {
        fun of(level: String?): AlertLevel = entries.firstOrNull { it.apiValue == level?.trim()?.lowercase() } ?: INFO
    }
}

object TodayRules {
    private const val HOUR_MS = 3_600_000L
    const val STALE_MS = 10 * 60_000L
    const val OLD_MS = 2 * HOUR_MS
    private const val HOURS_SHOWN = 12
    private const val DAYS_SHOWN = 7

    /** Alerts that apply now, most serious first. */
    fun activeAlerts(alerts: List<AlertDto>, nowMs: Long): List<AlertDto> = alerts
        .filter { alert ->
            val expires = CambodiaTime.parseInstant(alert.expiresAt)
            (expires == null || expires > nowMs) && (!alert.titleEn.isNullOrBlank() || !alert.titleKm.isNullOrBlank())
        }
        .sortedByDescending { AlertLevel.of(it.level).ordinal }

    /** The next twelve hours, without the ones a cached copy has already passed. */
    fun nextHours(hourly: List<HourlyWeatherDto>, nowMs: Long): List<HourlyWeatherDto> = hourly
        .filter { hour -> hour.tempC != null && (CambodiaTime.parseInstant(hour.time) ?: 0L) > nowMs - HOUR_MS }
        .take(HOURS_SHOWN)

    fun nextDays(daily: List<DailyWeatherDto>, today: CivilDate): List<DailyWeatherDto> = daily
        .filter { day -> day.minC != null && day.maxC != null && CivilDate.parse(day.date)?.let { it >= today } == true }
        .take(DAYS_SHOWN)

    fun upcomingHolidays(holidays: List<HolidayDto>, today: CivilDate, limit: Int = 3): List<Pair<CivilDate, HolidayDto>> =
        holidays.mapNotNull { holiday -> CivilDate.parse(holiday.date)?.let { it to holiday } }
            .filter { (date, holiday) -> date >= today && holiday.name(false).isNotBlank() }
            .sortedBy { it.first }
            .take(limit)

    /** Which cards can be drawn from [data]. The calendar works without any data. */
    fun drawable(cards: List<TodayCard>, data: TodayDto?, nowMs: Long): List<TodayCard> = cards.filter { card ->
        when (card) {
            TodayCard.CALENDAR -> true
            TodayCard.ALERTS -> data != null && activeAlerts(data.alerts, nowMs).isNotEmpty()
            TodayCard.WEATHER -> data?.weather?.let {
                it.current?.tempC != null || nextDays(it.daily, CambodiaTime.date(nowMs)).isNotEmpty()
            } == true
            TodayCard.AIR -> data?.air?.let { it.pm25 != null || it.usAqi != null } == true
            TodayCard.EXCHANGE -> data?.exchange?.rates.orEmpty().any { it.khr != null }
            TodayCard.FUEL -> data?.fuel?.let { it.petrolKhr != null || it.dieselKhr != null } == true
            TodayCard.GOLD -> data?.gold?.let { it.usdPerChi != null || it.usdPerDamlung != null } == true
        }
    }

    fun isFresh(savedAt: Long, nowMs: Long): Boolean = nowMs - savedAt in 0 until STALE_MS
}

/** Where the marker sits on the six equal steps of the air scale, 0..1. */
fun airPosition(usAqi: Int?, level: AirLevel?): Float? {
    val steps = AirLevel.entries
    if (usAqi == null) return level?.let { (it.ordinal + 0.5f) / steps.size }
    val step = steps.last { usAqi.coerceAtLeast(0) >= it.fromAqi }
    val end = steps.getOrNull(step.ordinal + 1)?.fromAqi ?: 501
    val within = (usAqi - step.fromAqi).toFloat() / (end - step.fromAqi)
    return ((step.ordinal + within.coerceIn(0f, 1f)) / steps.size)
}

object TodayNumbers {
    /** 4012 → "4,012", 121.456 → "121.46", 0.1523 → "0.152" */
    fun amount(value: Double): String {
        val decimals = when {
            value >= 1000 -> 0
            value >= 1 -> 2
            else -> 3
        }
        val text = String.format(java.util.Locale.US, "%,.${decimals}f", value)
        return if (decimals == 0) text else text.trimEnd('0').trimEnd('.')
    }

    fun usd(value: Double): String = "$" + String.format(java.util.Locale.US, "%,.2f", value)

    fun degrees(value: Double): String = "${value.roundToInt()}°"
}
