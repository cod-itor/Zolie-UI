package com.zolie.app.feature.today

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import kotlin.math.roundToInt

@Composable
internal fun TodayCardView(
    card: TodayCard,
    data: TodayDto,
    khmer: Boolean,
    now: Long,
    openLink: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    when (card) {
        TodayCard.ALERTS -> AlertCards(TodayRules.activeAlerts(data.alerts, now), khmer, now, openLink, modifier)
        TodayCard.WEATHER -> data.weather?.let { WeatherCard(it, khmer, now, modifier) }
        TodayCard.AIR -> data.air?.let { AirCard(it, now, modifier) }
        TodayCard.EXCHANGE -> data.exchange?.let { ExchangeCard(it, khmer, openLink, modifier) }
        TodayCard.FUEL -> data.fuel?.let { FuelCard(it, khmer, openLink, modifier) }
        TodayCard.GOLD -> data.gold?.let { GoldCard(it, now, modifier) }
        TodayCard.CALENDAR -> CalendarCard(data.holidays, khmer, CambodiaTime.date(now), modifier)
    }
}

@Composable
private fun CardFrame(
    card: TodayCard,
    modifier: Modifier = Modifier,
    footer: String? = null,
    link: String? = null,
    openLink: (String) -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = ZolieTheme.colors
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ZolieRadius.xl))
            .background(colors.surfaceDefault)
            .padding(top = ZolieSpacing.lg, bottom = if (footer == null) ZolieSpacing.lg else ZolieSpacing.sm)
    ) {
        Row(Modifier.padding(horizontal = ZolieSpacing.lg), verticalAlignment = Alignment.CenterVertically) {
            IconTile(card.icon, card.accent())
            Spacer(Modifier.width(ZolieSpacing.md))
            Text(
                stringResource(card.titleRes),
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
                modifier = Modifier.semantics { heading() }
            )
        }
        Spacer(Modifier.height(ZolieSpacing.md))
        Column(Modifier.padding(horizontal = ZolieSpacing.lg), content = content)
        if (footer != null) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .then(if (link.isNullOrBlank()) Modifier else Modifier.clickable(role = Role.Button) { openLink(link) })
                    .heightIn(min = if (link.isNullOrBlank()) 32.dp else 48.dp)
                    .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.xs),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(footer, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, modifier = Modifier.weight(1f))
                if (!link.isNullOrBlank()) {
                    Icon(
                        Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = stringResource(R.string.today_open_source),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun sourceLine(source: String?, updated: String?): String? =
    listOfNotNull(source?.takeIf { it.isNotBlank() }, updated).joinToString(" · ").ifEmpty { null }

@Composable
private fun fetched(raw: String?, now: Long): String? = CambodiaTime.parseInstant(raw)?.let { updatedAgo(it, now) }

// Alerts

@Composable
private fun AlertCards(alerts: List<AlertDto>, khmer: Boolean, now: Long, openLink: (String) -> Unit, modifier: Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
        alerts.forEach { alert -> AlertCard(alert, khmer, now, openLink) }
    }
}

@Composable
private fun AlertCard(alert: AlertDto, khmer: Boolean, now: Long, openLink: (String) -> Unit) {
    val dark = ZolieTheme.colors.isDark
    val level = AlertLevel.of(alert.level)
    val (container, accent) = when (level) {
        AlertLevel.INFO -> if (dark) Color(0xFF14294A) to Color(0xFF8FC2FF) else Color(0xFFE3EFFF) to Color(0xFF1D4FA8)
        AlertLevel.WATCH -> if (dark) Color(0xFF3A2D12) to Color(0xFFFFD166) else Color(0xFFFFF1CC) to Color(0xFF7A4B00)
        AlertLevel.WARNING -> if (dark) Color(0xFF45230C) to Color(0xFFFFB27A) else Color(0xFFFFE3CF) to Color(0xFF9A3412)
        AlertLevel.EMERGENCY -> Color(0xFFB91C1C) to Color.White
    }
    val body = if (level == AlertLevel.EMERGENCY) Color.White else ZolieTheme.colors.textPrimary
    val link = alert.sourceUrl?.takeIf { it.isNotBlank() }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ZolieRadius.xl))
            .background(container)
            .then(
                if (link == null) Modifier
                else Modifier.clickable(role = Role.Button, onClickLabel = stringResource(R.string.today_open_source)) { openLink(link) }
            )
            .semantics(mergeDescendants = true) {}
            .padding(ZolieSpacing.lg)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.WarningAmber, null, tint = accent, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(ZolieSpacing.sm))
            Text(
                stringResource(
                    when (level) {
                        AlertLevel.INFO -> R.string.today_alert_info
                        AlertLevel.WATCH -> R.string.today_alert_watch
                        AlertLevel.WARNING -> R.string.today_alert_warning
                        AlertLevel.EMERGENCY -> R.string.today_alert_emergency
                    }
                ),
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = accent
            )
        }
        Spacer(Modifier.height(ZolieSpacing.xs))
        Text(alert.title(khmer), style = MaterialTheme.typography.titleMedium, color = body)
        alert.body(khmer).takeIf { it.isNotBlank() }?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = body)
        }
        sourceLine(alert.sourceName, CambodiaTime.parseInstant(alert.startsAt)?.takeIf { it <= now }?.let { alertTime(it, khmer) })?.let {
            Spacer(Modifier.height(ZolieSpacing.sm))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(it, style = MaterialTheme.typography.bodySmall, color = accent, modifier = Modifier.weight(1f))
                if (link != null) Icon(Icons.AutoMirrored.Outlined.OpenInNew, null, tint = accent, modifier = Modifier.size(16.dp))
            }
        }
    }
}

private fun alertTime(epochMs: Long, khmer: Boolean): String =
    "${shortDate(CambodiaTime.date(epochMs), khmer)}, ${CambodiaTime.hour(epochMs)}:${CambodiaTime.minute(epochMs).toString().padStart(2, '0')}"

// Weather

@Composable
private fun WeatherCard(weather: WeatherDto, khmer: Boolean, now: Long, modifier: Modifier) {
    val today = CambodiaTime.date(now)
    val hours = remember(weather, now) { TodayRules.nextHours(weather.hourly, now) }
    val days = remember(weather, today) { TodayRules.nextDays(weather.daily, today) }
    val current = weather.current?.takeIf { it.tempC != null }
    val look = weatherLook(current?.symbol)
    val soft = Color.White.copy(alpha = 0.86f)
    val sky = when {
        look?.night == true -> listOf(Color(0xFF2A2568), Color(0xFF151333))
        look == null || look.kind == WeatherKind.CLEAR || look.kind == WeatherKind.FAIR || look.kind == WeatherKind.PARTLY_CLOUDY ->
            listOf(Color(0xFF2B6BD6), Color(0xFF3B3FA6))
        look.kind == WeatherKind.THUNDER || look.kind == WeatherKind.HEAVY_RAIN -> listOf(Color(0xFF3E4A6B), Color(0xFF242C47))
        else -> listOf(Color(0xFF4A6694), Color(0xFF34456F))
    }
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ZolieRadius.xl))
            .background(Brush.verticalGradient(sky))
            .padding(vertical = ZolieSpacing.lg)
    ) {
        Column(Modifier.padding(horizontal = ZolieSpacing.lg)) {
            Text(
                stringResource(R.string.today_card_weather),
                style = MaterialTheme.typography.titleSmall,
                color = Color.White,
                modifier = Modifier.semantics { heading() }
            )
            if (current != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                        Text(
                            TodayNumbers.degrees(current.tempC ?: 0.0),
                            style = MaterialTheme.typography.displayLarge,
                            color = Color.White
                        )
                        look?.let { Text(weatherName(it.kind), style = MaterialTheme.typography.titleMedium, color = Color.White) }
                    }
                    look?.let { WeatherIcon(it, 92.dp) }
                }
                Spacer(Modifier.height(ZolieSpacing.sm))
                Row(horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
                    current.humidity?.let { WeatherFact(stringResource(R.string.today_humidity), "${it.roundToInt()}%", Modifier.weight(1f)) }
                    current.windKph?.let {
                        WeatherFact(stringResource(R.string.today_wind), stringResource(R.string.today_kph, it.roundToInt()), Modifier.weight(1f))
                    }
                    current.rainMm?.let {
                        WeatherFact(stringResource(R.string.today_rain), stringResource(R.string.today_mm, TodayNumbers.amount(it)), Modifier.weight(1f))
                    }
                }
            }
        }
        if (hours.isNotEmpty()) {
            Spacer(Modifier.height(ZolieSpacing.lg))
            LazyRow(
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = ZolieSpacing.lg),
                horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.lg)
            ) {
                items(hours) { hour ->
                    Column(
                        Modifier.width(44.dp).semantics(mergeDescendants = true) {},
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            CambodiaTime.parseInstant(hour.time)?.let { "${CambodiaTime.hour(it)}:00" }.orEmpty(),
                            style = MaterialTheme.typography.labelSmall,
                            color = soft,
                            maxLines = 1
                        )
                        Spacer(Modifier.height(ZolieSpacing.xs))
                        weatherLook(hour.symbol)?.let { WeatherIcon(it, 32.dp) } ?: Spacer(Modifier.size(32.dp))
                        Text(TodayNumbers.degrees(hour.tempC ?: 0.0), style = MaterialTheme.typography.labelLarge, color = Color.White)
                        Text(rainChance(hour.rainChance), style = MaterialTheme.typography.labelSmall, color = RAIN_ON_SKY)
                    }
                }
            }
        }
        if (days.isNotEmpty()) {
            HorizontalDivider(
                color = Color.White.copy(alpha = 0.18f),
                modifier = Modifier.padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.md)
            )
            val low = days.minOf { it.minC ?: 0.0 }
            val high = days.maxOf { it.maxC ?: 0.0 }
            days.forEach { day -> DayRow(day, today, khmer, low, high) }
        }
        val credit = weather.attribution?.takeIf { it.isNotBlank() } ?: stringResource(R.string.today_weather_credit)
        Text(
            text = sourceLine(credit, fetched(weather.fetchedAt, now)).orEmpty(),
            style = MaterialTheme.typography.bodySmall,
            color = soft,
            modifier = Modifier.padding(horizontal = ZolieSpacing.lg).padding(top = ZolieSpacing.md)
        )
    }
}

private val RAIN_ON_SKY = Color(0xFFBFE0FF)

/** Small chances only add noise. */
private fun rainChance(chance: Double?): String = chance?.roundToInt()?.takeIf { it >= 5 }?.let { "$it%" }.orEmpty()

@Composable
private fun WeatherFact(label: String, value: String, modifier: Modifier) {
    Column(
        modifier
            .clip(RoundedCornerShape(ZolieRadius.md))
            .background(Color.White.copy(alpha = 0.12f))
            .padding(horizontal = ZolieSpacing.sm, vertical = ZolieSpacing.sm)
            .semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1)
    }
}

@Composable
private fun DayRow(day: DailyWeatherDto, today: CivilDate, khmer: Boolean, low: Double, high: Double) {
    val date = CivilDate.parse(day.date) ?: return
    val min = day.minC ?: return
    val max = day.maxC ?: return
    val look = weatherLook(day.symbol)
    val name = if (date == today) stringResource(R.string.today_day_today) else dayName(date, khmer)
    val condition = look?.let { weatherName(it.kind) }.orEmpty()
    val rain = rainChance(day.rainChance)
    val spoken = stringResource(R.string.today_day_spoken, name, condition, min.roundToInt(), max.roundToInt())
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .padding(horizontal = ZolieSpacing.lg)
            .clearAndSetSemantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            name,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(76.dp)
        )
        if (look != null) WeatherIcon(look, 28.dp) else Spacer(Modifier.width(28.dp))
        Text(rain, style = MaterialTheme.typography.labelSmall, color = RAIN_ON_SKY, textAlign = TextAlign.End, modifier = Modifier.width(38.dp))
        Text(TodayNumbers.degrees(min), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.86f), textAlign = TextAlign.End, modifier = Modifier.width(38.dp))
        Canvas(Modifier.weight(1f).height(6.dp).padding(horizontal = ZolieSpacing.sm)) {
            val span = (high - low).coerceAtLeast(1.0)
            val from = ((min - low) / span).toFloat() * size.width
            val to = ((max - low) / span).toFloat() * size.width
            val corner = CornerRadius(size.height / 2)
            drawRoundRect(Color.White.copy(alpha = 0.18f), cornerRadius = corner)
            drawRoundRect(
                Brush.horizontalGradient(listOf(Color(0xFF8FD3FF), Color(0xFFFFC76B)), 0f, size.width),
                topLeft = Offset(from, 0f),
                size = Size((to - from).coerceAtLeast(size.height), size.height),
                cornerRadius = corner
            )
        }
        Text(TodayNumbers.degrees(max), style = MaterialTheme.typography.labelMedium, color = Color.White, modifier = Modifier.width(32.dp))
    }
}

@Composable
private fun weatherName(kind: WeatherKind): String = stringResource(
    when (kind) {
        WeatherKind.CLEAR -> R.string.today_weather_clear
        WeatherKind.FAIR -> R.string.today_weather_fair
        WeatherKind.PARTLY_CLOUDY -> R.string.today_weather_partly_cloudy
        WeatherKind.CLOUDY -> R.string.today_weather_cloudy
        WeatherKind.FOG -> R.string.today_weather_fog
        WeatherKind.LIGHT_RAIN -> R.string.today_weather_light_rain
        WeatherKind.RAIN -> R.string.today_weather_rain
        WeatherKind.HEAVY_RAIN -> R.string.today_weather_heavy_rain
        WeatherKind.THUNDER -> R.string.today_weather_thunder
        WeatherKind.SNOW -> R.string.today_weather_snow
    }
)

// Air quality

private val AIR_COLORS = listOf(
    Color(0xFF34B36A), Color(0xFFF2C230), Color(0xFFF08A32), Color(0xFFE24848), Color(0xFF9350B8), Color(0xFF7E2440)
)

@Composable
private fun AirCard(air: AirDto, now: Long, modifier: Modifier) {
    val colors = ZolieTheme.colors
    val level = AirLevel.of(air.level)
    val color = level?.let { AIR_COLORS[it.ordinal] }
    CardFrame(TodayCard.AIR, modifier, footer = sourceLine(air.source, fetched(air.fetchedAt, now))) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                level?.let { Text(stringResource(airName(it)), style = MaterialTheme.typography.titleLarge, color = colors.textPrimary) }
                air.pm25?.let {
                    Text(
                        stringResource(R.string.today_pm25, TodayNumbers.amount(it)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textSecondary
                    )
                }
            }
            air.usAqi?.let { aqi ->
                Row(
                    Modifier
                        .clip(RoundedCornerShape(ZolieRadius.md))
                        .background((color ?: colors.textTertiary).copy(alpha = 0.2f))
                        .padding(horizontal = ZolieSpacing.md, vertical = ZolieSpacing.sm)
                        .semantics(mergeDescendants = true) {},
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    color?.let { Box(Modifier.size(10.dp).clip(CircleShape).background(it)); Spacer(Modifier.width(ZolieSpacing.sm)) }
                    Text(stringResource(R.string.today_aqi, aqi), style = MaterialTheme.typography.labelLarge, color = colors.textPrimary)
                }
            }
        }
        airPosition(air.usAqi, level)?.let { position ->
            Spacer(Modifier.height(ZolieSpacing.md))
            val ring = colors.textPrimary
            val hole = colors.surfaceDefault
            Canvas(Modifier.fillMaxWidth().height(16.dp)) {
                val gap = 3.dp.toPx()
                val bar = 8.dp.toPx()
                val top = (size.height - bar) / 2
                val step = (size.width - gap * (AIR_COLORS.size - 1)) / AIR_COLORS.size
                AIR_COLORS.forEachIndexed { index, segment ->
                    drawRoundRect(segment, Offset(index * (step + gap), top), Size(step, bar), CornerRadius(bar / 2))
                }
                val radius = size.height / 2
                val x = (position * size.width).coerceIn(radius, size.width - radius)
                drawCircle(ring, radius, Offset(x, radius))
                drawCircle(hole, radius - 3.dp.toPx(), Offset(x, radius))
            }
        }
        level?.let {
            Spacer(Modifier.height(ZolieSpacing.md))
            Text(stringResource(airAdvice(it)), style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary)
        }
    }
}

private fun airName(level: AirLevel): Int = when (level) {
    AirLevel.GOOD -> R.string.today_air_good
    AirLevel.MODERATE -> R.string.today_air_moderate
    AirLevel.SENSITIVE -> R.string.today_air_sensitive
    AirLevel.UNHEALTHY -> R.string.today_air_unhealthy
    AirLevel.VERY_UNHEALTHY -> R.string.today_air_very_unhealthy
    AirLevel.HAZARDOUS -> R.string.today_air_hazardous
}

private fun airAdvice(level: AirLevel): Int = when (level) {
    AirLevel.GOOD -> R.string.today_air_good_tip
    AirLevel.MODERATE -> R.string.today_air_moderate_tip
    AirLevel.SENSITIVE -> R.string.today_air_sensitive_tip
    AirLevel.UNHEALTHY -> R.string.today_air_unhealthy_tip
    AirLevel.VERY_UNHEALTHY -> R.string.today_air_very_unhealthy_tip
    AirLevel.HAZARDOUS -> R.string.today_air_hazardous_tip
}

// Money

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExchangeCard(exchange: ExchangeDto, khmer: Boolean, openLink: (String) -> Unit, modifier: Modifier) {
    val colors = ZolieTheme.colors
    val rates = exchange.rates.filter { it.khr != null && it.currency.isNotBlank() }
    val usd = rates.firstOrNull { it.currency.equals("USD", ignoreCase = true) }
    val date = CivilDate.parse(exchange.date)?.let { shortDate(it, khmer) }
    CardFrame(
        TodayCard.EXCHANGE,
        modifier,
        footer = sourceLine(exchange.source ?: stringResource(R.string.today_rate_source), date),
        link = exchange.sourceUrl,
        openLink = openLink
    ) {
        usd?.khr?.let { khr ->
            Text(stringResource(R.string.today_one_unit, "USD"), style = MaterialTheme.typography.bodyMedium, color = colors.textSecondary)
            Text(riel(khr), style = MaterialTheme.typography.displayMedium, color = colors.textPrimary)
            date?.let { Text(stringResource(R.string.today_rate_of, it), style = MaterialTheme.typography.labelLarge, color = colors.textSecondary) }
        }
        val others = rates - setOfNotNull(usd)
        if (others.isNotEmpty()) {
            Spacer(Modifier.height(ZolieSpacing.md))
            FlowRow(
                maxItemsInEachRow = 3,
                horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)
            ) {
                others.forEach { rate -> RateTile(rate, Modifier.weight(1f)) }
                // Keeps the last row's tiles as wide as the others.
                repeat((3 - others.size % 3) % 3) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun RateTile(rate: RateDto, modifier: Modifier) {
    val colors = ZolieTheme.colors
    Column(
        modifier
            .clip(RoundedCornerShape(ZolieRadius.md))
            .background(colors.surfaceContainer)
            .padding(horizontal = ZolieSpacing.md, vertical = ZolieSpacing.sm)
            .semantics(mergeDescendants = true) {}
    ) {
        Text("1 ${rate.currency.uppercase()}", style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
        Text(riel(rate.khr ?: 0.0), style = MaterialTheme.typography.titleSmall, color = colors.textPrimary, maxLines = 1)
        if (rate.derived) {
            Text(stringResource(R.string.today_calculated), style = MaterialTheme.typography.labelSmall, color = colors.textSecondary, maxLines = 1)
        }
    }
}

@Composable
private fun FuelCard(fuel: FuelDto, khmer: Boolean, openLink: (String) -> Unit, modifier: Modifier) {
    val from = CivilDate.parse(fuel.effectiveFrom)?.let { stringResource(R.string.today_effective_from, shortDate(it, khmer)) }
    CardFrame(TodayCard.FUEL, modifier, footer = sourceLine(fuel.source, from), link = fuel.sourceUrl, openLink = openLink) {
        TwoValues(
            fuel.petrolKhr?.let { stringResource(R.string.today_petrol) to riel(it) },
            fuel.dieselKhr?.let { stringResource(R.string.today_diesel) to riel(it) },
            note = stringResource(R.string.today_per_litre)
        )
    }
}

@Composable
private fun GoldCard(gold: GoldDto, now: Long, modifier: Modifier) {
    val colors = ZolieTheme.colors
    CardFrame(
        TodayCard.GOLD,
        modifier,
        footer = sourceLine(stringResource(R.string.today_gold_note), fetched(gold.fetchedAt, now))
    ) {
        TwoValues(
            gold.usdPerChi?.let { stringResource(R.string.today_per_chi) to TodayNumbers.usd(it) },
            gold.usdPerDamlung?.let { stringResource(R.string.today_per_damlung) to TodayNumbers.usd(it) },
            note = null
        )
        gold.khrPerChi?.let {
            Spacer(Modifier.height(ZolieSpacing.sm))
            Text(
                stringResource(R.string.today_chi_in_riel, riel(it)),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary
            )
        }
    }
}

@Composable
private fun TwoValues(first: Pair<String, String>?, second: Pair<String, String>?, note: String?) {
    val colors = ZolieTheme.colors
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(ZolieSpacing.sm)) {
        listOfNotNull(first, second).forEach { (label, value) ->
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(ZolieRadius.md))
                    .background(colors.surfaceContainer)
                    .padding(ZolieSpacing.md)
                    .semantics(mergeDescendants = true) {}
            ) {
                Text(label, style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                Text(value, style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                note?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = colors.textSecondary) }
            }
        }
    }
}

private fun riel(value: Double): String = "${TodayNumbers.amount(value)} ៛"

// Khmer calendar

@Composable
private fun CalendarCard(holidays: List<HolidayDto>, khmer: Boolean, today: CivilDate, modifier: Modifier) {
    val colors = ZolieTheme.colors
    val lunar = remember(today) { KhmerLunarCalendar.of(today) }
    val sila = remember(today) { KhmerLunarCalendar.nextSila(today) }
    val upcoming = remember(holidays, today) { TodayRules.upcomingHolidays(holidays, today) }
    CardFrame(TodayCard.CALENDAR, modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MoonPhase(lunar.dayIndex, 60.dp)
            Spacer(Modifier.width(ZolieSpacing.lg))
            Column(Modifier.weight(1f)) {
                Text("${lunar.dayName} ខែ${lunar.monthName}", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary)
                Text(
                    "ឆ្នាំ${lunar.animalName} ${lunar.eraName} ព.ស. ${khmerDigits(lunar.buddhistYear)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
                if (!khmer) {
                    Text(
                        stringResource(if (lunar.waxing) R.string.today_waxing else R.string.today_waning, lunar.day, lunar.buddhistYear),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary
                    )
                }
            }
        }
        Spacer(Modifier.height(ZolieSpacing.md))
        DateRow(
            title = stringResource(R.string.today_sila),
            subtitle = longDate(sila, khmer),
            away = daysAway(today.daysUntil(sila)),
            highlight = sila == today
        )
        upcoming.forEach { (date, holiday) ->
            HorizontalDivider(color = colors.borderSubtle)
            DateRow(title = holiday.name(khmer), subtitle = longDate(date, khmer), away = daysAway(today.daysUntil(date)), highlight = date == today)
        }
    }
}

@Composable
private fun DateRow(title: String, subtitle: String, away: String, highlight: Boolean) {
    val colors = ZolieTheme.colors
    Row(
        Modifier.fillMaxWidth().padding(vertical = ZolieSpacing.sm).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = colors.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
        }
        Spacer(Modifier.width(ZolieSpacing.sm))
        Text(
            away,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            color = if (highlight) colors.brandOnPrimary else colors.brandOnPrimaryContainer,
            modifier = Modifier
                .clip(CircleShape)
                .background(if (highlight) colors.brandPrimary else colors.brandPrimaryContainer)
                .padding(horizontal = ZolieSpacing.md, vertical = ZolieSpacing.xs)
        )
    }
}
