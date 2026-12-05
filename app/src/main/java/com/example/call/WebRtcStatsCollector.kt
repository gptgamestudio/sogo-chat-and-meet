package com.example.call

import android.util.Log
import org.webrtc.CameraVideoCapturer
import org.webrtc.PeerConnection
import org.webrtc.RTCStatsReport
import org.webrtc.RtpParameters
import org.webrtc.RtpSender
import kotlin.math.roundToInt

/**
 * Lightweight neutral representation of an RTCStats entry so telemetry parsing and delta
 * math can be unit-tested cleanly on JVM without loading native libwebrtc binaries.
 */
data class RawRtcStatEntry(
    val id: String,
    val type: String,
    val timestampUs: Double,
    val members: Map<String, Any?>
)

/**
 * Tracks real WebRTC stats across polls to compute accurate upload/download bitrates,
 * RTT, jitter, packet loss, and redacted candidate-pair routing without exposing IP addresses.
 */
class WebRtcStatsTracker {

    private var prevTimestampUs: Double? = null
    private var prevTotalBytesSent: Long = 0L
    private var prevTotalBytesReceived: Long = 0L
    private var prevAudioBytesSent: Long = 0L
    private var prevAudioBytesReceived: Long = 0L
    private var prevVideoBytesSent: Long = 0L
    private var prevVideoBytesReceived: Long = 0L

    fun reset() {
        prevTimestampUs = null
        prevTotalBytesSent = 0L
        prevTotalBytesReceived = 0L
        prevAudioBytesSent = 0L
        prevAudioBytesReceived = 0L
        prevVideoBytesSent = 0L
        prevVideoBytesReceived = 0L
    }

    fun parseReport(
        report: RTCStatsReport,
        deviceNetwork: DeviceNetworkSnapshot,
        iceConnectionState: String,
        adaptiveVideoProfile: AdaptiveVideoProfile
    ): CallMediaStatsSnapshot {
        val entries = report.statsMap.values.map { stat ->
            RawRtcStatEntry(
                id = stat.id,
                type = stat.type,
                timestampUs = stat.timestampUs,
                members = stat.members
            )
        }
        return parseEntries(
            reportTimestampUs = report.timestampUs,
            entries = entries,
            deviceNetwork = deviceNetwork,
            iceConnectionState = iceConnectionState,
            adaptiveVideoProfile = adaptiveVideoProfile
        )
    }

    fun parseEntries(
        reportTimestampUs: Double,
        entries: List<RawRtcStatEntry>,
        deviceNetwork: DeviceNetworkSnapshot,
        iceConnectionState: String,
        adaptiveVideoProfile: AdaptiveVideoProfile
    ): CallMediaStatsSnapshot {
        val byId = entries.associateBy { it.id }

        val transportSelectedPairId = entries
            .firstOrNull { it.type == "transport" }
            ?.members
            ?.get("selectedCandidatePairId") as? String

        val activePair = transportSelectedPairId?.let { byId[it] }
            ?: entries.firstOrNull {
                it.type == "candidate-pair" &&
                    it.members["nominated"] == true &&
                    (it.members["state"] as? String) == "succeeded"
            }
            ?: entries.firstOrNull {
                it.type == "candidate-pair" && (it.members["state"] as? String) == "succeeded"
            }

        var rttMs = activePair?.members?.doubleValue("currentRoundTripTime")
            ?.takeIf { it >= 0.0 }
            ?.let { (it * 1000.0).roundToInt() }

        val localCandId = activePair?.members?.get("localCandidateId") as? String
        val remoteCandId = activePair?.members?.get("remoteCandidateId") as? String
        val localCand = localCandId?.let { byId[it] }
        val remoteCand = remoteCandId?.let { byId[it] }

        val localType = localCand?.members?.get("candidateType") as? String
        val remoteType = remoteCand?.members?.get("candidateType") as? String
        val protocol = ((localCand?.members?.get("protocol") as? String)
            ?: (remoteCand?.members?.get("protocol") as? String))
            ?.uppercase()

        val usingRelay = localType.equals("relay", ignoreCase = true) ||
            remoteType.equals("relay", ignoreCase = true)

        val candidateSummary = buildRedactedCandidateSummary(localType, remoteType, protocol)

        var totalPacketsReceived = 0L
        var totalPacketsLost = 0L
        var maxJitterMs: Int? = null
        var inboundAudioBytes = 0L
        var inboundVideoBytes = 0L
        var outboundAudioBytes = 0L
        var outboundVideoBytes = 0L

        var audioCodec: String? = null
        var videoCodec: String? = null
        var videoWidth: Int? = null
        var videoHeight: Int? = null
        var videoFps: Int? = null

        entries.forEach { stat ->
            val m = stat.members
            val kind = (m["kind"] as? String) ?: (m["mediaType"] as? String)
            when (stat.type) {
                "inbound-rtp" -> {
                    val bytes = m.longValue("bytesReceived") ?: 0L
                    val pktsRx = m.longValue("packetsReceived") ?: 0L
                    val pktsLost = (m.longValue("packetsLost") ?: 0L).coerceAtLeast(0L)
                    totalPacketsReceived += pktsRx
                    totalPacketsLost += pktsLost

                    val jitter = m.doubleValue("jitter")?.takeIf { it >= 0.0 }?.let { (it * 1000.0).roundToInt() }
                    if (jitter != null) {
                        maxJitterMs = maxOf(maxJitterMs ?: 0, jitter)
                    }

                    val codecName = (m["codecId"] as? String)?.let { byId[it]?.members?.get("mimeType") as? String }
                        ?.substringAfter('/')

                    if (kind == "audio") {
                        inboundAudioBytes += bytes
                        if (audioCodec == null && !codecName.isNullOrBlank()) audioCodec = codecName
                    } else if (kind == "video") {
                        inboundVideoBytes += bytes
                        if (videoCodec == null && !codecName.isNullOrBlank()) videoCodec = codecName
                        val w = m.intValue("frameWidth")
                        val h = m.intValue("frameHeight")
                        val fps = m.doubleValue("framesPerSecond")?.roundToInt()
                        if (w != null && h != null && w > 0 && h > 0) {
                            videoWidth = w
                            videoHeight = h
                        }
                        if (fps != null && fps > 0) {
                            videoFps = fps
                        }
                    }
                }

                "outbound-rtp" -> {
                    val bytes = m.longValue("bytesSent") ?: 0L
                    val codecName = (m["codecId"] as? String)?.let { byId[it]?.members?.get("mimeType") as? String }
                        ?.substringAfter('/')
                    if (kind == "audio") {
                        outboundAudioBytes += bytes
                        if (audioCodec == null && !codecName.isNullOrBlank()) audioCodec = codecName
                    } else if (kind == "video") {
                        outboundVideoBytes += bytes
                        if (videoCodec == null && !codecName.isNullOrBlank()) videoCodec = codecName
                        if (videoWidth == null || videoHeight == null) {
                            val w = m.intValue("frameWidth")
                            val h = m.intValue("frameHeight")
                            if (w != null && h != null && w > 0 && h > 0) {
                                videoWidth = w
                                videoHeight = h
                            }
                        }
                        if (videoFps == null) {
                            val fps = m.doubleValue("framesPerSecond")?.roundToInt()
                            if (fps != null && fps > 0) videoFps = fps
                        }
                    }
                }

                "remote-inbound-rtp" -> {
                    if (rttMs == null) {
                        rttMs = m.doubleValue("roundTripTime")
                            ?.takeIf { it >= 0.0 }
                            ?.let { (it * 1000.0).roundToInt() }
                    }
                    if (maxJitterMs == null) {
                        val jitter = m.doubleValue("jitter")?.takeIf { it >= 0.0 }?.let { (it * 1000.0).roundToInt() }
                        if (jitter != null) maxJitterMs = jitter
                    }
                }
            }
        }

        val packetLossPercent: Double? = if (totalPacketsReceived + totalPacketsLost > 0L) {
            (totalPacketsLost.toDouble() * 100.0) / (totalPacketsReceived + totalPacketsLost).toDouble()
        } else {
            null
        }

        val totalSent = outboundAudioBytes + outboundVideoBytes
        val totalReceived = inboundAudioBytes + inboundVideoBytes
        val audioTotal = outboundAudioBytes + inboundAudioBytes
        val videoTotal = outboundVideoBytes + inboundVideoBytes

        val effectiveTs = reportTimestampUs.takeIf { it > 0.0 }
            ?: entries.maxOfOrNull { it.timestampUs }?.takeIf { it > 0.0 }
            ?: 0.0

        var uploadKbps: Int? = null
        var downloadKbps: Int? = null
        var audioKbps: Int? = null
        var videoKbps: Int? = null

        val lastTs = prevTimestampUs
        if (lastTs != null && effectiveTs > lastTs) {
            val dtSec = (effectiveTs - lastTs) / 1_000_000.0
            if (dtSec >= 0.2) {
                uploadKbps = (((totalSent - prevTotalBytesSent).coerceAtLeast(0L) * 8.0) / (dtSec * 1000.0)).roundToInt()
                downloadKbps = (((totalReceived - prevTotalBytesReceived).coerceAtLeast(0L) * 8.0) / (dtSec * 1000.0)).roundToInt()
                audioKbps = (((audioTotal - (prevAudioBytesSent + prevAudioBytesReceived)).coerceAtLeast(0L) * 8.0) / (dtSec * 1000.0)).roundToInt()
                videoKbps = (((videoTotal - (prevVideoBytesSent + prevVideoBytesReceived)).coerceAtLeast(0L) * 8.0) / (dtSec * 1000.0)).roundToInt()
            }
        }

        if (effectiveTs > 0.0) {
            prevTimestampUs = effectiveTs
            prevTotalBytesSent = totalSent
            prevTotalBytesReceived = totalReceived
            prevAudioBytesSent = outboundAudioBytes
            prevAudioBytesReceived = inboundAudioBytes
            prevVideoBytesSent = outboundVideoBytes
            prevVideoBytesReceived = inboundVideoBytes
        }

        val hasMeasuredMedia = rttMs != null || maxJitterMs != null || packetLossPercent != null ||
            (totalPacketsReceived > 0L) || (totalSent > 0L)

        val (tier, note) = ConnectionQualityEvaluator.classifyConnectionQuality(
            deviceNetwork = deviceNetwork,
            rttMs = rttMs,
            jitterMs = maxJitterMs,
            packetLossPercent = packetLossPercent,
            iceConnectionState = iceConnectionState,
            hasMeasuredMediaStats = hasMeasuredMedia
        )

        return CallMediaStatsSnapshot(
            rttMs = rttMs,
            jitterMs = maxJitterMs,
            packetLossPercent = packetLossPercent,
            uploadKbps = uploadKbps,
            downloadKbps = downloadKbps,
            audioKbps = audioKbps,
            audioCodec = audioCodec,
            videoKbps = videoKbps,
            videoWidth = videoWidth,
            videoHeight = videoHeight,
            videoFps = videoFps,
            videoCodec = videoCodec,
            iceConnectionState = iceConnectionState,
            selectedCandidatePairSummary = candidateSummary,
            usingTurnRelay = usingRelay,
            hasMeasuredMediaStats = hasMeasuredMedia,
            mediaQualityTier = tier,
            mediaQualityNote = note,
            adaptiveVideoProfile = adaptiveVideoProfile
        )
    }

    companion object {
        internal fun buildRedactedCandidateSummary(
            localType: String?,
            remoteType: String?,
            protocol: String?
        ): String {
            if (localType.isNullOrBlank() && remoteType.isNullOrBlank()) return ""
            val localLabel = formatCandidateType(localType)
            val remoteLabel = formatCandidateType(remoteType)
            val protoSuffix = protocol?.takeIf { it.isNotBlank() }?.let { " • $it" }.orEmpty()
            return "$localLabel ↔ $remoteLabel$protoSuffix"
        }

        private fun formatCandidateType(type: String?): String = when (type?.lowercase()) {
            "host" -> "Direct (host)"
            "srflx" -> "STUN NAT (srflx)"
            "prflx" -> "Peer Reflex (prflx)"
            "relay" -> "TURN Relay (relay)"
            else -> "ICE"
        }

        private fun Map<String, Any?>.doubleValue(key: String): Double? = when (val v = this[key]) {
            is Number -> v.toDouble()
            is String -> v.toDoubleOrNull()
            else -> null
        }

        private fun Map<String, Any?>.longValue(key: String): Long? = when (val v = this[key]) {
            is Number -> v.toLong()
            is String -> v.toLongOrNull()
            else -> null
        }

        private fun Map<String, Any?>.intValue(key: String): Int? = when (val v = this[key]) {
            is Number -> v.toInt()
            is String -> v.toIntOrNull()
            else -> null
        }
    }
}

/**
 * Applies adaptive video bitrate/resolution targets to PeerConnection senders while strictly
 * preserving higher network & bitrate priority for the audio sender.
 */
object AdaptiveVideoController {
    private const val TAG = "SogoAdaptiveVideo"

    fun prioritizeAudioSender(peerConnection: PeerConnection) {
        val audioSender = peerConnection.senders.firstOrNull { it.track()?.kind() == "audio" } ?: return
        runCatching {
            val params = audioSender.parameters
            params.encodings.forEach { enc ->
                enc.bitratePriority = 2.0
                enc.networkPriority = 3
            }
            audioSender.parameters = params
        }.onFailure {
            Log.w(TAG, "Unable to set audio sender priority: ${it.message}")
        }
    }

    fun applyVideoProfile(
        peerConnection: PeerConnection,
        videoCapturer: CameraVideoCapturer?,
        profile: AdaptiveVideoProfile,
        previousProfile: AdaptiveVideoProfile?
    ) {
        val videoSender: RtpSender? = peerConnection.senders.firstOrNull { it.track()?.kind() == "video" }
        if (videoSender != null) {
            runCatching {
                val params = videoSender.parameters
                params.degradationPreference = RtpParameters.DegradationPreference.BALANCED
                params.encodings.forEach { enc ->
                    enc.bitratePriority = 1.0
                    enc.networkPriority = 1
                    enc.maxBitrateBps = profile.maxBitrateBps
                    enc.minBitrateBps = profile.minBitrateBps
                    enc.maxFramerate = profile.maxFramerate
                    enc.scaleResolutionDownBy = profile.scaleResolutionDownBy
                }
                videoSender.parameters = params
            }.onFailure {
                Log.w(TAG, "Unable to update video RtpParameters: ${it.message}")
            }
        }

        // Also gently inform PeerConnection BWE ceiling without capping audio below safe floor
        runCatching {
            peerConnection.setBitrate(
                profile.minBitrateBps + 32_000,
                null,
                profile.maxBitrateBps + 64_000
            )
        }

        if (videoCapturer != null &&
            (previousProfile == null ||
                previousProfile.captureWidth != profile.captureWidth ||
                previousProfile.captureHeight != profile.captureHeight ||
                previousProfile.maxFramerate != profile.maxFramerate)
        ) {
            runCatching {
                videoCapturer.changeCaptureFormat(
                    profile.captureWidth,
                    profile.captureHeight,
                    profile.maxFramerate
                )
            }
        }
    }
}
