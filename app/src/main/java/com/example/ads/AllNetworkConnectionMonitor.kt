package com.example.ads

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import com.example.call.DeviceNetworkSnapshot
import com.example.call.NetworkTransportType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Spark-plan-compatible, purely client-side universal network monitor for AdMob ads.
 *
 * Uses Android's [ConnectivityManager.registerDefaultNetworkCallback] (requiring only
 * `ACCESS_NETWORK_STATE`) to track ALL supported transports — Wi-Fi, Mobile Data
 * (Globe, Smart, DITO, etc.), Ethernet, VPN, and other networks — with zero Firebase
 * Cloud Functions / Blaze billing dependencies, zero background ping loops, and no
 * private carrier or SSID exposure.
 */
class AllNetworkConnectionMonitor(
    private val context: Context,
    private val scope: CoroutineScope,
    private val handoffDebounceMs: Long = DEFAULT_HANDOFF_DEBOUNCE_MS,
    private val onNetworkStateChanged: (DeviceNetworkSnapshot) -> Unit = {},
    private val onValidatedInternetReady: (snapshot: DeviceNetworkSnapshot, isNetworkHandoff: Boolean) -> Unit = { _, _ -> },
    private val onUsableNetworkReady: (snapshot: DeviceNetworkSnapshot, isNetworkHandoff: Boolean) -> Unit = { _, _ -> }
) {
    private val _networkState = MutableStateFlow(DeviceNetworkSnapshot())
    val networkState: StateFlow<DeviceNetworkSnapshot> = _networkState.asStateFlow()

    private val _reconnectEpoch = MutableStateFlow(0L)
    val reconnectEpoch: StateFlow<Long> = _reconnectEpoch.asStateFlow()

    val isOnlineWithInternet: Boolean
        get() = _networkState.value.isOnlineWithInternet

    val isNetworkReachable: Boolean
        get() = _networkState.value.isNetworkAvailable

    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var handoffJob: Job? = null
    private var isStarted: Boolean = false
    private var wasValidatedOnline: Boolean = false
    private var wasNetworkReachable: Boolean = false
    private var lastCommittedHandle: Long? = null
    private var lastCommittedTransport: NetworkTransportType = NetworkTransportType.NONE
    private var lastReachableHandle: Long? = null
    private var lastReachableTransport: NetworkTransportType = NetworkTransportType.NONE

    fun start() {
        if (isStarted) return
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        isStarted = true

        val initialSnapshot = readBestSnapshot(cm)
        _networkState.value = initialSnapshot
        wasValidatedOnline = initialSnapshot.isOnlineWithInternet
        wasNetworkReachable = initialSnapshot.isNetworkAvailable
        if (initialSnapshot.isOnlineWithInternet) {
            lastCommittedHandle = initialSnapshot.activeNetworkHandle
            lastCommittedTransport = initialSnapshot.transportType
        }
        if (initialSnapshot.isNetworkAvailable) {
            lastReachableHandle = initialSnapshot.activeNetworkHandle
            lastReachableTransport = initialSnapshot.transportType
        }
        onNetworkStateChanged(initialSnapshot)

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                refreshFromConnectivityManager(cm, network)
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                val snapshot = snapshotFromCapabilities(network, networkCapabilities)
                if (snapshot.hasValidatedInternet) {
                    applySnapshot(snapshot)
                } else {
                    // Check if another active network route already has validated internet
                    applySnapshot(readBestSnapshot(cm))
                }
            }

            override fun onLost(network: Network) {
                val fallback = readBestSnapshot(cm, excludedNetwork = network)
                applySnapshot(fallback)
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
            Log.w(TAG, "Failed to register ad network callback (${error::class.java.simpleName})")
        }
    }

    fun stop() {
        isStarted = false
        handoffJob?.cancel()
        handoffJob = null
        val callback = networkCallback ?: return
        networkCallback = null
        runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            cm?.unregisterNetworkCallback(callback)
        }
    }

    fun refreshSnapshot() {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        applySnapshot(readBestSnapshot(cm))
    }

    internal fun applySnapshot(snapshot: DeviceNetworkSnapshot) {
        val previous = _networkState.value
        _networkState.value = snapshot

        if (previous != snapshot) {
            onNetworkStateChanged(snapshot)
        }

        if (snapshot.isNetworkAvailable) {
            val recoveredReachable = !wasNetworkReachable
            val reachableHandleChanged = lastReachableHandle != null &&
                snapshot.activeNetworkHandle != null &&
                lastReachableHandle != snapshot.activeNetworkHandle
            val reachableTransportChanged = lastReachableTransport != NetworkTransportType.NONE &&
                snapshot.transportType != NetworkTransportType.NONE &&
                lastReachableTransport != snapshot.transportType
            wasNetworkReachable = true
            lastReachableHandle = snapshot.activeNetworkHandle
            lastReachableTransport = snapshot.transportType
            if (recoveredReachable) {
                onUsableNetworkReady(snapshot, false)
            } else if (!snapshot.isOnlineWithInternet && (reachableHandleChanged || reachableTransportChanged)) {
                onUsableNetworkReady(snapshot, true)
            }
        } else {
            wasNetworkReachable = false
            lastReachableHandle = null
            lastReachableTransport = NetworkTransportType.NONE
        }

        if (!snapshot.isOnlineWithInternet) {
            wasValidatedOnline = false
            handoffJob?.cancel()
            handoffJob = null
            return
        }

        val recoveredFromOffline = !wasValidatedOnline
        wasValidatedOnline = true

        if (recoveredFromOffline) {
            handoffJob?.cancel()
            handoffJob = null
            lastCommittedHandle = snapshot.activeNetworkHandle
            lastCommittedTransport = snapshot.transportType
            _reconnectEpoch.value = _reconnectEpoch.value + 1L
            onValidatedInternetReady(snapshot, false)
            return
        }

        val handleChanged = lastCommittedHandle != null &&
            snapshot.activeNetworkHandle != null &&
            lastCommittedHandle != snapshot.activeNetworkHandle
        val transportChanged = lastCommittedTransport != NetworkTransportType.NONE &&
            snapshot.transportType != NetworkTransportType.NONE &&
            lastCommittedTransport != snapshot.transportType

        if (handleChanged || transportChanged) {
            scheduleDebouncedHandoff()
        } else if (lastCommittedHandle == null && snapshot.activeNetworkHandle != null) {
            lastCommittedHandle = snapshot.activeNetworkHandle
            lastCommittedTransport = snapshot.transportType
        }
    }

    private fun scheduleDebouncedHandoff() {
        handoffJob?.cancel()
        handoffJob = scope.launch {
            delay(handoffDebounceMs)
            val latest = _networkState.value
            if (!latest.isOnlineWithInternet) return@launch
            val handleMoved = lastCommittedHandle != null &&
                latest.activeNetworkHandle != null &&
                lastCommittedHandle != latest.activeNetworkHandle
            val transportMoved = lastCommittedTransport != NetworkTransportType.NONE &&
                latest.transportType != NetworkTransportType.NONE &&
                lastCommittedTransport != latest.transportType
            if (handleMoved || transportMoved) {
                lastCommittedHandle = latest.activeNetworkHandle
                lastCommittedTransport = latest.transportType
                _reconnectEpoch.value = _reconnectEpoch.value + 1L
                onValidatedInternetReady(latest, true)
            }
        }
    }

    private fun refreshFromConnectivityManager(
        cm: ConnectivityManager,
        targetNetwork: Network
    ) {
        val caps = runCatching { cm.getNetworkCapabilities(targetNetwork) }.getOrNull()
        val targetSnapshot = caps?.let { snapshotFromCapabilities(targetNetwork, it) }
        val resolved = if (targetSnapshot != null && targetSnapshot.isOnlineWithInternet) {
            targetSnapshot
        } else {
            readBestSnapshot(cm)
        }
        applySnapshot(resolved)
    }

    private fun readBestSnapshot(
        cm: ConnectivityManager,
        excludedNetwork: Network? = null
    ): DeviceNetworkSnapshot {
        val active = runCatching { cm.activeNetwork }.getOrNull()?.takeIf { it != excludedNetwork }
        val activeCaps = active?.let { runCatching { cm.getNetworkCapabilities(it) }.getOrNull() }
        val activeSnapshot = if (active != null && activeCaps != null) {
            snapshotFromCapabilities(active, activeCaps)
        } else {
            null
        }
        if (activeSnapshot != null && activeSnapshot.isOnlineWithInternet) {
            return activeSnapshot
        }

        var fallbackReachable: DeviceNetworkSnapshot? = activeSnapshot?.takeIf { it.isNetworkAvailable }

        // Fallback across all currently available OS networks (e.g., dual Wi-Fi / Mobile Data routes)
        @Suppress("DEPRECATION")
        val allNetworks = runCatching { cm.allNetworks }.getOrNull().orEmpty()
        for (net in allNetworks) {
            if (net == excludedNetwork || net == active) continue
            val caps = runCatching { cm.getNetworkCapabilities(net) }.getOrNull() ?: continue
            val candidate = snapshotFromCapabilities(net, caps)
            if (candidate.isOnlineWithInternet) {
                return candidate
            }
            if (fallbackReachable == null && candidate.isNetworkAvailable) {
                fallbackReachable = candidate
            }
        }

        return fallbackReachable ?: activeSnapshot ?: DeviceNetworkSnapshot(
            isNetworkAvailable = false,
            hasValidatedInternet = false,
            transportType = NetworkTransportType.NONE
        )
    }

    companion object {
        private const val TAG = "AllNetworkAdMonitor"
        private const val DEFAULT_HANDOFF_DEBOUNCE_MS = 1_200L

        fun snapshotFromCapabilities(
            network: Network,
            caps: NetworkCapabilities
        ): DeviceNetworkSnapshot {
            val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            val isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
            val isNotSuspended = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED)
            } else {
                true
            }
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
                isNetworkAvailable = hasInternet && isNotSuspended,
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
