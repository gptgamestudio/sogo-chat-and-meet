package com.example.call

import kotlin.math.roundToInt

enum class NetworkTransportType(val label: String) {
    WIFI("Wi-Fi"),
    MOBILE_DATA("Mobile Data"),
    ETHERNET("Ethernet"),
    VPN("VPN"),
    OTHER("Network"),
    NONE("Offline")
}

enum class ConnectionQualityTier(val label: String) {
    EXCELLENT("Excellent"),
    GOOD("Good"),
    FAIR("Fair"),
    POOR("Poor"),
    NO_INTERNET("No Internet")
}

enum class AdaptiveVideoProfile(
    val label: String,
    val maxBitrateBps: Int,
    val minBitrateBps: Int,
    val maxFramerate: Int,
    val scaleResolutionDownBy: Double,
    val captureWidth: Int,
    val captureHeight: Int
) {
    HIGH(
        label = "HD • 480p",
        maxBitrateBps = 950_000,
        minBitrateBps = 220_000,
        maxFramerate = 24,
        scaleResolutionDownBy = 1.0,
        captureWidth = 640,
        captureHeight = 480
    ),
    BALANCED(
        label = "Balanced • 360p",
        maxBitrateBps = 450_000,
        minBitrateBps = 120_000,
        maxFramerate = 20,
        scaleResolutionDownBy = 1.33,
        captureWidth = 480,
        captureHeight = 360
    ),
    LOW_BANDWIDTH(
        label = "Data Saver • 240p",
        maxBitrateBps = 180_000,
        minBitrateBps = 65_000,
        maxFramerate = 15,
        scaleResolutionDownBy = 2.0,
        captureWidth = 320,
        captureHeight = 240
    ),
    AUDIO_PRIORITY(
        label = "Audio Priority",
        maxBitrateBps = 95_000,
        minBitrateBps = 45_000,
        maxFramerate = 12,
        scaleResolutionDownBy = 2.5,
        captureWidth = 320,
        captureHeight = 240
    )
}

data class DeviceNetworkSnapshot(
    val isNetworkAvailable: Boolean = true,
    val hasValidatedInternet: Boolean = true,
    val transportType: NetworkTransportType = NetworkTransportType.NONE,
    val activeNetworkHandle: Long? = null,
    val estimatedDownstreamKbps: Int? = null,
    val estimatedUpstreamKbps: Int? = null,
    val isMetered: Boolean = false
) {
    val isOnlineWithInternet: Boolean
        get() = isNetworkAvailable && hasValidatedInternet

    val deviceStatusLabel: String
        get() = when {
            !isNetworkAvailable -> "No Network"
            !hasValidatedInternet -> "${transportType.label} • No Internet"
            isMetered -> "${transportType.label} • Validated (Metered)"
            else -> "${transportType.label} • Validated"
        }
}

data class CallMediaStatsSnapshot(
    val rttMs: Int? = null,
    val jitterMs: Int? = null,
    val packetLossPercent: Double? = null,
    val uploadKbps: Int? = null,
    val downloadKbps: Int? = null,
    val audioKbps: Int? = null,
    val audioCodec: String? = null,
    val videoKbps: Int? = null,
    val videoWidth: Int? = null,
    val videoHeight: Int? = null,
    val videoFps: Int? = null,
    val videoCodec: String? = null,
    val iceConnectionState: String = "",
    val selectedCandidatePairSummary: String = "",
    val usingTurnRelay: Boolean = false,
    val hasMeasuredMediaStats: Boolean = false,
    val mediaQualityTier: ConnectionQualityTier = ConnectionQualityTier.GOOD,
    val mediaQualityNote: String = "Checking connection...",
    val adaptiveVideoProfile: AdaptiveVideoProfile = AdaptiveVideoProfile.HIGH
) {
    val formattedPacketLoss: String
        get() = packetLossPercent?.let {
            val rounded = (it * 10.0).roundToInt() / 10.0
            "$rounded%"
        } ?: "--"

    val videoResolutionLabel: String
        get() = if (videoWidth != null && videoHeight != null && videoWidth > 0 && videoHeight > 0) {
            val fpsPart = videoFps?.takeIf { it > 0 }?.let { " @ ${it}fps" }.orEmpty()
            "${videoWidth}x${videoHeight}$fpsPart"
        } else {
            "--"
        }
}

data class AdaptiveVideoDecisionState(
    val currentProfile: AdaptiveVideoProfile = AdaptiveVideoProfile.HIGH,
    val consecutiveDegradedSamples: Int = 0,
    val consecutiveHealthySamples: Int = 0,
    val lastProfileChangeAtMs: Long = 0L
)

object ConnectionQualityEvaluator {

    private const val ADAPTIVE_COOLDOWN_MS = 8_000L
    private const val DOWNGRADE_REQUIRED_SAMPLES = 2
    private const val UPGRADE_REQUIRED_SAMPLES = 3

    fun classifyConnectionQuality(
        deviceNetwork: DeviceNetworkSnapshot,
        rttMs: Int?,
        jitterMs: Int?,
        packetLossPercent: Double?,
        iceConnectionState: String,
        hasMeasuredMediaStats: Boolean
    ): Pair<ConnectionQualityTier, String> {
        if (!deviceNetwork.isNetworkAvailable || !deviceNetwork.hasValidatedInternet) {
            return ConnectionQualityTier.NO_INTERNET to
                if (!deviceNetwork.isNetworkAvailable) {
                    "No active network interface detected."
                } else {
                    "Connected to ${deviceNetwork.transportType.label}, but internet is unreachable."
                }
        }

        if (iceConnectionState.equals("FAILED", ignoreCase = true) ||
            iceConnectionState.equals("DISCONNECTED", ignoreCase = true)
        ) {
            return ConnectionQualityTier.POOR to
                "Device internet is online (${deviceNetwork.transportType.label}), but call media path is interrupted."
        }

        if (!hasMeasuredMediaStats) {
            val linkUp = deviceNetwork.estimatedUpstreamKbps
            val preMediaTier = if (linkUp != null && linkUp in 1..249) {
                ConnectionQualityTier.FAIR
            } else {
                ConnectionQualityTier.GOOD
            }
            return preMediaTier to
                "Device internet online (${deviceNetwork.transportType.label}) • Measuring live call media..."
        }

        val rtt = rttMs ?: 0
        val jitter = jitterMs ?: 0
        val loss = packetLossPercent ?: 0.0

        return when {
            rtt >= 350 || jitter >= 60 || loss >= 5.0 -> {
                ConnectionQualityTier.POOR to
                    "Device internet online (${deviceNetwork.transportType.label}), but media quality is degraded (high latency/loss). Audio prioritized."
            }
            rtt >= 180 || jitter >= 30 || loss >= 2.0 -> {
                ConnectionQualityTier.FAIR to
                    "Moderate delay or packet loss on ${deviceNetwork.transportType.label}; adapting video bitrate."
            }
            rtt >= 90 || jitter >= 15 || loss >= 0.5 -> {
                ConnectionQualityTier.GOOD to
                    "Stable audio & video call on ${deviceNetwork.transportType.label}."
            }
            else -> {
                ConnectionQualityTier.EXCELLENT to
                    "Low latency & minimal packet loss on ${deviceNetwork.transportType.label}."
            }
        }
    }

    fun evaluateAdaptiveVideoStep(
        state: AdaptiveVideoDecisionState,
        qualityTier: ConnectionQualityTier,
        rttMs: Int?,
        packetLossPercent: Double?,
        nowMs: Long
    ): AdaptiveVideoDecisionState {
        if (qualityTier == ConnectionQualityTier.NO_INTERNET) {
            return state.copy(
                currentProfile = AdaptiveVideoProfile.AUDIO_PRIORITY,
                consecutiveDegradedSamples = 0,
                consecutiveHealthySamples = 0,
                lastProfileChangeAtMs = nowMs
            )
        }

        val isSeverelyDegraded = qualityTier == ConnectionQualityTier.POOR ||
            (rttMs != null && rttMs >= 320) ||
            (packetLossPercent != null && packetLossPercent >= 4.5)

        val isModeratelyDegraded = qualityTier == ConnectionQualityTier.FAIR ||
            (rttMs != null && rttMs >= 180) ||
            (packetLossPercent != null && packetLossPercent >= 2.0)

        val isHealthyForUpgrade = qualityTier == ConnectionQualityTier.EXCELLENT &&
            (rttMs == null || rttMs <= 105) &&
            (packetLossPercent == null || packetLossPercent <= 0.8)

        val canSwitch = (nowMs - state.lastProfileChangeAtMs) >= ADAPTIVE_COOLDOWN_MS ||
            state.lastProfileChangeAtMs == 0L

        if (isSeverelyDegraded || isModeratelyDegraded) {
            val degradedCount = state.consecutiveDegradedSamples + 1
            if (canSwitch && degradedCount >= DOWNGRADE_REQUIRED_SAMPLES) {
                val target = when {
                    isSeverelyDegraded && state.currentProfile.ordinal < AdaptiveVideoProfile.AUDIO_PRIORITY.ordinal -> {
                        if (state.currentProfile == AdaptiveVideoProfile.HIGH) {
                            AdaptiveVideoProfile.LOW_BANDWIDTH
                        } else {
                            AdaptiveVideoProfile.AUDIO_PRIORITY
                        }
                    }
                    state.currentProfile == AdaptiveVideoProfile.HIGH -> AdaptiveVideoProfile.BALANCED
                    state.currentProfile == AdaptiveVideoProfile.BALANCED -> AdaptiveVideoProfile.LOW_BANDWIDTH
                    else -> state.currentProfile
                }
                if (target != state.currentProfile) {
                    return AdaptiveVideoDecisionState(
                        currentProfile = target,
                        consecutiveDegradedSamples = 0,
                        consecutiveHealthySamples = 0,
                        lastProfileChangeAtMs = nowMs
                    )
                }
            }
            return state.copy(
                consecutiveDegradedSamples = degradedCount,
                consecutiveHealthySamples = 0
            )
        }

        if (isHealthyForUpgrade) {
            val healthyCount = state.consecutiveHealthySamples + 1
            if (canSwitch && healthyCount >= UPGRADE_REQUIRED_SAMPLES) {
                val upgraded = when (state.currentProfile) {
                    AdaptiveVideoProfile.AUDIO_PRIORITY -> AdaptiveVideoProfile.LOW_BANDWIDTH
                    AdaptiveVideoProfile.LOW_BANDWIDTH -> AdaptiveVideoProfile.BALANCED
                    AdaptiveVideoProfile.BALANCED -> AdaptiveVideoProfile.HIGH
                    AdaptiveVideoProfile.HIGH -> AdaptiveVideoProfile.HIGH
                }
                if (upgraded != state.currentProfile) {
                    return AdaptiveVideoDecisionState(
                        currentProfile = upgraded,
                        consecutiveDegradedSamples = 0,
                        consecutiveHealthySamples = 0,
                        lastProfileChangeAtMs = nowMs
                    )
                }
            }
            return state.copy(
                consecutiveDegradedSamples = 0,
                consecutiveHealthySamples = healthyCount
            )
        }

        // GOOD tier: hold steady without oscillating
        return state.copy(
            consecutiveDegradedSamples = 0,
            consecutiveHealthySamples = 0
        )
    }
}
