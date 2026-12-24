package com.zolie.app.feature.today

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json

private val Context.todaySettingsStore: DataStore<Preferences> by preferencesDataStore(name = "cambodia_today")
private val Context.todayCacheStore: DataStore<Preferences> by preferencesDataStore(name = "cambodia_today_cache")

data class CachedToday(val data: TodayDto, val savedAt: Long)

interface TodayPreferences {
    val settings: Flow<TodaySettings>
    suspend fun update(change: (TodaySettings) -> TodaySettings)
}

interface TodayCache {
    suspend fun read(province: String?): CachedToday?
    suspend fun write(province: String?, value: CachedToday)
    suspend fun readProvinces(): List<ProvinceDto>?
    suspend fun writeProvinces(provinces: List<ProvinceDto>)
}

class TodaySettingsStore(context: Context) : TodayPreferences {
    private val store = context.applicationContext.todaySettingsStore

    override val settings: Flow<TodaySettings> = store.data.map(::read).distinctUntilChanged()

    override suspend fun update(change: (TodaySettings) -> TodaySettings) {
        store.edit { prefs ->
            val next = change(read(prefs))
            prefs[ENABLED] = next.enabled
            prefs[AUTO] = next.autoProvince
            prefs[ORDER] = TodaySettingsRules.encode(next.order)
            prefs[HIDDEN] = TodaySettingsRules.encode(next.hidden)
            prefs[INTRO_SEEN] = next.introSeen
            next.provinceCode?.let { prefs[PROVINCE] = it } ?: prefs.remove(PROVINCE)
        }
    }

    private fun read(prefs: Preferences) = TodaySettings(
        enabled = prefs[ENABLED] ?: true,
        provinceCode = prefs[PROVINCE],
        autoProvince = prefs[AUTO] ?: false,
        order = TodaySettingsRules.parseOrder(prefs[ORDER]),
        hidden = TodaySettingsRules.parseHidden(prefs[HIDDEN]),
        introSeen = prefs[INTRO_SEEN] ?: false
    )

    private companion object {
        val ENABLED = booleanPreferencesKey("enabled")
        val PROVINCE = stringPreferencesKey("province")
        val AUTO = booleanPreferencesKey("auto_province")
        val ORDER = stringPreferencesKey("card_order")
        val HIDDEN = stringPreferencesKey("hidden_cards")
        val INTRO_SEEN = booleanPreferencesKey("intro_seen")
    }
}

/**
 * The last answer for each province, so the panel opens at once and works offline.
 * Answers are kept apart by where they came from, so made-up sample data can never show in live mode.
 */
class TodayCacheStore(
    context: Context,
    private val json: Json,
    private val source: String = TodayCacheRules.source(TodayFlags.useSampleData)
) : TodayCache {
    private val store = context.applicationContext.todayCacheStore

    override suspend fun read(province: String?): CachedToday? {
        val prefs = store.data.first()
        val raw = prefs[data(province)] ?: return null
        val savedAt = prefs[savedAt(province)] ?: return null
        // A copy written by an older version may no longer parse; the panel then simply loads again.
        return runCatching { CachedToday(json.decodeFromString<TodayDto>(raw), savedAt) }.getOrNull()
    }

    override suspend fun write(province: String?, value: CachedToday) {
        val raw = json.encodeToString(TodayDto.serializer(), value.data)
        store.edit {
            it[data(province)] = raw
            it[savedAt(province)] = value.savedAt
            it.remove(stringPreferencesKey(TodayCacheRules.legacyDataKey(province)))
            it.remove(longPreferencesKey(TodayCacheRules.legacySavedAtKey(province)))
        }
    }

    override suspend fun readProvinces(): List<ProvinceDto>? {
        val raw = store.data.first()[PROVINCES] ?: return null
        return runCatching { json.decodeFromString<List<ProvinceDto>>(raw) }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    override suspend fun writeProvinces(provinces: List<ProvinceDto>) {
        store.edit { it[PROVINCES] = json.encodeToString(provinces) }
    }

    private fun data(province: String?) = stringPreferencesKey(TodayCacheRules.dataKey(source, province))
    private fun savedAt(province: String?) = longPreferencesKey(TodayCacheRules.savedAtKey(source, province))

    private companion object {
        val PROVINCES = stringPreferencesKey("provinces")
    }
}

object TodayCacheRules {
    const val LIVE = "live"
    const val SAMPLE = "sample"

    fun source(sample: Boolean): String = if (sample) SAMPLE else LIVE

    fun dataKey(source: String, province: String?): String = "today_${source}_${province ?: "auto"}"
    fun savedAtKey(source: String, province: String?): String = "saved_at_${source}_${province ?: "auto"}"

    /** Keys from before answers were tagged; they may hold sample data, so they are never read. */
    fun legacyDataKey(province: String?): String = "today_${province ?: "auto"}"
    fun legacySavedAtKey(province: String?): String = "saved_at_${province ?: "auto"}"
}
