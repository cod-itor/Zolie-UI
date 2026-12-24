package com.zolie.app.feature.today

import com.zolie.app.BuildConfig
import com.zolie.app.core.di.AppContainer
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.safeApiCall
import kotlinx.coroutines.delay
import kotlinx.serialization.json.Json

interface TodayRepository {
    /** True when the numbers are made up; the panel then says so. */
    val isSample: Boolean get() = false

    /** [province] null lets the server choose (the person's city, else Phnom Penh). */
    suspend fun today(province: String?): ApiResult<TodayDto>
    suspend fun provinces(): ApiResult<List<ProvinceDto>>
}

object TodayFlags {
    /** SAMPLE DATA: set to false once GET /today is live. Release builds always use the server. */
    private const val SAMPLE_DATA_IN_DEBUG = false

    val useSampleData: Boolean get() = BuildConfig.DEBUG && SAMPLE_DATA_IN_DEBUG
}

class ApiTodayRepository(private val api: TodayApi, private val json: Json) : TodayRepository {
    override suspend fun today(province: String?) = safeApiCall(json) { api.today(province) }
    override suspend fun provinces() = safeApiCall(json) { api.provinces() }
}

fun AppContainer.todayRepository(): TodayRepository =
    if (TodayFlags.useSampleData) SampleTodayRepository()
    else ApiTodayRepository(retrofit.create(TodayApi::class.java), json)

/** Provinces by ISO 3166-2:KH number, for choosing one before the server's list was ever loaded. */
val BUNDLED_PROVINCES = listOf(
    ProvinceDto("12", "Phnom Penh", "ភ្នំពេញ", 11.5564, 104.9282),
    ProvinceDto("1", "Banteay Meanchey", "បន្ទាយមានជ័យ", 13.5859, 102.9737),
    ProvinceDto("2", "Battambang", "បាត់ដំបង", 13.0957, 103.2022),
    ProvinceDto("3", "Kampong Cham", "កំពង់ចាម", 11.9934, 105.4635),
    ProvinceDto("4", "Kampong Chhnang", "កំពង់ឆ្នាំង", 12.2500, 104.6667),
    ProvinceDto("5", "Kampong Speu", "កំពង់ស្ពឺ", 11.4533, 104.5206),
    ProvinceDto("6", "Kampong Thom", "កំពង់ធំ", 12.7111, 104.8887),
    ProvinceDto("7", "Kampot", "កំពត", 10.6104, 104.1815),
    ProvinceDto("8", "Kandal", "កណ្ដាល", 11.4833, 104.9500),
    ProvinceDto("9", "Koh Kong", "កោះកុង", 11.6153, 102.9838),
    ProvinceDto("10", "Kratie", "ក្រចេះ", 12.4881, 106.0188),
    ProvinceDto("11", "Mondulkiri", "មណ្ឌលគិរី", 12.4558, 107.1881),
    ProvinceDto("13", "Preah Vihear", "ព្រះវិហារ", 13.8073, 104.9803),
    ProvinceDto("14", "Prey Veng", "ព្រៃវែង", 11.4868, 105.3253),
    ProvinceDto("15", "Pursat", "ពោធិ៍សាត់", 12.5388, 103.9192),
    ProvinceDto("16", "Ratanakiri", "រតនគិរី", 13.7394, 106.9873),
    ProvinceDto("17", "Siem Reap", "សៀមរាប", 13.3618, 103.8606),
    ProvinceDto("18", "Preah Sihanouk", "ព្រះសីហនុ", 10.6268, 103.5116),
    ProvinceDto("19", "Stung Treng", "ស្ទឹងត្រែង", 13.5259, 105.9683),
    ProvinceDto("20", "Svay Rieng", "ស្វាយរៀង", 11.0878, 105.7993),
    ProvinceDto("21", "Takeo", "តាកែវ", 10.9908, 104.7850),
    ProvinceDto("22", "Oddar Meanchey", "ឧត្ដរមានជ័យ", 14.1818, 103.5176),
    ProvinceDto("23", "Kep", "កែប", 10.4829, 104.3167),
    ProvinceDto("24", "Pailin", "ប៉ៃលិន", 12.8489, 102.6093),
    ProvinceDto("25", "Tboung Khmum", "ត្បូងឃ្មុំ", 11.9100, 105.6500)
)

/** SAMPLE DATA: realistic but invented numbers, so the panel can be built before the server is live. */
class SampleTodayRepository(
    private val now: () -> Long = System::currentTimeMillis,
    private val waitMs: Long = 700
) : TodayRepository {
    override val isSample = true

    override suspend fun provinces(): ApiResult<List<ProvinceDto>> = ApiResult.Success(BUNDLED_PROVINCES)

    override suspend fun today(province: String?): ApiResult<TodayDto> {
        delay(waitMs)
        val nowMs = now()
        val place = BUNDLED_PROVINCES.firstOrNull { it.code == province } ?: BUNDLED_PROVINCES.first()
        val today = CambodiaTime.date(nowMs)
        val stamp = CambodiaTime.toInstant(nowMs - 6 * 60_000L)
        val hourStart = nowMs - nowMs % 3_600_000L
        val hourly = (0 until 24).map { index ->
            val time = hourStart + index * 3_600_000L
            val hour = CambodiaTime.hour(time)
            val night = hour < 6 || hour >= 18
            val symbol = when (hour) {
                in 0..5 -> "clearsky_night"
                in 6..8 -> "fair_day"
                in 9..12 -> "partlycloudy_day"
                in 13..14 -> "cloudy"
                in 15..16 -> "rainshowersandthunder_day"
                17 -> "lightrainshowers_day"
                else -> "partlycloudy_night"
            }
            HourlyWeatherDto(
                time = CambodiaTime.toInstant(time),
                tempC = if (night) 25.0 + hour % 3 else 27.0 + (6 - kotlin.math.abs(13 - hour)).coerceAtLeast(0),
                symbol = symbol,
                rainMm = if ("rain" in symbol) 2.4 else 0.0,
                rainChance = if ("rain" in symbol) 70.0 else 10.0
            )
        }
        val symbols = listOf("partlycloudy_day", "lightrainshowers_day", "rainshowersandthunder_day", "heavyrain", "cloudy", "fair_day", "clearsky_day")
        return ApiResult.Success(
            TodayDto(
                province = place,
                updatedAt = stamp,
                exchange = ExchangeDto(
                    date = today.toString(),
                    rates = listOf(
                        RateDto("USD", 4012.0), RateDto("THB", 123.45, derived = true), RateDto("EUR", 4688.0, derived = true),
                        RateDto("CNY", 563.2, derived = true), RateDto("VND", 0.153, derived = true), RateDto("JPY", 26.31, derived = true)
                    ),
                    source = "NBC official rate (via Frankfurter)",
                    sourceUrl = "https://www.nbc.gov.kh"
                ),
                weather = WeatherDto(
                    current = CurrentWeatherDto(hourly.first().tempC, hourly.first().symbol, 74.0, 11.0, hourly.first().rainMm),
                    hourly = hourly,
                    daily = symbols.mapIndexed { index, symbol ->
                        DailyWeatherDto(today.plusDays(index).toString(), 24.0 + index % 2, 31.0 + index % 4, symbol, listOf(20, 55, 80, 90, 40, 10, 5)[index].toDouble())
                    },
                    source = "MET Norway",
                    attribution = "Weather data from MET Norway",
                    fetchedAt = stamp
                ),
                air = AirDto(pm25 = 28.4, usAqi = 87, level = "moderate", source = "Sample", fetchedAt = stamp),
                fuel = FuelDto(4150.0, 3950.0, today.plusDays(-4).toString(), "Ministry of Commerce", "https://www.moc.gov.kh"),
                gold = GoldDto(2650.0, 319.5, 3195.0, 1_281_834.0, "International reference", stamp),
                alerts = listOf(
                    AlertDto(
                        id = "sample-1", level = "watch",
                        titleEn = "Heavy rain expected this week",
                        titleKm = "រំពឹងមានភ្លៀងធ្លាក់ខ្លាំងក្នុងសប្ដាហ៍នេះ",
                        bodyEn = "Sample alert. Low areas may flood after long rain.",
                        bodyKm = "ការជូនដំណឹងគំរូ។ តំបន់ទាបអាចលិចទឹកក្រោយភ្លៀងយូរ។",
                        provinceCodes = listOf(place.code), sourceName = "GDACS", sourceUrl = "https://www.gdacs.org",
                        startsAt = CambodiaTime.toInstant(nowMs - 2 * 3_600_000L),
                        expiresAt = CambodiaTime.toInstant(nowMs + 48 * 3_600_000L)
                    )
                ),
                holidays = listOf(
                    HolidayDto("${today.year + 1}-01-01", "International New Year's Day", "ទិវាចូលឆ្នាំសកល"),
                    HolidayDto("${today.year + 1}-01-07", "Victory over Genocide Day", "ទិវាជ័យជម្នះលើរបបប្រល័យពូជសាសន៍"),
                    HolidayDto("${today.year + 1}-03-08", "International Women's Day", "ទិវានារីអន្តរជាតិ")
                )
            )
        )
    }
}
