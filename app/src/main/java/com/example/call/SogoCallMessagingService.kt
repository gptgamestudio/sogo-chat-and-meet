package com.example.call

import android.util.Log
import com.example.data.repository.SogoRepository
import com.example.ui.auth.isGoogleAuthenticatedUser
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch

class SogoCallMessagingService : FirebaseMessagingService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        val cleanToken = token.trim()
        if (cleanToken.isBlank()) return

        val currentUser = Firebase.auth.currentUser
        if (!isGoogleAuthenticatedUser(currentUser)) {
            Log.d(TAG, "FCM token refreshed while signed out; deferring sync until Google Sign-In.")
            return
        }

        serviceScope.launch {
            runCatching {
                val repository = SogoRepository(
                    db = SogoRepository.getFirestoreInstance(applicationContext),
                    auth = Firebase.auth
                )
                repository.saveFcmToken(cleanToken)
            }.onFailure { error ->
                Log.w(TAG, "Deferred FCM token sync failed (${error::class.java.simpleName})")
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        if (data.isEmpty()) return

        val currentUser = Firebase.auth.currentUser
        val currentUid = if (isGoogleAuthenticatedUser(currentUser)) {
            currentUser?.uid
        } else {
            null
        }

        when (
            val result = IncomingCallNotificationHelper.parseAndValidateIncomingCall(
                data = data,
                expectedRecipientUid = currentUid
            )
        ) {
            is IncomingCallValidationResult.Ignored -> {
                Log.d(TAG, "Ignored call FCM push: ${result.reason}")
            }

            is IncomingCallValidationResult.CancelCall -> {
                IncomingCallNotificationHelper.cancelCallNotification(
                    context = applicationContext,
                    callId = result.payload.callId
                )
            }

            is IncomingCallValidationResult.ValidIncoming -> {
                val payload = result.payload
                serviceScope.launch {
                    val isVerifiedActive = verifyIncomingCallSession(
                        callId = payload.callId,
                        expectedCallerId = payload.callerId,
                        expectedRecipientId = payload.recipientId,
                        sentAtMillis = payload.sentAtMillis
                    )
                    if (!isVerifiedActive) {
                        IncomingCallNotificationHelper.cancelCallNotification(
                            context = applicationContext,
                            callId = payload.callId
                        )
                        return@launch
                    }
                    IncomingCallNotificationHelper.showIncomingCallNotification(
                        context = applicationContext,
                        payload = payload
                    )
                }
            }
        }
    }

    private suspend fun verifyIncomingCallSession(
        callId: String,
        expectedCallerId: String,
        expectedRecipientId: String,
        sentAtMillis: Long?
    ): Boolean {
        return try {
            val repository = SogoRepository(
                db = SogoRepository.getFirestoreInstance(applicationContext),
                auth = Firebase.auth
            )
            val blocked = runCatching { repository.observeBlockedUserIds().firstOrNull() }.getOrNull().orEmpty()
            if (blocked.contains(expectedCallerId)) {
                return false
            }

            val session = repository.fetchCallSessionById(callId)
                ?: return true // Session may still be propagating to cache; client checks again on tap

            if (session.callerId != expectedCallerId || session.calleeId != expectedRecipientId) {
                return false
            }
            if (session.status != "RINGING") {
                return false
            }
            val createdMs = session.createdAt?.toDate()?.time ?: sentAtMillis
            if (createdMs != null &&
                System.currentTimeMillis() - createdMs > IncomingCallNotificationHelper.MAX_CALL_PUSH_AGE_MS
            ) {
                return false
            }
            true
        } catch (_: Exception) {
            true
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "SogoCallFcmService"
    }
}
