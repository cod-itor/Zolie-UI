package com.zolie.app.core.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.userPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "zolie_preferences"
)

interface PreferencesRepository {
    val themeMode: Flow<ThemeMode>
    val locale: Flow<AppLocale>
    val isGuest: Flow<Boolean>
    val rememberedLogin: Flow<String?>

    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setLocale(locale: AppLocale)
    suspend fun setGuest(guest: Boolean)
    suspend fun setRememberedLogin(identifier: String?)
    suspend fun isGuestNow(): Boolean
}

class UserPreferencesStore(context: Context) : PreferencesRepository {

    private val store = context.applicationContext.userPreferencesDataStore

    override val themeMode: Flow<ThemeMode> = store.data.map { prefs ->
        ThemeMode.fromApi(prefs[KEY_THEME_MODE])
    }

    override val locale: Flow<AppLocale> = store.data.map { prefs ->
        AppLocale.fromTag(prefs[KEY_LOCALE])
    }

    override val isGuest: Flow<Boolean> = store.data.map { prefs ->
        prefs[KEY_IS_GUEST] ?: false
    }

    override val rememberedLogin: Flow<String?> = store.data.map { prefs ->
        prefs[KEY_REMEMBERED_LOGIN]
    }

    override suspend fun setThemeMode(mode: ThemeMode) {
        store.edit { it[KEY_THEME_MODE] = mode.apiValue }
    }

    override suspend fun setLocale(locale: AppLocale) {
        store.edit { it[KEY_LOCALE] = locale.tag }
    }

    override suspend fun setGuest(guest: Boolean) {
        store.edit { it[KEY_IS_GUEST] = guest }
    }

    override suspend fun setRememberedLogin(identifier: String?) {
        store.edit { prefs ->
            val cleaned = identifier?.trim().orEmpty()
            if (cleaned.isEmpty()) {
                prefs.remove(KEY_REMEMBERED_LOGIN)
            } else {
                prefs[KEY_REMEMBERED_LOGIN] = cleaned
            }
        }
    }

    override suspend fun isGuestNow(): Boolean = isGuest.first()

    private companion object {
        val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        val KEY_LOCALE = stringPreferencesKey("locale")
        val KEY_IS_GUEST = booleanPreferencesKey("is_guest")
        val KEY_REMEMBERED_LOGIN = stringPreferencesKey("remembered_login")
    }
}