package com.zolie.app.feature.today

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.feature.sneh.SnehLocationResult
import com.zolie.app.feature.sneh.SnehLocationSource
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class LocateIssue { DENIED, TURNED_OFF, NOT_FOUND, OUTSIDE }

class TodayViewModel(
    private val repository: TodayRepository,
    private val preferences: TodayPreferences,
    private val cache: TodayCache,
    private val location: SnehLocationSource,
    private val canLocate: () -> Boolean,
    private val now: () -> Long = System::currentTimeMillis
) : ViewModel() {
    val isSample: Boolean get() = repository.isSample

    /** Null until read from the phone. */
    var settings by mutableStateOf<TodaySettings?>(null)
        private set
    var data by mutableStateOf<CachedToday?>(null)
        private set
    var isLoading by mutableStateOf(false)
        private set
    var error by mutableStateOf<AppError?>(null)
        private set
    var provinces by mutableStateOf(BUNDLED_PROVINCES)
        private set
    var isLocating by mutableStateOf(false)
        private set
    var locateIssue by mutableStateOf<LocateIssue?>(null)
        private set

    /** Survives rotation; the pager clears it when the person leaves Home. */
    var panelOpen = false

    private var shownProvince: String? = null
    private var isReady = false
    private var loadJob: Job? = null
    private var provincesLoaded = false
    private var lastLocatedAt = 0L

    init {
        viewModelScope.launch {
            preferences.settings.collect { next ->
                val changed = !isReady || next.provinceCode != shownProvince
                settings = next
                if (changed) {
                    shownProvince = next.provinceCode
                    // Not ready while the saved copy is read, so it can never replace a newer answer.
                    isReady = false
                    loadJob?.cancel()
                    isLoading = false
                    error = null
                    data = null
                    data = cache.read(next.provinceCode)
                    isReady = true
                    if (panelOpen) load(force = false)
                }
            }
        }
        viewModelScope.launch { cache.readProvinces()?.let { provinces = it } }
    }

    /** The panel is coming into view. */
    fun onOpen() {
        panelOpen = true
        if (isReady) load(force = false)
        loadProvinces()
        followLocation()
    }

    fun refresh() {
        if (isReady) load(force = true)
    }

    private fun load(force: Boolean) {
        if (isLoading) return
        if (!force && data?.let { TodayRules.isFresh(it.savedAt, now()) } == true) return
        val province = shownProvince
        isLoading = true
        error = null
        loadJob = viewModelScope.launch {
            when (val result = repository.today(province)) {
                is ApiResult.Success -> {
                    val fresh = CachedToday(result.data, now())
                    data = fresh
                    isLoading = false
                    cache.write(province, fresh)
                }
                is ApiResult.Failure -> {
                    error = result.error
                    isLoading = false
                }
            }
        }
    }

    fun loadProvinces() {
        if (provincesLoaded) return
        provincesLoaded = true
        viewModelScope.launch {
            when (val result = repository.provinces()) {
                is ApiResult.Success -> if (result.data.isNotEmpty()) {
                    provinces = result.data
                    cache.writeProvinces(result.data)
                }
                // The list on the phone still works, so there is nothing to tell the person; try again next time.
                is ApiResult.Failure -> provincesLoaded = false
            }
        }
    }

    fun pickProvince(code: String) {
        locateIssue = null
        change { it.copy(provinceCode = code, autoProvince = false) }
    }

    fun setEnabled(on: Boolean) = change { it.copy(enabled = on, introSeen = true) }

    fun setCardVisible(card: TodayCard, visible: Boolean) =
        change { it.copy(hidden = if (visible) it.hidden - card else it.hidden + card) }

    fun setOrder(order: List<TodayCard>) = change { it.copy(order = order) }

    fun choose(choice: IntroChoice) = change { TodayIntroRules.apply(choice, it) }

    fun onLocationDenied() {
        locateIssue = LocateIssue.DENIED
    }

    fun clearLocateIssue() {
        locateIssue = null
    }

    /** Finds the province from the approximate location. The position never leaves the phone. */
    fun useLocation(onDone: (found: Boolean) -> Unit = {}) {
        if (isLocating) return
        isLocating = true
        locateIssue = null
        viewModelScope.launch {
            val issue = locate()
            locateIssue = issue
            isLocating = false
            onDone(issue == null)
        }
    }

    private fun followLocation() {
        val auto = settings?.autoProvince == true
        if (!auto || isLocating || !canLocate() || now() - lastLocatedAt < FOLLOW_EVERY_MS) return
        // Quietly keeps the last province when this fails: the chip shows which one is in use.
        viewModelScope.launch { locate() }
    }

    private suspend fun locate(): LocateIssue? {
        lastLocatedAt = now()
        return when (val result = withTimeoutOrNull(LOCATE_TIMEOUT_MS) { location.locate() }) {
            is SnehLocationResult.Found -> {
                val province = ProvinceRules.nearest(result.lat, result.lng, provinces) ?: return LocateIssue.OUTSIDE
                preferences.update { it.copy(provinceCode = province.code, autoProvince = true) }
                null
            }
            SnehLocationResult.TurnedOff -> LocateIssue.TURNED_OFF
            SnehLocationResult.NotFound, null -> LocateIssue.NOT_FOUND
        }
    }

    private fun change(edit: (TodaySettings) -> TodaySettings) {
        // Undispatched keeps quick taps in order.
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) { preferences.update(edit) }
    }

    private companion object {
        const val LOCATE_TIMEOUT_MS = 12_000L
        const val FOLLOW_EVERY_MS = 30 * 60_000L
    }
}
