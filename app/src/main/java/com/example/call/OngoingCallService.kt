package com.example.call

import android.Manifest
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/**
 * Foreground service active only while a WebRTC voice/video call is connecting or connected
 * and after runtime microphone (and camera for video) permissions have already been granted.
 * Uses Android 14+ `microphone` / `camera` foreground service types for Google Play compliance.
 */
class OngoingCallService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopServiceAndNotification()
            return START_NOT_STICKY
        }

        val callId = intent?.getStringExtra(IncomingCallNotificationHelper.EXTRA_CALL_ID)?.trim().orEmpty()
        val peerName = intent?.getStringExtra(IncomingCallNotificationHelper.EXTRA_CALLER_NAME)?.trim().orEmpty()
            .ifBlank { "SOGO Member" }
        val callType = if (intent?.getStringExtra(IncomingCallNotificationHelper.EXTRA_CALL_TYPE) == "AUDIO") {
            "AUDIO"
        } else {
            "VIDEO"
        }

        val hasMic = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (callId.isBlank() || !hasMic) {
            stopServiceAndNotification()
            return START_NOT_STICKY
        }

        val hasCamera = ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        val includeCameraType = callType == "VIDEO" && hasCamera

        IncomingCallNotificationHelper.ensureNotificationChannel(this)
        val notification = IncomingCallNotificationHelper.buildOngoingCallNotification(
            context = this,
            callId = callId,
            peerName = peerName,
            callType = callType
        )

        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            if (includeCameraType) {
                type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            }
            type
        } else {
            0
        }

        val started = runCatching {
            ServiceCompat.startForeground(this, ONGOING_NOTIFICATION_ID, notification, fgsType)
            true
        }.getOrDefault(false)

        if (!started) {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun stopServiceAndNotification() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    companion object {
        private const val ACTION_START = "com.sogo.chatandmeet.action.START_ONGOING_CALL"
        private const val ACTION_STOP = "com.sogo.chatandmeet.action.STOP_ONGOING_CALL"
        private const val ONGOING_NOTIFICATION_ID = 9_901

        fun tryStart(
            context: Context,
            callId: String,
            peerName: String,
            callType: String
        ): Boolean {
            if (callId.isBlank()) return false
            val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            if (!hasMic) return false

            val intent = Intent(context, OngoingCallService::class.java).apply {
                action = ACTION_START
                putExtra(IncomingCallNotificationHelper.EXTRA_CALL_ID, callId)
                putExtra(IncomingCallNotificationHelper.EXTRA_CALLER_NAME, peerName)
                putExtra(IncomingCallNotificationHelper.EXTRA_CALL_TYPE, callType)
            }
            return runCatching {
                ContextCompat.startForegroundService(context, intent)
                true
            }.getOrDefault(false)
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, OngoingCallService::class.java))
            }
        }
    }
}
