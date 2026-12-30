package com.zolie.app.feature.sneh

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import kotlin.coroutines.resume
import kotlin.math.round
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

sealed interface SnehLocationResult {
    data class Found(val lat: Double, val lng: Double) : SnehLocationResult
    data object TurnedOff : SnehLocationResult
    data object NotFound : SnehLocationResult
}

enum class SnehLocationIssue {
    PERMISSION_DENIED,
    TURNED_OFF,
    NOT_FOUND
}

fun interface SnehLocationSource {
    suspend fun locate(): SnehLocationResult
}

class SnehLocationViewModel(
    private val repository: SnehRepository,
    private val source: SnehLocationSource
) : ViewModel() {
    var isBusy by mutableStateOf(false)
        private set
    var issue by mutableStateOf<SnehLocationIssue?>(null)
        private set
    var error by mutableStateOf<AppError?>(null)
        private set

    private val savedChannel = Channel<Unit>(Channel.BUFFERED)
    val saved: Flow<Unit> = savedChannel.receiveAsFlow()

    fun onPermissionDenied() {
        error = null
        issue = SnehLocationIssue.PERMISSION_DENIED
    }

    fun share() {
        if (isBusy) return
        isBusy = true
        issue = null
        error = null
        viewModelScope.launch {
            when (val location = source.locate()) {
                is SnehLocationResult.Found -> save(location)
                SnehLocationResult.TurnedOff -> issue = SnehLocationIssue.TURNED_OFF
                SnehLocationResult.NotFound -> issue = SnehLocationIssue.NOT_FOUND
            }
            isBusy = false
        }
    }

    private suspend fun save(location: SnehLocationResult.Found) {
        when (val result = repository.saveLocation(location.lat.rounded(), location.lng.rounded())) {
            is ApiResult.Success -> savedChannel.trySend(Unit)
            is ApiResult.Failure -> error = result.error
        }
    }

    private fun Double.rounded(): Double = round(this * PRECISION) / PRECISION

    private companion object {
        const val PRECISION = 100.0
    }
}

/**
 * Keeps the Sneh location current without asking: when location permission is already granted, it reads the
 * phone's position and saves it. Without this the first location ever shared (for example an emulator's default)
 * would stay forever and Sneh would show nobody nearby.
 */
class SnehLocationRefresher(
    private val repository: SnehRepository,
    private val source: SnehLocationSource,
    private val hasPermission: () -> Boolean
) {
    /** True when a fresh location was saved. Never throws and never asks for permission. */
    suspend fun refresh(): Boolean {
        if (!hasPermission()) return false
        val found = source.locate() as? SnehLocationResult.Found ?: return false
        val lat = round(found.lat * 100.0) / 100.0
        val lng = round(found.lng * 100.0) / 100.0
        return repository.saveLocation(lat, lng) is ApiResult.Success
    }

    companion object {
        fun device(repository: SnehRepository, context: Context): SnehLocationRefresher {
            val appContext = context.applicationContext
            return SnehLocationRefresher(repository, DeviceSnehLocationSource(appContext)) {
                ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                    PackageManager.PERMISSION_GRANTED
            }
        }
    }
}

class DeviceSnehLocationSource(context: Context) : SnehLocationSource {
    private val appContext = context.applicationContext

    override suspend fun locate(): SnehLocationResult {
        val manager = ContextCompat.getSystemService(appContext, LocationManager::class.java)
            ?: return SnehLocationResult.NotFound
        if (!hasPermission()) return SnehLocationResult.NotFound
        if (!LocationManagerCompat.isLocationEnabled(manager)) return SnehLocationResult.TurnedOff
        val providers = usableProviders(manager)
        val location = providers.firstNotNullOfOrNull { provider ->
            withTimeoutOrNull(LOCATE_TIMEOUT_MS) { current(manager, provider) }
        } ?: lastKnown(manager, providers)
        return location?.let { SnehLocationResult.Found(it.latitude, it.longitude) } ?: SnehLocationResult.NotFound
    }

    private fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    private fun usableProviders(manager: LocationManager): List<String> {
        val candidates = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
        } else {
            listOf(LocationManager.NETWORK_PROVIDER)
        }
        val available = manager.allProviders
        return candidates.filter { it in available && manager.isProviderEnabled(it) }
    }

    @SuppressLint("MissingPermission")
    private suspend fun current(manager: LocationManager, provider: String): Location? =
        suspendCancellableCoroutine { continuation ->
            val signal = CancellationSignal()
            continuation.invokeOnCancellation { signal.cancel() }
            try {
                LocationManagerCompat.getCurrentLocation(
                    manager,
                    provider,
                    signal,
                    ContextCompat.getMainExecutor(appContext)
                ) { location -> if (continuation.isActive) continuation.resume(location) }
            } catch (_: SecurityException) {
                if (continuation.isActive) continuation.resume(null)
            }
        }

    @SuppressLint("MissingPermission")
    private fun lastKnown(manager: LocationManager, providers: List<String>): Location? = providers
        .mapNotNull { provider ->
            try {
                manager.getLastKnownLocation(provider)
            } catch (_: SecurityException) {
                null
            }
        }
        .maxByOrNull { it.time }

    private companion object {
        const val LOCATE_TIMEOUT_MS = 10_000L
    }
}
