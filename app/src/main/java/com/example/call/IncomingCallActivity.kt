package com.example.call

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import androidx.lifecycle.lifecycleScope
import coil.compose.AsyncImage
import com.example.data.preferences.AppPreferencesStore
import com.example.data.repository.SogoRepository
import com.example.ui.auth.isGoogleAuthenticatedUser
import com.example.ui.theme.AlertRed
import com.example.ui.theme.BurgundyDark
import com.example.ui.theme.BurgundyPrimary
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.GoldLight
import com.example.ui.theme.MatteBlackBackground
import com.example.ui.theme.OnlineGreen
import com.example.ui.theme.SogoChatTheme
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextWhite
import com.example.ui.theme.ThemeMode
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicBoolean

class IncomingCallActivity : ComponentActivity() {

    private var activePayload: IncomingCallPushPayload? = null
    private var sessionWatcherJob: Job? = null
    private val isHandlingUserDecision = AtomicBoolean(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        configureLockscreenVisibility()

        val payload = extractPayloadFromIntent(intent)
        val currentUser = Firebase.auth.currentUser
        if (payload == null || !isGoogleAuthenticatedUser(currentUser) || currentUser?.uid != payload.recipientId) {
            finishAndRemoveTaskSafely()
            return
        }
        activePayload = payload

        CallRingtonePlayer.shared(this).startIncomingCallRingtone(
            callId = payload.callId,
            callType = payload.callType
        )
        startLiveSessionMonitor(payload)

        setContent {
            val prefsStore = AppPreferencesStore(applicationContext)
            val themeMode by prefsStore.themeMode.collectAsState(initial = ThemeMode.DARK)
            val ringtoneStatus by CallRingtonePlayer.shared(applicationContext).playbackState.collectAsState()

            SogoChatTheme(themeMode = themeMode) {
                BackHandler(enabled = true) {
                    // Keep call alert on screen until answered, declined, or timed out.
                }
                IncomingCallFullScreenContent(
                    callerName = payload.callerName,
                    callerPhotoUrl = payload.callerPhotoUrl,
                    callType = payload.callType,
                    ringtoneStatus = ringtoneStatus,
                    onAccept = { handleAcceptCall(payload) },
                    onDecline = { handleDeclineCall(payload) }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val newPayload = extractPayloadFromIntent(intent) ?: return
        val prev = activePayload
        if (prev != null && prev.callId != newPayload.callId) {
            activePayload = newPayload
            CallRingtonePlayer.shared(this).startIncomingCallRingtone(
                callId = newPayload.callId,
                callType = newPayload.callType
            )
            startLiveSessionMonitor(newPayload)
        }
    }

    override fun onDestroy() {
        sessionWatcherJob?.cancel()
        sessionWatcherJob = null
        if (!isChangingConfigurations) {
            activePayload?.callId?.let { callId ->
                if (!isHandlingUserDecision.get()) {
                    // Do not leave endless ringtone orphaned if Activity destroyed by caller cancel/OS
                    CallRingtonePlayer.shared(this).stopIfCallMatches(callId)
                }
            }
        }
        super.onDestroy()
    }

    private fun configureLockscreenVisibility() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    private fun startLiveSessionMonitor(payload: IncomingCallPushPayload) {
        sessionWatcherJob?.cancel()
        sessionWatcherJob = lifecycleScope.launch {
            val repo = SogoRepository(
                db = SogoRepository.getFirestoreInstance(applicationContext),
                auth = Firebase.auth
            )
            // Observe call sessions live so caller cancel or accept-elsewhere dismisses lockscreen immediately
            launch {
                runCatching {
                    repo.observeCallSessions().collect { sessions ->
                        val session = sessions.firstOrNull { it.callId == payload.callId }
                        if (session != null && session.status != "RINGING") {
                            dismissFromRemoteState(payload.callId)
                        }
                    }
                }
            }
            // Initial remote verification + hard safety ring timeout
            val initialValid = withContext(Dispatchers.IO) {
                val blocked = runCatching {
                    false // Blocked check happens inside SogoCallMessagingService & ViewModel
                }.getOrDefault(false)
                if (blocked) return@withContext false
                val session = runCatching { repo.fetchCallSessionById(payload.callId) }.getOrNull()
                if (session == null) {
                    false
                } else {
                    val createdMs = session.createdAt?.toDate()?.time ?: payload.sentAtMillis
                    val expired = createdMs != null &&
                        (System.currentTimeMillis() - createdMs) > IncomingCallNotificationHelper.MAX_CALL_PUSH_AGE_MS
                    session.status == "RINGING" &&
                        session.callerId == payload.callerId &&
                        session.calleeId == payload.recipientId &&
                        !expired
                }
            }
            if (!initialValid) {
                dismissFromRemoteState(payload.callId)
                return@launch
            }

            delay(MAX_INCOMING_SCREEN_MS)
            dismissFromRemoteState(payload.callId)
        }
    }

    private fun dismissFromRemoteState(callId: String) {
        if (!isHandlingUserDecision.compareAndSet(false, true)) return
        CallRingtonePlayer.shared(this).stopIfCallMatches(callId)
        IncomingCallNotificationHelper.cancelCallNotification(this, callId)
        finishAndRemoveTaskSafely()
    }

    private fun handleAcceptCall(payload: IncomingCallPushPayload) {
        if (!isHandlingUserDecision.compareAndSet(false, true)) return
        CallRingtonePlayer.shared(this).stopIfCallMatches(payload.callId)
        IncomingCallNotificationHelper.cancelCallNotification(this, payload.callId)

        val launchIntent = IncomingCallNotificationHelper.buildMainActivityTapIntent(
            context = this,
            payload = payload,
            action = IncomingCallNotificationHelper.ACTION_ACCEPT
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            if (km?.isKeyguardLocked == true) {
                km.requestDismissKeyguard(
                    this,
                    object : KeyguardManager.KeyguardDismissCallback() {
                        override fun onDismissSucceeded() {
                            startActivity(launchIntent)
                            finishAndRemoveTaskSafely()
                        }

                        override fun onDismissError() {
                            startActivity(launchIntent)
                            finishAndRemoveTaskSafely()
                        }

                        override fun onDismissCancelled() {
                            startActivity(launchIntent)
                            finishAndRemoveTaskSafely()
                        }
                    }
                )
                return
            }
        }

        startActivity(launchIntent)
        finishAndRemoveTaskSafely()
    }

    private fun handleDeclineCall(payload: IncomingCallPushPayload) {
        if (!isHandlingUserDecision.compareAndSet(false, true)) return
        CallRingtonePlayer.shared(this).stopIfCallMatches(payload.callId)
        IncomingCallNotificationHelper.cancelCallNotification(this, payload.callId)
        IncomingCallNotificationHelper.markCallEndedOrDismissed(payload.callId)

        lifecycleScope.launch(Dispatchers.IO) {
            runCatching {
                val repo = SogoRepository(
                    db = SogoRepository.getFirestoreInstance(applicationContext),
                    auth = Firebase.auth
                )
                repo.finishCallSession(
                    callId = payload.callId,
                    status = "DECLINED",
                    durationSeconds = 0L,
                    endedReason = "DECLINED"
                )
            }
            withContext(Dispatchers.Main) {
                finishAndRemoveTaskSafely()
            }
        }
    }

    private fun finishAndRemoveTaskSafely() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            finishAndRemoveTask()
        } else {
            finish()
        }
    }

    private fun extractPayloadFromIntent(intent: Intent?): IncomingCallPushPayload? {
        val tapEvent = IncomingCallNotificationHelper.parseNotificationTapIntent(intent) ?: return null
        val photo = intent?.getStringExtra(IncomingCallNotificationHelper.EXTRA_CALLER_PHOTO_URL)
        return IncomingCallPushPayload(
            type = CallPushType.CALL_INCOMING,
            callId = tapEvent.callId,
            callerId = tapEvent.callerId,
            recipientId = tapEvent.recipientId,
            callerName = tapEvent.callerName,
            callerPhotoUrl = photo,
            callType = tapEvent.callType,
            sentAtMillis = intent?.getLongExtra(EXTRA_SENT_AT_MS, System.currentTimeMillis())
        )
    }

    companion object {
        private const val EXTRA_SENT_AT_MS = "sogo_extra_sent_at_ms"
        private const val MAX_INCOMING_SCREEN_MS = 55_000L

        fun buildIntent(
            context: Context,
            payload: IncomingCallPushPayload
        ): Intent {
            return Intent(context, IncomingCallActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_NO_USER_ACTION
                putExtra(IncomingCallNotificationHelper.EXTRA_CALL_ID, payload.callId)
                putExtra(IncomingCallNotificationHelper.EXTRA_CALLER_ID, payload.callerId)
                putExtra(IncomingCallNotificationHelper.EXTRA_RECIPIENT_ID, payload.recipientId)
                putExtra(IncomingCallNotificationHelper.EXTRA_CALLER_NAME, payload.callerName)
                payload.callerPhotoUrl?.let {
                    putExtra(IncomingCallNotificationHelper.EXTRA_CALLER_PHOTO_URL, it)
                }
                putExtra(IncomingCallNotificationHelper.EXTRA_CALL_TYPE, payload.callType)
                putExtra(IncomingCallNotificationHelper.EXTRA_CALL_ACTION, IncomingCallNotificationHelper.ACTION_OPEN)
                payload.sentAtMillis?.let { putExtra(EXTRA_SENT_AT_MS, it) }
            }
        }
    }
}

@Composable
fun IncomingCallFullScreenContent(
    callerName: String,
    callerPhotoUrl: String?,
    callType: String,
    ringtoneStatus: RingtonePlaybackStatus,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    val isVideo = callType.equals("VIDEO", ignoreCase = true)
    val pulseTransition = rememberInfiniteTransition(label = "incoming_call_pulse")
    val outerScale by pulseTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        BurgundyDark,
                        Color(0xFF1A050B),
                        MatteBlackBackground,
                        MatteBlackBackground
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(horizontal = 24.dp, vertical = 28.dp)
            .testTag("incoming_call_fullscreen")
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top call type & app branding header
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = GoldAccent.copy(alpha = 0.16f),
                    border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.7f)),
                    modifier = Modifier.testTag("incoming_call_type_badge")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isVideo) Icons.Default.Videocam else Icons.Default.Call,
                            contentDescription = null,
                            tint = GoldLight,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isVideo) "INCOMING VIDEO CALL" else "INCOMING VOICE CALL",
                            color = GoldLight,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "SOGO Chat & Meet",
                    color = TextMuted,
                    fontSize = 13.sp,
                    letterSpacing = 1.2.sp
                )
            }

            // Center Caller Photo + Animated Golden Ring + Caller Name
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        modifier = Modifier
                            .size(172.dp)
                            .scale(outerScale)
                            .clip(CircleShape)
                            .background(GoldAccent.copy(alpha = 0.14f))
                    )
                    Box(
                        modifier = Modifier
                            .size(144.dp)
                            .clip(CircleShape)
                            .background(BurgundyPrimary)
                            .border(3.dp, GoldLight, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!callerPhotoUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = callerPhotoUrl,
                                contentDescription = "Caller photo of $callerName",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                text = callerName.trim().take(1).uppercase().ifBlank { "S" },
                                color = GoldLight,
                                fontSize = 48.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Text(
                    text = callerName.ifBlank { "SOGO Member" },
                    color = TextWhite,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("incoming_call_caller_name")
                )

                Spacer(modifier = Modifier.height(8.dp))

                val statusLabel = when {
                    ringtoneStatus.isRinging && ringtoneStatus.activePreset != null ->
                        "Ringing • ${ringtoneStatus.activePreset.label}"
                    ringtoneStatus.isVibrating -> "Incoming call • Vibrating"
                    else -> if (isVideo) "Video call waiting..." else "Voice call waiting..."
                }
                Text(
                    text = statusLabel,
                    color = GoldLight,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center
                )
            }

            // Bottom Messenger-Style Accept / Decline Controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onDecline,
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = AlertRed,
                            contentColor = TextWhite
                        ),
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .testTag("incoming_call_decline_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.CallEnd,
                            contentDescription = "Decline incoming call",
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Decline",
                        color = TextWhite,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = onAccept,
                        colors = IconButtonDefaults.iconButtonColors(
                            containerColor = OnlineGreen,
                            contentColor = MatteBlackBackground
                        ),
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .testTag("incoming_call_accept_button")
                    ) {
                        Icon(
                            imageVector = if (isVideo) Icons.Default.Videocam else Icons.Default.Call,
                            contentDescription = "Accept incoming call",
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Accept",
                        color = OnlineGreen,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
