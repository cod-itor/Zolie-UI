package com.zolie.app.feature.home

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** How posts look on Home. */
enum class HomeLayout { CLASSIC, MOSAIC, FOCUS }

/** Parts of Home a person can hide. */
enum class HomeSection { STORIES, GREETING, EVENTS, PEOPLE, CLIPS, TRENDING }

data class HomePrefs(
    val layout: HomeLayout = HomeLayout.CLASSIC,
    val hidden: Set<HomeSection> = emptySet()
) {
    fun shows(section: HomeSection): Boolean = section !in hidden
}

object HomePrefsRules {
    fun section(module: HomeModule): HomeSection = when (module) {
        HomeModule.PEOPLE -> HomeSection.PEOPLE
        HomeModule.CLIPS -> HomeSection.CLIPS
        HomeModule.TAGS -> HomeSection.TRENDING
    }

    fun visibleModules(available: List<HomeModule>, prefs: HomePrefs): List<HomeModule> =
        available.filter { prefs.shows(section(it)) }

    fun setShown(prefs: HomePrefs, section: HomeSection, shown: Boolean): HomePrefs =
        prefs.copy(hidden = if (shown) prefs.hidden - section else prefs.hidden + section)

    fun layoutOf(raw: String?): HomeLayout = when (raw) {
        "COMPACT" -> HomeLayout.MOSAIC
        "GALLERY" -> HomeLayout.FOCUS
        else -> HomeLayout.entries.firstOrNull { it.name == raw } ?: HomeLayout.CLASSIC
    }

    /** Mosaic shows posts in groups of three: one large, two small. */
    fun mosaicGroups(count: Int): List<IntRange> = (0 until count step 3).map { it until minOf(it + 3, count) }

    fun hiddenOf(raw: Set<String>?): Set<HomeSection> =
        raw.orEmpty().mapNotNull { name -> HomeSection.entries.firstOrNull { it.name == name } }.toSet()
}

private val Context.homeLayoutDataStore: DataStore<Preferences> by preferencesDataStore(name = "home_layout")

class HomePrefsStore(context: Context) {
    private val store = context.applicationContext.homeLayoutDataStore

    val prefs: Flow<HomePrefs> = store.data.map { data ->
        HomePrefs(layout = HomePrefsRules.layoutOf(data[LAYOUT]), hidden = HomePrefsRules.hiddenOf(data[HIDDEN]))
    }

    suspend fun setLayout(layout: HomeLayout) {
        store.edit { it[LAYOUT] = layout.name }
    }

    suspend fun setShown(current: HomePrefs, section: HomeSection, shown: Boolean) {
        val next = HomePrefsRules.setShown(current, section, shown)
        store.edit { it[HIDDEN] = next.hidden.map(HomeSection::name).toSet() }
    }

    private companion object {
        val LAYOUT = stringPreferencesKey("layout")
        val HIDDEN = stringSetPreferencesKey("hidden")
    }
}
