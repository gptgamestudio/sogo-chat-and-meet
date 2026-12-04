package com.example.call

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.repository.SogoRepository
import com.example.ui.auth.isGoogleAuthenticatedUser
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class CallNotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val callId = intent.getStringExtra(IncomingCallNotificationHelper.EXTRA_CALL_ID)?.trim().orEmpty()
        if (callId.isBlank()) return

        when (action) {
            ACTION_DECLINE_CALL -> {
                val recipientId = intent.getStringExtra(IncomingCallNotificationHelper.EXTRA_RECIPIENT_ID)?.trim().orEmpty()
                val currentUser = Firebase.auth.currentUser
                if (!isGoogleAuthenticatedUser(currentUser) ||
                    (recipientId.isNotBlank() && currentUser?.uid != recipientId)
                ) {
                    return
                }
                CallRingtonePlayer.shared(context).stopIfCallMatches(callId)
                IncomingCallNotificationHelper.cancelCallNotification(context, callId)

                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val repo = SogoRepository(
                            db = SogoRepository.getFirestoreInstance(context.applicationContext),
                            auth = Firebase.auth
                        )
                        runCatching {
                            repo.finishCallSession(
                                callId = callId,
                                status = "DECLINED",
                                durationSeconds = 0L,
                                endedReason = "DECLINED"
                            )
                        }
                    } finally {
                        pending.finish()
                    }
                }
            }

            ACTION_HANGUP_CALL -> {
                val durationSeconds = intent.getLongExtra(EXTRA_DURATION_SECONDS, 0L).coerceAtLeast(0L)
                CallRingtonePlayer.shared(context).stopIfCallMatches(callId)
                IncomingCallNotificationHelper.cancelCallNotification(context, callId)
                OngoingCallService.stop(context)

                val currentUser = Firebase.auth.currentUser
                if (!isGoogleAuthenticatedUser(currentUser)) return

                val pending = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val repo = SogoRepository(
                            db = SogoRepository.getFirestoreInstance(context.applicationContext),
                            auth = Firebase.auth
                        )
                        runCatching {
                            repo.finishCallSession(
                                callId = callId,
                                status = "ENDED",
                                durationSeconds = durationSeconds,
                                endedReason = "COMPLETED"
                            )
                        }
                    } finally {
                        pending.finish()
                    }
                }
            }
        }
    }

    companion object {
        const val ACTION_DECLINE_CALL = "com.sogo.chatandmeet.action.DECLINE_CALL"
        const val ACTION_HANGUP_CALL = "com.sogo.chatandmeet.action.HANGUP_CALL"
        const val EXTRA_DURATION_SECONDS = "sogo_extra_duration_seconds"

        fun buildDeclineIntent(context: Context, payload: IncomingCallPushPayload): Intent {
            return Intent(context, CallNotificationActionReceiver::class.java).apply {
                action = ACTION_DECLINE_CALL
                putExtra(IncomingCallNotificationHelper.EXTRA_CALL_ID, payload.callId)
                putExtra(IncomingCallNotificationHelper.EXTRA_CALLER_ID, payload.callerId)
                putExtra(IncomingCallNotificationHelper.EXTRA_RECIPIENT_ID, payload.recipientId)
            }
        }

        fun buildHangupIntent(context: Context, callId: String, durationSeconds: Long = 0L): Intent {
            return Intent(context, CallNotificationActionReceiver::class.java).apply {
                action = ACTION_HANGUP_CALL
                putExtra(IncomingCallNotificationHelper.EXTRA_CALL_ID, callId)
                putExtra(EXTRA_DURATION_SECONDS, durationSeconds)
            }
        }
    }
}
