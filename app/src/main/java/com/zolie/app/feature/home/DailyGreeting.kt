package com.zolie.app.feature.home

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.zolie.app.R
import com.zolie.app.core.designsystem.theme.ZolieRadius
import com.zolie.app.core.designsystem.theme.ZolieSpacing
import com.zolie.app.core.designsystem.theme.ZolieTheme
import com.zolie.app.core.preferences.AppLocale
import com.zolie.app.core.preferences.LocaleController
import com.zolie.app.core.ui.rememberAnimationsOff
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class DayPart { MORNING, AFTERNOON, EVENING }

/** Holds the daily greeting back while something more important is on screen (for example a first-run intro). */
interface GreetingGate {
    val blocking: StateFlow<Boolean>
}

object NoGreetingGate : GreetingGate {
    override val blocking: StateFlow<Boolean> = MutableStateFlow(false)
}

/** One greeting per part of the day: morning 05–11, afternoon 12–17, evening 18–04 (after midnight still counts as the evening before). */
object DailyGreetingRules {
    const val SHOW_MS = 3_500L

    fun part(hour: Int): DayPart = when (hour) {
        in 5..11 -> DayPart.MORNING
        in 12..17 -> DayPart.AFTERNOON
        else -> DayPart.EVENING
    }

    /** "2026-12-24/AFTERNOON". The hours after midnight belong to the previous day's evening. */
    fun slotKey(now: Calendar): String {
        val day = now.clone() as Calendar
        val hour = day.get(Calendar.HOUR_OF_DAY)
        if (hour < 5) day.add(Calendar.DAY_OF_MONTH, -1)
        val date = String.format(
            Locale.ROOT, "%04d-%02d-%02d", day.get(Calendar.YEAR), day.get(Calendar.MONTH) + 1, day.get(Calendar.DAY_OF_MONTH)
        )
        return "$date/${part(hour).name}"
    }

    fun shouldShow(currentSlot: String, lastShownSlot: String?): Boolean = currentSlot != lastShownSlot
}

private val Context.greetingDataStore: DataStore<Preferences> by preferencesDataStore(name = "daily_greeting")

class DailyGreetingStore(context: Context) {
    private val store = context.applicationContext.greetingDataStore

    suspend fun lastShown(): String? = store.data.map { it[LAST_SHOWN] }.first()

    suspend fun markShown(slot: String) {
        store.edit { it[LAST_SHOWN] = slot }
    }

    private companion object {
        val LAST_SHOWN = stringPreferencesKey("last_shown_slot")
    }
}

/** An in-app card that slides down under the status bar, then leaves by itself. Tap or swipe up to dismiss. */
@Composable
fun DailyGreetingBanner(part: DayPart?, name: String, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val colors = ZolieTheme.colors
    val animationsOff = rememberAnimationsOff()
    var lastPart by remember { mutableStateOf(part) }
    if (part != null) lastPart = part
    LaunchedEffect(part) {
        if (part != null) {
            delay(DailyGreetingRules.SHOW_MS)
            onDismiss()
        }
    }
    AnimatedVisibility(
        visible = part != null,
        enter = if (animationsOff) fadeIn() else slideInVertically { -it } + fadeIn(),
        exit = if (animationsOff) fadeOut() else slideOutVertically { -it } + fadeOut(),
        modifier = modifier
    ) {
        val current = lastPart ?: DayPart.MORNING
        var dragged by remember { mutableFloatStateOf(0f) }
        val (greeting, khmer, emoji) = when (current) {
            DayPart.MORNING -> Triple(R.string.home_greeting_morning_name, R.string.home_greeting_morning_km, "☀️")
            DayPart.AFTERNOON -> Triple(R.string.home_greeting_afternoon_name, R.string.home_greeting_afternoon_km, "🌤️")
            DayPart.EVENING -> Triple(R.string.home_greeting_evening_name, R.string.home_greeting_evening_km, "🌙")
        }
        val secondary = if (LocaleController.current() == AppLocale.KHMER) null else stringResource(khmer)
        Row(
            modifier = Modifier
                .statusBarsPadding()
                .padding(horizontal = ZolieSpacing.lg, vertical = ZolieSpacing.sm)
                .fillMaxWidth()
                .graphicsLayer { translationY = dragged.coerceAtMost(0f) }
                .draggable(
                    orientation = Orientation.Vertical,
                    state = rememberDraggableState { delta -> dragged += delta },
                    onDragStopped = { velocity ->
                        if (dragged < -40f || velocity < -400f) onDismiss() else dragged = 0f
                    }
                )
                .shadow(10.dp, RoundedCornerShape(ZolieRadius.xl))
                .clip(RoundedCornerShape(ZolieRadius.xl))
                .background(colors.surfaceDefault)
                .background(Brush.horizontalGradient(listOf(colors.brandPrimaryContainer, colors.brandAccentContainer.copy(alpha = 0.6f))))
                .border(1.dp, colors.brandPrimary.copy(alpha = 0.25f), RoundedCornerShape(ZolieRadius.xl))
                .clickable(onClick = onDismiss)
                .semantics { liveRegion = LiveRegionMode.Polite }
                .padding(horizontal = ZolieSpacing.md, vertical = ZolieSpacing.md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(colors.brandAccent, colors.brandPrimary))),
                contentAlignment = Alignment.Center
            ) { Text(emoji, style = MaterialTheme.typography.titleMedium) }
            Spacer(Modifier.width(ZolieSpacing.md))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(greeting, name),
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = colors.textPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (secondary != null) {
                    Text(secondary, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary, maxLines = 1)
                }
            }
        }
    }
}
