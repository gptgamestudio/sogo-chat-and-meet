package com.example.dating

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.example.data.dating.DatingDeckFilter
import com.example.data.dating.DatingDiscoveryEngine
import com.example.data.dating.ProfileCompletionCalculator
import com.example.data.dating.ProximityTier
import com.example.data.model.DatingMatchRecord
import com.example.data.model.UserProfile
import com.example.ui.dashboard.MainDashboardViewModel
import com.google.firebase.Timestamp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DatingUpgradeViewModelTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun profileCompletionCalculator_computesAccurateScoreAndMissingItems() {
        val sparse = UserProfile(userId = "u1", displayName = "Mia")
        val sparseSummary = ProfileCompletionCalculator.calculate(sparse, galleryCount = 0)
        assertEquals(20, sparseSummary.percent)
        assertTrue(sparseSummary.missingItems.contains("Profile photo"))

        val complete = UserProfile(
            userId = "u1",
            username = "mia_mnl",
            displayName = "Mia",
            photoUrl = "https://example.com/photo.jpg",
            aboutMe = "Coffee lover exploring Manila and Cebu.",
            interests = listOf("Coffee", "Travel"),
            lookingFor = "Serious Dating",
            relationshipStatus = "Single",
            country = "Philippines",
            city = "Manila"
        )
        val fullSummary = ProfileCompletionCalculator.calculate(complete, galleryCount = 1)
        assertEquals(100, fullSummary.percent)
        assertTrue(fullSummary.isComplete)
        assertTrue(fullSummary.missingItems.isEmpty())
    }

    @Test
    fun discoveryEngine_prioritizesProximityAndExcludesBlockedSuspendedAndSwiped() {
        val me = UserProfile(
            userId = "uid_me",
            displayName = "Alex",
            age = 27,
            country = "Philippines",
            city = "Manila",
            interests = listOf("Coffee", "Music")
        )
        val sameCity = UserProfile(
            userId = "u_city",
            displayName = "Bea",
            age = 25,
            gender = "Female",
            country = "Philippines",
            city = "Manila",
            interests = listOf("Coffee"),
            isOnline = true,
            lastActive = Timestamp(Date())
        )
        val sameCountry = UserProfile(
            userId = "u_country",
            displayName = "Cara",
            age = 26,
            gender = "Female",
            country = "Philippines",
            city = "Cebu",
            isOnline = true,
            lastActive = Timestamp(Date())
        )
        val globalMember = UserProfile(
            userId = "u_global",
            displayName = "Dana",
            age = 28,
            gender = "Female",
            country = "Japan",
            city = "Tokyo",
            isOnline = true,
            lastActive = Timestamp(Date())
        )
        val suspended = globalMember.copy(userId = "u_suspended", accountStatus = "SUSPENDED")
        val blocked = globalMember.copy(userId = "u_blocked")
        val alreadyLiked = globalMember.copy(userId = "u_liked")
        val alreadyPassed = globalMember.copy(userId = "u_passed")

        val deck = DatingDiscoveryEngine.buildDeck(
            currentUser = me,
            allMembers = listOf(globalMember, sameCountry, sameCity, suspended, blocked, alreadyLiked, alreadyPassed),
            blockedUserIds = setOf("u_blocked"),
            alreadyLikedIds = setOf("u_liked"),
            alreadyPassedIds = setOf("u_passed"),
            filter = DatingDeckFilter(gender = "Female", minAge = 21, maxAge = 35)
        )

        assertEquals(listOf("u_city", "u_country", "u_global"), deck.map { it.profile.userId })
        assertEquals(ProximityTier.SAME_CITY, deck[0].proximityTier)
        assertEquals(ProximityTier.SAME_COUNTRY, deck[1].proximityTier)
        assertEquals(ProximityTier.GLOBAL, deck[2].proximityTier)
        assertEquals(listOf("Coffee"), deck[0].mutualInterests)
    }

    @Test
    fun dashboardViewModel_swipeLikeMutualMatch_andUnmatchFlow() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)

        val repo = DatingFakeDataSource("uid_me")
        val me = UserProfile(userId = "uid_me", displayName = "Alex", age = 27, country = "Philippines", city = "Manila")
        val target = UserProfile(userId = "uid_bea", displayName = "Bea", age = 25, country = "Philippines", city = "Manila")
        repo.currentUserFlow.value = me
        repo.membersFlow.value = listOf(me, target)
        repo.mutualMatchToReturn = DatingMatchRecord(
            matchId = "dmatch_uid_bea_uid_me",
            participantUids = listOf("uid_bea", "uid_me"),
            isSuperMatch = true
        )

        val vm = MainDashboardViewModel(app, repo)
        val job = launch { vm.uiState.collect() }
        advanceUntilIdle()

        assertEquals(1, vm.uiState.value.datingDeck.size)

        vm.swipeLike(target, isSuperLike = true)
        advanceUntilIdle()

        // Duplicate swipeLike should be ignored safely
        vm.swipeLike(target, isSuperLike = false)
        advanceUntilIdle()

        assertEquals(1, repo.datingLikesGivenFlow.value.size)
        assertNotNull(vm.uiState.value.pendingMatchCelebration)
        assertEquals("uid_bea", vm.uiState.value.pendingMatchCelebration?.first?.userId)
        assertTrue(vm.uiState.value.datingDeck.isEmpty())

        vm.dismissMatchCelebration()
        advanceUntilIdle()
        assertNull(vm.uiState.value.pendingMatchCelebration)

        vm.unmatchDating("dmatch_uid_bea_uid_me", "Bea")
        advanceUntilIdle()
        assertEquals(listOf("dmatch_uid_bea_uid_me"), repo.unmatchedIds)
        assertTrue(vm.uiState.value.datingMatches.isEmpty())

        job.cancel()
    }
}
