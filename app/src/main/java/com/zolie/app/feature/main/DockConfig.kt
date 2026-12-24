package com.zolie.app.feature.main

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.zolie.app.R
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Everything that can sit in the bottom bar. The four tabs switch in place; the rest open their screen on top. */
enum class DockItem(
    @param:StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tab: MainTab? = null
) {
    HOME(R.string.tab_home, Icons.Filled.Home, Icons.Outlined.Home, MainTab.HOME),
    CLIPS(R.string.tab_clips, Icons.Filled.VideoLibrary, Icons.Outlined.VideoLibrary, MainTab.CLIPS),
    SNEH(R.string.tab_sneh, Icons.Filled.Favorite, Icons.Outlined.FavoriteBorder, MainTab.SNEH),
    EXPLORE(R.string.dock_explore, Icons.Filled.Explore, Icons.Outlined.Explore),
    MESSAGES(R.string.dock_messages, Icons.Filled.ChatBubble, Icons.Outlined.ChatBubbleOutline),
    NOTIFICATIONS(R.string.dock_notifications, Icons.Filled.Notifications, Icons.Outlined.NotificationsNone),
    EVENTS(R.string.dock_events, Icons.Filled.Event, Icons.Outlined.Event),
    ME(R.string.tab_me, Icons.Filled.Person, Icons.Outlined.PersonOutline, MainTab.ME)
}

enum class DockProblem { FULL, TOO_FEW, LOCKED, NOT_AVAILABLE }

data class DockChange(val items: List<DockItem>, val problem: DockProblem? = null)

object DockRules {
    const val MIN = 3
    const val MAX = 5
    val DEFAULT = listOf(DockItem.HOME, DockItem.CLIPS, DockItem.SNEH, DockItem.ME)
    val LOCKED = setOf(DockItem.HOME, DockItem.ME)

    fun isLocked(item: DockItem): Boolean = item in LOCKED

    /** Sneh is for dating-eligible (18+) accounts only. */
    fun available(snehEligible: Boolean): List<DockItem> =
        DockItem.entries.filter { it != DockItem.SNEH || snehEligible }

    /** What the bar really shows: saved order, without anything unavailable, with the locked items, within the limits. */
    fun effective(saved: List<DockItem>?, snehEligible: Boolean): List<DockItem> {
        val allowed = available(snehEligible)
        val base = (saved ?: DEFAULT).distinct().filter { it in allowed }.toMutableList()
        LOCKED.forEach { locked -> if (locked !in base) { if (locked == DockItem.HOME) base.add(0, locked) else base.add(locked) } }
        DEFAULT.filter { it in allowed && it !in base }.forEach { if (base.size < MIN) base.add(base.size - 1, it) }
        while (base.size > MAX) base.removeAt(base.indexOfLast { !isLocked(it) })
        return base
    }

    fun toggle(current: List<DockItem>, item: DockItem, on: Boolean, snehEligible: Boolean): DockChange = when {
        isLocked(item) -> DockChange(current, DockProblem.LOCKED)
        on && item !in available(snehEligible) -> DockChange(current, DockProblem.NOT_AVAILABLE)
        on && item in current -> DockChange(current)
        on && current.size >= MAX -> DockChange(current, DockProblem.FULL)
        on -> DockChange(insertBeforeProfile(current, item))
        item !in current -> DockChange(current)
        current.size <= MIN -> DockChange(current, DockProblem.TOO_FEW)
        else -> DockChange(current - item)
    }

    private fun insertBeforeProfile(current: List<DockItem>, item: DockItem): List<DockItem> {
        val at = current.indexOf(DockItem.ME).takeIf { it == current.lastIndex } ?: current.size
        return current.toMutableList().apply { add(at, item) }
    }

    fun move(current: List<DockItem>, from: Int, to: Int): List<DockItem> {
        if (from !in current.indices || to !in current.indices || from == to) return current
        return current.toMutableList().apply { add(to, removeAt(from)) }
    }

    /** A header shortcut is left out when the same thing already sits in the bar. */
    fun headerShows(item: DockItem, dock: List<DockItem>): Boolean = item !in dock

    fun encode(items: List<DockItem>): String = items.joinToString(",") { it.name }

    fun decode(raw: String?): List<DockItem>? =
        raw?.split(",")?.mapNotNull { name -> DockItem.entries.firstOrNull { it.name == name.trim() } }?.takeIf { it.isNotEmpty() }
}

private val Context.dockDataStore: DataStore<Preferences> by preferencesDataStore(name = "dock")

class DockStore(context: Context) {
    private val store = context.applicationContext.dockDataStore

    /** Null until the person changes the bar, so the default can still change later. */
    val saved: Flow<List<DockItem>?> = store.data.map { DockRules.decode(it[ITEMS]) }

    suspend fun save(items: List<DockItem>) {
        store.edit { it[ITEMS] = DockRules.encode(items) }
    }

    suspend fun reset() {
        store.edit { it.remove(ITEMS) }
    }

    private companion object {
        val ITEMS = stringPreferencesKey("items")
    }
}
