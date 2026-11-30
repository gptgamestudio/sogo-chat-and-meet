package com.example.call

import android.content.Context
import com.example.BuildConfig
import com.example.R
import org.webrtc.PeerConnection

data class IceEndpointSpec(
    val urls: List<String>,
    val username: String? = null,
    val credential: String? = null,
    val isTurn: Boolean = false
)

data class ResolvedIceConfiguration(
    val endpoints: List<IceEndpointSpec>,
    val hasConfiguredTurnRelay: Boolean,
    val stunEndpointCount: Int,
    val turnEndpointCount: Int,
    val redactedSummary: String,
    val diagnosticNote: String? = null
)

object IceServerConfig {

    val DEFAULT_STUN_URLS: List<String> = listOf(
        "stun:stun.l.google.com:19302",
        "stun:stun1.l.google.com:19302",
        "stun:stun2.l.google.com:19302",
        "stun:stun3.l.google.com:19302",
        "stun:stun4.l.google.com:19302"
    )

    fun resolveFromBuildConfig(context: Context): ResolvedIceConfiguration {
        val buildConfigUrl = BuildConfig.WEBRTC_TURN_URL
        val buildConfigUser = BuildConfig.WEBRTC_TURN_USERNAME
        val buildConfigCred = BuildConfig.WEBRTC_TURN_CREDENTIAL

        val fallbackUrl = if (isPlaceholderOrBlank(buildConfigUrl)) {
            runCatching { context.getString(R.string.webrtc_turn_url) }.getOrDefault("")
        } else {
            ""
        }
        val fallbackUser = if (isPlaceholderOrBlank(buildConfigUser)) {
            runCatching { context.getString(R.string.webrtc_turn_username) }.getOrDefault("")
        } else {
            ""
        }
        val fallbackCred = if (isPlaceholderOrBlank(buildConfigCred)) {
            runCatching { context.getString(R.string.webrtc_turn_credential) }.getOrDefault("")
        } else {
            ""
        }

        return resolveFromInputs(
            rawTurnUrls = if (!isPlaceholderOrBlank(buildConfigUrl)) buildConfigUrl else fallbackUrl,
            rawUsername = if (!isPlaceholderOrBlank(buildConfigUser)) buildConfigUser else fallbackUser,
            rawCredential = if (!isPlaceholderOrBlank(buildConfigCred)) buildConfigCred else fallbackCred
        )
    }

    fun resolveFromInputs(
        rawTurnUrls: String?,
        rawUsername: String?,
        rawCredential: String?
    ): ResolvedIceConfiguration {
        val endpoints = mutableListOf<IceEndpointSpec>()
        val seenUrls = linkedSetOf<String>()

        DEFAULT_STUN_URLS.forEach { stunUrl ->
            if (seenUrls.add(stunUrl)) {
                endpoints += IceEndpointSpec(urls = listOf(stunUrl), isTurn = false)
            }
        }

        val cleanUrlsRaw = rawTurnUrls?.trim().orEmpty()
        val cleanUser = rawUsername?.trim().orEmpty()
        val cleanCred = rawCredential?.trim().orEmpty()

        val hasUrlInput = !isPlaceholderOrBlank(cleanUrlsRaw)
        val hasUser = !isPlaceholderOrBlank(cleanUser)
        val hasCred = !isPlaceholderOrBlank(cleanCred)

        val validTurnUrls = mutableListOf<String>()
        val extraStunUrls = mutableListOf<String>()
        var rejectedMalformedCount = 0

        if (hasUrlInput) {
            cleanUrlsRaw
                .split(',', ';', '\n', '\r')
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .forEach { candidate ->
                    val lower = candidate.lowercase()
                    when {
                        (lower.startsWith("turn:") || lower.startsWith("turns:")) &&
                            isValidIceHostUri(candidate) -> {
                            if (seenUrls.add(candidate)) {
                                validTurnUrls += candidate
                            }
                        }
                        (lower.startsWith("stun:") || lower.startsWith("stuns:")) &&
                            isValidIceHostUri(candidate) -> {
                            if (seenUrls.add(candidate)) {
                                extraStunUrls += candidate
                            }
                        }
                        else -> rejectedMalformedCount++
                    }
                }
        }

        extraStunUrls.forEach { stunUrl ->
            endpoints += IceEndpointSpec(urls = listOf(stunUrl), isTurn = false)
        }

        var diagnosticNote: String? = null
        if (rejectedMalformedCount > 0) {
            diagnosticNote = "Ignored $rejectedMalformedCount invalid ICE URL(s)."
        }

        val addedTurnUrls = mutableListOf<String>()
        if (validTurnUrls.isNotEmpty()) {
            if (hasUser && hasCred) {
                endpoints += IceEndpointSpec(
                    urls = validTurnUrls.toList(),
                    username = cleanUser,
                    credential = cleanCred,
                    isTurn = true
                )
                addedTurnUrls += validTurnUrls
            } else {
                diagnosticNote = "TURN URL configured without valid username/credential; using STUN fallback."
            }
        } else if (hasUrlInput && rejectedMalformedCount > 0) {
            diagnosticNote = "No valid turn:/turns: URI found; using STUN fallback."
        }

        val stunCount = DEFAULT_STUN_URLS.size + extraStunUrls.size
        val turnCount = addedTurnUrls.size
        val redactedHosts = addedTurnUrls.joinToString(", ") { sanitizeUrlForLog(it) }
        val summary = if (turnCount > 0) {
            "STUN ($stunCount) + TURN ($turnCount: $redactedHosts)"
        } else {
            "STUN ($stunCount) • TURN unconfigured"
        }

        return ResolvedIceConfiguration(
            endpoints = endpoints,
            hasConfiguredTurnRelay = turnCount > 0,
            stunEndpointCount = stunCount,
            turnEndpointCount = turnCount,
            redactedSummary = summary,
            diagnosticNote = diagnosticNote
        )
    }

    fun buildIceServers(config: ResolvedIceConfiguration): List<PeerConnection.IceServer> {
        return config.endpoints.map { spec ->
            val builder = if (spec.urls.size == 1) {
                PeerConnection.IceServer.builder(spec.urls.first())
            } else {
                PeerConnection.IceServer.builder(spec.urls)
            }
            if (spec.isTurn) {
                spec.username?.let { builder.setUsername(it) }
                spec.credential?.let { builder.setPassword(it) }
                builder.setTlsCertPolicy(PeerConnection.TlsCertPolicy.TLS_CERT_POLICY_SECURE)
            }
            builder.createIceServer()
        }
    }

    fun buildRtcConfiguration(config: ResolvedIceConfiguration): PeerConnection.RTCConfiguration {
        return PeerConnection.RTCConfiguration(buildIceServers(config)).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
            iceTransportsType = PeerConnection.IceTransportsType.ALL
            bundlePolicy = PeerConnection.BundlePolicy.MAXBUNDLE
            rtcpMuxPolicy = PeerConnection.RtcpMuxPolicy.REQUIRE
        }
    }

    internal fun isPlaceholderOrBlank(raw: String?): Boolean {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return true
        val upper = value.uppercase()
        return upper.endsWith("_DEFAULT_VALUE") ||
            upper.startsWith("YOUR_") ||
            upper.startsWith("MY_") ||
            upper.startsWith("REPLACE_") ||
            upper.startsWith("CHANGE_ME") ||
            upper.startsWith("<")
    }

    private fun isValidIceHostUri(uri: String): Boolean {
        val afterColon = uri.substringAfter(':', "").trim()
        if (afterColon.isEmpty() || afterColon.contains(' ')) return false
        val hostPort = afterColon.substringBefore('?')
        return hostPort.isNotBlank() && !hostPort.startsWith(":")
    }

    internal fun sanitizeUrlForLog(uri: String): String {
        val scheme = uri.substringBefore(':', "turn")
        val withoutQuery = uri.substringAfter(':', "").substringBefore('?')
        val query = uri.substringAfter('?', "")
        val transport = query.split('&')
            .firstOrNull { it.startsWith("transport=", ignoreCase = true) }
            ?.let { "?$it" }
            .orEmpty()
        return "$scheme:$withoutQuery$transport"
    }
}
