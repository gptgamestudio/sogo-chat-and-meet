package com.example.call

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Event-driven Android ConnectivityManager monitor.
 *
 * Uses zero background ping loops and requests only ACCESS_NETWORK_STATE so it adds no
 * measurable battery or mobile-data overhead and exposes no SSID/BSSID/carrier private identifiers.
 */
class SmartConnectionMonitor(
    private val context: Context,
    private val scope: CoroutineScope,
    private val handoffDebounceMs: Long = DEFAULT_HANDOFF_DEBOUNCE_MS,
    private val onNetworkAvailabilityChanged: (DeviceNetworkSnapshot) -> Unit = {},
    private val onValidatedNetworkHandoff: (DeviceNetworkSnapshot) -> Unit = {}
) {
    private val _networkState = MutableStateFlow(DeviceNetworkSnapshot())
    val networkState: StateFlow<DeviceNetworkSnapshot> = _networkState.asStateFlow()

    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var handoffJob: Job? = null
    private var lastCommittedHandle: Long? = null
    private var lastCommittedTransport: NetworkTransportType = NetworkTransportType.NONE

    fun start() {
        if (networkCallback != null) return
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return

        val initialSnapshot = readCurrentSnapshot(cm)
        _networkState.value = initialSnapshot
        if (initialSnapshot.isOnlineWithInternet) {
            lastCommittedHandle = initialSnapshot.activeNetworkHandle
            lastCommittedTransport = initialSnapshot.transportType
        }
        onNetworkAvailabilityChanged(initialSnapshot)

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                refreshFromConnectivityManager(cm, network)
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                val snapshot = snapshotFromCapabilities(
                    network = network,
                    caps = networkCapabilities
                )
                applySnapshot(snapshot)
            }

            override fun onLost(network: Network) {
                val active = cm.activeNetwork
                if (active == null || active == network) {
                    val fallback = readCurrentSnapshot(cm, excludedNetwork = network)
                    applySnapshot(fallback)
                } else {
                    refreshFromConnectivityManager(cm, active)
                }
            }

            override fun onUnavailable() {
                applySnapshot(
                    DeviceNetworkSnapshot(
                        isNetworkAvailable = false,
                        hasValidatedInternet = false,
                        transportType = NetworkTransportType.NONE
                    )
                )
            }
        }

        runCatching {
            cm.registerDefaultNetworkCallback(callback)
            networkCallback = callback
        }.onFailure { error ->
            Log.w(TAG, "Failed to register network callback: ${error.message}")
        }
    }

    fun stop() {
        handoffJob?.cancel()
        handoffJob = null
        val callback = networkCallback ?: return
        networkCallback = null
        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            cm?.unregisterNetworkCallback(callback)
        }
    }

    internal fun applySnapshot(snapshot: DeviceNetworkSnapshot) {
        val previous = _networkState.value
        _networkState.value = snapshot

        val onlineChanged = previous.isOnlineWithInternet != snapshot.isOnlineWithInternet ||
            previous.isNetworkAvailable != snapshot.isNetworkAvailable
        if (onlineChanged) {
            onNetworkAvailabilityChanged(snapshot)
        }

        if (snapshot.isOnlineWithInternet) {
            val handleChanged = lastCommittedHandle != null &&
                snapshot.activeNetworkHandle != null &&
                lastCommittedHandle != snapshot.activeNetworkHandle
            val transportChanged = lastCommittedTransport != NetworkTransportType.NONE &&
                snapshot.transportType != NetworkTransportType.NONE &&
                lastCommittedTransport != snapshot.transportType

            if (handleChanged || transportChanged) {
                scheduleDebouncedHandoff(snapshot)
            } else if (lastCommittedHandle == null) {
                lastCommittedHandle = snapshot.activeNetworkHandle
                lastCommittedTransport = snapshot.transportType
            }
        } else {
            handoffJob?.cancel()
            handoffJob = null
        }
    }

    private fun scheduleDebouncedHandoff(snapshot: DeviceNetworkSnapshot) {
        handoffJob?.cancel()
        handoffJob = scope.launch {
            delay(handoffDebounceMs)
            val latest = _networkState.value
            if (!latest.isOnlineWithInternet) return@launch
            val handleMoved = lastCommittedHandle != null &&
                latest.activeNetworkHandle != null &&
                lastCommittedHandle != latest.activeNetworkHandle
            val transportMoved = lastCommittedTransport != NetworkTransportType.NONE &&
                latest.transportType != lastCommittedTransport
            if (handleMoved || transportMoved) {
                lastCommittedHandle = latest.activeNetworkHandle
                lastCommittedTransport = latest.transportType
                onValidatedNetworkHandoff(latest)
            }
        }
    }

    private fun refreshFromConnectivityManager(
        cm: ConnectivityManager,
        targetNetwork: Network? = cm.activeNetwork
    ) {
        val snapshot = if (targetNetwork != null) {
            val caps = runCatching { cm.getNetworkCapabilities(targetNetwork) }.getOrNull()
            if (caps != null) {
                snapshotFromCapabilities(targetNetwork, caps)
            } else {
                readCurrentSnapshot(cm)
            }
        } else {
            readCurrentSnapshot(cm)
        }
        applySnapshot(snapshot)
    }

    private fun readCurrentSnapshot(
        cm: ConnectivityManager,
        excludedNetwork: Network? = null
    ): DeviceNetworkSnapshot {
        val active = runCatching { cm.activeNetwork }.getOrNull()
            ?.takeIf { it != excludedNetwork }
            ?: return DeviceNetworkSnapshot(
                isNetworkAvailable = false,
                hasValidatedInternet = false,
                transportType = NetworkTransportType.NONE
            )

        val caps = runCatching { cm.getNetworkCapabilities(active) }.getOrNull()
            ?: return DeviceNetworkSnapshot(
                isNetworkAvailable = false,
                hasValidatedInternet = false,
                transportType = NetworkTransportType.NONE
            )
        return snapshotFromCapabilities(active, caps)
    }

    companion object {
        private const val TAG = "SogoConnectionMonitor"
        private const val DEFAULT_HANDOFF_DEBOUNCE_MS = 1_500L

        fun snapshotFromCapabilities(
            network: Network,
            caps: NetworkCapabilities
        ): DeviceNetworkSnapshot {
            val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            val isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            val isNotMetered = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)

            val transport = when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkTransportType.WIFI
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkTransportType.MOBILE_DATA
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkTransportType.ETHERNET
                caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> NetworkTransportType.VPN
                else -> NetworkTransportType.OTHER
            }

            val downKbps = caps.linkDownstreamBandwidthKbps.takeIf { it > 0 }
            val upKbps = caps.linkUpstreamBandwidthKbps.takeIf { it > 0 }

            return DeviceNetworkSnapshot(
                isNetworkAvailable = true,
                hasValidatedInternet = hasInternet && isValidated,
                transportType = transport,
                activeNetworkHandle = runCatching { network.networkHandle }.getOrNull(),
                estimatedDownstreamKbps = downKbps,
                estimatedUpstreamKbps = upKbps,
                isMetered = !isNotMetered
            )
        }
    }
}
