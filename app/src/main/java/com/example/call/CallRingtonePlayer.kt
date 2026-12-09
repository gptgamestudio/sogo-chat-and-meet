package com.example.call

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log
import com.example.data.preferences.AppPreferencesStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.WeakHashMap

data class RingtonePlaybackStatus(
    val isRinging: Boolean = false,
    val isPreviewing: Boolean = false,
    val activeCallId: String? = null,
    val activePreset: CallRingtonePreset? = null,
    val isVibrating: Boolean = false,
    val usedFallbackDefault: Boolean = false
)

interface RingtoneAudioBackend {
    fun startAudio(uri: Uri, volume: Float, looping: Boolean, onCompletion: () -> Unit): Boolean
    fun startAudio(
        uri: Uri,
        volume: Float,
        looping: Boolean,
        isPreview: Boolean,
        onCompletion: () -> Unit
    ): Boolean = startAudio(uri, volume, looping, onCompletion)
    fun stopAudio()
    fun startVibration()
    fun stopVibration()
}

class CallRingtonePlayer internal constructor(
    context: Context,
    private val audioBackend: RingtoneAudioBackend = AndroidRingtoneAudioBackend(context.applicationContext),
    initialCachedConfig: CallRingtoneConfig? = null,
    private val loadConfig: (suspend () -> CallRingtoneConfig)? = null
) {
    private val appContext = context.applicationContext
    private val prefsStore = AppPreferencesStore(appContext)
    private val lock = Any()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val playerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var activeTimeoutJob: Job? = null
    private var activeLoadJob: Job? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var hasAudioFocus = false
    private var activeCallIdInternal: String? = null
    private var activeConfigInternal: CallRingtoneConfig? = null

    @Volatile
    private var cachedConfig: CallRingtoneConfig? = initialCachedConfig

    private val _playbackState = MutableStateFlow(RingtonePlaybackStatus())
    val playbackState: StateFlow<RingtonePlaybackStatus> = _playbackState.asStateFlow()

    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                Log.d(TAG, "Audio focus lost ($focusChange); stopping ringtone playback.")
                stopAudioOnly()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                // Keep vibration intact; pause audio cleanly on ringtone channel
                stopAudioOnly()
            }
        }
    }

    fun updateCachedConfig(config: CallRingtoneConfig) {
        cachedConfig = config
    }

    fun warmUpConfigAsync() {
        playerScope.launch {
            runCatching {
                cachedConfig = prefsStore.getCallRingtoneConfigSnapshot()
            }
        }
    }

    fun startIncomingCallRingtone(
        callId: String,
        callType: String,
        configOverride: CallRingtoneConfig? = null
    ) {
        val cleanCallId = callId.trim()
        if (cleanCallId.isBlank()) return

        synchronized(lock) {
            if (configOverride == null &&
                activeCallIdInternal == cleanCallId &&
                (_playbackState.value.isRinging || activeLoadJob?.isActive == true)
            ) {
                // Ignore duplicate start for the exact same active or pending call
                return
            }
            if (configOverride != null &&
                activeCallIdInternal == cleanCallId &&
                _playbackState.value.isRinging
            ) {
                return
            }
            // Cancel any preview or previous call ringtone before starting a new call
            stopAllLocked()
            activeCallIdInternal = cleanCallId
        }

        val immediateConfig = configOverride ?: cachedConfig
        if (immediateConfig != null) {
            beginIncomingPlayback(cleanCallId, callType, immediateConfig)
        } else {
            val job = playerScope.launch {
                val loadedConfig = runCatching {
                    loadConfig?.invoke() ?: prefsStore.getCallRingtoneConfigSnapshot()
                }.getOrDefault(CallRingtoneConfig())
                cachedConfig = loadedConfig
                synchronized(lock) {
                    activeLoadJob = null
                    if (activeCallIdInternal != cleanCallId) return@launch
                }
                beginIncomingPlayback(cleanCallId, callType, loadedConfig)
            }
            synchronized(lock) {
                if (activeCallIdInternal == cleanCallId && !job.isCompleted) {
                    activeLoadJob = job
                }
            }
        }
    }

    private fun beginIncomingPlayback(
        callId: String,
        callType: String,
        config: CallRingtoneConfig
    ) {
        synchronized(lock) {
            if (activeCallIdInternal != callId) return
            activeConfigInternal = config

            val ringerPolicy = evaluateSystemRingerPolicy(config)
            val chosenPreset = config.resolveEffectivePreset(callType)
            var audioStarted = false
            var usedFallback = false

            if (ringerPolicy.allowAudio) {
                if (requestRingtoneAudioFocus()) {
                    val primaryStarted = tryStartPresetAudio(
                        preset = chosenPreset,
                        customAudioUri = config.customAudioUri,
                        volume = config.sanitizedVolume,
                        looping = true,
                        onCompletion = {}
                    )
                    if (primaryStarted) {
                        audioStarted = true
                    } else if (chosenPreset != CallRingtonePreset.SOGO_DEFAULT) {
                        usedFallback = true
                        audioStarted = tryStartPresetAudio(
                            preset = CallRingtonePreset.SOGO_DEFAULT,
                            customAudioUri = null,
                            volume = config.sanitizedVolume,
                            looping = true,
                            onCompletion = {}
                        )
                    }
                }
            }

            if (ringerPolicy.allowVibration) {
                audioBackend.startVibration()
            }

            _playbackState.value = RingtonePlaybackStatus(
                isRinging = audioStarted || ringerPolicy.allowVibration,
                isPreviewing = false,
                activeCallId = callId,
                activePreset = if (usedFallback) CallRingtonePreset.SOGO_DEFAULT else chosenPreset,
                isVibrating = ringerPolicy.allowVibration,
                usedFallbackDefault = usedFallback
            )

            scheduleSafetyTimeoutLocked(callId, MAX_RING_DURATION_MS)
        }
    }

    fun startPreview(
        preset: CallRingtonePreset,
        volume: Float,
        customAudioUri: String? = null,
        onComplete: () -> Unit = {}
    ): Boolean {
        synchronized(lock) {
            if (activeCallIdInternal != null && _playbackState.value.isRinging) {
                // Never interrupt a live incoming call ringtone for a settings preview
                return false
            }
            stopAllLocked()
            if (!requestPreviewAudioFocus()) {
                return false
            }
            val safeVolume = volume.coerceIn(0f, 1f)
            var usedFallback = false
            var started = tryStartPresetAudio(
                preset = preset,
                customAudioUri = customAudioUri,
                volume = safeVolume,
                looping = false,
                isPreview = true,
                onCompletion = {
                    mainHandler.post {
                        stopAll()
                        onComplete()
                    }
                }
            )
            var resolvedPreset = preset
            if (!started && preset != CallRingtonePreset.SOGO_DEFAULT) {
                usedFallback = true
                resolvedPreset = CallRingtonePreset.SOGO_DEFAULT
                started = tryStartPresetAudio(
                    preset = CallRingtonePreset.SOGO_DEFAULT,
                    customAudioUri = null,
                    volume = safeVolume,
                    looping = false,
                    isPreview = true,
                    onCompletion = {
                        mainHandler.post {
                            stopAll()
                            onComplete()
                        }
                    }
                )
            }
            if (!started) {
                abandonRingtoneAudioFocus()
                return false
            }
            _playbackState.value = RingtonePlaybackStatus(
                isRinging = false,
                isPreviewing = true,
                activeCallId = null,
                activePreset = resolvedPreset,
                isVibrating = false,
                usedFallbackDefault = usedFallback
            )
            schedulePreviewTimeoutLocked(MAX_PREVIEW_DURATION_MS, onComplete)
            return true
        }
    }

    fun stopIfCallMatches(callId: String?) {
        val clean = callId?.trim().orEmpty()
        if (clean.isBlank()) return
        synchronized(lock) {
            if (activeCallIdInternal == clean) {
                stopAllLocked()
            }
        }
    }

    fun stopAll() {
        synchronized(lock) {
            stopAllLocked()
        }
    }

    internal fun evaluateSystemRingerPolicy(config: CallRingtoneConfig): SystemRingerPolicy {
        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        val ringerMode = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL

        val notifManager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val interruptionFilter = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            notifManager?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
        } else {
            NotificationManager.INTERRUPTION_FILTER_ALL
        }

        val dndSuppressesCalls = interruptionFilter == NotificationManager.INTERRUPTION_FILTER_NONE ||
            interruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALARMS

        val allowVibration = config.vibrationEnabled &&
            !dndSuppressesCalls &&
            ringerMode != AudioManager.RINGER_MODE_SILENT

        val allowAudio = config.ringtoneEnabled &&
            config.sanitizedVolume > 0f &&
            !dndSuppressesCalls &&
            ringerMode == AudioManager.RINGER_MODE_NORMAL

        return SystemRingerPolicy(allowAudio = allowAudio, allowVibration = allowVibration)
    }

    private fun tryStartPresetAudio(
        preset: CallRingtonePreset,
        customAudioUri: String?,
        volume: Float,
        looping: Boolean,
        isPreview: Boolean = false,
        onCompletion: () -> Unit
    ): Boolean {
        val uri = resolvePresetUri(preset, customAudioUri) ?: return false
        return runCatching {
            audioBackend.startAudio(uri, volume, looping, isPreview, onCompletion)
        }.getOrDefault(false)
    }

    internal fun resolvePresetUri(
        preset: CallRingtonePreset,
        customAudioUri: String?
    ): Uri? {
        return when (preset) {
            CallRingtonePreset.CUSTOM_DEVICE_AUDIO -> {
                val parsed = customAudioUri?.trim()?.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
                parsed ?: rawResourceUri(CallRingtonePreset.SOGO_DEFAULT.rawResId)
            }
            CallRingtonePreset.SYSTEM_DEFAULT -> {
                RingtoneManager.getActualDefaultRingtoneUri(appContext, RingtoneManager.TYPE_RINGTONE)
                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
                    ?: rawResourceUri(CallRingtonePreset.SOGO_DEFAULT.rawResId)
            }
            else -> rawResourceUri(preset.rawResId)
        }
    }

    private fun rawResourceUri(rawResId: Int?): Uri? {
        val resId = rawResId ?: return null
        return Uri.parse("android.resource://${appContext.packageName}/$resId")
    }

    private fun stopAudioOnly() {
        synchronized(lock) {
            audioBackend.stopAudio()
            abandonRingtoneAudioFocus()
            val cur = _playbackState.value
            _playbackState.value = cur.copy(
                isRinging = cur.isVibrating,
                isPreviewing = false
            )
        }
    }

    private fun stopAllLocked() {
        activeLoadJob?.cancel()
        activeLoadJob = null
        activeTimeoutJob?.cancel()
        activeTimeoutJob = null
        activeCallIdInternal = null
        activeConfigInternal = null
        audioBackend.stopAudio()
        audioBackend.stopVibration()
        abandonRingtoneAudioFocus()
        _playbackState.value = RingtonePlaybackStatus()
    }

    private fun scheduleSafetyTimeoutLocked(callId: String, timeoutMs: Long) {
        activeTimeoutJob?.cancel()
        activeTimeoutJob = playerScope.launch {
            delay(timeoutMs)
            synchronized(lock) {
                if (activeCallIdInternal == callId) {
                    stopAllLocked()
                }
            }
        }
    }

    private fun schedulePreviewTimeoutLocked(timeoutMs: Long, onComplete: () -> Unit) {
        activeTimeoutJob?.cancel()
        activeTimeoutJob = playerScope.launch {
            delay(timeoutMs)
            var stopped = false
            synchronized(lock) {
                if (_playbackState.value.isPreviewing) {
                    stopAllLocked()
                    stopped = true
                }
            }
            if (stopped) {
                onComplete()
            }
        }
    }

    private fun requestRingtoneAudioFocus(): Boolean =
        requestAudioFocusInternal(
            usage = AudioAttributes.USAGE_NOTIFICATION_RINGTONE,
            contentType = AudioAttributes.CONTENT_TYPE_SONIFICATION,
            legacyStreamType = AudioManager.STREAM_RING
        )

    private fun requestPreviewAudioFocus(): Boolean =
        requestAudioFocusInternal(
            usage = AudioAttributes.USAGE_MEDIA,
            contentType = AudioAttributes.CONTENT_TYPE_MUSIC,
            legacyStreamType = AudioManager.STREAM_MUSIC
        )

    private fun requestAudioFocusInternal(
        usage: Int,
        contentType: Int,
        legacyStreamType: Int
    ): Boolean {
        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return true
        val attrs = AudioAttributes.Builder()
            .setUsage(usage)
            .setContentType(contentType)
            .build()

        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attrs)
                .setAcceptsDelayedFocusGain(false)
                .setOnAudioFocusChangeListener(focusChangeListener)
                .build()
            audioFocusRequest = req
            audioManager.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            audioManager.requestAudioFocus(
                focusChangeListener,
                legacyStreamType,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
            )
        }
        hasAudioFocus = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        return hasAudioFocus
    }

    private fun abandonRingtoneAudioFocus() {
        if (!hasAudioFocus) return
        val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (audioManager != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                audioFocusRequest?.let { req ->
                    runCatching { audioManager.abandonAudioFocusRequest(req) }
                }
            } else {
                @Suppress("DEPRECATION")
                runCatching { audioManager.abandonAudioFocus(focusChangeListener) }
            }
        }
        audioFocusRequest = null
        hasAudioFocus = false
    }

    internal fun simulateAudioFocusChangeForTests(focusChange: Int) {
        focusChangeListener.onAudioFocusChange(focusChange)
    }

    data class SystemRingerPolicy(
        val allowAudio: Boolean,
        val allowVibration: Boolean
    )

    companion object {
        private const val TAG = "SogoCallRingtone"
        private const val MAX_RING_DURATION_MS = 55_000L
        private const val MAX_PREVIEW_DURATION_MS = 8_000L

        private val instancesByAppContext = WeakHashMap<Context, CallRingtonePlayer>()

        fun shared(context: Context): CallRingtonePlayer {
            val appCtx = context.applicationContext ?: context
            return synchronized(this) {
                instancesByAppContext.getOrPut(appCtx) {
                    CallRingtonePlayer(appCtx)
                }
            }
        }
    }
}

private class AndroidRingtoneAudioBackend(
    private val appContext: Context
) : RingtoneAudioBackend {
    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null

    override fun startAudio(
        uri: Uri,
        volume: Float,
        looping: Boolean,
        onCompletion: () -> Unit
    ): Boolean = startAudio(uri, volume, looping, isPreview = false, onCompletion = onCompletion)

    override fun startAudio(
        uri: Uri,
        volume: Float,
        looping: Boolean,
        isPreview: Boolean,
        onCompletion: () -> Unit
    ): Boolean {
        stopAudio()
        val player = MediaPlayer()
        val safeVol = volume.coerceIn(0f, 1f)
        return try {
            val attrs = AudioAttributes.Builder()
                .setUsage(
                    if (isPreview) AudioAttributes.USAGE_MEDIA
                    else AudioAttributes.USAGE_NOTIFICATION_RINGTONE
                )
                .setContentType(
                    if (isPreview) AudioAttributes.CONTENT_TYPE_MUSIC
                    else AudioAttributes.CONTENT_TYPE_SONIFICATION
                )
                .build()
            player.setAudioAttributes(attrs)
            player.setDataSource(appContext, uri)
            player.isLooping = looping
            player.setOnErrorListener { mp, _, _ ->
                runCatching { mp.release() }
                if (mediaPlayer === mp) mediaPlayer = null
                true
            }
            player.setOnCompletionListener { mp ->
                if (!looping) {
                    runCatching { mp.release() }
                    if (mediaPlayer === mp) mediaPlayer = null
                    onCompletion()
                }
            }
            player.prepare()
            player.setVolume(safeVol, safeVol)
            player.start()
            mediaPlayer = player
            true
        } catch (e: Exception) {
            Log.w("SogoCallRingtone", "Unable to start ringtone URI ($uri): ${e.message}")
            runCatching { player.reset() }
            runCatching { player.release() }
            false
        }
    }

    override fun stopAudio() {
        val player = mediaPlayer ?: return
        mediaPlayer = null
        runCatching {
            if (player.isPlaying) {
                player.stop()
            }
        }
        runCatching { player.reset() }
        runCatching { player.release() }
    }

    override fun startVibration() {
        stopVibration()
        val vib = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return

        if (!vib.hasVibrator()) return
        vibrator = vib
        val pattern = longArrayOf(0L, 650L, 850L)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val effect = VibrationEffect.createWaveform(pattern, 0)
            val vibAttrs = VibrationAttributes.Builder()
                .setUsage(VibrationAttributes.USAGE_RINGTONE)
                .build()
            vib.vibrate(effect, vibAttrs)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val effect = VibrationEffect.createWaveform(pattern, 0)
            vib.vibrate(effect)
        } else {
            @Suppress("DEPRECATION")
            vib.vibrate(pattern, 0)
        }
    }

    override fun stopVibration() {
        val vib = vibrator ?: return
        vibrator = null
        runCatching { vib.cancel() }
    }
}
