package com.zolie.app.feature.today

import kotlinx.serialization.Serializable
import retrofit2.http.GET
import retrofit2.http.Query

@Serializable
data class TodayDto(
    val province: ProvinceDto? = null,
    val updatedAt: String? = null,
    val exchange: ExchangeDto? = null,
    val weather: WeatherDto? = null,
    val air: AirDto? = null,
    val fuel: FuelDto? = null,
    val gold: GoldDto? = null,
    val alerts: List<AlertDto> = emptyList(),
    val holidays: List<HolidayDto> = emptyList()
)

@Serializable
data class ProvinceDto(
    val code: String = "",
    val nameEn: String = "",
    val nameKm: String = "",
    val lat: Double? = null,
    val lon: Double? = null
) {
    fun name(khmer: Boolean): String = localized(khmer, nameEn, nameKm)
}

@Serializable
data class ExchangeDto(
    val date: String? = null,
    val rates: List<RateDto> = emptyList(),
    val source: String? = null,
    val sourceUrl: String? = null
)

/** [derived] marks a calculated cross rate; only USD is the official NBC one. */
@Serializable
data class RateDto(val currency: String = "", val khr: Double? = null, val derived: Boolean = false)

@Serializable
data class WeatherDto(
    val current: CurrentWeatherDto? = null,
    val hourly: List<HourlyWeatherDto> = emptyList(),
    val daily: List<DailyWeatherDto> = emptyList(),
    val source: String? = null,
    val attribution: String? = null,
    val fetchedAt: String? = null
)

@Serializable
data class CurrentWeatherDto(
    val tempC: Double? = null,
    val symbol: String? = null,
    val humidity: Double? = null,
    val windKph: Double? = null,
    val rainMm: Double? = null
)

@Serializable
data class HourlyWeatherDto(
    val time: String? = null,
    val tempC: Double? = null,
    val symbol: String? = null,
    val rainMm: Double? = null,
    val rainChance: Double? = null
)

@Serializable
data class DailyWeatherDto(
    val date: String? = null,
    val minC: Double? = null,
    val maxC: Double? = null,
    val symbol: String? = null,
    val rainChance: Double? = null
)

@Serializable
data class AirDto(
    val pm25: Double? = null,
    val usAqi: Int? = null,
    val level: String? = null,
    val source: String? = null,
    val fetchedAt: String? = null
)

@Serializable
data class FuelDto(
    val petrolKhr: Double? = null,
    val dieselKhr: Double? = null,
    val effectiveFrom: String? = null,
    val source: String? = null,
    val sourceUrl: String? = null
)

@Serializable
data class GoldDto(
    val usdPerOunce: Double? = null,
    val usdPerChi: Double? = null,
    val usdPerDamlung: Double? = null,
    val khrPerChi: Double? = null,
    val source: String? = null,
    val fetchedAt: String? = null
)

@Serializable
data class AlertDto(
    val id: String = "",
    val level: String? = null,
    val titleEn: String? = null,
    val titleKm: String? = null,
    val bodyEn: String? = null,
    val bodyKm: String? = null,
    val provinceCodes: List<String> = emptyList(),
    val sourceName: String? = null,
    val sourceUrl: String? = null,
    val startsAt: String? = null,
    val expiresAt: String? = null
) {
    fun title(khmer: Boolean): String = localized(khmer, titleEn, titleKm)
    fun body(khmer: Boolean): String = localized(khmer, bodyEn, bodyKm)
}

@Serializable
data class HolidayDto(val date: String? = null, val nameEn: String? = null, val nameKm: String? = null) {
    fun name(khmer: Boolean): String = localized(khmer, nameEn, nameKm)
}

/** The person's language, or the other one when it's missing. */
internal fun localized(khmer: Boolean, en: String?, km: String?): String {
    val (first, second) = if (khmer) km to en else en to km
    return first?.takeIf { it.isNotBlank() } ?: second.orEmpty()
}

interface TodayApi {
    @GET("today")
    suspend fun today(@Query("province") province: String?): TodayDto

    @GET("today/provinces")
    suspend fun provinces(): List<ProvinceDto>
}
