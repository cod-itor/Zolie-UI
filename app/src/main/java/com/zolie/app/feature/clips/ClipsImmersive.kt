package com.zolie.app.feature.clips

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import com.zolie.app.core.ui.HoldInAppBanners
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** When Clips fills the whole screen. */
object ClipsViewRules {
    /** A clip opened from elsewhere always starts full screen; the tab starts the way it was left. */
    fun startsImmersive(openedDirectly: Boolean, remembered: Boolean): Boolean = openedDirectly || remembered

    fun hidesDock(onClipsTab: Boolean, immersive: Boolean, covered: Boolean): Boolean = onClipsTab && immersive && !covered
}

private val Context.clipsViewDataStore: DataStore<Preferences> by preferencesDataStore(name = "clips_view")

class ClipsViewStore(context: Context) {
    private val store = context.applicationContext.clipsViewDataStore

    val immersive = store.data.map { it[IMMERSIVE] ?: false }

    suspend fun current(): Boolean = immersive.first()

    suspend fun setImmersive(on: Boolean) {
        store.edit { it[IMMERSIVE] = on }
    }

    private companion object {
        val IMMERSIVE = booleanPreferencesKey("immersive")
    }
}

/** Hides the status and navigation bars while [on]; a swipe from an edge shows them for a moment. */
@Composable
fun ImmersiveSystemBars(on: Boolean) {
    HoldInAppBanners(on)
    val view = LocalView.current
    DisposableEffect(view, on) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        if (on && controller != null) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { if (on) controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
