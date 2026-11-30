package com.example.call

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class IncomingCallNotificationTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        IncomingCallNotificationHelper.resetDeduplicationForTests()
    }

    @Test
    fun validIncomingCallPush_passesValidation_andDuplicateIsSuppressed() {
        val nowMs = 1_700_000_000_000L
        val data = mapOf(
            "type" to "CALL_INCOMING",
            "callId" to "call_valid_101",
            "callerId" to "uid_alice",
            "recipientId" to "uid_bob",
            "callerName" to "Alice",
            "callType" to "VIDEO",
            "sentAtMs" to (nowMs - 5_000L).toString()
        )

        val first = IncomingCallNotificationHelper.parseAndValidateIncomingCall(
            data = data,
            expectedRecipientUid = "uid_bob",
            nowMillis = nowMs
        )
        assertTrue(first is IncomingCallValidationResult.ValidIncoming)
        val payload = (first as IncomingCallValidationResult.ValidIncoming).payload
        assertEquals("call_valid_101", payload.callId)
        assertEquals("uid_alice", payload.callerId)
        assertEquals("uid_bob", payload.recipientId)
        assertEquals("VIDEO", payload.callType)

        // Duplicate delivery with same callId must be ignored
        val duplicate = IncomingCallNotificationHelper.parseAndValidateIncomingCall(
            data = data,
            expectedRecipientUid = "uid_bob",
            nowMillis = nowMs + 1_000L
        )
        assertTrue(duplicate is IncomingCallValidationResult.Ignored)
    }

    @Test
    fun mismatchedRecipientSignedOutSelfCallAndExpiredCalls_areRejected() {
        val nowMs = 1_700_000_000_000L
        val base = mapOf(
            "type" to "CALL_INCOMING",
            "callId" to "call_check_1",
            "callerId" to "uid_alice",
            "recipientId" to "uid_bob",
            "callType" to "VIDEO",
            "sentAtMs" to nowMs.toString()
        )

        // Signed out
        assertTrue(
            IncomingCallNotificationHelper.parseAndValidateIncomingCall(
                data = base,
                expectedRecipientUid = null,
                nowMillis = nowMs
            ) is IncomingCallValidationResult.Ignored
        )

        // Wrong signed-in UID
        assertTrue(
            IncomingCallNotificationHelper.parseAndValidateIncomingCall(
                data = base,
                expectedRecipientUid = "uid_charlie",
                nowMillis = nowMs
            ) is IncomingCallValidationResult.Ignored
        )

        // Caller equals recipient
        assertTrue(
            IncomingCallNotificationHelper.parseAndValidateIncomingCall(
                data = base + ("recipientId" to "uid_alice"),
                expectedRecipientUid = "uid_alice",
                nowMillis = nowMs
            ) is IncomingCallValidationResult.Ignored
        )

        // Expired push older than MAX_CALL_PUSH_AGE_MS
        assertTrue(
            IncomingCallNotificationHelper.parseAndValidateIncomingCall(
                data = base + ("sentAtMs" to (nowMs - 120_000L).toString()),
                expectedRecipientUid = "uid_bob",
                nowMillis = nowMs
            ) is IncomingCallValidationResult.Ignored
        )

        // Explicit expiresAtMs passed
        assertTrue(
            IncomingCallNotificationHelper.parseAndValidateIncomingCall(
                data = base + ("expiresAtMs" to (nowMs - 1L).toString()),
                expectedRecipientUid = "uid_bob",
                nowMillis = nowMs
            ) is IncomingCallValidationResult.Ignored
        )
    }

    @Test
    fun cancellationPush_blocksDelayedIncomingDuplicate() {
        val nowMs = 1_700_000_000_000L
        val cancelPush = mapOf(
            "type" to "CALL_CANCELLED",
            "callId" to "call_race_202",
            "callerId" to "uid_alice",
            "recipientId" to "uid_bob",
            "sentAtMs" to nowMs.toString()
        )
        val cancelResult = IncomingCallNotificationHelper.parseAndValidateIncomingCall(
            data = cancelPush,
            expectedRecipientUid = "uid_bob",
            nowMillis = nowMs
        )
        assertTrue(cancelResult is IncomingCallValidationResult.CancelCall)

        // Out-of-order delayed CALL_INCOMING for already-cancelled call must be dropped
        val lateIncoming = IncomingCallNotificationHelper.parseAndValidateIncomingCall(
            data = mapOf(
                "type" to "CALL_INCOMING",
                "callId" to "call_race_202",
                "callerId" to "uid_alice",
                "recipientId" to "uid_bob",
                "sentAtMs" to nowMs.toString()
            ),
            expectedRecipientUid = "uid_bob",
            nowMillis = nowMs + 500L
        )
        assertTrue(lateIncoming is IncomingCallValidationResult.Ignored)
    }

    @Test
    fun tapIntentRoundTrip_extractsAndClearsExtras() {
        val payload = IncomingCallPushPayload(
            type = CallPushType.CALL_INCOMING,
            callId = "call_tap_303",
            callerId = "uid_alice",
            recipientId = "uid_bob",
            callerName = "Alice",
            callerPhotoUrl = null,
            callType = "VIDEO",
            sentAtMillis = 1_700_000_000_000L
        )

        val intent = IncomingCallNotificationHelper.buildMainActivityTapIntent(
            context = app,
            payload = payload,
            action = IncomingCallNotificationHelper.ACTION_ACCEPT
        )

        val parsed = IncomingCallNotificationHelper.parseNotificationTapIntent(intent)
        assertEquals("call_tap_303", parsed?.callId)
        assertEquals("uid_alice", parsed?.callerId)
        assertEquals("uid_bob", parsed?.recipientId)
        assertEquals("VIDEO", parsed?.callType)
        assertEquals(IncomingCallNotificationHelper.ACTION_ACCEPT, parsed?.action)

        IncomingCallNotificationHelper.clearCallExtras(intent)
        assertNull(IncomingCallNotificationHelper.parseNotificationTapIntent(intent))
    }
}
