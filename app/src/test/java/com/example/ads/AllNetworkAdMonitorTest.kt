package com.example.ads

import android.app.Activity
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.test.core.app.ApplicationProvider
import com.example.call.DeviceNetworkSnapshot
import com.example.call.NetworkTransportType
import com.example.ui.theme.SogoChatTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AllNetworkAdMonitorTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun allNetworkConnectionMonitor_supportsAllTransportsRecoveryAndDebouncedHandoff() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val context = ApplicationProvider.getApplicationContext<Context>()

        val readyEvents = mutableListOf<Pair<NetworkTransportType, Boolean>>()
        val monitor = AllNetworkConnectionMonitor(
            context = context,
            scope = backgroundScope,
            handoffDebounceMs = 1_200L,
            onValidatedInternetReady = { snapshot, isHandoff ->
                readyEvents += snapshot.transportType to isHandoff
            }
        )

        // Start offline -> transition to Wi-Fi triggers immediate recovery (isHandoff = false)
        monitor.applySnapshot(
            DeviceNetworkSnapshot(
                isNetworkAvailable = false,
                hasValidatedInternet = false,
                transportType = NetworkTransportType.NONE
            )
        )
        assertFalse(monitor.isOnlineWithInternet)

        monitor.applySnapshot(
            DeviceNetworkSnapshot(
                isNetworkAvailable = true,
                hasValidatedInternet = true,
                transportType = NetworkTransportType.WIFI,
                activeNetworkHandle = 1001L,
                isMetered = false
            )
        )
        assertTrue(monitor.isOnlineWithInternet)
        assertEquals(1L, monitor.reconnectEpoch.value)
        assertEquals(listOf(NetworkTransportType.WIFI to false), readyEvents)

        // Handoff from Wi-Fi to Mobile Data (Globe / Smart / DITO) debounces 1,200ms
        monitor.applySnapshot(
            DeviceNetworkSnapshot(
                isNetworkAvailable = true,
                hasValidatedInternet = true,
                transportType = NetworkTransportType.MOBILE_DATA,
                activeNetworkHandle = 1002L,
                isMetered = true
            )
        )
        advanceTimeBy(800L)
        runCurrent()
        assertEquals(1, readyEvents.size)

        advanceTimeBy(500L)
        runCurrent()
        assertEquals(2L, monitor.reconnectEpoch.value)
        assertEquals(
            listOf(
                NetworkTransportType.WIFI to false,
                NetworkTransportType.MOBILE_DATA to true
            ),
            readyEvents
        )

        // Switching to Ethernet or VPN also transitions cleanly after debounce
        monitor.applySnapshot(
            DeviceNetworkSnapshot(
                isNetworkAvailable = true,
                hasValidatedInternet = true,
                transportType = NetworkTransportType.VPN,
                activeNetworkHandle = 1003L
            )
        )
        advanceTimeBy(1_300L)
        runCurrent()
        assertEquals(3L, monitor.reconnectEpoch.value)
        assertEquals(NetworkTransportType.VPN to true, readyEvents.last())

        // Captive portal / unvalidated Ethernet drops online status without throwing
        monitor.applySnapshot(
            DeviceNetworkSnapshot(
                isNetworkAvailable = true,
                hasValidatedInternet = false,
                transportType = NetworkTransportType.ETHERNET,
                activeNetworkHandle = 1004L
            )
        )
        assertFalse(monitor.isOnlineWithInternet)
    }

    @Test
    fun adMobManager_reportsHonestOfflineStatusOnRewardedTapAndTracksReconnectEpochs() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val controller = Robolectric.buildActivity(Activity::class.java).create().start().resume()
        val activity = controller.get()

        val manager = AdMobManager(context, enableNetworkMonitoring = false)

        manager.applyNetworkSnapshotForTest(
            DeviceNetworkSnapshot(
                isNetworkAvailable = false,
                hasValidatedInternet = false,
                transportType = NetworkTransportType.NONE
            )
        )
        assertFalse(manager.networkState.value.isOnlineWithInternet)

        manager.showRewardedAd(activity)
        val offlineMsg = manager.adStatusMessage.value.orEmpty()
        assertTrue(offlineMsg.contains("No internet connection", ignoreCase = true))

        // Recovering on Mobile Data bumps reconnectEpoch and switches status cleanly
        manager.applyNetworkSnapshotForTest(
            DeviceNetworkSnapshot(
                isNetworkAvailable = true,
                hasValidatedInternet = true,
                transportType = NetworkTransportType.MOBILE_DATA,
                activeNetworkHandle = 2001L,
                isMetered = true
            )
        )
        assertTrue(manager.networkState.value.isOnlineWithInternet)
        assertEquals(NetworkTransportType.MOBILE_DATA, manager.networkState.value.transportType)
        assertEquals(1L, manager.networkReconnectEpoch.value)

        // When online without cached ad, showRewardedAd switches to preparing status
        manager.showRewardedAd(activity)
        assertTrue(manager.adStatusMessage.value.orEmpty().contains("preparing", ignoreCase = true))

        controller.pause().stop().destroy()
    }

    @Test
    fun movableBottomAdBanner_waitsWhileOfflineAndLoadsAutomaticallyOnReconnect() {
        var isOnline by mutableStateOf(false)
        var reconnectToken by mutableLongStateOf(0L)

        composeTestRule.setContent {
            SogoChatTheme(darkTheme = true) {
                MovableBottomAdBanner(
                    bannerUnitId = AdMobConfig.PROD_BANNER_UNIT_ID,
                    isSdkReady = true,
                    canRequestAds = true,
                    isHidden = false,
                    isNetworkOnline = isOnline,
                    networkReconnectToken = reconnectToken,
                    testBannerViewFactory = { ctx -> android.widget.FrameLayout(ctx) }
                )
            }
        }

        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithTag("ad_banner_drag_handle").fetchSemanticsNodes().isEmpty())

        // Restoring connectivity across any network triggers immediate banner load
        isOnline = true
        reconnectToken = 1L
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithTag("ad_banner_drag_handle").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun unvalidatedMobileData_stillAllowsAdRequestsAndFiresUsableCallback() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        val context = ApplicationProvider.getApplicationContext<Context>()
        val controller = Robolectric.buildActivity(Activity::class.java).create().start().resume()
        val activity = controller.get()

        val usableEvents = mutableListOf<Pair<NetworkTransportType, Boolean>>()
        val monitor = AllNetworkConnectionMonitor(
            context = context,
            scope = backgroundScope,
            onUsableNetworkReady = { snapshot, isHandoff ->
                usableEvents += snapshot.transportType to isHandoff
            }
        )

        monitor.applySnapshot(
            DeviceNetworkSnapshot(
                isNetworkAvailable = false,
                hasValidatedInternet = false,
                transportType = NetworkTransportType.NONE
            )
        )
        assertFalse(monitor.isNetworkReachable)

        monitor.applySnapshot(
            DeviceNetworkSnapshot(
                isNetworkAvailable = true,
                hasValidatedInternet = false,
                transportType = NetworkTransportType.MOBILE_DATA,
                activeNetworkHandle = 3001L,
                isMetered = true
            )
        )
        assertTrue(monitor.isNetworkReachable)
        assertFalse(monitor.isOnlineWithInternet)
        assertEquals(listOf(NetworkTransportType.MOBILE_DATA to false), usableEvents)

        val manager = AdMobManager(context, enableNetworkMonitoring = false)
        manager.applyNetworkSnapshotForTest(
            DeviceNetworkSnapshot(
                isNetworkAvailable = true,
                hasValidatedInternet = false,
                transportType = NetworkTransportType.MOBILE_DATA,
                activeNetworkHandle = 3002L,
                isMetered = true
            )
        )
        assertTrue(manager.isUsableNetworkAvailable)
        manager.showRewardedAd(activity)
        assertTrue(manager.adStatusMessage.value.orEmpty().contains("preparing", ignoreCase = true))

        controller.pause().stop().destroy()
    }
}
