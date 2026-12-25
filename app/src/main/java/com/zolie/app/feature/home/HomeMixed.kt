package com.zolie.app.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.feature.today.LocalOpenToday
import com.zolie.app.feature.today.TodayDto
import com.zolie.app.feature.today.TodayViewModel
import com.zolie.app.feature.people.isKhmerLocale
import java.text.NumberFormat
import kotlin.math.roundToInt

/** The rows Option C puts between posts. */
enum class MixedModule { CLIPS, TODAY, PEOPLE, WEEKEND }

object MixedRules {
    const val FIRST_AFTER = 0
    const val EVERY = 3

    /**
     * Each available row appears once, in this order, after the first post and then every few posts.
     * Rows without data are left out, so two rows of the same kind never meet.
     */
    fun placement(postCount: Int, available: List<MixedModule>): Map<Int, MixedModule> {
        if (postCount <= 0) return emptyMap()
        val ordered = MixedModule.entries.filter { it in available }
        val result = linkedMapOf<Int, MixedModule>()
        ordered.forEachIndexed { i, module ->
            val at = FIRST_AFTER + i * EVERY
            if (at <= postCount - 1) result[at] = module
        }
        return result
    }

    /** The three numbers on the strip, each only when the server sent it. */
    fun todayTiles(data: TodayDto?, khmer: Boolean): List<TodayTile> {
        if (data == null) return emptyList()
        return buildList {
            val temp = data.weather?.current?.tempC
            if (temp != null) add(TodayTile.Weather(data.province?.name(khmer).orEmpty(), temp.roundToInt()))
            data.exchange?.rates?.firstOrNull { it.currency.equals("USD", ignoreCase = true) && it.khr != null }?.khr?.let { add(TodayTile.Exchange(it)) }
            data.gold?.usdPerChi?.let { add(TodayTile.Gold(it)) }
        }
    }
}

/** The strip's tiles, or none when Today is off, only sample data, or not loaded. */
fun todayStripTiles(vm: TodayViewModel, khmer: Boolean): List<TodayTile> {
    val settings = vm.settings ?: return emptyList()
    if (!settings.enabled || vm.isSample) return emptyList()
    return MixedRules.todayTiles(vm.data?.data, khmer)
}

sealed interface TodayTile {
    data class Weather(val place: String, val celsius: Int) : TodayTile
    data class Exchange(val khrPerUsd: Double) : TodayTile
    data class Gold(val usdPerChi: Double) : TodayTile
}

/** A small Cambodia Today strip: weather, the dollar rate and gold, from the same data as the panel. Hidden without real data. */
@Composable
fun TodayMiniStrip(vm: TodayViewModel, modifier: Modifier = Modifier) {
    val khmer = isKhmerLocale()
    val tiles = todayStripTiles(vm, khmer)
    if (tiles.isEmpty()) return
    val colors = ZolieTheme.colors
    val open = LocalOpenToday.current
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.home_mixed_today),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = colors.textPrimary,
                modifier = Modifier.weight(1f).semantics { heading() }
            )
            if (open != null) {
                Text(
                    stringResource(R.string.home_mixed_open),
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.brandPrimary,
                    modifier = Modifier.clip(CircleShape).clickable(role = Role.Button) { open() }.padding(horizontal = 10.dp, vertical = 12.dp)
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val number = NumberFormat.getNumberInstance(LocalConfiguration.current.locales[0])
            tiles.forEach { tile ->
                val (label, value, tint) = when (tile) {
                    is TodayTile.Weather -> Triple(tile.place.ifBlank { stringResource(R.string.home_mixed_weather) }, "${tile.celsius}°", colors.sunContainer)
                    is TodayTile.Exchange -> Triple(stringResource(R.string.home_mixed_usd_khr), number.format(tile.khrPerUsd.roundToInt()), colors.infoContainer)
                    is TodayTile.Gold -> Triple(stringResource(R.string.home_mixed_gold), "$" + number.format(tile.usdPerChi.roundToInt()), colors.brandAccentContainer)
                }
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(tint)
                        .then(if (open != null) Modifier.clickable(role = Role.Button) { open() } else Modifier)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(label, style = MaterialTheme.typography.labelSmall, color = colors.textSecondary, maxLines = 1)
                    Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = colors.textPrimary, maxLines = 1)
                }
            }
        }
    }
}
