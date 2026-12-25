package com.zolie.app.core.perf

import android.app.ActivityManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Whether Lite mode follows the phone, or the person turned it on or off. */
enum class LiteSetting(val key: String) {
    AUTO("auto"),
    ON("on"),
    OFF("off");

    companion object {
        fun fromKey(key: String?): LiteSetting = entries.firstOrNull { it.key == key } ?: AUTO
    }
}

/**
 * A phone counts as weak when Android says it is low on RAM, it has about 3 GB of RAM or less, or apps get
 * 192 MB of memory or less. Core count is left out: most cheap phones have 8 slow cores, and many good
 * phones would be caught by a core rule.
 */
object DeviceClass {
    const val WEAK_MEMORY_CLASS_MB = 192

    /** A "3 GB" phone reports about 2.7 to 2.9 GB, and a "4 GB" one about 3.6 GB or more. */
    const val WEAK_TOTAL_RAM_MB = 3_200L

    fun isWeak(lowRam: Boolean, memoryClassMb: Int, totalRamMb: Long): Boolean =
        lowRam || memoryClassMb <= WEAK_MEMORY_CLASS_MB || totalRamMb in 1..WEAK_TOTAL_RAM_MB

    fun isWeak(context: Context): Boolean {
        val am = context.getSystemService(ActivityManager::class.java) ?: return false
        val info = ActivityManager.MemoryInfo().also(am::getMemoryInfo)
        return isWeak(am.isLowRamDevice, am.memoryClass, info.totalMem / (1024L * 1024L))
    }
}

/**
 * Lite mode: fewer effects, no video autoplay or preloading, lighter images. It starts from the device class
 * and the saved setting, and screens read it through [rememberLiteMode]; non-UI code reads [LiteMode.enabled].
 */
object LiteMode {
    private const val PREFS = "performance"
    private const val KEY = "lite_mode"

    private val _setting = MutableStateFlow(LiteSetting.AUTO)
    val setting: StateFlow<LiteSetting> = _setting.asStateFlow()

    private val _enabled = MutableStateFlow(false)
    val state: StateFlow<Boolean> = _enabled.asStateFlow()

    var weakDevice: Boolean = false
        private set

    val enabled: Boolean get() = _enabled.value

    fun init(context: Context) {
        weakDevice = DeviceClass.isWeak(context)
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        apply(LiteSetting.fromKey(saved))
    }

    fun set(context: Context, value: LiteSetting) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, value.key).apply()
        apply(value)
    }

    fun resolve(setting: LiteSetting, weakDevice: Boolean): Boolean = when (setting) {
        LiteSetting.AUTO -> weakDevice
        LiteSetting.ON -> true
        LiteSetting.OFF -> false
    }

    private fun apply(value: LiteSetting) {
        _setting.value = value
        _enabled.value = resolve(value, weakDevice)
    }
}

@Composable
fun rememberLiteMode(): Boolean {
    val on by LiteMode.state.collectAsState()
    return on
}
