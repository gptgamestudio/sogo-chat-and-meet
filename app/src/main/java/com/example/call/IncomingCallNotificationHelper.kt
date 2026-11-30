package com.example.call

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import java.util.Collections

enum class CallPushType {
    CALL_INCOMING,
    CALL_CANCELLED,
    CALL_ENDED
}

data class IncomingCallPushPayload(
    val type: CallPushType,
    val callId: String,
    val callerId: String,
    val recipientId: String,
    val callerName: String,
    val callerPhotoUrl: String?,
    val callType: String,
    val sentAtMillis: Long?
)

data class CallNotificationTapEvent(
    val callId: String,
    val callerId: String,
    val recipientId: String,
    val callerName: String,
    val callType: String,
    val action: String
)

sealed class IncomingCallValidationResult {
    data class ValidIncoming(val payload: IncomingCallPushPayload) : IncomingCallValidationResult()
    data class CancelCall(val payload: IncomingCallPushPayload) : IncomingCallValidationResult()
    data class Ignored(val reason: String) : IncomingCallValidationResult()
}

object IncomingCallNotificationHelper {

    private const val TAG = "SogoCallPush"

    const val CHANNEL_ID = "sogo_incoming_calls"
    const val CHANNEL_NAME = "Incoming Video & Voice Calls"

    const val EXTRA_CALL_ID = "sogo_extra_call_id"
    const val EXTRA_CALLER_ID = "sogo_extra_caller_id"
    const val EXTRA_RECIPIENT_ID = "sogo_extra_recipient_id"
    const val EXTRA_CALLER_NAME = "sogo_extra_caller_name"
    const val EXTRA_CALLER_PHOTO_URL = "sogo_extra_caller_photo_url"
    const val EXTRA_CALL_TYPE = "sogo_extra_call_type"
    const val EXTRA_CALL_ACTION = "sogo_extra_call_action"

    const val ACTION_OPEN = "OPEN"
    const val ACTION_ACCEPT = "ACCEPT"
    const val ACTION_DECLINE = "DECLINE"

    const val MAX_CALL_PUSH_AGE_MS = 90_000L
    private const val MAX_FUTURE_CLOCK_SKEW_MS = 30_000L
    private const val MAX_TRACKED_CALL_IDS = 128

    private val SAFE_ID_REGEX = Regex("^[A-Za-z0-9_-]{3,128}$")

    private val seenIncomingCallIds = Collections.synchronizedSet(linkedSetOf<String>())
    private val cancelledCallIds = Collections.synchronizedSet(linkedSetOf<String>())

    fun parseAndValidateIncomingCall(
        data: Map<String, String>,
        expectedRecipientUid: String?,
        nowMillis: Long = System.currentTimeMillis(),
        recordDeduplication: Boolean = true
    ): IncomingCallValidationResult {
        val rawType = data["type"]?.trim()?.uppercase().orEmpty()
        val pushType = when (rawType) {
            "CALL_INCOMING", "INCOMING_CALL" -> CallPushType.CALL_INCOMING
            "CALL_CANCELLED", "CALL_CANCELED", "CALL_DECLINED" -> CallPushType.CALL_CANCELLED
            "CALL_ENDED" -> CallPushType.CALL_ENDED
            else -> return IncomingCallValidationResult.Ignored("Unsupported push type: $rawType")
        }

        val callId = data["callId"]?.trim().orEmpty()
        val callerId = data["callerId"]?.trim().orEmpty()
        val recipientId = (data["recipientId"] ?: data["calleeId"])?.trim().orEmpty()

        if (!SAFE_ID_REGEX.matches(callId)) {
            return IncomingCallValidationResult.Ignored("Invalid callId format.")
        }
        if (!SAFE_ID_REGEX.matches(callerId) || !SAFE_ID_REGEX.matches(recipientId)) {
            return IncomingCallValidationResult.Ignored("Missing or invalid participant UIDs.")
        }
        if (callerId == recipientId) {
            return IncomingCallValidationResult.Ignored("Caller and recipient UIDs cannot match.")
        }
        if (expectedRecipientUid.isNullOrBlank()) {
            return IncomingCallValidationResult.Ignored("No signed-in recipient session.")
        }
        if (recipientId != expectedRecipientUid) {
            return IncomingCallValidationResult.Ignored("Push recipient UID does not match signed-in user.")
        }

        val expiresAtMillis = data["expiresAtMs"]?.trim()?.toLongOrNull()
        if (expiresAtMillis != null && nowMillis > expiresAtMillis) {
            return IncomingCallValidationResult.Ignored("Call notification expired.")
        }

        val sentAtMillis = (data["sentAtMs"] ?: data["timestampMs"] ?: data["createdAtMs"])
            ?.trim()
            ?.toLongOrNull()
        if (sentAtMillis != null) {
            if (nowMillis - sentAtMillis > MAX_CALL_PUSH_AGE_MS) {
                return IncomingCallValidationResult.Ignored("Stale incoming call notification.")
            }
            if (sentAtMillis - nowMillis > MAX_FUTURE_CLOCK_SKEW_MS) {
                return IncomingCallValidationResult.Ignored("Invalid call timestamp skew.")
            }
        }

        val callerName = data["callerName"]?.trim()?.takeIf { it.isNotBlank() }?.take(60)
            ?: "SOGO Member"
        val callerPhotoUrl = data["callerPhotoUrl"]?.trim()?.takeIf { it.isNotBlank() && it.length <= 2048 }
        val callType = if (data["callType"]?.trim()?.uppercase() == "AUDIO") "AUDIO" else "VIDEO"

        val payload = IncomingCallPushPayload(
            type = pushType,
            callId = callId,
            callerId = callerId,
            recipientId = recipientId,
            callerName = callerName,
            callerPhotoUrl = callerPhotoUrl,
            callType = callType,
            sentAtMillis = sentAtMillis
        )

        if (pushType == CallPushType.CALL_CANCELLED || pushType == CallPushType.CALL_ENDED) {
            if (recordDeduplication) {
                trackBounded(cancelledCallIds, callId)
            }
            return IncomingCallValidationResult.CancelCall(payload)
        }

        if (recordDeduplication) {
            if (cancelledCallIds.contains(callId)) {
                return IncomingCallValidationResult.Ignored("Call already cancelled/ended.")
            }
            if (!seenIncomingCallIds.add(callId)) {
                return IncomingCallValidationResult.Ignored("Duplicate incoming call push suppressed.")
            }
            trimSetIfNeeded(seenIncomingCallIds)
        }

        return IncomingCallValidationResult.ValidIncoming(payload)
    }

    fun markCallEndedOrDismissed(callId: String) {
        if (callId.isBlank()) return
        trackBounded(cancelledCallIds, callId)
    }

    fun resetDeduplicationForTests() {
        seenIncomingCallIds.clear()
        cancelledCallIds.clear()
    }

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts for incoming SOGO Chat & Meet calls when the app is in the background."
            enableVibration(true)
            setShowBadge(true)
            lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
        }
        manager.createNotificationChannel(channel)
    }

    fun canPostNotifications(context: Context): Boolean {
        val runtimeGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return runtimeGranted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun showIncomingCallNotification(
        context: Context,
        payload: IncomingCallPushPayload
    ): Boolean {
        ensureNotificationChannel(context)
        if (!canPostNotifications(context)) {
            Log.d(TAG, "POST_NOTIFICATIONS disabled/denied; relying on in-app Firestore call signaling.")
            return false
        }

        val notificationId = notificationIdForCall(payload.callId)
        val openIntent = buildTapPendingIntent(context, payload, ACTION_OPEN, requestOffset = 1)
        val acceptIntent = buildTapPendingIntent(context, payload, ACTION_ACCEPT, requestOffset = 2)
        val declineIntent = buildTapPendingIntent(context, payload, ACTION_DECLINE, requestOffset = 3)

        val typeLabel = if (payload.callType == "VIDEO") "Incoming Video Call" else "Incoming Voice Call"
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(payload.callerName)
            .setContentText("$typeLabel • Tap to answer")
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setTimeoutAfter(MAX_CALL_PUSH_AGE_MS)
            .setContentIntent(openIntent)
            .addAction(0, "Decline", declineIntent)
            .addAction(0, "Accept", acceptIntent)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            true
        } catch (se: SecurityException) {
            Log.w(TAG, "SecurityException posting call notification: ${se.message}")
            false
        }
    }

    fun cancelCallNotification(context: Context, callId: String) {
        if (callId.isBlank()) return
        markCallEndedOrDismissed(callId)
        runCatching {
            NotificationManagerCompat.from(context).cancel(notificationIdForCall(callId))
        }
    }

    fun buildMainActivityTapIntent(
        context: Context,
        payload: IncomingCallPushPayload,
        action: String = ACTION_OPEN
    ): Intent {
        return Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_CALL_ID, payload.callId)
            putExtra(EXTRA_CALLER_ID, payload.callerId)
            putExtra(EXTRA_RECIPIENT_ID, payload.recipientId)
            putExtra(EXTRA_CALLER_NAME, payload.callerName)
            payload.callerPhotoUrl?.let { putExtra(EXTRA_CALLER_PHOTO_URL, it) }
            putExtra(EXTRA_CALL_TYPE, payload.callType)
            putExtra(EXTRA_CALL_ACTION, action)
        }
    }

    fun parseNotificationTapIntent(intent: Intent?): CallNotificationTapEvent? {
        if (intent == null) return null
        val callId = intent.getStringExtra(EXTRA_CALL_ID)?.trim().orEmpty()
        val callerId = intent.getStringExtra(EXTRA_CALLER_ID)?.trim().orEmpty()
        val recipientId = intent.getStringExtra(EXTRA_RECIPIENT_ID)?.trim().orEmpty()
        if (!SAFE_ID_REGEX.matches(callId) ||
            !SAFE_ID_REGEX.matches(callerId) ||
            !SAFE_ID_REGEX.matches(recipientId) ||
            callerId == recipientId
        ) {
            return null
        }
        val callerName = intent.getStringExtra(EXTRA_CALLER_NAME)?.trim()?.takeIf { it.isNotBlank() }
            ?: "SOGO Member"
        val callType = if (intent.getStringExtra(EXTRA_CALL_TYPE)?.trim()?.uppercase() == "AUDIO") {
            "AUDIO"
        } else {
            "VIDEO"
        }
        val action = when (intent.getStringExtra(EXTRA_CALL_ACTION)?.trim()?.uppercase()) {
            ACTION_ACCEPT -> ACTION_ACCEPT
            ACTION_DECLINE -> ACTION_DECLINE
            else -> ACTION_OPEN
        }
        return CallNotificationTapEvent(
            callId = callId,
            callerId = callerId,
            recipientId = recipientId,
            callerName = callerName,
            callType = callType,
            action = action
        )
    }

    fun clearCallExtras(intent: Intent?) {
        intent ?: return
        intent.removeExtra(EXTRA_CALL_ID)
        intent.removeExtra(EXTRA_CALLER_ID)
        intent.removeExtra(EXTRA_RECIPIENT_ID)
        intent.removeExtra(EXTRA_CALLER_NAME)
        intent.removeExtra(EXTRA_CALLER_PHOTO_URL)
        intent.removeExtra(EXTRA_CALL_TYPE)
        intent.removeExtra(EXTRA_CALL_ACTION)
    }

    private fun buildTapPendingIntent(
        context: Context,
        payload: IncomingCallPushPayload,
        action: String,
        requestOffset: Int
    ): PendingIntent {
        val intent = buildMainActivityTapIntent(context, payload, action)
        val requestCode = (payload.callId.hashCode() and 0x0FFFFFFF) + requestOffset
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    internal fun notificationIdForCall(callId: String): Int =
        10_000 + (callId.hashCode() and 0x7FFF)

    private fun trackBounded(set: MutableSet<String>, value: String) {
        synchronized(set) {
            set.add(value)
            trimSetIfNeeded(set)
        }
    }

    private fun trimSetIfNeeded(set: MutableSet<String>) {
        synchronized(set) {
            while (set.size > MAX_TRACKED_CALL_IDS) {
                val oldest = set.firstOrNull() ?: break
                set.remove(oldest)
            }
        }
    }
}
