package com.example.dating

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.call.CallPhase
import com.example.call.CallViewModel
import com.example.call.IncomingCallNotificationHelper
import com.example.data.dating.CallDurationFormatter
import com.example.data.dating.CallEligibilityResult
import com.example.data.dating.CallPermissionEvaluator
import com.example.data.dating.CallRateLimiter
import com.example.data.dating.RateLimitDecision
import com.example.data.model.CallSession
import com.example.data.model.FriendStatus
import com.example.data.model.UserProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CallPermissionsAndRateLimitTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        IncomingCallNotificationHelper.resetDeduplicationForTests()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun callPermissionEvaluator_enforcesPrivacyModesCorrectly() {
        val baseCallee = UserProfile(userId = "uid_callee", displayName = "Bea", directCallsEnabled = true, callPermission = "FRIENDS_AND_MATCHES")

        val strangerDenied = CallPermissionEvaluator.evaluate(
            callerUid = "uid_me",
            callee = baseCallee,
            isBlocked = false,
            friendStatus = FriendStatus.NONE,
            isMatched = false
        )
        assertTrue(strangerDenied is CallEligibilityResult.Denied)

        val friendAllowed = CallPermissionEvaluator.evaluate(
            callerUid = "uid_me",
            callee = baseCallee,
            isBlocked = false,
            friendStatus = FriendStatus.FRIENDS,
            isMatched = false
        )
        assertEquals(CallEligibilityResult.Allowed, friendAllowed)

        val matchAllowed = CallPermissionEvaluator.evaluate(
            callerUid = "uid_me",
            callee = baseCallee,
            isBlocked = false,
            friendStatus = FriendStatus.NONE,
            isMatched = true
        )
        assertEquals(CallEligibilityResult.Allowed, matchAllowed)

        val directDisabled = CallPermissionEvaluator.evaluate(
            callerUid = "uid_me",
            callee = baseCallee.copy(callPermission = "EVERYONE", directCallsEnabled = false),
            isBlocked = false,
            friendStatus = FriendStatus.FRIENDS,
            isMatched = true
        )
        assertTrue(directDisabled is CallEligibilityResult.Denied)
    }

    @Test
    fun callRateLimiter_blocksRapidRepeatAttemptsAndClearsOnAnswer() {
        var fakeNow = 10_000L
        val limiter = CallRateLimiter(cooldownMs = 30_000L, nowProvider = { fakeNow })

        assertEquals(RateLimitDecision.Allowed, limiter.checkAndRecordAttempt("uid_bea"))
        fakeNow += 5_000L
        val blocked = limiter.checkAndRecordAttempt("uid_bea")
        assertTrue(blocked is RateLimitDecision.Blocked)
        assertEquals(25L, (blocked as RateLimitDecision.Blocked).remainingSeconds)

        limiter.clearCallee("uid_bea")
        assertEquals(RateLimitDecision.Allowed, limiter.checkAndRecordAttempt("uid_bea"))

        fakeNow += 31_000L
        assertEquals(RateLimitDecision.Allowed, limiter.checkAndRecordAttempt("uid_bea"))
    }

    @Test
    fun callViewModel_blocksDisallowedOutgoingCallAndPersistsDurationOnFinish() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)

        val repo = DatingFakeDataSource("uid_me")
        val restrictedCallee = UserProfile(
            userId = "uid_strict",
            displayName = "Strict",
            callPermission = "FRIENDS_AND_MATCHES",
            directCallsEnabled = true
        )
        val openCallee = UserProfile(
            userId = "uid_open",
            displayName = "Open",
            callPermission = "EVERYONE",
            directCallsEnabled = true
        )
        var clock = 1_000L
        val limiter = CallRateLimiter(cooldownMs = 30_000L, nowProvider = { clock })
        val vm = CallViewModel(app, repo, ioDispatcher = dispatcher, callRateLimiter = limiter)
        advanceUntilIdle()

        // Disallowed by FRIENDS_AND_MATCHES when not friend/matched
        vm.startOutgoingCall(
            callee = restrictedCallee,
            callerProfile = UserProfile(userId = "uid_me", displayName = "Me"),
            callType = "VIDEO",
            callerFriendStatus = FriendStatus.NONE,
            isMatched = false
        )
        advanceUntilIdle()
        assertEquals(CallPhase.IDLE, vm.uiState.value.phase)
        assertTrue(vm.uiState.value.errorMessage?.contains("Friends or Mutual Matches") == true)
        assertEquals(0, repo.createdCallCounter)

        vm.dismissEndedCall()
        advanceUntilIdle()

        // Incoming call accept -> end persists duration & reason
        repo.callSessionsFlow.value = listOf(
            CallSession(
                callId = "call_hist_1",
                callerId = "uid_open",
                callerName = "Open",
                calleeId = "uid_me",
                calleeName = "Me",
                participantUids = listOf("uid_open", "uid_me"),
                callType = "AUDIO",
                status = "RINGING",
                offerSdp = "v=0\r\no=- 123 2 IN IP4 127.0.0.1\r\ns=-\r\nt=0 0\r\n"
            )
        )
        runCurrent()
        assertEquals(CallPhase.RINGING_INCOMING, vm.uiState.value.phase)

        vm.endCurrentCall()
        runCurrent()
        assertTrue(repo.finishedCalls.any { it.first == "ENDED" })
        assertEquals("No answer", CallDurationFormatter.formatDuration(0L))
        assertEquals("2m 05s", CallDurationFormatter.formatDuration(125L))

        // Rate limit enforced on rapid repeat attempt to open callee
        vm.dismissEndedCall()
        runCurrent()
        assertEquals(RateLimitDecision.Allowed, limiter.checkAndRecordAttempt(openCallee.userId))
        vm.startOutgoingCall(
            callee = openCallee,
            callerProfile = UserProfile(userId = "uid_me", displayName = "Me"),
            callType = "AUDIO"
        )
        runCurrent()
        assertEquals(CallPhase.IDLE, vm.uiState.value.phase)
        assertTrue(vm.uiState.value.errorMessage?.contains("Please wait") == true)
        assertEquals(0, repo.createdCallCounter)
    }
}
