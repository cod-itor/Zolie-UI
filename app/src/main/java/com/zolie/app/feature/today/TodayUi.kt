package com.zolie.app.feature.today

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CurrencyExchange
import androidx.compose.material.icons.outlined.LocalGasStation
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.WbCloudy
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.zolie.app.R
import com.zolie.app.core.designsystem.icons.ZolieIcons
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.feature.people.PeopleSheet

@get:StringRes
internal val TodayCard.titleRes: Int
    get() = when (this) {
        TodayCard.ALERTS -> R.string.today_card_alerts
        TodayCard.WEATHER -> R.string.today_card_weather
        TodayCard.AIR -> R.string.today_card_air
        TodayCard.EXCHANGE -> R.string.today_card_exchange
        TodayCard.FUEL -> R.string.today_card_fuel
        TodayCard.GOLD -> R.string.today_card_gold
        TodayCard.CALENDAR -> R.string.today_card_calendar
    }

internal val TodayCard.icon: ImageVector
    get() = when (this) {
        TodayCard.ALERTS -> Icons.Outlined.NotificationsActive
        TodayCard.WEATHER -> Icons.Outlined.WbCloudy
        TodayCard.AIR -> Icons.Outlined.Air
        TodayCard.EXCHANGE -> Icons.Outlined.CurrencyExchange
        TodayCard.FUEL -> Icons.Outlined.LocalGasStation
        TodayCard.GOLD -> Icons.Outlined.Savings
        TodayCard.CALENDAR -> ZolieIcons.CalendarMonth
    }

/** Each card's own colour, readable on its tinted icon tile in both themes. */
@Composable
internal fun TodayCard.accent(): Color {
    val dark = ZolieTheme.colors.isDark
    return when (this) {
        TodayCard.ALERTS -> if (dark) Color(0xFFFFB454) else Color(0xFFB45309)
        TodayCard.WEATHER -> if (dark) Color(0xFF7CB8FF) else Color(0xFF1D5FD1)
        TodayCard.AIR -> if (dark) Color(0xFF5FD6C5) else Color(0xFF0F766E)
        TodayCard.EXCHANGE -> if (dark) Color(0xFF6EE7A0) else Color(0xFF15803D)
        TodayCard.FUEL -> if (dark) Color(0xFFFF9BAE) else Color(0xFFC81E4F)
        TodayCard.GOLD -> if (dark) Color(0xFFFFD166) else Color(0xFF946200)
        TodayCard.CALENDAR -> ZolieTheme.colors.brandPrimary
    }
}

/** "Thursday, 24 December 2026" or "ថ្ងៃព្រហស្បតិ៍ ទី២៤ ខែធ្នូ ឆ្នាំ២០២៦", whatever the app's language is. */
internal fun longDate(date: CivilDate, khmer: Boolean): String = if (khmer) {
    "ថ្ងៃ${KHMER_DAYS[date.weekday]} ទី${khmerDigits(date.day)} ខែ${KHMER_MONTHS[date.month - 1]} ឆ្នាំ${khmerDigits(date.year)}"
} else {
    "${ENGLISH_DAYS[date.weekday]}, ${date.day} ${ENGLISH_MONTHS[date.month - 1]} ${date.year}"
}

/** "24 December" or "២៤ ធ្នូ" */
internal fun shortDate(date: CivilDate, khmer: Boolean): String =
    if (khmer) "${khmerDigits(date.day)} ${KHMER_MONTHS[date.month - 1]}" else "${date.day} ${ENGLISH_MONTHS[date.month - 1]}"

internal fun dayName(date: CivilDate, khmer: Boolean): String =
    if (khmer) KHMER_DAYS[date.weekday] else ENGLISH_DAYS[date.weekday].take(3)

private val ENGLISH_DAYS = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
private val ENGLISH_MONTHS = listOf(
    "January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December"
)
private val KHMER_DAYS = listOf("អាទិត្យ", "ចន្ទ", "អង្គារ", "ពុធ", "ព្រហស្បតិ៍", "សុក្រ", "សៅរ៍")
private val KHMER_MONTHS = listOf("មករា", "កុម្ភៈ", "មីនា", "មេសា", "ឧសភា", "មិថុនា", "កក្កដា", "សីហា", "កញ្ញា", "តុលា", "វិច្ឆិកា", "ធ្នូ")

@Composable
internal fun updatedAgo(epochMs: Long, nowMs: Long): String {
    val minutes = ((nowMs - epochMs) / 60_000L).coerceAtLeast(0L).toInt()
    return when {
        minutes < 1 -> stringResource(R.string.today_updated_now)
        minutes < 60 -> stringResource(R.string.today_updated_minutes, minutes)
        minutes < 48 * 60 -> stringResource(R.string.today_updated_hours, minutes / 60)
        else -> stringResource(R.string.today_updated_days, minutes / (24 * 60))
    }
}

@Composable
internal fun daysAway(days: Int): String = when (days) {
    0 -> stringResource(R.string.today_day_today)
    1 -> stringResource(R.string.today_day_tomorrow)
    else -> stringResource(R.string.today_day_in, days)
}

@StringRes
internal fun LocateIssue.messageRes(): Int = when (this) {
    LocateIssue.DENIED -> R.string.today_location_denied
    LocateIssue.TURNED_OFF -> R.string.today_location_off
    LocateIssue.NOT_FOUND -> R.string.today_location_not_found
    LocateIssue.OUTSIDE -> R.string.today_location_outside
}

/** Asks for the approximate location when needed, then finds the province. Only ever called from a tap. */
@Composable
internal fun rememberUseLocation(vm: TodayViewModel, onDone: (found: Boolean) -> Unit = {}): () -> Unit {
    val context = LocalContext.current
    val currentOnDone by rememberUpdatedState(onDone)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            vm.useLocation { currentOnDone(it) }
        } else {
            vm.onLocationDenied()
            currentOnDone(false)
        }
    }
    return {
        if (context.hasCoarseLocation()) vm.useLocation { currentOnDone(it) }
        else launcher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
    }
}

@Composable
internal fun ProvincePickerSheet(vm: TodayViewModel, khmer: Boolean, onDismiss: () -> Unit) {
    val useLocation = rememberUseLocation(vm) { found -> if (found) onDismiss() }
    PeopleSheet(onDismiss = onDismiss, title = stringResource(R.string.today_province_title)) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 64.dp)
                    .clickable(enabled = !vm.isLocating, role = Role.Button, onClick = useLocation)
                    .padding(horizontal = ZolieSpacing.xl, vertical = ZolieSpacing.sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconTile(Icons.Outlined.MyLocation, ZolieTheme.colors.brandPrimary)
                Spacer(Modifier.width(ZolieSpacing.md))
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.today_use_location),
                        style = MaterialTheme.typography.titleSmall,
                        color = ZolieTheme.colors.textPrimary
                    )
                    Text(
                        stringResource(if (vm.isLocating) R.string.today_locating else R.string.today_use_location_sub),
                        style = MaterialTheme.typography.bodySmall,
                        color = ZolieTheme.colors.textSecondary
                    )
                }
                if (vm.isLocating) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            }
            LocateIssueText(vm, Modifier.padding(horizontal = ZolieSpacing.xl))
            ProvinceList(vm, khmer, Modifier.heightIn(max = 420.dp)) { code ->
                vm.pickProvince(code)
                onDismiss()
            }
        }
    }
}

@Composable
internal fun LocateIssueText(vm: TodayViewModel, modifier: Modifier = Modifier) {
    val issue = vm.locateIssue ?: return
    Text(
        text = stringResource(issue.messageRes()),
        style = MaterialTheme.typography.bodySmall,
        color = ZolieTheme.colors.statusError,
        modifier = modifier.padding(vertical = ZolieSpacing.sm).semantics { liveRegion = LiveRegionMode.Polite }
    )
}

@Composable
internal fun ProvinceList(vm: TodayViewModel, khmer: Boolean, modifier: Modifier = Modifier, onPick: (String) -> Unit) {
    val colors = ZolieTheme.colors
    val selected = vm.settings?.provinceCode ?: vm.data?.data?.province?.code
    LazyColumn(modifier.fillMaxWidth()) {
        items(vm.provinces, key = { it.code }) { province ->
            val active = province.code == selected
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .selectable(selected = active, role = Role.RadioButton) { onPick(province.code) }
                    .padding(horizontal = ZolieSpacing.xl),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = province.name(khmer),
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal),
                    color = if (active) colors.brandPrimary else colors.textPrimary,
                    modifier = Modifier.weight(1f)
                )
                if (active) Icon(ZolieIcons.Check, contentDescription = null, tint = colors.brandPrimary, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
internal fun IconTile(icon: ImageVector, tint: Color, modifier: Modifier = Modifier) {
    Box(
        modifier.size(36.dp).clip(RoundedCornerShape(ZolieRadius.md)).background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
    }
}

