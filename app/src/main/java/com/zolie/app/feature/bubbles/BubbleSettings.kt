package com.zolie.app.feature.bubbles

import android.content.Context
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.zolie.app.core.push.PushKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class BubbleScope { ALL, CHOSEN }

enum class BubbleIconStyle { PLAIN, RING, RING_LOGO }

/** Brand-friendly ring colours, as ARGB. */
val BUBBLE_ACCENTS = listOf(0xFF7B2FF2.toInt(), 0xFFE0457B.toInt(), 0xFFFF8A3D.toInt(), 0xFF22B07D.toInt(), 0xFF2F80ED.toInt())

data class BubbleSettings(
    val enabled: Boolean = false,
    val scope: BubbleScope = BubbleScope.ALL,
    val chosen: Set<String> = emptySet(),
    val style: BubbleIconStyle = BubbleIconStyle.RING,
    val accent: Int = 0,
    val unreadDot: Boolean = true
) {
    val accentColor: Int get() = BUBBLE_ACCENTS[accent.coerceIn(0, BUBBLE_ACCENTS.lastIndex)]
}

object BubbleRules {
    const val MIN_SDK = Build.VERSION_CODES.R
    const val PREVIEW_CONVERSATION = "zolie-bubble-preview"

    fun supported(sdk: Int): Boolean = sdk >= MIN_SDK

    fun allowsChat(settings: BubbleSettings, conversationId: String?): Boolean {
        if (!settings.enabled || conversationId.isNullOrBlank()) return false
        return settings.scope == BubbleScope.ALL || conversationId in settings.chosen
    }

    fun shouldBubble(settings: BubbleSettings, kind: PushKind, conversationId: String?, sdk: Int): Boolean =
        supported(sdk) && kind == PushKind.MESSAGE && allowsChat(settings, conversationId)

    fun toggleChat(settings: BubbleSettings, conversationId: String, on: Boolean): BubbleSettings =
        settings.copy(chosen = if (on) settings.chosen + conversationId else settings.chosen - conversationId)

    fun initials(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        return when {
            parts.isEmpty() -> "Z"
            parts.size == 1 -> parts[0].take(1).uppercase()
            else -> (parts[0].take(1) + parts[1].take(1)).uppercase()
        }
    }
}

private val Context.bubbleDataStore: DataStore<Preferences> by preferencesDataStore(name = "chat_bubbles")

class BubbleSettingsStore(context: Context) {
    private val store = context.applicationContext.bubbleDataStore

    val settings: Flow<BubbleSettings> = store.data.map { prefs ->
        BubbleSettings(
            enabled = prefs[ENABLED] ?: false,
            scope = prefs[SCOPE]?.let { runCatching { BubbleScope.valueOf(it) }.getOrNull() } ?: BubbleScope.ALL,
            chosen = prefs[CHOSEN] ?: emptySet(),
            style = prefs[STYLE]?.let { runCatching { BubbleIconStyle.valueOf(it) }.getOrNull() } ?: BubbleIconStyle.RING,
            accent = prefs[ACCENT] ?: 0,
            unreadDot = prefs[UNREAD_DOT] ?: true
        )
    }

    suspend fun current(): BubbleSettings = settings.first()

    suspend fun update(transform: (BubbleSettings) -> BubbleSettings) {
        store.edit { prefs ->
            val now = BubbleSettings(
                enabled = prefs[ENABLED] ?: false,
                scope = prefs[SCOPE]?.let { runCatching { BubbleScope.valueOf(it) }.getOrNull() } ?: BubbleScope.ALL,
                chosen = prefs[CHOSEN] ?: emptySet(),
                style = prefs[STYLE]?.let { runCatching { BubbleIconStyle.valueOf(it) }.getOrNull() } ?: BubbleIconStyle.RING,
                accent = prefs[ACCENT] ?: 0,
                unreadDot = prefs[UNREAD_DOT] ?: true
            )
            val next = transform(now)
            prefs[ENABLED] = next.enabled
            prefs[SCOPE] = next.scope.name
            prefs[CHOSEN] = next.chosen
            prefs[STYLE] = next.style.name
            prefs[ACCENT] = next.accent
            prefs[UNREAD_DOT] = next.unreadDot
        }
    }

    private companion object {
        val ENABLED = booleanPreferencesKey("enabled")
        val SCOPE = stringPreferencesKey("scope")
        val CHOSEN = stringSetPreferencesKey("chosen")
        val STYLE = stringPreferencesKey("style")
        val ACCENT = intPreferencesKey("accent")
        val UNREAD_DOT = booleanPreferencesKey("unread_dot")
    }
}
