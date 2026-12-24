package com.zolie.app.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient

/** App-wide connectivity signals that screens and clients can react to. */
object NetworkStatus {
    private val _online = MutableStateFlow(true)
    val online: StateFlow<Boolean> = _online.asStateFlow()

    private val _restored = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)
    /** Fires when the device gets a usable network back, or moves to a different one. */
    val restored: SharedFlow<Unit> = _restored.asSharedFlow()

    internal fun update(online: Boolean, changed: Boolean) {
        val wasOnline = _online.value
        _online.value = online
        if (online && (changed || !wasOnline)) _restored.tryEmit(Unit)
    }
}

/** Decides when the default network really changed (Wi-Fi ↔ mobile, lost and back). The first network seen is not a change. */
class NetworkChangeTracker {
    private var current: String? = null
    private var seenAny = false

    /** Returns true when pooled connections should be dropped. */
    fun onAvailable(networkId: String): Boolean {
        if (!seenAny) {
            seenAny = true
            current = networkId
            return false
        }
        val changed = current != networkId
        current = networkId
        return changed
    }

    fun onCapabilities(networkId: String): Boolean = onAvailable(networkId)

    fun onLost(networkId: String): Boolean {
        if (current != networkId) return false
        current = null
        return true
    }

    val isOnline: Boolean get() = current != null
}

class NetworkMonitor(
    context: Context,
    private val clients: List<OkHttpClient>,
    private val onNetworkChanged: () -> Unit
) {
    private val tracker = NetworkChangeTracker()
    private val manager = context.applicationContext.getSystemService(ConnectivityManager::class.java)

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            if (tracker.onAvailable(network.toString())) reset(online = true)
        }

        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            if (!capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return
            if (tracker.onCapabilities(network.toString())) reset(online = true)
        }

        override fun onLost(network: Network) {
            if (tracker.onLost(network.toString())) {
                evict()
                NetworkStatus.update(online = false, changed = true)
            }
        }
    }

    fun start() {
        runCatching { manager?.registerDefaultNetworkCallback(callback) }
    }

    private fun reset(online: Boolean) {
        evict()
        onNetworkChanged()
        NetworkStatus.update(online = online, changed = true)
    }

    private fun evict() {
        clients.forEach { client -> runCatching { client.connectionPool.evictAll() } }
    }
}
