package com.example.call

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.example.ui.theme.SogoChatTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LiveCallOverlayConnectionUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun liveCallOverlay_displaysQualityBadgeAndExpandsTelemetryCard() {
        val state = ActiveCallUiState(
            phase = CallPhase.CONNECTED,
            callType = "VIDEO",
            peerName = "Camille",
            statusLabel = "Connected • Free P2P Call",
            durationSeconds = 45,
            iceStatusLabel = "STUN NAT (srflx) ↔ TURN Relay (relay) • UDP",
            iceConnectionState = "CONNECTED",
            connectionTier = ConnectionQualityTier.EXCELLENT,
            deviceNetwork = DeviceNetworkSnapshot(
                isNetworkAvailable = true,
                hasValidatedInternet = true,
                transportType = NetworkTransportType.MOBILE_DATA,
                isMetered = true
            ),
            mediaStats = CallMediaStatsSnapshot(
                rttMs = 54,
                jitterMs = 8,
                packetLossPercent = 0.2,
                uploadKbps = 340,
                downloadKbps = 480,
                audioKbps = 32,
                audioCodec = "opus",
                videoWidth = 640,
                videoHeight = 480,
                videoFps = 24,
                iceConnectionState = "CONNECTED",
                selectedCandidatePairSummary = "STUN NAT (srflx) ↔ TURN Relay (relay) • UDP",
                usingTurnRelay = true,
                hasMeasuredMediaStats = true,
                mediaQualityTier = ConnectionQualityTier.EXCELLENT,
                mediaQualityNote = "Low latency & minimal packet loss on Mobile Data.",
                adaptiveVideoProfile = AdaptiveVideoProfile.HIGH
            )
        )

        composeRule.setContent {
            SogoChatTheme {
                LiveCallOverlay(
                    callState = state,
                    onAccept = {},
                    onDecline = {},
                    onEndCall = {},
                    onToggleMute = {},
                    onToggleSpeaker = {},
                    onToggleVideo = {},
                    onSwitchCamera = {}
                )
            }
        }

        composeRule.onNodeWithTag("connection_quality_pill").assertIsDisplayed()
        composeRule.onNodeWithText("Excellent • Mobile Data • 54ms").assertIsDisplayed()

        // Tap quality pill to expand real telemetry details
        composeRule.onNodeWithTag("connection_quality_pill").performClick()
        composeRule.onNodeWithTag("connection_stats_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("stats_device_internet_value").assertIsDisplayed()
        composeRule.onNodeWithTag("stats_media_quality_value").assertIsDisplayed()
        composeRule.onNodeWithText("54 ms").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("8 ms").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("0.2%").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("↑340 / ↓480 kbps").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun liveCallOverlay_showsNoInternetBadgeSeparatelyFromMediaState() {
        val offlineState = ActiveCallUiState(
            phase = CallPhase.CONNECTED,
            callType = "AUDIO",
            peerName = "Marco",
            statusLabel = "Network lost — waiting to reconnect...",
            iceStatusLabel = "No Internet — Waiting for Network",
            iceConnectionState = "DISCONNECTED",
            connectionTier = ConnectionQualityTier.NO_INTERNET,
            deviceNetwork = DeviceNetworkSnapshot(
                isNetworkAvailable = false,
                hasValidatedInternet = false,
                transportType = NetworkTransportType.NONE
            ),
            mediaStats = CallMediaStatsSnapshot(
                iceConnectionState = "DISCONNECTED",
                mediaQualityTier = ConnectionQualityTier.NO_INTERNET,
                mediaQualityNote = "No active network interface detected."
            )
        )

        composeRule.setContent {
            SogoChatTheme {
                LiveCallOverlay(
                    callState = offlineState,
                    onAccept = {},
                    onDecline = {},
                    onEndCall = {},
                    onToggleMute = {},
                    onToggleSpeaker = {},
                    onToggleVideo = {},
                    onSwitchCamera = {}
                )
            }
        }

        composeRule.onNodeWithTag("connection_quality_pill").assertIsDisplayed()
        composeRule.onNodeWithText("No Internet").assertIsDisplayed()
        composeRule.onNodeWithTag("connection_quality_pill").performClick()
        composeRule.onNodeWithText("No Network").assertIsDisplayed()
    }
}
