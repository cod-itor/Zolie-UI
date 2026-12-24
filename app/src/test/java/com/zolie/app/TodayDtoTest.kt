package com.zolie.app

import com.zolie.app.core.network.NetworkClient
import com.zolie.app.feature.today.AirLevel
import com.zolie.app.feature.today.AlertDto
import com.zolie.app.feature.today.AlertLevel
import com.zolie.app.feature.today.CambodiaTime
import com.zolie.app.feature.today.CivilDate
import com.zolie.app.feature.today.DailyWeatherDto
import com.zolie.app.feature.today.HolidayDto
import com.zolie.app.feature.today.HourlyWeatherDto
import com.zolie.app.feature.today.TodayCard
import com.zolie.app.feature.today.TodayDto
import com.zolie.app.feature.today.TodayNumbers
import com.zolie.app.feature.today.TodayRules
import com.zolie.app.feature.today.WeatherKind
import com.zolie.app.feature.today.WeatherLook
import com.zolie.app.feature.today.airPosition
import com.zolie.app.feature.today.weatherLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TodayDtoTest {
    private val json = NetworkClient.createJson()
    private val now = CambodiaTime.parseInstant("2026-12-24T03:00:00Z")!!
    private val today = CivilDate(2026, 12, 24)

    private fun parse(raw: String) = json.decodeFromString<TodayDto>(raw)

    private val full = """
        {"province":{"code":"12","nameEn":"Phnom Penh","nameKm":"ភ្នំពេញ","lat":11.55,"lon":104.92},
         "updatedAt":"2026-12-24T02:50:00.123456Z",
         "exchange":{"date":"2026-12-24","rates":[{"currency":"USD","khr":4012},{"currency":"THB","khr":123.45,"derived":true}],"source":"NBC","sourceUrl":"https://example.org"},
         "weather":{"current":{"tempC":29.5,"symbol":"fair_day","humidity":70,"windKph":9,"rainMm":0},
           "hourly":[{"time":"2026-12-24T04:00:00Z","tempC":30,"symbol":"cloudy","rainMm":0,"rainChance":10}],
           "daily":[{"date":"2026-12-24","minC":23,"maxC":32,"symbol":"rain","rainChance":50}],
           "source":"MET","attribution":"MET Norway","fetchedAt":"2026-12-24T02:00:00Z"},
         "air":{"pm25":28.4,"usAqi":87,"level":"moderate","source":"s","fetchedAt":"2026-12-24T02:00:00Z"},
         "fuel":{"petrolKhr":4150,"dieselKhr":3950,"effectiveFrom":"2026-12-20","source":"MoC","sourceUrl":"https://example.org"},
         "gold":{"usdPerOunce":2650,"usdPerChi":319.5,"usdPerDamlung":3195,"khrPerChi":1281834,"source":"r","fetchedAt":"2026-12-24T02:00:00Z"},
         "alerts":[{"id":"a","level":"watch","titleEn":"Rain","titleKm":"ភ្លៀង","bodyEn":"b","bodyKm":"k","provinceCodes":["12"],"sourceName":"GDACS","sourceUrl":"https://example.org","startsAt":"2026-12-24T00:00:00Z","expiresAt":"2026-12-25T00:00:00Z"}],
         "holidays":[{"date":"2027-01-01","nameEn":"New Year","nameKm":"ឆ្នាំថ្មី"}]}
    """.trimIndent()

    @Test
    fun parsesTheFullContractAndDrawsEveryCard() {
        val data = parse(full)
        assertEquals("Phnom Penh", data.province?.nameEn)
        assertEquals(listOf(false, true), data.exchange?.rates?.map { it.derived })
        assertEquals(29.5, data.weather?.current?.tempC!!, 0.0)
        assertEquals(87, data.air?.usAqi)
        assertEquals(1281834.0, data.gold?.khrPerChi!!, 0.0)
        assertEquals(listOf("12"), data.alerts.single().provinceCodes)
        assertEquals(TodayCard.entries, TodayRules.drawable(TodayCard.entries, data, now))
    }

    @Test
    fun missingAndNullSectionsParseAndOnlyTheCalendarIsDrawn() {
        val nulls = """{"province":null,"updatedAt":null,"exchange":null,"weather":null,"air":null,"fuel":null,"gold":null,"alerts":null,"holidays":null}"""
        for (data in listOf(parse("{}"), parse(nulls))) {
            assertNull(data.exchange)
            assertNull(data.weather)
            assertTrue(data.alerts.isEmpty())
            assertTrue(data.holidays.isEmpty())
            assertEquals(listOf(TodayCard.CALENDAR), TodayRules.drawable(TodayCard.entries, data, now))
        }
        assertEquals(listOf(TodayCard.CALENDAR), TodayRules.drawable(TodayCard.entries, null, now))
    }

    @Test
    fun unknownFieldsAndNullInnerListsAreTolerated() {
        val data = parse(
            """{"later":1,"exchange":{"rates":null,"new":{}},"weather":{"hourly":null,"daily":null},
               "alerts":[{"id":"a","titleEn":"t","provinceCodes":null,"extra":[1]}]}"""
        )
        assertTrue(data.exchange!!.rates.isEmpty())
        assertTrue(data.weather!!.hourly.isEmpty())
        assertTrue(data.weather!!.daily.isEmpty())
        assertTrue(data.alerts.single().provinceCodes.isEmpty())
    }

    @Test
    fun cardsWhoseValuesAreAllNullAreHidden() {
        val data = parse("""{"exchange":{"rates":[{"currency":"USD","khr":null}]},"weather":{"current":{"tempC":null}},"air":{},"fuel":{},"gold":{"usdPerOunce":1}}""")
        assertEquals(listOf(TodayCard.CALENDAR), TodayRules.drawable(TodayCard.entries, data, now))
    }

    @Test
    fun expiredAndUntitledAlertsGoAndTheRestSortBySeriousness() {
        val alerts = listOf(
            AlertDto(id = "info", level = "info", titleEn = "i"),
            AlertDto(id = "old", level = "emergency", titleEn = "o", expiresAt = "2026-12-24T03:00:00Z"),
            AlertDto(id = "blank", level = "warning"),
            AlertDto(id = "emergency", level = "EMERGENCY", titleKm = "ក", expiresAt = "2026-12-24T04:00:00Z"),
            AlertDto(id = "odd", level = "purple", titleEn = "p"),
            AlertDto(id = "watch", level = "watch", titleEn = "w")
        )
        assertEquals(listOf("emergency", "watch", "info", "odd"), TodayRules.activeAlerts(alerts, now).map { it.id })
        assertEquals(AlertLevel.INFO, AlertLevel.of(null))
    }

    @Test
    fun passedHoursAndDaysAreDropped() {
        val hours = listOf("2026-12-24T01:00:00Z", "2026-12-24T02:00:00Z", "2026-12-24T02:30:00Z", "bad")
            .map { HourlyWeatherDto(time = it, tempC = 1.0) } +
            (3..20).map { HourlyWeatherDto(time = "2026-12-24T%02d:00:00Z".format(it), tempC = 1.0) }
        val next = TodayRules.nextHours(hours, now)
        assertEquals(12, next.size)
        assertEquals("2026-12-24T02:30:00Z", next.first().time)

        val days = (0..10).map { DailyWeatherDto(date = today.plusDays(it - 2).toString(), minC = 1.0, maxC = 2.0) }
        val kept = TodayRules.nextDays(days, today)
        assertEquals(7, kept.size)
        assertEquals("2026-12-24", kept.first().date)
    }

    @Test
    fun holidaysAreSortedWithoutPastOrNamelessOnes() {
        val holidays = listOf(
            HolidayDto("2027-03-08", "c"), HolidayDto("2026-12-01", "past"), HolidayDto("2026-12-24", nameKm = "ថ្ងៃនេះ"),
            HolidayDto("2027-01-01", "b"), HolidayDto("2027-01-02"), HolidayDto("soon", "x"), HolidayDto("2027-04-14", "d")
        )
        assertEquals(
            listOf("2026-12-24", "2027-01-01", "2027-03-08"),
            TodayRules.upcomingHolidays(holidays, today).map { it.first.toString() }
        )
    }

    @Test
    fun namesFallBackToTheOtherLanguage() {
        assertEquals("Holiday", HolidayDto(nameEn = "Holiday", nameKm = " ").name(true))
        assertEquals("បុណ្យ", HolidayDto(nameKm = "បុណ្យ").name(false))
        assertEquals("ក", AlertDto(titleEn = "A", titleKm = "ក").title(true))
        assertEquals("A", AlertDto(titleEn = "A", titleKm = "ក").title(false))
        assertEquals("", AlertDto().body(false))
    }

    @Test
    fun weatherSymbolsMapToLooks() {
        val expected = mapOf(
            "clearsky_day" to WeatherLook(WeatherKind.CLEAR, false),
            "clearsky_night" to WeatherLook(WeatherKind.CLEAR, true),
            "fair_polartwilight" to WeatherLook(WeatherKind.FAIR, false),
            "partlycloudy_night" to WeatherLook(WeatherKind.PARTLY_CLOUDY, true),
            "cloudy" to WeatherLook(WeatherKind.CLOUDY, false),
            "fog" to WeatherLook(WeatherKind.FOG, false),
            "lightrainshowers_day" to WeatherLook(WeatherKind.LIGHT_RAIN, false),
            "rain" to WeatherLook(WeatherKind.RAIN, false),
            "heavyrain" to WeatherLook(WeatherKind.HEAVY_RAIN, false),
            "rainshowersandthunder_day" to WeatherLook(WeatherKind.THUNDER, false),
            "lightsleet" to WeatherLook(WeatherKind.SNOW, false)
        )
        expected.forEach { (symbol, look) -> assertEquals(symbol, look, weatherLook(symbol)) }
        assertNull(weatherLook(null))
        assertNull(weatherLook("  "))
        assertNull(weatherLook("meteors_day"))
    }

    @Test
    fun airLevelAndMarkerPosition() {
        assertEquals(AirLevel.SENSITIVE, AirLevel.of(" Unhealthy_Sensitive "))
        assertNull(AirLevel.of("purple"))
        assertNull(AirLevel.of(null))
        assertNull(airPosition(null, null))
        assertEquals(0.25f, airPosition(null, AirLevel.MODERATE)!!, 0.0001f)
        assertEquals(0f, airPosition(0, null)!!, 0f)
        assertEquals(1f / 6f, airPosition(51, null)!!, 0.0001f)
        assertEquals(1f, airPosition(900, null)!!, 0f)
        assertFalse(airPosition(-5, null)!! < 0f)
    }

    @Test
    fun numbersAreFormattedForReading() {
        assertEquals("4,012", TodayNumbers.amount(4012.0))
        assertEquals("121.46", TodayNumbers.amount(121.456))
        assertEquals("0.152", TodayNumbers.amount(0.1523))
        assertEquals("4", TodayNumbers.amount(4.0))
        assertEquals("$3,195.00", TodayNumbers.usd(3195.0))
        assertEquals("30°", TodayNumbers.degrees(29.5))
    }
}
