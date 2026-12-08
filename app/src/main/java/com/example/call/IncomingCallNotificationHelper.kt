package com.example.call

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Base64
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import com.example.MainActivity
import com.example.R
import com.example.ui.common.SogoEmojiTextHelper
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

    const val CHANNEL_ID = "sogo_incoming_calls_v2"
    const val CHANNEL_NAME = "Incoming Video & Voice Calls"
    const val ONGOING_CHANNEL_ID = "sogo_ongoing_calls"
    const val ONGOING_CHANNEL_NAME = "Ongoing Calls"
    const val MESSAGES_CHANNEL_ID = "sogo_messages_v1"
    const val MESSAGES_CHANNEL_NAME = "Messages & Chat"
    const val SOCIAL_CHANNEL_ID = "sogo_social_alerts_v1"
    const val SOCIAL_CHANNEL_NAME = "Calls, Likes & Matches"

    const val EXTRA_CALL_ID = "sogo_extra_call_id"
    const val EXTRA_CALLER_ID = "sogo_extra_caller_id"
    const val EXTRA_RECIPIENT_ID = "sogo_extra_recipient_id"
    const val EXTRA_CALLER_NAME = "sogo_extra_caller_name"
    const val EXTRA_CALLER_PHOTO_URL = "sogo_extra_caller_photo_url"
    const val EXTRA_CALL_TYPE = "sogo_extra_call_type"
    const val EXTRA_CALL_ACTION = "sogo_extra_call_action"

    const val EXTRA_DEEP_LINK_PARTNER_UID = "sogo_extra_deep_link_partner_uid"
    const val EXTRA_DEEP_LINK_OPEN_CHAT = "sogo_extra_deep_link_open_chat"
    const val EXTRA_DEEP_LINK_OPEN_CALLS = "sogo_extra_deep_link_open_calls"
    const val EXTRA_DEEP_LINK_NOTIFICATION_ID = "sogo_extra_deep_link_notif_id"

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

        val callerName = data["callerName"]?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.let { SogoEmojiTextHelper.safeTruncate(it, 60) }
            ?.ifBlank { "SOGO Member" }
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

        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Full-screen and heads-up alerts for incoming SOGO voice and video calls."
                // Audio is managed by CallRingtonePlayer so custom ringtones and DND work cleanly without double audio.
                setSound(null, null)
                enableVibration(false)
                setShowBadge(true)
                lockscreenVisibility = NotificationCompat.VISIBILITY_PUBLIC
            }
            manager.createNotificationChannel(channel)
        }

        if (manager.getNotificationChannel(ONGOING_CHANNEL_ID) == null) {
            val ongoing = NotificationChannel(
                ONGOING_CHANNEL_ID,
                ONGOING_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows while you are connected on a SOGO voice or video call."
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            }
            manager.createNotificationChannel(ongoing)
        }

        if (manager.getNotificationChannel(MESSAGES_CHANNEL_ID) == null) {
            val messagesChannel = NotificationChannel(
                MESSAGES_CHANNEL_ID,
                MESSAGES_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Alerts for new private messages and replies in SOGO."
                setShowBadge(true)
            }
            manager.createNotificationChannel(messagesChannel)
        }

        if (manager.getNotificationChannel(SOCIAL_CHANNEL_ID) == null) {
            val socialChannel = NotificationChannel(
                SOCIAL_CHANNEL_ID,
                SOCIAL_CHANNEL_NAME,
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Missed calls, matches, likes, and friend alerts."
                setShowBadge(true)
            }
            manager.createNotificationChannel(socialChannel)
        }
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

    fun canUseFullScreenIntent(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return false
        return runCatching { nm.canUseFullScreenIntent() }.getOrDefault(true)
    }

    fun buildManageFullScreenIntentSettingsIntent(context: Context): Intent? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return null
        return Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT).apply {
            data = Uri.parse("package:${context.packageName}")
        }
    }

    fun buildIncomingCallNotification(
        context: Context,
        payload: IncomingCallPushPayload
    ): Notification {
        ensureNotificationChannel(context)
        val openPendingIntent = buildIncomingScreenPendingIntent(context, payload, requestOffset = 1)
        val acceptPendingIntent = buildTapPendingIntent(context, payload, ACTION_ACCEPT, requestOffset = 2)
        val declinePendingIntent = buildDeclineBroadcastPendingIntent(context, payload, requestOffset = 3)
        val fullScreenPendingIntent = buildIncomingScreenPendingIntent(context, payload, requestOffset = 4)

        val callerPerson = buildPerson(payload.callerName, payload.callerPhotoUrl)
        val isVideo = payload.callType.equals("VIDEO", ignoreCase = true)
        val typeLabel = if (isVideo) "Incoming Video Call" else "Incoming Voice Call"

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(payload.callerName)
            .setContentText("$typeLabel • SOGO Chat & Meet")
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setTimeoutAfter(MAX_CALL_PUSH_AGE_MS)
            .setContentIntent(openPendingIntent)
            .addPerson(callerPerson)
            .setStyle(
                NotificationCompat.CallStyle.forIncomingCall(
                    callerPerson,
                    declinePendingIntent,
                    acceptPendingIntent
                ).setIsVideo(isVideo)
            )

        if (canUseFullScreenIntent(context)) {
            builder.setFullScreenIntent(fullScreenPendingIntent, true)
        }

        return builder.build()
    }

    fun buildOngoingCallNotification(
        context: Context,
        callId: String,
        peerName: String,
        callType: String
    ): Notification {
        ensureNotificationChannel(context)
        val openAppIntent = PendingIntent.getActivity(
            context,
            (callId.hashCode() and 0x0FFFFFFF) + 10,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val hangupPendingIntent = PendingIntent.getBroadcast(
            context,
            (callId.hashCode() and 0x0FFFFFFF) + 11,
            CallNotificationActionReceiver.buildHangupIntent(context, callId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val peerPerson = buildPerson(peerName, null)
        val isVideo = callType.equals("VIDEO", ignoreCase = true)

        return NotificationCompat.Builder(context, ONGOING_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(peerName)
            .setContentText(if (isVideo) "Ongoing SOGO Video Call" else "Ongoing SOGO Voice Call")
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOngoing(true)
            .setSilent(true)
            .setUsesChronometer(true)
            .setContentIntent(openAppIntent)
            .addPerson(peerPerson)
            .setStyle(
                NotificationCompat.CallStyle.forOngoingCall(
                    peerPerson,
                    hangupPendingIntent
                ).setIsVideo(isVideo)
            )
            .build()
    }

    fun showIncomingCallNotification(
        context: Context,
        payload: IncomingCallPushPayload
    ): Boolean {
        ensureNotificationChannel(context)
        if (!canPostNotifications(context)) {
            Log.d(TAG, "POST_NOTIFICATIONS disabled/denied; starting ringtone alert without system notification.")
            CallRingtonePlayer.shared(context).startIncomingCallRingtone(payload.callId, payload.callType)
            return false
        }

        val notificationId = notificationIdForCall(payload.callId)
        val notification = buildIncomingCallNotification(context, payload)

        val posted = try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            true
        } catch (se: SecurityException) {
            Log.w(TAG, "SecurityException posting call notification: ${se.message}")
            false
        }

        CallRingtonePlayer.shared(context).startIncomingCallRingtone(payload.callId, payload.callType)
        // Promote to short-lived incoming call alert foreground service when OS allows
        IncomingCallAlertService.tryStart(context, payload)
        return posted
    }

    fun cancelCallNotification(context: Context, callId: String) {
        if (callId.isBlank()) return
        markCallEndedOrDismissed(callId)
        CallRingtonePlayer.shared(context).stopIfCallMatches(callId)
        IncomingCallAlertService.stop(context, callId)
        runCatching {
            NotificationManagerCompat.from(context).cancel(notificationIdForCall(callId))
        }
    }

    data class AppNotificationTapEvent(
        val partnerUid: String?,
        val openChatTab: Boolean,
        val openCallsHistory: Boolean,
        val notificationId: String?
    )

    fun showMissedCallNotification(
        context: Context,
        callId: String,
        callerName: String,
        callerId: String,
        callType: String
    ): Boolean {
        ensureNotificationChannel(context)
        if (!canPostNotifications(context)) return false
        val safeName = SogoEmojiTextHelper.safeTruncate(callerName.ifBlank { "SOGO Member" }, 60)
        val isVideo = callType.equals("VIDEO", ignoreCase = true)
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_DEEP_LINK_OPEN_CALLS, true)
            if (SAFE_ID_REGEX.matches(callerId)) {
                putExtra(EXTRA_DEEP_LINK_PARTNER_UID, callerId)
            }
        }
        val requestCode = 30_000 + (callId.hashCode() and 0x7FFF)
        val pendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, SOCIAL_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(if (isVideo) "Missed video call" else "Missed voice call")
            .setContentText("From $safeName")
            .setCategory(NotificationCompat.CATEGORY_MISSED_CALL)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(requestCode, notification)
            true
        } catch (se: SecurityException) {
            Log.w(TAG, "SecurityException posting missed call notification: ${se.message}")
            false
        }
    }

    fun showAppNotification(
        context: Context,
        notificationId: String,
        type: String,
        title: String,
        body: String,
        senderId: String?,
        openChatTab: Boolean,
        openCallsHistory: Boolean
    ): Boolean {
        if (notificationId.isBlank()) return false
        ensureNotificationChannel(context)
        if (!canPostNotifications(context)) return false

        val isChatAlert = type in setOf("CHAT_MESSAGE", "SAY_HI", "MESSAGE_REQUEST", "STORY_REPLY")
        val channelId = if (isChatAlert) MESSAGES_CHANNEL_ID else SOCIAL_CHANNEL_ID
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_DEEP_LINK_NOTIFICATION_ID, notificationId)
            if (!senderId.isNullOrBlank() && SAFE_ID_REGEX.matches(senderId)) {
                putExtra(EXTRA_DEEP_LINK_PARTNER_UID, senderId)
                putExtra(EXTRA_DEEP_LINK_OPEN_CHAT, openChatTab)
            }
            if (openCallsHistory) {
                putExtra(EXTRA_DEEP_LINK_OPEN_CALLS, true)
            }
        }
        val notifIntId = 40_000 + (notificationId.hashCode() and 0x7FFF)
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifIntId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val safeTitle = SogoEmojiTextHelper.safeTruncate(title.ifBlank { "SOGO Chat & Meet" }, 64)
        val safeBody = SogoEmojiTextHelper.safeTruncate(body.ifBlank { "You have a new update." }, 180)
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(safeTitle)
            .setContentText(safeBody)
            .setStyle(NotificationCompat.BigTextStyle().bigText(safeBody))
            .setCategory(if (isChatAlert) NotificationCompat.CATEGORY_MESSAGE else NotificationCompat.CATEGORY_SOCIAL)
            .setPriority(if (isChatAlert) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(notifIntId, notification)
            true
        } catch (se: SecurityException) {
            Log.w(TAG, "SecurityException posting app notification: ${se.message}")
            false
        }
    }

    fun parseAppNotificationTapIntent(intent: Intent?): AppNotificationTapEvent? {
        if (intent == null) return null
        val partnerUid = intent.getStringExtra(EXTRA_DEEP_LINK_PARTNER_UID)
            ?.trim()
            ?.takeIf { SAFE_ID_REGEX.matches(it) }
        val openChatTab = intent.getBooleanExtra(EXTRA_DEEP_LINK_OPEN_CHAT, false)
        val openCallsHistory = intent.getBooleanExtra(EXTRA_DEEP_LINK_OPEN_CALLS, false)
        val notifId = intent.getStringExtra(EXTRA_DEEP_LINK_NOTIFICATION_ID)
            ?.trim()
            ?.takeIf { it.isNotBlank() }
        if (partnerUid == null && !openCallsHistory) return null
        return AppNotificationTapEvent(
            partnerUid = partnerUid,
            openChatTab = openChatTab,
            openCallsHistory = openCallsHistory,
            notificationId = notifId
        )
    }

    fun clearAppNotificationExtras(intent: Intent?) {
        intent ?: return
        intent.removeExtra(EXTRA_DEEP_LINK_PARTNER_UID)
        intent.removeExtra(EXTRA_DEEP_LINK_OPEN_CHAT)
        intent.removeExtra(EXTRA_DEEP_LINK_OPEN_CALLS)
        intent.removeExtra(EXTRA_DEEP_LINK_NOTIFICATION_ID)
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

    private fun buildPerson(name: String, photoUrl: String?): Person {
        val builder = Person.Builder()
            .setName(name.ifBlank { "SOGO Member" })
            .setImportant(true)
        decodeSmallAvatarBitmap(photoUrl)?.let { bitmap ->
            builder.setIcon(IconCompat.createWithBitmap(bitmap))
        }
        return builder.build()
    }

    private fun decodeSmallAvatarBitmap(photoUrl: String?): Bitmap? {
        val raw = photoUrl?.trim() ?: return null
        if (!raw.startsWith("data:image/", ignoreCase = true)) return null
        val comma = raw.indexOf(',')
        if (comma <= 0) return null
        return runCatching {
            val encoded = raw.substring(comma + 1)
            val bytes = Base64.decode(encoded, Base64.DEFAULT)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
            var sample = 1
            while (maxDim / (sample * 2) >= 96) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        }.getOrNull()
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

    private fun buildIncomingScreenPendingIntent(
        context: Context,
        payload: IncomingCallPushPayload,
        requestOffset: Int
    ): PendingIntent {
        val intent = IncomingCallActivity.buildIntent(context, payload)
        val requestCode = (payload.callId.hashCode() and 0x0FFFFFFF) + requestOffset
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildDeclineBroadcastPendingIntent(
        context: Context,
        payload: IncomingCallPushPayload,
        requestOffset: Int
    ): PendingIntent {
        val intent = CallNotificationActionReceiver.buildDeclineIntent(context, payload)
        val requestCode = (payload.callId.hashCode() and 0x0FFFFFFF) + requestOffset
        return PendingIntent.getBroadcast(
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
