package com.example.call

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.ui.theme.AlertRed
import com.example.ui.theme.BurgundyDark
import com.example.ui.theme.BurgundyPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldLight
import com.example.ui.theme.MatteBlackBackground
import com.example.ui.theme.MatteBlackSurface
import com.example.ui.theme.MatteBlackSurfaceVariant
import com.example.ui.theme.OnlineGreen
import com.example.ui.theme.OutlineGold
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextWhite
import org.webrtc.EglBase
import org.webrtc.RendererCommon
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoTrack

@Composable
fun LiveCallOverlay(
    callState: ActiveCallUiState,
    onAccept: () -> Unit,
    onDecline: () -> Unit,
    onEndCall: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleSpeaker: () -> Unit,
    onToggleVideo: () -> Unit,
    onSwitchCamera: () -> Unit,
    onDismissEnded: () -> Unit = {}
) {
    if (callState.phase == CallPhase.IDLE) return

    var showConnectionDetails by remember(callState.callSession?.callId) { mutableStateOf(false) }

    Dialog(
        onDismissRequest = { /* Keep active call open until explicit hangup or decline */ },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = false,
            dismissOnClickOutside = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            BurgundyDark,
                            Color(0xFF1F060D),
                            MatteBlackBackground,
                            MatteBlackBackground
                        )
                    )
                )
                .testTag("live_call_overlay")
        ) {
            // Full-screen Remote Video Stage if active video track is present
            if (callState.callType == "VIDEO" &&
                callState.eglContext != null &&
                callState.remoteVideoTrack != null
            ) {
                WebRtcVideoRenderer(
                    eglContext = callState.eglContext,
                    videoTrack = callState.remoteVideoTrack,
                    mirror = false,
                    isOverlay = false,
                    modifier = Modifier.fillMaxSize()
                )
                // Dark scrim top & bottom for clear readable controls
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.55f),
                                    Color.Transparent,
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.72f)
                                )
                            )
                        )
                )
            }

            // Local Picture-in-Picture Camera Preview
            if (callState.callType == "VIDEO" &&
                callState.isVideoEnabled &&
                callState.eglContext != null &&
                callState.localVideoTrack != null &&
                callState.phase != CallPhase.RINGING_INCOMING &&
                callState.phase != CallPhase.ENDED
            ) {
                Surface(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(top = 64.dp, end = 16.dp)
                        .width(108.dp)
                        .height(152.dp)
                        .border(2.dp, OutlineGold, RoundedCornerShape(16.dp)),
                    shape = RoundedCornerShape(16.dp),
                    color = MatteBlackSurface
                ) {
                    WebRtcVideoRenderer(
                        eglContext = callState.eglContext,
                        videoTrack = callState.localVideoTrack,
                        mirror = true,
                        isOverlay = true,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }

            // Main UI Chrome
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // Header with live Call State badge & peer status
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    val phaseLabel = when (callState.phase) {
                        CallPhase.CALLING -> if (callState.callType == "VIDEO") "CALLING • VIDEO" else "CALLING • VOICE"
                        CallPhase.RINGING_OUTGOING -> "RINGING..."
                        CallPhase.RINGING_INCOMING -> if (callState.callType == "VIDEO") "INCOMING VIDEO CALL" else "INCOMING VOICE CALL"
                        CallPhase.CONNECTING -> "CONNECTING..."
                        CallPhase.CONNECTED -> "CONNECTED • LIVE"
                        CallPhase.ENDED -> "CALL ENDED"
                        CallPhase.IDLE -> ""
                    }
                    val phaseTint = when (callState.phase) {
                        CallPhase.ENDED -> AlertRed
                        CallPhase.CALLING,
                        CallPhase.RINGING_OUTGOING,
                        CallPhase.CONNECTING -> GoldLight
                        else -> OnlineGreen
                    }
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = phaseTint.copy(alpha = 0.16f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, phaseTint.copy(alpha = 0.75f)),
                        modifier = Modifier.testTag("call_phase_badge")
                    ) {
                        Text(
                            text = phaseLabel,
                            color = phaseTint,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Text(
                        text = callState.peerName.ifBlank { "SOGO Member" },
                        color = TextWhite,
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    val subtitleText = if (callState.phase == CallPhase.CONNECTED && callState.durationSeconds > 0) {
                        "${callState.statusLabel} • ${formatCallDuration(callState.durationSeconds)}"
                    } else if (callState.phase == CallPhase.ENDED && callState.durationSeconds > 0) {
                        "${callState.statusLabel} • Duration ${formatCallDuration(callState.durationSeconds)}"
                    } else {
                        callState.statusLabel
                    }
                    Text(
                        text = subtitleText,
                        color = if (callState.phase == CallPhase.ENDED) AlertRed else GoldLight,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )

                    if (callState.phase == CallPhase.ENDED && !callState.errorMessage.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = callState.errorMessage,
                            color = TextMuted,
                            fontSize = 12.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.testTag("call_ended_error_text")
                        )
                    } else if (callState.phase != CallPhase.ENDED) {
                        Spacer(modifier = Modifier.height(8.dp))
                        ConnectionQualityPill(
                            callState = callState,
                            isExpanded = showConnectionDetails,
                            onToggleExpand = { showConnectionDetails = !showConnectionDetails }
                        )

                        if (callState.iceStatusLabel.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            val isNetworkWarning = callState.iceStatusLabel.contains("Offline", ignoreCase = true) ||
                                callState.iceStatusLabel.contains("No Internet", ignoreCase = true) ||
                                callState.iceStatusLabel.contains("Reconnect", ignoreCase = true)
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isNetworkWarning) {
                                    AlertRed.copy(alpha = 0.22f)
                                } else {
                                    MatteBlackSurfaceVariant.copy(alpha = 0.72f)
                                },
                                modifier = Modifier.testTag("call_ice_status_badge")
                            ) {
                                Text(
                                    text = callState.iceStatusLabel,
                                    color = if (isNetworkWarning) AlertRed else TextMuted,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }

                // Middle stage: Peer avatar behind optional expandable connection telemetry card
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    if (callState.remoteVideoTrack == null || callState.callType != "VIDEO" || callState.phase == CallPhase.ENDED) {
                        PulsingPeerAvatar(
                            peerName = callState.peerName,
                            peerPhotoUrl = callState.peerPhotoUrl,
                            isRinging = callState.phase == CallPhase.CALLING ||
                                callState.phase == CallPhase.RINGING_INCOMING ||
                                callState.phase == CallPhase.RINGING_OUTGOING
                        )
                    }

                    if (callState.phase != CallPhase.ENDED) {
                        androidx.compose.animation.AnimatedVisibility(
                            visible = showConnectionDetails,
                            modifier = Modifier.align(Alignment.TopCenter)
                        ) {
                            ConnectionStatsDiagnosticsCard(
                                callState = callState,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }
                    }
                }

                // Bottom Controls
                if (callState.phase == CallPhase.ENDED) {
                    Button(
                        onClick = onDismissEnded,
                        shape = RoundedCornerShape(24.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MatteBlackSurfaceVariant,
                            contentColor = TextWhite
                        ),
                        modifier = Modifier
                            .padding(bottom = 18.dp)
                            .height(50.dp)
                            .testTag("dismiss_ended_call_button")
                    ) {
                        Text("Close", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                } else if (callState.phase == CallPhase.RINGING_INCOMING) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 18.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(
                                onClick = onDecline,
                                modifier = Modifier
                                    .size(68.dp)
                                    .clip(CircleShape)
                                    .background(AlertRed)
                                    .testTag("decline_call_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CallEnd,
                                    contentDescription = "Reject Call",
                                    tint = TextWhite,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Reject", color = TextMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            IconButton(
                                onClick = onAccept,
                                modifier = Modifier
                                    .size(68.dp)
                                    .clip(CircleShape)
                                    .background(OnlineGreen)
                                    .testTag("accept_call_button")
                            ) {
                                Icon(
                                    imageVector = if (callState.callType == "VIDEO") {
                                        Icons.Default.Videocam
                                    } else {
                                        Icons.Default.Call
                                    },
                                    contentDescription = "Accept Free Call",
                                    tint = MatteBlackBackground,
                                    modifier = Modifier.size(30.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Accept", color = GoldLight, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onToggleMute,
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(if (callState.isMuted) AlertRed else MatteBlackSurfaceVariant)
                                .testTag("call_mute_button")
                        ) {
                            Icon(
                                imageVector = if (callState.isMuted) Icons.Default.MicOff else Icons.Default.Mic,
                                contentDescription = "Toggle Microphone",
                                tint = TextWhite
                            )
                        }

                        IconButton(
                            onClick = onToggleSpeaker,
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape)
                                .background(if (callState.isSpeakerOn) GoldAccent else MatteBlackSurfaceVariant)
                                .testTag("call_speaker_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = "Toggle Speaker",
                                tint = if (callState.isSpeakerOn) MatteBlackBackground else TextWhite
                            )
                        }

                        if (callState.callType == "VIDEO") {
                            IconButton(
                                onClick = onToggleVideo,
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(if (!callState.isVideoEnabled) AlertRed else MatteBlackSurfaceVariant)
                                    .testTag("call_video_toggle_button")
                            ) {
                                Icon(
                                    imageVector = if (callState.isVideoEnabled) Icons.Default.Videocam else Icons.Default.VideocamOff,
                                    contentDescription = "Toggle Camera",
                                    tint = TextWhite
                                )
                            }

                            IconButton(
                                onClick = onSwitchCamera,
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .background(MatteBlackSurfaceVariant)
                                    .testTag("call_switch_camera_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Cameraswitch,
                                    contentDescription = "Switch Camera",
                                    tint = TextWhite
                                )
                            }
                        }

                        IconButton(
                            onClick = onEndCall,
                            modifier = Modifier
                                .size(62.dp)
                                .clip(CircleShape)
                                .background(AlertRed)
                                .testTag("end_call_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.CallEnd,
                                contentDescription = "End Call",
                                tint = TextWhite,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PulsingPeerAvatar(
    peerName: String,
    peerPhotoUrl: String?,
    isRinging: Boolean
) {
    val transition = rememberInfiniteTransition(label = "ringPulse")
    val pulse by transition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (isRinging) 1.12f else 1.03f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseScale"
    )

    Box(contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .size(182.dp)
                .scale(pulse)
                .clip(CircleShape)
                .background(BurgundyPrimary.copy(alpha = 0.25f))
                .border(2.dp, OutlineGold.copy(alpha = 0.6f), CircleShape)
        )
        Box(
            modifier = Modifier
                .size(152.dp)
                .clip(CircleShape)
                .border(3.dp, GoldAccent, CircleShape)
        ) {
            if (!peerPhotoUrl.isNullOrBlank()) {
                AsyncImage(
                    model = peerPhotoUrl,
                    contentDescription = peerName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(BurgundyPrimary),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = peerName.take(1).ifBlank { "S" }.uppercase(),
                        color = GoldLight,
                        fontSize = 58.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun WebRtcVideoRenderer(
    eglContext: EglBase.Context,
    videoTrack: VideoTrack,
    mirror: Boolean,
    isOverlay: Boolean,
    modifier: Modifier = Modifier
) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            SurfaceViewRenderer(context).apply {
                init(eglContext, null)
                setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FILL)
                setEnableHardwareScaler(true)
                setMirror(mirror)
                setZOrderMediaOverlay(isOverlay)
                tag = null
            }
        },
        update = { view ->
            val previousTrack = view.tag as? VideoTrack
            if (previousTrack !== videoTrack) {
                runCatching { previousTrack?.removeSink(view) }
                runCatching { videoTrack.addSink(view) }
                view.tag = videoTrack
            }
        },
        onRelease = { view ->
            val previousTrack = view.tag as? VideoTrack
            runCatching { previousTrack?.removeSink(view) }
            view.tag = null
            runCatching { view.release() }
        }
    )
}

@Composable
private fun ConnectionQualityPill(
    callState: ActiveCallUiState,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit
) {
    val tier = callState.connectionTier
    val transport = callState.deviceNetwork.transportType
    val tint = connectionTierColor(tier)

    val icon = when {
        tier == ConnectionQualityTier.NO_INTERNET -> Icons.Default.WifiOff
        transport == NetworkTransportType.WIFI -> Icons.Default.Wifi
        transport == NetworkTransportType.MOBILE_DATA -> Icons.Default.SignalCellularAlt
        else -> Icons.Default.NetworkCheck
    }

    val summaryText = buildString {
        append(tier.label)
        if (tier != ConnectionQualityTier.NO_INTERNET && transport != NetworkTransportType.NONE) {
            append(" • ")
            append(transport.label)
        }
        callState.mediaStats.rttMs?.let { rtt ->
            append(" • ${rtt}ms")
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = tint.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.7f)),
        modifier = Modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onToggleExpand)
            .testTag("connection_quality_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = "Connection status ${tier.label}",
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = summaryText,
                color = tint,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
            Icon(
                imageVector = if (isExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = if (isExpanded) "Hide network details" else "Show network details",
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun ConnectionStatsDiagnosticsCard(
    callState: ActiveCallUiState,
    modifier: Modifier = Modifier
) {
    val stats = callState.mediaStats
    val device = callState.deviceNetwork
    val tierColor = connectionTierColor(callState.connectionTier)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MatteBlackSurface.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, OutlineGold.copy(alpha = 0.35f)),
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 360.dp)
            .testTag("connection_stats_panel")
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Device Internet",
                    color = TextMuted,
                    fontSize = 11.sp
                )
                Text(
                    text = device.deviceStatusLabel,
                    color = if (device.isOnlineWithInternet) OnlineGreen else AlertRed,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.testTag("stats_device_internet_value")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Media Call Quality",
                    color = TextMuted,
                    fontSize = 11.sp
                )
                Text(
                    text = stats.mediaQualityTier.label,
                    color = tierColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("stats_media_quality_value")
                )
            }

            Text(
                text = stats.mediaQualityNote,
                color = TextMuted,
                fontSize = 10.sp,
                lineHeight = 13.sp
            )

            HorizontalDivider(color = OutlineGold.copy(alpha = 0.18f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StatMetricItem(
                    label = "RTT Latency",
                    value = stats.rttMs?.let { "$it ms" } ?: "--",
                    modifier = Modifier.weight(1f)
                )
                StatMetricItem(
                    label = "Jitter",
                    value = stats.jitterMs?.let { "$it ms" } ?: "--",
                    modifier = Modifier.weight(1f)
                )
                StatMetricItem(
                    label = "Packet Loss",
                    value = stats.formattedPacketLoss,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val throughputText = if (stats.uploadKbps != null || stats.downloadKbps != null) {
                    "↑${stats.uploadKbps ?: 0} / ↓${stats.downloadKbps ?: 0} kbps"
                } else if (device.estimatedUpstreamKbps != null || device.estimatedDownstreamKbps != null) {
                    "Est ↑${device.estimatedUpstreamKbps ?: 0} / ↓${device.estimatedDownstreamKbps ?: 0} kbps"
                } else {
                    "--"
                }
                StatMetricItem(
                    label = "Bandwidth",
                    value = throughputText,
                    modifier = Modifier.weight(1.3f)
                )
                StatMetricItem(
                    label = "ICE State",
                    value = callState.iceConnectionState.ifBlank { "NEW" },
                    modifier = Modifier.weight(0.9f)
                )
            }

            val routeText = stats.selectedCandidatePairSummary.ifBlank {
                callState.iceStatusLabel.ifBlank { "Negotiating" }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StatMetricItem(
                    label = "ICE Route",
                    value = routeText,
                    modifier = Modifier.weight(1.2f)
                )
                StatMetricItem(
                    label = if (callState.callType == "VIDEO") "Video" else "Audio",
                    value = if (callState.callType == "VIDEO") {
                        "${stats.videoResolutionLabel} (${stats.adaptiveVideoProfile.label})"
                    } else {
                        listOfNotNull(
                            stats.audioCodec,
                            stats.audioKbps?.let { "$it kbps" }
                        ).joinToString(" • ").ifBlank { "Voice Only" }
                    },
                    modifier = Modifier.weight(1.2f)
                )
            }

            if (callState.callType == "VIDEO" && (!stats.audioCodec.isNullOrBlank() || stats.audioKbps != null)) {
                Text(
                    text = "Audio: ${listOfNotNull(stats.audioCodec, stats.audioKbps?.let { "$it kbps" }).joinToString(" • ")} (Prioritized)",
                    color = GoldLight,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }
}

@Composable
private fun StatMetricItem(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.padding(end = 4.dp)) {
        Text(
            text = label,
            color = TextMuted,
            fontSize = 9.sp
        )
        Text(
            text = value,
            color = TextWhite,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

private fun connectionTierColor(tier: ConnectionQualityTier): Color = when (tier) {
    ConnectionQualityTier.EXCELLENT,
    ConnectionQualityTier.GOOD -> OnlineGreen
    ConnectionQualityTier.FAIR -> GoldLight
    ConnectionQualityTier.POOR,
    ConnectionQualityTier.NO_INTERNET -> AlertRed
}

private fun formatCallDuration(totalSeconds: Int): String {
    val mins = totalSeconds / 60
    val secs = totalSeconds % 60
    return "%02d:%02d".format(mins, secs)
}
