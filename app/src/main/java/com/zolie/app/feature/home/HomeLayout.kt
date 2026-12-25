package com.zolie.app.feature.home

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import androidx.compose.ui.unit.dp

/** How posts look on Home. CLEAN is the default; the others are picked in Settings. */
enum class HomeLayout { CLEAN, LIVELY, PHOTO, MIXED, CLASSIC, MOSAIC, FOCUS }

/** Parts of Home a person can hide. */
enum class HomeSection { STORIES, GREETING, EVENTS, PEOPLE, CLIPS, TRENDING }

data class HomePrefs(
    val layout: HomeLayout = HomeLayout.CLEAN,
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

    /**
     * Classic used to be the default and was stored by the old picker even when nobody chose it, so a stored
     * Classic from before the new styles counts as "never picked" once, and the new default applies.
     */
    fun layoutOf(raw: String?, migrated: Boolean = true): HomeLayout = when {
        raw == "COMPACT" -> HomeLayout.MOSAIC
        raw == "GALLERY" -> HomeLayout.FOCUS
        raw == HomeLayout.CLASSIC.name && !migrated -> HomeLayout.CLEAN
        else -> HomeLayout.entries.firstOrNull { it.name == raw } ?: HomeLayout.CLEAN
    }

    fun needsDefaultMigration(raw: String?, migrated: Boolean): Boolean = !migrated && raw == HomeLayout.CLASSIC.name

    /** Styles that draw posts edge to edge, without cards. */
    fun isEdgeToEdge(layout: HomeLayout): Boolean = layout == HomeLayout.CLEAN || layout == HomeLayout.PHOTO

    /** Only the clean style swaps Home to plain black or white. */
    fun usesNeutralLook(layout: HomeLayout): Boolean = layout == HomeLayout.CLEAN

    /** Mosaic shows posts in groups of three: one large, two small. */
    fun mosaicGroups(count: Int): List<IntRange> = (0 until count step 3).map { it until minOf(it + 3, count) }

    fun hiddenOf(raw: Set<String>?): Set<HomeSection> =
        raw.orEmpty().mapNotNull { name -> HomeSection.entries.firstOrNull { it.name == name } }.toSet()
}

private val Context.homeLayoutDataStore: DataStore<Preferences> by preferencesDataStore(name = "home_layout")

class HomePrefsStore(context: Context) {
    private val store = context.applicationContext.homeLayoutDataStore

    val prefs: Flow<HomePrefs> = store.data.map { data ->
        HomePrefs(
            layout = HomePrefsRules.layoutOf(data[LAYOUT], data[MIGRATED] == true),
            hidden = HomePrefsRules.hiddenOf(data[HIDDEN])
        )
    }

    val hint: Flow<StylesHintState> = store.data.map { data ->
        StylesHintState(seen = data[HINT_SEEN] == true, introDoneSession = data[INTRO_DONE_SESSION], session = data[SESSION] ?: 0)
    }

    /** Runs once: drops a stored Classic that was only ever the old default. */
    suspend fun migrateDefault() {
        store.edit { data ->
            if (data[MIGRATED] != true) {
                if (HomePrefsRules.needsDefaultMigration(data[LAYOUT], migrated = false)) data.remove(LAYOUT)
                data[MIGRATED] = true
            }
        }
    }

    suspend fun setLayout(layout: HomeLayout) {
        store.edit {
            it[LAYOUT] = layout.name
            it[MIGRATED] = true
        }
    }

    /** Counts app launches that reached Home, so the styles hint can wait for a later one. */
    suspend fun startSession(): Int {
        var next = 0
        store.edit { data ->
            next = (data[SESSION] ?: 0) + 1
            data[SESSION] = next
        }
        return next
    }

    suspend fun noteTodayIntroDone(session: Int) {
        store.edit { data -> if (data[INTRO_DONE_SESSION] == null) data[INTRO_DONE_SESSION] = session }
    }

    suspend fun markHintSeen() {
        store.edit { it[HINT_SEEN] = true }
    }

    suspend fun setShown(current: HomePrefs, section: HomeSection, shown: Boolean) {
        val next = HomePrefsRules.setShown(current, section, shown)
        store.edit { it[HIDDEN] = next.hidden.map(HomeSection::name).toSet() }
    }

    private companion object {
        val LAYOUT = stringPreferencesKey("layout")
        val HIDDEN = stringSetPreferencesKey("hidden")
        val MIGRATED = booleanPreferencesKey("default_migrated_v2")
        val HINT_SEEN = booleanPreferencesKey("styles_hint_seen")
        val SESSION = intPreferencesKey("home_sessions")
        val INTRO_DONE_SESSION = intPreferencesKey("today_intro_done_session")
    }
}

object HomeStyleSpacing {
    fun itemGap(layout: HomeLayout): androidx.compose.ui.unit.Dp = when (layout) {
        HomeLayout.CLEAN -> 0.dp
        HomeLayout.PHOTO -> 10.dp
        else -> 16.dp
    }
}

/** Which discovery rows a style puts between posts. */
object HomeStyleModules {
    /** The clean style shows clips as their own "Clips for you" rows, so the generic clips module stays out. */
    fun modulesFor(layout: HomeLayout, visible: List<HomeModule>): List<HomeModule> = when (layout) {
        HomeLayout.CLEAN -> visible.filterNot { it == HomeModule.CLIPS }
        else -> visible
    }

    fun usesClipRows(layout: HomeLayout): Boolean = layout == HomeLayout.CLEAN
}
