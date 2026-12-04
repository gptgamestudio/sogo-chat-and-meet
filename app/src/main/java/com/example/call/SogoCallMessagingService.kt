package com.example.call

import android.util.Log
import com.example.data.model.CallSession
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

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
                CallRingtonePlayer.shared(applicationContext).stopIfCallMatches(result.payload.callId)
                IncomingCallNotificationHelper.cancelCallNotification(
                    context = applicationContext,
                    callId = result.payload.callId
                )
            }

            is IncomingCallValidationResult.ValidIncoming -> {
                val payload = result.payload
                // Keep Firebase wakelock active briefly while verifying call session & showing alert
                runBlocking(Dispatchers.IO) {
                    val isVerifiedActive = withTimeoutOrNull(VERIFY_TIMEOUT_MS) {
                        verifyIncomingCallSession(
                            callId = payload.callId,
                            expectedCallerId = payload.callerId,
                            expectedRecipientId = payload.recipientId,
                            sentAtMillis = payload.sentAtMillis
                        )
                    } ?: false

                    if (!isVerifiedActive) {
                        CallRingtonePlayer.shared(applicationContext).stopIfCallMatches(payload.callId)
                        IncomingCallNotificationHelper.cancelCallNotification(
                            context = applicationContext,
                            callId = payload.callId
                        )
                        return@runBlocking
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
            var session = repository.fetchCallSessionById(callId)
            if (session == null) {
                // Retry once briefly if Firestore replica/cache is propagating right after creation
                delay(SESSION_PROPAGATION_RETRY_MS)
                session = repository.fetchCallSessionById(callId)
            }
            validateIncomingCallSession(
                session = session,
                expectedCallerId = expectedCallerId,
                expectedRecipientId = expectedRecipientId,
                blockedUserIds = blocked,
                sentAtMillis = sentAtMillis
            )
        } catch (e: Exception) {
            Log.w(TAG, "Incoming call session verification failed (${e::class.java.simpleName})")
            false
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "SogoCallFcmService"
        private const val VERIFY_TIMEOUT_MS = 4_500L
        private const val SESSION_PROPAGATION_RETRY_MS = 350L

        internal fun validateIncomingCallSession(
            session: CallSession?,
            expectedCallerId: String,
            expectedRecipientId: String,
            blockedUserIds: Set<String>,
            sentAtMillis: Long?,
            nowMillis: Long = System.currentTimeMillis()
        ): Boolean {
            if (session == null) return false
            if (blockedUserIds.contains(expectedCallerId)) return false
            if (session.callerId != expectedCallerId || session.calleeId != expectedRecipientId) {
                return false
            }
            if (session.status != "RINGING") return false
            if (session.offerSdp.isBlank()) return false
            val createdMs = session.createdAt?.toDate()?.time ?: sentAtMillis
            if (createdMs != null &&
                nowMillis - createdMs > IncomingCallNotificationHelper.MAX_CALL_PUSH_AGE_MS
            ) {
                return false
            }
            return true
        }
    }
}
