package com.example.call

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Short-lived foreground service (`shortService` on Android 14+) keeping incoming-call alerting,
 * notification priority, full-screen intent, and custom ringtone playback reliable while ringing.
 * Stops automatically when answered, declined, cancelled, or after max 55s incoming ring timeout.
 */
class IncomingCallAlertService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var timeoutJob: Job? = null
    private var activeCallId: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        if (action == ACTION_STOP) {
            val targetId = intent.getStringExtra(IncomingCallNotificationHelper.EXTRA_CALL_ID)
            if (targetId.isNullOrBlank() || targetId == activeCallId) {
                stopAlertingAndSelf()
            }
            return START_NOT_STICKY
        }

        val payload = extractPayload(intent)
        if (payload == null) {
            stopAlertingAndSelf()
            return START_NOT_STICKY
        }

        activeCallId = payload.callId
        IncomingCallNotificationHelper.ensureNotificationChannel(this)
        val notification = IncomingCallNotificationHelper.buildIncomingCallNotification(this, payload)
        val notificationId = IncomingCallNotificationHelper.notificationIdForCall(payload.callId)

        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE
        } else {
            0
        }
        val startedForeground = runCatching {
            ServiceCompat.startForeground(this, notificationId, notification, fgsType)
            true
        }.getOrDefault(false)

        if (!startedForeground) {
            stopSelf()
            return START_NOT_STICKY
        }

        CallRingtonePlayer.shared(this).startIncomingCallRingtone(
            callId = payload.callId,
            callType = payload.callType
        )

        timeoutJob?.cancel()
        timeoutJob = serviceScope.launch {
            delay(MAX_RING_SERVICE_DURATION_MS)
            stopAlertingAndSelf()
        }

        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        stopAlertingAndSelf()
        super.onTimeout(startId, fgsType)
    }

    override fun onDestroy() {
        timeoutJob?.cancel()
        timeoutJob = null
        activeCallId?.let { CallRingtonePlayer.shared(this).stopIfCallMatches(it) }
        activeCallId = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun stopAlertingAndSelf() {
        timeoutJob?.cancel()
        timeoutJob = null
        activeCallId?.let { CallRingtonePlayer.shared(this).stopIfCallMatches(it) }
        activeCallId = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun extractPayload(intent: Intent?): IncomingCallPushPayload? {
        val tap = IncomingCallNotificationHelper.parseNotificationTapIntent(intent) ?: return null
        val photo = intent?.getStringExtra(IncomingCallNotificationHelper.EXTRA_CALLER_PHOTO_URL)
        return IncomingCallPushPayload(
            type = CallPushType.CALL_INCOMING,
            callId = tap.callId,
            callerId = tap.callerId,
            recipientId = tap.recipientId,
            callerName = tap.callerName,
            callerPhotoUrl = photo,
            callType = tap.callType,
            sentAtMillis = null
        )
    }

    companion object {
        private const val ACTION_START = "com.sogo.chatandmeet.action.START_INCOMING_ALERT"
        private const val ACTION_STOP = "com.sogo.chatandmeet.action.STOP_INCOMING_ALERT"
        private const val MAX_RING_SERVICE_DURATION_MS = 55_000L

        fun tryStart(context: Context, payload: IncomingCallPushPayload): Boolean {
            val intent = Intent(context, IncomingCallAlertService::class.java).apply {
                action = ACTION_START
                putExtra(IncomingCallNotificationHelper.EXTRA_CALL_ID, payload.callId)
                putExtra(IncomingCallNotificationHelper.EXTRA_CALLER_ID, payload.callerId)
                putExtra(IncomingCallNotificationHelper.EXTRA_RECIPIENT_ID, payload.recipientId)
                putExtra(IncomingCallNotificationHelper.EXTRA_CALLER_NAME, payload.callerName)
                payload.callerPhotoUrl?.let {
                    putExtra(IncomingCallNotificationHelper.EXTRA_CALLER_PHOTO_URL, it)
                }
                putExtra(IncomingCallNotificationHelper.EXTRA_CALL_TYPE, payload.callType)
            }
            return runCatching {
                ContextCompat.startForegroundService(context, intent)
                true
            }.getOrDefault(false)
        }

        fun stop(context: Context, callId: String? = null) {
            val stopIntent = Intent(context, IncomingCallAlertService::class.java).apply {
                action = ACTION_STOP
                callId?.let { putExtra(IncomingCallNotificationHelper.EXTRA_CALL_ID, it) }
            }
            runCatching { context.stopService(stopIntent) }
        }
    }
}
