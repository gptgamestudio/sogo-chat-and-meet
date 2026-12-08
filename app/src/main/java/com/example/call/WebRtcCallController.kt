package com.example.call

import android.app.Application
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.dating.CallEligibilityResult
import com.example.data.dating.CallPermissionEvaluator
import com.example.data.dating.CallRateLimiter
import com.example.data.dating.RateLimitDecision
import com.example.data.model.CallSession
import com.example.data.model.FriendStatus
import com.example.data.model.UserProfile
import com.example.data.repository.SogoDataSource
import com.example.data.repository.SogoRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera1Enumerator
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraEnumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RTCStatsReport
import org.webrtc.RtpReceiver
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import java.util.Collections
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class CallPhase {
    IDLE,
    CALLING,
    RINGING_OUTGOING,
    RINGING_INCOMING,
    CONNECTING,
    CONNECTED,
    ENDED
}

data class ActiveCallUiState(
    val phase: CallPhase = CallPhase.IDLE,
    val callSession: CallSession? = null,
    val callType: String = "VIDEO", // "VIDEO" or "AUDIO"
    val peerName: String = "",
    val peerPhotoUrl: String? = null,
    val isIncoming: Boolean = false,
    val isMuted: Boolean = false,
    val isSpeakerOn: Boolean = true,
    val isVideoEnabled: Boolean = true,
    val durationSeconds: Int = 0,
    val statusLabel: String = "",
    val errorMessage: String? = null,
    val eglContext: EglBase.Context? = null,
    val localVideoTrack: VideoTrack? = null,
    val remoteVideoTrack: VideoTrack? = null,
    val hasTurnConfigured: Boolean = false,
    val iceStatusLabel: String = "",
    val iceGatheringState: String = "",
    val iceConnectionState: String = "",
    val peerConnectionState: String = "",
    val gatheredCandidatesCount: Int = 0,
    val connectionTier: ConnectionQualityTier = ConnectionQualityTier.GOOD,
    val deviceNetwork: DeviceNetworkSnapshot = DeviceNetworkSnapshot(),
    val mediaStats: CallMediaStatsSnapshot = CallMediaStatsSnapshot(),
    val isNetworkHandoffInProgress: Boolean = false
)

class CallViewModel(
    application: Application,
    private val repository: SogoDataSource,
    private val outgoingRingTimeoutMs: Long = OUTGOING_RING_TIMEOUT_MS,
    private val incomingRingTimeoutMs: Long = INCOMING_RING_TIMEOUT_MS,
    private val connectingTimeoutMs: Long = CONNECTING_TIMEOUT_MS,
    private val iceReconnectTimeoutMs: Long = ICE_RECONNECT_TIMEOUT_MS,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val callRateLimiter: CallRateLimiter = CallRateLimiter(),
    private val ringtonePlayer: CallRingtonePlayer = CallRingtonePlayer.shared(application)
) : AndroidViewModel(application) {

    constructor(application: Application) : this(application, SogoRepository(application))

    private val _uiState = MutableStateFlow(ActiveCallUiState())
    val uiState: StateFlow<ActiveCallUiState> = _uiState.asStateFlow()

    private var eglBase: EglBase? = null
    private var peerConnectionFactory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null

    private var iceObserverJob: Job? = null
    private var iceReconnectJob: Job? = null
    private var ringTimeoutJob: Job? = null
    private var connectingTimeoutJob: Job? = null
    private var timerJob: Job? = null
    private var statsPollingJob: Job? = null
    private var endedResetJob: Job? = null

    private var smartConnectionMonitor: SmartConnectionMonitor? = null
    private val statsTracker = WebRtcStatsTracker()
    private var adaptiveVideoState = AdaptiveVideoDecisionState()
    private var activeIceConfig: ResolvedIceConfiguration? = null
    private var lastIceRefreshElapsedMs: Long = 0L
    private var iceRefreshAttempts: Int = 0
    private var appliedRenegotiationOfferSeq: Long = 0L
    private var appliedRenegotiationAnswerSeq: Long = 0L
    private var nextRenegotiationSeq: Long = 0L

    @Volatile
    private var isRenegotiationInProgress: Boolean = false

    private val processedCandidateIds = Collections.synchronizedSet(mutableSetOf<String>())
    private val pendingRemoteCandidates = Collections.synchronizedList(mutableListOf<IceCandidate>())
    private val dismissedCallIds = Collections.synchronizedSet(mutableSetOf<String>())
    private val isStartingCall = AtomicBoolean(false)

    @Volatile
    private var isRemoteDescriptionSet = false

    @Volatile
    private var isAnswerApplied = false

    @Volatile
    private var activeCallId: String? = null

    @Volatile
    private var activeParticipants: List<String> = emptyList()

    @Volatile
    private var blockedUserIds: Set<String> = emptySet()

    @Volatile
    private var turnConfiguredForSession: Boolean = false

    private var previousAudioMode: Int? = null
    private var previousSpeakerState: Boolean? = null
    private var isBluetoothScoStarted: Boolean = false
    private var callAudioFocusRequest: AudioFocusRequest? = null
    internal var hasCallAudioFocus: Boolean = false
        private set
    private val callAudioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        if (focusChange == AudioManager.AUDIOFOCUS_LOSS) {
            hasCallAudioFocus = false
        }
    }

    init {
        if (repository.getCurrentUserId() != null) {
            observeBlockedUsers()
            observeSignalingSessions()
        }
    }

    private fun observeBlockedUsers() {
        viewModelScope.launch {
            try {
                repository.observeBlockedUserIds().collect { blocked ->
                    blockedUserIds = blocked
                    val currentSession = _uiState.value.callSession
                    if (currentSession != null) {
                        val otherUid = if (currentSession.callerId == repository.getCurrentUserId()) {
                            currentSession.calleeId
                        } else {
                            currentSession.callerId
                        }
                        if (blocked.contains(otherUid)) {
                            val blockingCallId = activeCallId ?: currentSession.callId
                            if (blockingCallId.isNotBlank()) {
                                IncomingCallNotificationHelper.cancelCallNotification(
                                    getApplication(),
                                    blockingCallId
                                )
                            }
                            teardownWebRtcAndReset()
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
            }
        }
    }

    private fun observeSignalingSessions() {
        viewModelScope.launch {
            try {
                repository.observeCallSessions().collect { sessions ->
                    handleSessionsSnapshot(sessions)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Call session listener stopped: ${e.message}")
            }
        }
    }

    private fun handleSessionsSnapshot(sessions: List<CallSession>) {
        val myUid = repository.getCurrentUserId() ?: return
        val currentCallId = activeCallId
        val currentPhase = _uiState.value.phase

        if (currentCallId != null) {
            val match = sessions.firstOrNull { it.callId == currentCallId }
            if (match == null || match.status == "ENDED" || match.status == "DECLINED") {
                IncomingCallNotificationHelper.cancelCallNotification(getApplication(), currentCallId)
                if (currentPhase == CallPhase.RINGING_INCOMING &&
                    match != null &&
                    match.status == "ENDED" &&
                    match.callerId != myUid
                ) {
                    IncomingCallNotificationHelper.showMissedCallNotification(
                        context = getApplication(),
                        callId = match.callId,
                        callerName = match.callerName,
                        callerId = match.callerId,
                        callType = match.callType
                    )
                }
                val declined = match?.status == "DECLINED"
                val endNotice = if (declined) {
                    "Call was declined."
                } else {
                    null
                }
                teardownWebRtcAndShowEnded(
                    statusText = if (declined) "Call Declined" else "Call Ended",
                    errorNotice = endNotice
                )
                return
            }

            // Caller receives callee's SDP answer
            if (match.callerId == myUid &&
                match.status == "ANSWERED" &&
                !match.answerSdp.isNullOrBlank() &&
                !isAnswerApplied
            ) {
                isAnswerApplied = true
                callRateLimiter.clearCallee(match.calleeId)
                ringTimeoutJob?.cancel()
                ringTimeoutJob = null
                applyRemoteAnswer(match)
            }

            if (match.status == "ANSWERED" && match.renegotiationSeq > 0L) {
                if (match.renegotiationSeq > nextRenegotiationSeq) {
                    nextRenegotiationSeq = match.renegotiationSeq
                }
                if (!match.renegotiationOfferSdp.isNullOrBlank() &&
                    match.renegotiationByUid != null &&
                    match.renegotiationByUid != myUid &&
                    match.renegotiationAnswerSdp.isNullOrBlank() &&
                    match.renegotiationSeq > appliedRenegotiationOfferSeq &&
                    peerConnection != null &&
                    !isRenegotiationInProgress
                ) {
                    applyIncomingRenegotiationOffer(match)
                } else if (!match.renegotiationAnswerSdp.isNullOrBlank() &&
                    match.renegotiationByUid == myUid &&
                    match.renegotiationSeq > appliedRenegotiationAnswerSeq &&
                    peerConnection != null &&
                    !isRenegotiationInProgress
                ) {
                    applyIncomingRenegotiationAnswer(match)
                }
            }
            return
        }

        // Only surface new incoming ringing calls when currently IDLE and not starting an outgoing call
        if (currentPhase == CallPhase.IDLE && !isStartingCall.get()) {
            val nowMs = System.currentTimeMillis()
            val incoming = sessions
                .filter { session ->
                    session.calleeId == myUid &&
                        session.status == "RINGING" &&
                        session.callerId !in blockedUserIds &&
                        session.callId !in dismissedCallIds &&
                        session.offerSdp.isNotBlank() &&
                        (session.createdAt == null || (nowMs - session.createdAt.toDate().time) <= MAX_RING_AGE_MS)
                }
                .maxByOrNull { it.createdAt?.toDate()?.time ?: nowMs }

            if (incoming != null) {
                presentIncomingCallSession(incoming)
            }
        }
    }

    private fun presentIncomingCallSession(incoming: CallSession) {
        activeCallId = incoming.callId
        activeParticipants = incoming.participantUids
        val icePreview = IceServerConfig.resolveFromBuildConfig(getApplication())
        turnConfiguredForSession = icePreview.hasConfiguredTurnRelay
        _uiState.value = ActiveCallUiState(
            phase = CallPhase.RINGING_INCOMING,
            callSession = incoming,
            callType = incoming.callType,
            peerName = incoming.callerName,
            peerPhotoUrl = incoming.callerPhotoUrl,
            isIncoming = true,
            isMuted = false,
            isSpeakerOn = incoming.callType == "VIDEO",
            isVideoEnabled = incoming.callType == "VIDEO",
            statusLabel = if (incoming.callType == "VIDEO") {
                "Incoming Free Video Call..."
            } else {
                "Incoming Free Voice Call..."
            },
            hasTurnConfigured = icePreview.hasConfiguredTurnRelay,
            iceStatusLabel = if (icePreview.hasConfiguredTurnRelay) "STUN + TURN Ready" else "STUN Ready"
        )
        ringtonePlayer.startIncomingCallRingtone(
            callId = incoming.callId,
            callType = incoming.callType
        )
        startIncomingRingTimeout(incoming.callId)
    }

    fun focusIncomingCallFromNotification(
        callId: String,
        callerId: String,
        autoAction: String? = null
    ) {
        val cleanCallId = callId.trim()
        val cleanCallerId = callerId.trim()
        if (cleanCallId.isBlank() || cleanCallerId.isBlank()) return

        val myUid = repository.getCurrentUserId()
        if (myUid.isNullOrBlank()) {
            _uiState.update { it.copy(errorMessage = "Sign in with Google to answer incoming calls.") }
            return
        }

        if (blockedUserIds.contains(cleanCallerId)) {
            IncomingCallNotificationHelper.cancelCallNotification(getApplication(), cleanCallId)
            return
        }

        // Prevent notification taps from interrupting an unrelated live call
        val existingCallId = activeCallId
        val existingPhase = _uiState.value.phase
        if (existingCallId != null &&
            existingCallId != cleanCallId &&
            existingPhase != CallPhase.IDLE &&
            existingPhase != CallPhase.ENDED
        ) {
            _uiState.update {
                it.copy(errorMessage = "Another call is already active on this device.")
            }
            return
        }

        if (existingCallId == cleanCallId && existingPhase == CallPhase.RINGING_INCOMING) {
            IncomingCallNotificationHelper.cancelCallNotification(getApplication(), cleanCallId)
            if (autoAction == IncomingCallNotificationHelper.ACTION_DECLINE) {
                declineIncomingCall()
            }
            return
        }

        viewModelScope.launch {
            val session = withContext(ioDispatcher) {
                repository.fetchCallSessionById(cleanCallId)
            }
            val nowMs = System.currentTimeMillis()
            val createdMs = session?.createdAt?.toDate()?.time
            val isExpired = createdMs != null && (nowMs - createdMs) > MAX_RING_AGE_MS

            if (session == null ||
                session.calleeId != myUid ||
                session.callerId != cleanCallerId ||
                session.status != "RINGING" ||
                isExpired ||
                session.offerSdp.isBlank()
            ) {
                dismissedCallIds.add(cleanCallId)
                IncomingCallNotificationHelper.cancelCallNotification(getApplication(), cleanCallId)
                _uiState.update {
                    it.copy(errorMessage = "That incoming call has already ended or expired.")
                }
                return@launch
            }

            IncomingCallNotificationHelper.cancelCallNotification(getApplication(), cleanCallId)
            if (_uiState.value.phase == CallPhase.IDLE && activeCallId == null && !isStartingCall.get()) {
                presentIncomingCallSession(session)
                if (autoAction == IncomingCallNotificationHelper.ACTION_DECLINE) {
                    declineIncomingCall()
                }
            }
        }
    }

    fun startOutgoingCall(
        callee: UserProfile,
        callerProfile: UserProfile?,
        callType: String,
        callerFriendStatus: FriendStatus = FriendStatus.NONE,
        isMatched: Boolean = false
    ) {
        val myUid = try {
            repository.requireUserId()
        } catch (e: Exception) {
            _uiState.update { it.copy(errorMessage = e.message ?: "Sign in with Google to call.") }
            return
        }
        if (callee.userId == myUid) return
        val eligibility = CallPermissionEvaluator.evaluate(
            callerUid = myUid,
            callee = callee,
            isBlocked = blockedUserIds.contains(callee.userId),
            friendStatus = callerFriendStatus,
            isMatched = isMatched
        )
        if (eligibility is CallEligibilityResult.Denied) {
            _uiState.update { it.copy(errorMessage = eligibility.reason) }
            return
        }

        val currentPhase = _uiState.value.phase
        if ((currentPhase != CallPhase.IDLE && currentPhase != CallPhase.ENDED) ||
            activeCallId != null ||
            !isStartingCall.compareAndSet(false, true)
        ) {
            _uiState.update {
                it.copy(errorMessage = "A call is already active. End the current call first.")
            }
            return
        }

        when (val limit = callRateLimiter.checkAndRecordAttempt(callee.userId)) {
            is RateLimitDecision.Blocked -> {
                isStartingCall.set(false)
                _uiState.update {
                    it.copy(errorMessage = "Please wait ${limit.remainingSeconds}s before calling ${callee.displayName} again.")
                }
                return
            }
            RateLimitDecision.Allowed -> Unit
        }

        endedResetJob?.cancel()
        endedResetJob = null
        ringtonePlayer.stopAll()

        val normalizedType = if (callType == "AUDIO") "AUDIO" else "VIDEO"
        val callerName = callerProfile?.displayName?.takeIf { it.isNotBlank() } ?: "SOGO Member"
        val callerPhoto = callerProfile?.photoUrl
        val participants = listOf(myUid, callee.userId).sorted()

        activeParticipants = participants
        isRemoteDescriptionSet = false
        isAnswerApplied = false
        processedCandidateIds.clear()
        pendingRemoteCandidates.clear()

        val iceConfig = IceServerConfig.resolveFromBuildConfig(getApplication())
        turnConfiguredForSession = iceConfig.hasConfiguredTurnRelay

        _uiState.value = ActiveCallUiState(
            phase = CallPhase.CALLING,
            callType = normalizedType,
            peerName = callee.displayName,
            peerPhotoUrl = callee.photoUrl,
            isIncoming = false,
            isMuted = false,
            isSpeakerOn = normalizedType == "VIDEO",
            isVideoEnabled = normalizedType == "VIDEO",
            statusLabel = "Calling ${callee.displayName}...",
            hasTurnConfigured = iceConfig.hasConfiguredTurnRelay,
            iceStatusLabel = if (iceConfig.hasConfiguredTurnRelay) "STUN + TURN Relay" else "STUN P2P"
        )

        viewModelScope.launch {
            try {
                registerNetworkCallback()
                configureAudioForCall(speakerOn = normalizedType == "VIDEO")
                initPeerConnection(enableVideo = normalizedType == "VIDEO", iceConfig = iceConfig)

                val pc = peerConnection ?: throw IllegalStateException("Could not initialize call engine.")
                val offer = createSdpOffer(pc, enableVideo = normalizedType == "VIDEO")
                setLocalSdp(pc, offer)

                val createdCallId = withContext(ioDispatcher) {
                    repository.createCallSession(
                        callee = callee,
                        callerName = callerName,
                        callerPhotoUrl = callerPhoto,
                        callType = normalizedType,
                        offerSdp = offer.description
                    )
                }

                // Caller may have cancelled while offer/doc creation was in flight
                if (_uiState.value.phase == CallPhase.IDLE || _uiState.value.phase == CallPhase.ENDED) {
                    withContext(ioDispatcher) {
                        runCatching {
                            repository.finishCallSession(createdCallId, "ENDED", 0L, "CANCELLED")
                        }
                    }
                    releaseWebRtcResources()
                    return@launch
                }

                activeCallId = createdCallId
                startObservingRemoteCandidates(createdCallId)
                startOutgoingRingTimeout(createdCallId, callee.displayName)
                _uiState.update {
                    it.copy(
                        phase = CallPhase.RINGING_OUTGOING,
                        statusLabel = "Ringing ${callee.displayName}..."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to start free call", e)
                teardownWebRtcAndReset(
                    errorNotice = e.message ?: "Unable to start free call. Please try again."
                )
            } finally {
                isStartingCall.set(false)
            }
        }
    }

    fun acceptIncomingCall() {
        val session = _uiState.value.callSession ?: return
        if (_uiState.value.phase != CallPhase.RINGING_INCOMING) return

        val callId = session.callId
        ringtonePlayer.stopIfCallMatches(callId)
        IncomingCallNotificationHelper.cancelCallNotification(getApplication(), callId)
        ringTimeoutJob?.cancel()
        ringTimeoutJob = null

        val enableVideo = session.callType == "VIDEO"
        activeCallId = callId
        activeParticipants = session.participantUids
        isRemoteDescriptionSet = false
        processedCandidateIds.clear()
        pendingRemoteCandidates.clear()

        val iceConfig = IceServerConfig.resolveFromBuildConfig(getApplication())
        turnConfiguredForSession = iceConfig.hasConfiguredTurnRelay

        _uiState.update {
            it.copy(
                phase = CallPhase.CONNECTING,
                isSpeakerOn = enableVideo,
                isVideoEnabled = enableVideo,
                statusLabel = "Connecting live call...",
                hasTurnConfigured = iceConfig.hasConfiguredTurnRelay,
                iceStatusLabel = if (iceConfig.hasConfiguredTurnRelay) "STUN + TURN Relay" else "STUN P2P"
            )
        }
        OngoingCallService.tryStart(
            context = getApplication(),
            callId = callId,
            peerName = session.callerName,
            callType = session.callType
        )
        startConnectingTimeout(callId)

        viewModelScope.launch {
            try {
                registerNetworkCallback()
                configureAudioForCall(speakerOn = enableVideo)
                initPeerConnection(enableVideo = enableVideo, iceConfig = iceConfig)

                val pc = peerConnection ?: throw IllegalStateException("Could not initialize call engine.")
                val remoteOffer = SessionDescription(SessionDescription.Type.OFFER, session.offerSdp)
                setRemoteSdp(pc, remoteOffer)
                isRemoteDescriptionSet = true
                drainPendingRemoteCandidates(pc)

                val answer = createSdpAnswer(pc)
                setLocalSdp(pc, answer)

                withContext(ioDispatcher) {
                    repository.answerCallSession(callId, answer.description)
                }
                startObservingRemoteCandidates(callId)
                startCallTimerIfNeeded()
                _uiState.update {
                    if (it.phase == CallPhase.CONNECTING) {
                        it.copy(
                            phase = CallPhase.CONNECTED,
                            statusLabel = "Connected • Free P2P Call"
                        )
                    } else it
                }
                connectingTimeoutJob?.cancel()
                connectingTimeoutJob = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to answer incoming call", e)
                val duration = _uiState.value.durationSeconds.toLong()
                withContext(ioDispatcher) {
                    runCatching {
                        repository.finishCallSession(callId, "ENDED", duration, "CONNECTION_FAILED")
                    }
                }
                teardownWebRtcAndReset(
                    errorNotice = e.message ?: "Could not connect the call."
                )
            }
        }
    }

    fun declineIncomingCall(errorNotice: String? = null) {
        val callId = _uiState.value.callSession?.callId ?: activeCallId ?: return
        val duration = _uiState.value.durationSeconds.toLong()
        dismissedCallIds.add(callId)
        ringtonePlayer.stopIfCallMatches(callId)
        IncomingCallNotificationHelper.cancelCallNotification(getApplication(), callId)
        viewModelScope.launch(ioDispatcher) {
            runCatching {
                repository.finishCallSession(
                    callId = callId,
                    status = "DECLINED",
                    durationSeconds = duration,
                    endedReason = if (errorNotice != null) "PERMISSION_DENIED" else "DECLINED"
                )
            }
        }
        teardownWebRtcAndReset(errorNotice = errorNotice)
    }

    fun endCurrentCall() {
        val callId = activeCallId ?: _uiState.value.callSession?.callId
        val duration = _uiState.value.durationSeconds.toLong()
        val reason = if (duration > 0L) "COMPLETED" else "CANCELLED"
        ringtonePlayer.stopAll()
        OngoingCallService.stop(getApplication())
        if (callId != null) {
            dismissedCallIds.add(callId)
            IncomingCallNotificationHelper.cancelCallNotification(getApplication(), callId)
            viewModelScope.launch(ioDispatcher) {
                runCatching {
                    repository.finishCallSession(
                        callId = callId,
                        status = "ENDED",
                        durationSeconds = duration,
                        endedReason = reason
                    )
                }
            }
        }
        teardownWebRtcAndShowEnded(statusText = "Call Ended")
    }

    fun dismissEndedCall() {
        endedResetJob?.cancel()
        endedResetJob = null
        _uiState.value = ActiveCallUiState(phase = CallPhase.IDLE)
    }

    fun toggleMute() {
        val newMuted = !_uiState.value.isMuted
        runCatching { localAudioTrack?.setEnabled(!newMuted) }
        _uiState.update { it.copy(isMuted = newMuted) }
    }

    fun toggleSpeaker() {
        val newSpeaker = !_uiState.value.isSpeakerOn
        runCatching {
            val am = getApplication<Application>().getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (am != null) {
                applySpeakerRouting(am, newSpeaker)
            }
        }
        _uiState.update { it.copy(isSpeakerOn = newSpeaker) }
    }

    fun toggleVideo() {
        if (_uiState.value.callType != "VIDEO") return
        val newEnabled = !_uiState.value.isVideoEnabled
        runCatching { localVideoTrack?.setEnabled(newEnabled) }
        _uiState.update { it.copy(isVideoEnabled = newEnabled) }
    }

    fun switchCamera() {
        runCatching { videoCapturer?.switchCamera(null) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun reportPermissionDenied(message: String) {
        _uiState.update { it.copy(errorMessage = message) }
    }

    private fun startOutgoingRingTimeout(callId: String, peerName: String) {
        ringTimeoutJob?.cancel()
        ringTimeoutJob = viewModelScope.launch {
            delay(outgoingRingTimeoutMs)
            val state = _uiState.value
            if (activeCallId == callId &&
                (state.phase == CallPhase.CALLING || state.phase == CallPhase.RINGING_OUTGOING)
            ) {
                dismissedCallIds.add(callId)
                teardownWebRtcAndShowEnded(
                    statusText = "No Answer",
                    errorNotice = "No answer from ${peerName.ifBlank { "member" }}."
                )
                viewModelScope.launch(ioDispatcher) {
                    runCatching {
                        repository.finishCallSession(callId, "ENDED", 0L, "NO_ANSWER")
                    }
                }
            }
        }
    }

    private fun startIncomingRingTimeout(callId: String) {
        ringTimeoutJob?.cancel()
        ringTimeoutJob = viewModelScope.launch {
            delay(incomingRingTimeoutMs)
            if (activeCallId == callId && _uiState.value.phase == CallPhase.RINGING_INCOMING) {
                dismissedCallIds.add(callId)
                ringtonePlayer.stopIfCallMatches(callId)
                IncomingCallNotificationHelper.cancelCallNotification(getApplication(), callId)
                val snapshotState = _uiState.value
                IncomingCallNotificationHelper.showMissedCallNotification(
                    context = getApplication(),
                    callId = callId,
                    callerName = snapshotState.peerName,
                    callerId = snapshotState.callSession?.callerId.orEmpty(),
                    callType = snapshotState.callType
                )
                teardownWebRtcAndShowEnded(
                    statusText = "Missed Call",
                    errorNotice = "Missed incoming call."
                )
                viewModelScope.launch(ioDispatcher) {
                    runCatching {
                        repository.finishCallSession(callId, "ENDED", 0L, "MISSED")
                    }
                }
            }
        }
    }

    private fun startConnectingTimeout(callId: String) {
        connectingTimeoutJob?.cancel()
        connectingTimeoutJob = viewModelScope.launch {
            delay(connectingTimeoutMs)
            if (activeCallId == callId && _uiState.value.phase == CallPhase.CONNECTING) {
                val duration = _uiState.value.durationSeconds.toLong()
                dismissedCallIds.add(callId)
                teardownWebRtcAndShowEnded(
                    statusText = "Connection Failed",
                    errorNotice = "Call connection timed out. Please check your network or TURN relay settings."
                )
                viewModelScope.launch(ioDispatcher) {
                    runCatching {
                        repository.finishCallSession(callId, "ENDED", duration, "CONNECT_TIMEOUT")
                    }
                }
            }
        }
    }

    private fun applyRemoteAnswer(session: CallSession) {
        val pc = peerConnection ?: return
        val answerText = session.answerSdp ?: return

        viewModelScope.launch {
            try {
                ringtonePlayer.stopAll()
                _uiState.update {
                    it.copy(
                        phase = CallPhase.CONNECTING,
                        callSession = session,
                        statusLabel = "Connecting media stream..."
                    )
                }
                startConnectingTimeout(session.callId)
                OngoingCallService.tryStart(
                    context = getApplication(),
                    callId = session.callId,
                    peerName = _uiState.value.peerName.ifBlank { session.calleeName },
                    callType = _uiState.value.callType
                )
                val remoteAnswer = SessionDescription(SessionDescription.Type.ANSWER, answerText)
                setRemoteSdp(pc, remoteAnswer)
                isRemoteDescriptionSet = true
                drainPendingRemoteCandidates(pc)
                startCallTimerIfNeeded()
                _uiState.update {
                    if (it.phase == CallPhase.CONNECTING) {
                        it.copy(
                            phase = CallPhase.CONNECTED,
                            statusLabel = "Connected • Free P2P Call"
                        )
                    } else it
                }
                connectingTimeoutJob?.cancel()
                connectingTimeoutJob = null
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Error setting remote answer", e)
                endCurrentCall()
            }
        }
    }

    private fun startObservingRemoteCandidates(callId: String) {
        iceObserverJob?.cancel()
        val myUid = repository.getCurrentUserId()
        iceObserverJob = viewModelScope.launch {
            try {
                repository.observeIceCandidates(callId).collect { list ->
                    val pc = peerConnection ?: return@collect
                    list.filter { it.senderId != myUid }.forEach { record ->
                        if (processedCandidateIds.add(record.candidateId)) {
                            val ice = IceCandidate(record.sdpMid, record.sdpMLineIndex, record.candidate)
                            if (isRemoteDescriptionSet) {
                                runCatching { pc.addIceCandidate(ice) }
                            } else {
                                pendingRemoteCandidates.add(ice)
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Candidate stream error: ${e.message}")
            }
        }
    }

    private fun drainPendingRemoteCandidates(pc: PeerConnection) {
        synchronized(pendingRemoteCandidates) {
            pendingRemoteCandidates.forEach { candidate ->
                runCatching { pc.addIceCandidate(candidate) }
            }
            pendingRemoteCandidates.clear()
        }
    }

    private fun startCallTimerIfNeeded() {
        if (timerJob?.isActive == true) return
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000L)
                _uiState.update { it.copy(durationSeconds = it.durationSeconds + 1) }
            }
        }
    }

    private fun registerNetworkCallback() {
        if (smartConnectionMonitor != null) return
        val monitor = SmartConnectionMonitor(
            context = getApplication(),
            scope = viewModelScope,
            onNetworkAvailabilityChanged = { snapshot ->
                handleDeviceNetworkSnapshotChanged(snapshot)
            },
            onValidatedNetworkHandoff = { snapshot ->
                handleValidatedNetworkHandoff(snapshot)
            }
        )
        smartConnectionMonitor = monitor
        monitor.start()
    }

    private fun unregisterNetworkCallback() {
        smartConnectionMonitor?.stop()
        smartConnectionMonitor = null
    }

    internal fun handleNetworkAvailabilityChanged(isAvailable: Boolean) {
        val currentTransport = _uiState.value.deviceNetwork.transportType.takeIf {
            it != NetworkTransportType.NONE
        } ?: NetworkTransportType.WIFI
        val snapshot = if (isAvailable) {
            DeviceNetworkSnapshot(
                isNetworkAvailable = true,
                hasValidatedInternet = true,
                transportType = currentTransport
            )
        } else {
            DeviceNetworkSnapshot(
                isNetworkAvailable = false,
                hasValidatedInternet = false,
                transportType = NetworkTransportType.NONE
            )
        }
        handleDeviceNetworkSnapshotChanged(snapshot)
    }

    internal fun handleDeviceNetworkSnapshotChanged(snapshot: DeviceNetworkSnapshot) {
        val callId = activeCallId ?: return
        val currentPhase = _uiState.value.phase
        if (currentPhase == CallPhase.IDLE || currentPhase == CallPhase.ENDED) return

        if (snapshot.isOnlineWithInternet) {
            iceReconnectJob?.cancel()
            iceReconnectJob = null
            _uiState.update { state ->
                val (tier, note) = ConnectionQualityEvaluator.classifyConnectionQuality(
                    deviceNetwork = snapshot,
                    rttMs = state.mediaStats.rttMs,
                    jitterMs = state.mediaStats.jitterMs,
                    packetLossPercent = state.mediaStats.packetLossPercent,
                    iceConnectionState = state.iceConnectionState,
                    hasMeasuredMediaStats = state.mediaStats.hasMeasuredMediaStats
                )
                val restoredIceLabel = buildIceStatusLabel(state, snapshot, tier)
                val restoredStatus = if (state.phase == CallPhase.CONNECTED &&
                    (state.statusLabel.contains("Network lost", ignoreCase = true) ||
                        state.statusLabel.contains("Reconnecting", ignoreCase = true))
                ) {
                    "Connected • Free P2P Call"
                } else {
                    state.statusLabel
                }
                state.copy(
                    statusLabel = restoredStatus,
                    iceStatusLabel = restoredIceLabel,
                    deviceNetwork = snapshot,
                    connectionTier = tier,
                    mediaStats = state.mediaStats.copy(
                        mediaQualityTier = tier,
                        mediaQualityNote = note
                    )
                )
            }
        } else {
            _uiState.update { state ->
                val (_, note) = ConnectionQualityEvaluator.classifyConnectionQuality(
                    deviceNetwork = snapshot,
                    rttMs = state.mediaStats.rttMs,
                    jitterMs = state.mediaStats.jitterMs,
                    packetLossPercent = state.mediaStats.packetLossPercent,
                    iceConnectionState = state.iceConnectionState,
                    hasMeasuredMediaStats = state.mediaStats.hasMeasuredMediaStats
                )
                state.copy(
                    statusLabel = "Network lost — waiting to reconnect...",
                    iceStatusLabel = "No Internet — Waiting for Network",
                    deviceNetwork = snapshot,
                    connectionTier = ConnectionQualityTier.NO_INTERNET,
                    isNetworkHandoffInProgress = false,
                    mediaStats = state.mediaStats.copy(
                        mediaQualityTier = ConnectionQualityTier.NO_INTERNET,
                        mediaQualityNote = note
                    )
                )
            }
            scheduleIceReconnectTimeout(
                callId = callId,
                errorNotice = "Call ended: device lost internet connectivity."
            )
        }
    }

    internal fun handleValidatedNetworkHandoff(snapshot: DeviceNetworkSnapshot) {
        val currentPhase = _uiState.value.phase
        if (activeCallId == null || currentPhase == CallPhase.IDLE || currentPhase == CallPhase.ENDED) return
        if (!snapshot.isOnlineWithInternet) return

        Log.i(TAG, "Validated network handoff detected -> ${snapshot.transportType.label}")
        _uiState.update { state ->
            state.copy(
                deviceNetwork = snapshot,
                isNetworkHandoffInProgress = true,
                iceStatusLabel = "Switching to ${snapshot.transportType.label}..."
            )
        }
        triggerSafeIceRefresh(reason = "network_handoff")
    }

    internal fun triggerSafeIceRefresh(
        reason: String,
        nowElapsedMs: Long = SystemClock.elapsedRealtime()
    ): Boolean {
        val state = _uiState.value
        val callId = activeCallId ?: return false
        if (state.phase == CallPhase.IDLE || state.phase == CallPhase.ENDED) return false
        if (!state.deviceNetwork.isOnlineWithInternet) return false
        if (iceRefreshAttempts >= MAX_ICE_REFRESH_ATTEMPTS) return false
        if (lastIceRefreshElapsedMs != 0L && (nowElapsedMs - lastIceRefreshElapsedMs) < ICE_REFRESH_COOLDOWN_MS) {
            return false
        }

        lastIceRefreshElapsedMs = nowElapsedMs
        iceRefreshAttempts += 1

        val pc = peerConnection ?: return true
        val config = activeIceConfig
        if (config != null) {
            runCatching {
                pc.setConfiguration(IceServerConfig.buildRtcConfiguration(config))
            }.onFailure {
                Log.w(TAG, "ICE setConfiguration refresh failed ($reason): ${it.message}")
            }
        }
        val iceState = runCatching { pc.iceConnectionState() }.getOrNull()
        if (iceState == PeerConnection.IceConnectionState.DISCONNECTED ||
            iceState == PeerConnection.IceConnectionState.FAILED
        ) {
            runCatching { pc.restartIce() }
        }

        val canSignalIceRestart = (state.phase == CallPhase.CONNECTED ||
            isAnswerApplied ||
            state.callSession?.status == "ANSWERED") &&
            runCatching { pc.signalingState() == PeerConnection.SignalingState.STABLE }.getOrDefault(false) &&
            !isRenegotiationInProgress

        if (canSignalIceRestart) {
            val seq = nextRenegotiationSeq + 1L
            nextRenegotiationSeq = seq
            isRenegotiationInProgress = true
            viewModelScope.launch {
                try {
                    val offer = createSdpOffer(
                        pc = pc,
                        enableVideo = state.callType == "VIDEO",
                        iceRestart = true
                    )
                    setLocalSdp(pc, offer)
                    withContext(ioDispatcher) {
                        repository.sendCallRenegotiationOffer(callId, offer.description, seq)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Cross-peer ICE restart offer skipped ($reason): ${e.message}")
                } finally {
                    isRenegotiationInProgress = false
                }
            }
        }
        return true
    }

    private fun applyIncomingRenegotiationOffer(session: CallSession) {
        val pc = peerConnection ?: return
        val offerSdp = session.renegotiationOfferSdp ?: return
        val seq = session.renegotiationSeq
        if (isRenegotiationInProgress) return
        val currentSigState = runCatching { pc.signalingState() }.getOrNull()
        if (currentSigState != PeerConnection.SignalingState.STABLE) return

        isRenegotiationInProgress = true
        appliedRenegotiationOfferSeq = seq
        viewModelScope.launch {
            try {
                val remoteOffer = SessionDescription(SessionDescription.Type.OFFER, offerSdp)
                setRemoteSdp(pc, remoteOffer)
                isRemoteDescriptionSet = true
                drainPendingRemoteCandidates(pc)
                val answer = createSdpAnswer(pc)
                setLocalSdp(pc, answer)
                withContext(ioDispatcher) {
                    repository.sendCallRenegotiationAnswer(session.callId, answer.description)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed handling peer ICE restart offer: ${e.message}")
            } finally {
                isRenegotiationInProgress = false
            }
        }
    }

    private fun applyIncomingRenegotiationAnswer(session: CallSession) {
        val pc = peerConnection ?: return
        val answerSdp = session.renegotiationAnswerSdp ?: return
        val seq = session.renegotiationSeq
        if (isRenegotiationInProgress) return
        val currentSigState = runCatching { pc.signalingState() }.getOrNull()
        if (currentSigState != PeerConnection.SignalingState.HAVE_LOCAL_OFFER) return

        isRenegotiationInProgress = true
        appliedRenegotiationAnswerSeq = seq
        viewModelScope.launch {
            try {
                val remoteAnswer = SessionDescription(SessionDescription.Type.ANSWER, answerSdp)
                setRemoteSdp(pc, remoteAnswer)
                isRemoteDescriptionSet = true
                drainPendingRemoteCandidates(pc)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Failed applying ICE restart answer: ${e.message}")
            } finally {
                isRenegotiationInProgress = false
            }
        }
    }

    internal fun handleIceConnectionStateChanged(newState: PeerConnection.IceConnectionState?) {
        if (newState == null) return
        val callId = activeCallId ?: return
        _uiState.update { it.copy(iceConnectionState = newState.name) }

        when (newState) {
            PeerConnection.IceConnectionState.CHECKING -> {
                _uiState.update { state ->
                    if (state.phase == CallPhase.CONNECTING || state.phase == CallPhase.CONNECTED) {
                        state.copy(iceStatusLabel = "Negotiating ICE Path...")
                    } else state
                }
            }

            PeerConnection.IceConnectionState.CONNECTED,
            PeerConnection.IceConnectionState.COMPLETED -> {
                iceReconnectJob?.cancel()
                iceReconnectJob = null
                ringTimeoutJob?.cancel()
                ringTimeoutJob = null
                connectingTimeoutJob?.cancel()
                connectingTimeoutJob = null
                iceRefreshAttempts = 0
                viewModelScope.launch {
                    startCallTimerIfNeeded()
                    startStatsPollingIfNeeded()
                    _uiState.update { state ->
                        if (state.phase != CallPhase.IDLE && state.phase != CallPhase.ENDED) {
                            val (tier, note) = ConnectionQualityEvaluator.classifyConnectionQuality(
                                deviceNetwork = state.deviceNetwork,
                                rttMs = state.mediaStats.rttMs,
                                jitterMs = state.mediaStats.jitterMs,
                                packetLossPercent = state.mediaStats.packetLossPercent,
                                iceConnectionState = newState.name,
                                hasMeasuredMediaStats = state.mediaStats.hasMeasuredMediaStats
                            )
                            state.copy(
                                phase = CallPhase.CONNECTED,
                                statusLabel = "Connected • Free P2P Call",
                                isNetworkHandoffInProgress = false,
                                connectionTier = tier,
                                iceStatusLabel = buildIceStatusLabel(state, state.deviceNetwork, tier),
                                mediaStats = state.mediaStats.copy(
                                    iceConnectionState = newState.name,
                                    mediaQualityTier = tier,
                                    mediaQualityNote = note
                                )
                            )
                        } else state
                    }
                }
            }

            PeerConnection.IceConnectionState.DISCONNECTED,
            PeerConnection.IceConnectionState.FAILED -> {
                val hint = if (turnConfiguredForSession) {
                    "Call ended: peer network unreachable. Please try again."
                } else {
                    "Call ended: peer network unreachable (strict NAT/Wi-Fi without TURN relay)."
                }
                viewModelScope.launch {
                    _uiState.update { state ->
                        val (tier, note) = ConnectionQualityEvaluator.classifyConnectionQuality(
                            deviceNetwork = state.deviceNetwork,
                            rttMs = state.mediaStats.rttMs,
                            jitterMs = state.mediaStats.jitterMs,
                            packetLossPercent = state.mediaStats.packetLossPercent,
                            iceConnectionState = newState.name,
                            hasMeasuredMediaStats = state.mediaStats.hasMeasuredMediaStats
                        )
                        state.copy(
                            statusLabel = if (state.deviceNetwork.isOnlineWithInternet) {
                                "Reconnecting network..."
                            } else {
                                "Network lost — waiting to reconnect..."
                            },
                            iceStatusLabel = if (state.deviceNetwork.isOnlineWithInternet) {
                                "Reconnecting ICE..."
                            } else {
                                "No Internet — Waiting for Network"
                            },
                            connectionTier = tier,
                            mediaStats = state.mediaStats.copy(
                                iceConnectionState = newState.name,
                                mediaQualityTier = tier,
                                mediaQualityNote = note
                            )
                        )
                    }
                    if (_uiState.value.deviceNetwork.isOnlineWithInternet) {
                        triggerSafeIceRefresh(reason = "ice_${newState.name.lowercase()}")
                    }
                }
                scheduleIceReconnectTimeout(callId = callId, errorNotice = hint)
            }

            PeerConnection.IceConnectionState.CLOSED -> {
                iceReconnectJob?.cancel()
                iceReconnectJob = null
                statsPollingJob?.cancel()
                statsPollingJob = null
            }

            PeerConnection.IceConnectionState.NEW -> Unit
        }
    }

    private fun startStatsPollingIfNeeded() {
        if (statsPollingJob?.isActive == true) return
        statsPollingJob = viewModelScope.launch {
            while (true) {
                val state = _uiState.value
                val pc = peerConnection
                if (activeCallId == null || pc == null ||
                    (state.phase != CallPhase.CONNECTING && state.phase != CallPhase.CONNECTED)
                ) {
                    break
                }

                val report = withTimeoutOrNull(1_800L) {
                    collectPeerConnectionStats(pc)
                }
                if (report != null) {
                    val latestState = _uiState.value
                    val snapshot = statsTracker.parseReport(
                        report = report,
                        deviceNetwork = latestState.deviceNetwork,
                        iceConnectionState = latestState.iceConnectionState.ifBlank {
                            runCatching { pc.iceConnectionState().name }.getOrDefault("")
                        },
                        adaptiveVideoProfile = adaptiveVideoState.currentProfile
                    )

                    val previousProfile = adaptiveVideoState.currentProfile
                    val nextAdaptive = if (latestState.callType == "VIDEO" && latestState.isVideoEnabled) {
                        ConnectionQualityEvaluator.evaluateAdaptiveVideoStep(
                            state = adaptiveVideoState,
                            qualityTier = snapshot.mediaQualityTier,
                            rttMs = snapshot.rttMs,
                            packetLossPercent = snapshot.packetLossPercent,
                            nowMs = SystemClock.elapsedRealtime()
                        )
                    } else {
                        adaptiveVideoState
                    }
                    adaptiveVideoState = nextAdaptive

                    if (latestState.callType == "VIDEO" &&
                        latestState.isVideoEnabled &&
                        nextAdaptive.currentProfile != previousProfile
                    ) {
                        AdaptiveVideoController.applyVideoProfile(
                            peerConnection = pc,
                            videoCapturer = videoCapturer,
                            profile = nextAdaptive.currentProfile,
                            previousProfile = previousProfile
                        )
                    }

                    val finalSnapshot = snapshot.copy(adaptiveVideoProfile = nextAdaptive.currentProfile)
                    _uiState.update { current ->
                        current.copy(
                            connectionTier = finalSnapshot.mediaQualityTier,
                            mediaStats = finalSnapshot,
                            iceStatusLabel = buildIceStatusLabel(
                                state = current,
                                deviceNetwork = current.deviceNetwork,
                                tier = finalSnapshot.mediaQualityTier,
                                candidateSummary = finalSnapshot.selectedCandidatePairSummary
                            )
                        )
                    }
                }
                delay(STATS_POLL_INTERVAL_MS)
            }
        }
    }

    private suspend fun collectPeerConnectionStats(pc: PeerConnection): RTCStatsReport? =
        suspendCancellableCoroutine { cont ->
            runCatching {
                pc.getStats { report ->
                    if (cont.isActive) cont.resume(report)
                }
            }.onFailure {
                if (cont.isActive) cont.resume(null)
            }
        }

    private fun buildIceStatusLabel(
        state: ActiveCallUiState,
        deviceNetwork: DeviceNetworkSnapshot,
        tier: ConnectionQualityTier,
        candidateSummary: String = state.mediaStats.selectedCandidatePairSummary
    ): String {
        if (!deviceNetwork.isOnlineWithInternet || tier == ConnectionQualityTier.NO_INTERNET) {
            return "No Internet — Waiting for Network"
        }
        if (state.isNetworkHandoffInProgress) {
            return "Switching to ${deviceNetwork.transportType.label}..."
        }
        if (candidateSummary.isNotBlank()) {
            return candidateSummary
        }
        return if (state.hasTurnConfigured) "STUN + TURN Relay" else "STUN P2P"
    }

    private fun scheduleIceReconnectTimeout(callId: String, errorNotice: String) {
        if (iceReconnectJob?.isActive == true) return
        iceReconnectJob = viewModelScope.launch {
            delay(iceReconnectTimeoutMs)
            val currentPhase = _uiState.value.phase
            if (activeCallId == callId && currentPhase != CallPhase.IDLE && currentPhase != CallPhase.ENDED) {
                val duration = _uiState.value.durationSeconds.toLong()
                dismissedCallIds.add(callId)
                teardownWebRtcAndShowEnded(
                    statusText = "Call Ended",
                    errorNotice = errorNotice
                )
                viewModelScope.launch(ioDispatcher) {
                    runCatching {
                        repository.finishCallSession(callId, "ENDED", duration, "NETWORK_LOST")
                    }
                }
            }
        }
    }

    internal fun triggerTestIncomingCallSession(session: CallSession) {
        handleSessionsSnapshot(listOf(session))
    }

    private fun initPeerConnection(
        enableVideo: Boolean,
        iceConfig: ResolvedIceConfiguration
    ) {
        val appContext = getApplication<Application>().applicationContext

        val egl = EglBase.create()
        eglBase = egl

        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(appContext)
                .setEnableInternalTracer(false)
                .createInitializationOptions()
        )

        val encoderFactory = DefaultVideoEncoderFactory(egl.eglBaseContext, true, true)
        val decoderFactory = DefaultVideoDecoderFactory(egl.eglBaseContext)
        val factory = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(encoderFactory)
            .setVideoDecoderFactory(decoderFactory)
            .createPeerConnectionFactory()
        peerConnectionFactory = factory

        Log.d(TAG, "Initializing PeerConnection with ICE config: ${iceConfig.redactedSummary}")
        iceConfig.diagnosticNote?.let { note -> Log.w(TAG, note) }
        activeIceConfig = iceConfig
        val rtcConfig = IceServerConfig.buildRtcConfiguration(iceConfig)

        val observer = object : PeerConnection.Observer {
            override fun onSignalingChange(newState: PeerConnection.SignalingState?) = Unit

            override fun onIceConnectionChange(newState: PeerConnection.IceConnectionState?) {
                handleIceConnectionStateChanged(newState)
            }

            override fun onConnectionChange(newState: PeerConnection.PeerConnectionState?) {
                if (newState != null) {
                    _uiState.update { it.copy(peerConnectionState = newState.name) }
                }
            }

            override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit

            override fun onIceGatheringChange(newState: PeerConnection.IceGatheringState?) {
                if (newState != null) {
                    _uiState.update { it.copy(iceGatheringState = newState.name) }
                    Log.d(TAG, "ICE gathering state -> ${newState.name}")
                }
            }

            override fun onIceCandidate(candidate: IceCandidate?) {
                if (candidate == null) return
                val callId = activeCallId ?: return
                val participants = activeParticipants
                if (participants.size != 2) return
                _uiState.update { it.copy(gatheredCandidatesCount = it.gatheredCandidatesCount + 1) }
                viewModelScope.launch(ioDispatcher) {
                    repository.addIceCandidate(
                        callId = callId,
                        participantUids = participants,
                        sdpMid = candidate.sdpMid ?: "0",
                        sdpMLineIndex = candidate.sdpMLineIndex,
                        candidate = candidate.sdp
                    )
                }
            }

            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit

            override fun onAddStream(stream: MediaStream?) {
                val track = stream?.videoTracks?.firstOrNull() ?: return
                viewModelScope.launch {
                    _uiState.update { it.copy(remoteVideoTrack = track) }
                }
            }

            override fun onRemoveStream(stream: MediaStream?) = Unit
            override fun onDataChannel(dataChannel: DataChannel?) = Unit
            override fun onRenegotiationNeeded() = Unit

            override fun onAddTrack(receiver: RtpReceiver?, mediaStreams: Array<out MediaStream>?) {
                val track = receiver?.track()
                if (track is VideoTrack) {
                    viewModelScope.launch {
                        _uiState.update { it.copy(remoteVideoTrack = track) }
                    }
                }
            }

            override fun onTrack(transceiver: RtpTransceiver?) {
                val track = transceiver?.receiver?.track()
                if (track is VideoTrack) {
                    viewModelScope.launch {
                        _uiState.update { it.copy(remoteVideoTrack = track) }
                    }
                }
            }
        }

        val pc = factory.createPeerConnection(rtcConfig, observer)
            ?: throw IllegalStateException("PeerConnection creation failed.")
        peerConnection = pc

        val audioConstraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("googEchoCancellation", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googAutoGainControl", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googNoiseSuppression", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("googHighpassFilter", "true"))
        }
        val audioSrc = factory.createAudioSource(audioConstraints)
        audioSource = audioSrc
        val audioTrack = factory.createAudioTrack("ARDAMSa0", audioSrc).apply { setEnabled(true) }
        localAudioTrack = audioTrack
        pc.addTrack(audioTrack, listOf("ARDAMS"))

        if (enableVideo) {
            val capturer = createCameraCapturer(appContext)
            videoCapturer = capturer
            if (capturer != null) {
                val helper = SurfaceTextureHelper.create("SogoCaptureThread", egl.eglBaseContext)
                surfaceTextureHelper = helper
                val vSource = factory.createVideoSource(capturer.isScreencast)
                videoSource = vSource
                capturer.initialize(helper, appContext, vSource.capturerObserver)
                runCatching {
                    capturer.startCapture(
                        AdaptiveVideoProfile.HIGH.captureWidth,
                        AdaptiveVideoProfile.HIGH.captureHeight,
                        AdaptiveVideoProfile.HIGH.maxFramerate
                    )
                }
                val vTrack = factory.createVideoTrack("ARDAMSv0", vSource).apply { setEnabled(true) }
                localVideoTrack = vTrack
                pc.addTrack(vTrack, listOf("ARDAMS"))
            }
        }

        // Prioritize audio packet delivery over video and set sensible mobile video ceiling
        AdaptiveVideoController.prioritizeAudioSender(pc)
        adaptiveVideoState = AdaptiveVideoDecisionState(currentProfile = AdaptiveVideoProfile.HIGH)
        if (enableVideo) {
            AdaptiveVideoController.applyVideoProfile(
                peerConnection = pc,
                videoCapturer = null,
                profile = AdaptiveVideoProfile.HIGH,
                previousProfile = null
            )
        }
        startStatsPollingIfNeeded()

        _uiState.update {
            it.copy(
                eglContext = egl.eglBaseContext,
                localVideoTrack = localVideoTrack
            )
        }
    }

    private fun createCameraCapturer(context: Context): CameraVideoCapturer? {
        return runCatching {
            val enumerator: CameraEnumerator = if (Camera2Enumerator.isSupported(context)) {
                Camera2Enumerator(context)
            } else {
                Camera1Enumerator(false)
            }
            val deviceNames = enumerator.deviceNames
            val frontCamera = deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
                ?: deviceNames.firstOrNull()
            frontCamera?.let { enumerator.createCapturer(it, null) }
        }.getOrNull()
    }

    private fun configureAudioForCall(speakerOn: Boolean) {
        runCatching {
            val am = getApplication<Application>().getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (am != null) {
                requestCallAudioFocus(am)
                if (previousAudioMode == null) {
                    previousAudioMode = am.mode
                }
                if (previousSpeakerState == null) {
                    @Suppress("DEPRECATION")
                    previousSpeakerState = am.isSpeakerphoneOn
                }
                am.mode = AudioManager.MODE_IN_COMMUNICATION
                applySpeakerRouting(am, speakerOn)
            }
        }
    }

    internal fun applySpeakerRouting(am: AudioManager, speakerOn: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val devices = am.availableCommunicationDevices
                val targetDevice = if (speakerOn) {
                    devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                } else {
                    devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET }
                        ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES }
                        ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_USB_HEADSET }
                        ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLE_HEADSET }
                        ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }
                        ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
                }
                if (targetDevice != null) {
                    am.setCommunicationDevice(targetDevice)
                } else if (!speakerOn) {
                    am.clearCommunicationDevice()
                }
            }
        } else {
            runCatching {
                val outputs = am.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                val hasWiredHeadset = outputs.any {
                    it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                        it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                        it.type == AudioDeviceInfo.TYPE_USB_HEADSET
                }
                val hasBluetoothHeadset = outputs.any {
                    it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
                }
                @Suppress("DEPRECATION")
                if (!speakerOn && !hasWiredHeadset && hasBluetoothHeadset) {
                    am.startBluetoothSco()
                    am.isBluetoothScoOn = true
                    isBluetoothScoStarted = true
                } else if (isBluetoothScoStarted) {
                    am.isBluetoothScoOn = false
                    am.stopBluetoothSco()
                    isBluetoothScoStarted = false
                }
            }
        }
        runCatching {
            @Suppress("DEPRECATION")
            am.isSpeakerphoneOn = speakerOn
        }
    }

    internal fun requestCallAudioFocus(am: AudioManager) {
        if (hasCallAudioFocus) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .build()
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attrs)
                .setAcceptsDelayedFocusGain(false)
                .setOnAudioFocusChangeListener(callAudioFocusListener)
                .build()
            callAudioFocusRequest = req
            hasCallAudioFocus = am.requestAudioFocus(req) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } else {
            @Suppress("DEPRECATION")
            val result = am.requestAudioFocus(
                callAudioFocusListener,
                AudioManager.STREAM_VOICE_CALL,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
            )
            hasCallAudioFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        }
    }

    internal fun restoreAudioState() {
        runCatching {
            val am = getApplication<Application>().getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            if (am != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    runCatching { am.clearCommunicationDevice() }
                } else if (isBluetoothScoStarted) {
                    runCatching {
                        @Suppress("DEPRECATION")
                        am.isBluetoothScoOn = false
                        @Suppress("DEPRECATION")
                        am.stopBluetoothSco()
                    }
                }
                previousAudioMode?.let { am.mode = it }
                previousSpeakerState?.let {
                    @Suppress("DEPRECATION")
                    am.isSpeakerphoneOn = it
                }
                if (hasCallAudioFocus) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                        callAudioFocusRequest?.let { req ->
                            runCatching { am.abandonAudioFocusRequest(req) }
                        }
                    } else {
                        @Suppress("DEPRECATION")
                        runCatching { am.abandonAudioFocus(callAudioFocusListener) }
                    }
                }
            }
        }
        isBluetoothScoStarted = false
        callAudioFocusRequest = null
        hasCallAudioFocus = false
        previousAudioMode = null
        previousSpeakerState = null
    }

    private suspend fun createSdpOffer(
        pc: PeerConnection,
        enableVideo: Boolean,
        iceRestart: Boolean = false
    ): SessionDescription = suspendCancellableCoroutine { cont ->
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (enableVideo) "true" else "false"))
            if (iceRestart) {
                mandatory.add(MediaConstraints.KeyValuePair("IceRestart", "true"))
            }
        }
        pc.createOffer(object : SdpObserver {
            override fun onCreateSuccess(sdp: SessionDescription?) {
                if (sdp != null && cont.isActive) cont.resume(sdp)
                else if (cont.isActive) cont.resumeWithException(IllegalStateException("Null SDP offer"))
            }

            override fun onCreateFailure(error: String?) {
                if (cont.isActive) cont.resumeWithException(IllegalStateException(error ?: "Create offer failed"))
            }

            override fun onSetSuccess() = Unit
            override fun onSetFailure(error: String?) = Unit
        }, constraints)
    }

    private suspend fun createSdpAnswer(pc: PeerConnection): SessionDescription =
        suspendCancellableCoroutine { cont ->
            val constraints = MediaConstraints().apply {
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "true"))
            }
            pc.createAnswer(object : SdpObserver {
                override fun onCreateSuccess(sdp: SessionDescription?) {
                    if (sdp != null && cont.isActive) cont.resume(sdp)
                    else if (cont.isActive) cont.resumeWithException(IllegalStateException("Null SDP answer"))
                }

                override fun onCreateFailure(error: String?) {
                    if (cont.isActive) cont.resumeWithException(IllegalStateException(error ?: "Create answer failed"))
                }

                override fun onSetSuccess() = Unit
                override fun onSetFailure(error: String?) = Unit
            }, constraints)
        }

    private suspend fun setLocalSdp(pc: PeerConnection, sdp: SessionDescription) =
        suspendCancellableCoroutine<Unit> { cont ->
            pc.setLocalDescription(object : SdpObserver {
                override fun onSetSuccess() {
                    if (cont.isActive) cont.resume(Unit)
                }

                override fun onSetFailure(error: String?) {
                    if (cont.isActive) cont.resumeWithException(IllegalStateException(error ?: "Set local SDP failed"))
                }

                override fun onCreateSuccess(p0: SessionDescription?) = Unit
                override fun onCreateFailure(p0: String?) = Unit
            }, sdp)
        }

    private suspend fun setRemoteSdp(pc: PeerConnection, sdp: SessionDescription) =
        suspendCancellableCoroutine<Unit> { cont ->
            pc.setRemoteDescription(object : SdpObserver {
                override fun onSetSuccess() {
                    if (cont.isActive) cont.resume(Unit)
                }

                override fun onSetFailure(error: String?) {
                    if (cont.isActive) cont.resumeWithException(IllegalStateException(error ?: "Set remote SDP failed"))
                }

                override fun onCreateSuccess(p0: SessionDescription?) = Unit
                override fun onCreateFailure(p0: String?) = Unit
            }, sdp)
        }

    private fun releaseWebRtcResources() {
        ringtonePlayer.stopAll()
        OngoingCallService.stop(getApplication())
        unregisterNetworkCallback()

        iceObserverJob?.cancel()
        iceObserverJob = null
        iceReconnectJob?.cancel()
        iceReconnectJob = null
        ringTimeoutJob?.cancel()
        ringTimeoutJob = null
        connectingTimeoutJob?.cancel()
        connectingTimeoutJob = null
        timerJob?.cancel()
        timerJob = null
        statsPollingJob?.cancel()
        statsPollingJob = null

        statsTracker.reset()
        adaptiveVideoState = AdaptiveVideoDecisionState()
        activeIceConfig = null
        lastIceRefreshElapsedMs = 0L
        iceRefreshAttempts = 0
        appliedRenegotiationOfferSeq = 0L
        appliedRenegotiationAnswerSeq = 0L
        nextRenegotiationSeq = 0L
        isRenegotiationInProgress = false

        isStartingCall.set(false)
        activeCallId = null
        activeParticipants = emptyList()
        turnConfiguredForSession = false
        isRemoteDescriptionSet = false
        isAnswerApplied = false
        processedCandidateIds.clear()
        pendingRemoteCandidates.clear()

        runCatching { videoCapturer?.stopCapture() }
        runCatching { videoCapturer?.dispose() }
        videoCapturer = null

        runCatching { localVideoTrack?.dispose() }
        localVideoTrack = null

        runCatching { localAudioTrack?.dispose() }
        localAudioTrack = null

        runCatching { videoSource?.dispose() }
        videoSource = null

        runCatching { audioSource?.dispose() }
        audioSource = null

        runCatching { surfaceTextureHelper?.dispose() }
        surfaceTextureHelper = null

        runCatching { peerConnection?.close() }
        runCatching { peerConnection?.dispose() }
        peerConnection = null

        runCatching { peerConnectionFactory?.dispose() }
        peerConnectionFactory = null

        runCatching { eglBase?.release() }
        eglBase = null

        restoreAudioState()
    }

    private fun teardownWebRtcAndShowEnded(
        statusText: String = "Call Ended",
        errorNotice: String? = null
    ) {
        val prevState = _uiState.value
        releaseWebRtcResources()
        endedResetJob?.cancel()

        _uiState.value = ActiveCallUiState(
            phase = CallPhase.ENDED,
            callType = prevState.callType,
            peerName = prevState.peerName,
            peerPhotoUrl = prevState.peerPhotoUrl,
            isIncoming = prevState.isIncoming,
            durationSeconds = prevState.durationSeconds,
            statusLabel = statusText,
            errorMessage = errorNotice
        )

        endedResetJob = viewModelScope.launch {
            delay(ENDED_BANNER_DURATION_MS)
            if (_uiState.value.phase == CallPhase.ENDED) {
                _uiState.value = ActiveCallUiState(phase = CallPhase.IDLE)
            }
        }
    }

    private fun teardownWebRtcAndReset(errorNotice: String? = null) {
        endedResetJob?.cancel()
        endedResetJob = null
        releaseWebRtcResources()

        _uiState.value = ActiveCallUiState(
            phase = CallPhase.IDLE,
            errorMessage = errorNotice
        )
    }

    override fun onCleared() {
        val remainingId = activeCallId
        val duration = _uiState.value.durationSeconds.toLong()
        if (remainingId != null) {
            IncomingCallNotificationHelper.cancelCallNotification(getApplication(), remainingId)
            runCatching {
                kotlinx.coroutines.runBlocking(ioDispatcher) {
                    runCatching {
                        repository.finishCallSession(remainingId, "ENDED", duration, "APP_CLOSED")
                    }
                }
            }
        }
        teardownWebRtcAndReset()
        super.onCleared()
    }

    companion object {
        private const val TAG = "SogoWebRtcCall"
        private const val MAX_RING_AGE_MS = 5 * 60 * 1000L
        private const val OUTGOING_RING_TIMEOUT_MS = 45_000L
        private const val INCOMING_RING_TIMEOUT_MS = 50_000L
        private const val CONNECTING_TIMEOUT_MS = 22_000L
        private const val ICE_RECONNECT_TIMEOUT_MS = 18_000L
        private const val ENDED_BANNER_DURATION_MS = 1_600L
        private const val STATS_POLL_INTERVAL_MS = 2_500L
        private const val ICE_REFRESH_COOLDOWN_MS = 8_000L
        private const val MAX_ICE_REFRESH_ATTEMPTS = 4
    }
}
