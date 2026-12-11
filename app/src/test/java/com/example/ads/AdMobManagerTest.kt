package com.example.ads

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.R
import com.example.ui.theme.SogoChatTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AdMobManagerTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun stringsXml_containsConfiguredLiveProductionAdMobAppIdAndUnitIds() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        assertEquals(
            AdMobConfig.PROD_APP_ID,
            context.getString(R.string.admob_app_id)
        )
        assertEquals(
            AdMobConfig.PROD_INTERSTITIAL_PRIMARY_UNIT_ID,
            context.getString(R.string.admob_interstitial_primary_unit_id)
        )
        assertEquals(
            AdMobConfig.PROD_INTERSTITIAL_SECONDARY_UNIT_ID,
            context.getString(R.string.admob_interstitial_secondary_unit_id)
        )
        assertEquals(
            AdMobConfig.PROD_REWARDED_UNIT_ID,
            context.getString(R.string.admob_rewarded_unit_id)
        )
        assertEquals(
            AdMobConfig.PROD_BANNER_UNIT_ID,
            context.getString(R.string.admob_banner_unit_id)
        )
    }

    @Test
    fun resolveUnitIds_returnsOnlyLiveProductionPublisherUnits() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val units = AdMobConfig.resolveUnitIds(context)
        assertEquals("ca-app-pub-9786472984542330/7764767269", units.interstitialPrimaryId)
        assertEquals("ca-app-pub-9786472984542330/2624296233", units.interstitialSecondaryId)
        assertEquals("ca-app-pub-9786472984542330/7930474134", units.rewardedId)
        assertEquals("ca-app-pub-9786472984542330/7035475658", units.bannerId)
        listOf(
            units.interstitialPrimaryId,
            units.interstitialSecondaryId,
            units.rewardedId,
            units.bannerId
        ).forEach { unitId ->
            assertTrue(unitId.startsWith("ca-app-pub-9786472984542330/"))
        }
    }

    @Test
    fun clampBannerOffsetY_constrainsVerticalDragWithinScreenBounds() {
        val maxDragUpPx = -1200f

        assertEquals(0f, AdMobConfig.clampBannerOffsetY(150f, maxDragUpPx), 0.001f)
        assertEquals(-1200f, AdMobConfig.clampBannerOffsetY(-1800f, maxDragUpPx), 0.001f)
        assertEquals(-450f, AdMobConfig.clampBannerOffsetY(-450f, maxDragUpPx), 0.001f)
        assertEquals(0f, AdMobConfig.clampBannerOffsetY(-100f, 10f), 0.001f)
        assertEquals(0f, AdMobConfig.clampBannerOffsetY(-100f, 0f), 0.001f)
    }

    @Test
    fun canShowInterstitial_enforcesWarmupAndCooldown() {
        val sessionStart = 1_000_000L

        assertFalse(AdMobConfig.canShowInterstitial(sessionStart, 0L, sessionStart + 10_000L))
        assertFalse(AdMobConfig.canShowInterstitial(sessionStart, 0L, sessionStart + 19_999L))

        val firstShowAt = sessionStart + 20_000L
        assertTrue(AdMobConfig.canShowInterstitial(sessionStart, 0L, firstShowAt))

        assertFalse(AdMobConfig.canShowInterstitial(sessionStart, firstShowAt, firstShowAt + 30_000L))
        assertFalse(AdMobConfig.canShowInterstitial(sessionStart, firstShowAt, firstShowAt + 89_999L))

        assertTrue(AdMobConfig.canShowInterstitial(sessionStart, firstShowAt, firstShowAt + 90_000L))
    }

    @Test
    fun isCachedAdFresh_andCanPresentInActivity_preventStaleOrDestroyedCrashes() {
        val now = 10_000_000L
        assertFalse(AdMobConfig.isCachedAdFresh(0L, now))
        assertTrue(AdMobConfig.isCachedAdFresh(now - 60_000L, now))
        assertFalse(AdMobConfig.isCachedAdFresh(now - AdMobConfig.MAX_AD_CACHE_AGE_MS, now))

        assertFalse(AdMobConfig.canPresentInActivity(null))
        val controller = Robolectric.buildActivity(Activity::class.java).create().start().resume()
        val activity = controller.get()
        assertTrue(AdMobConfig.canPresentInActivity(activity))
        activity.finish()
        assertFalse(AdMobConfig.canPresentInActivity(activity))
    }

    @Test
    fun showInterstitialIfEligible_alwaysInvokesCallbackWhenNotLoadedOrNoActivity() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var now = 1_000_000L
        val manager = AdMobManager(context, clockMs = { now })

        now += 30_000L
        var callbackCount = 0
        manager.showInterstitialIfEligible(activity = null) {
            callbackCount++
        }

        assertEquals(1, callbackCount)
    }

    @Test
    fun spendRewardCredit_persistsAndDecrementsBalance() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("sogo_admob_prefs", Context.MODE_PRIVATE)
        prefs.edit().putInt("reward_credits", 2).commit()

        val manager1 = AdMobManager(context)
        assertEquals(2, manager1.rewardCredits.value)
        assertTrue(manager1.spendRewardCredit(1))
        assertEquals(1, manager1.rewardCredits.value)

        val manager2 = AdMobManager(context)
        assertEquals(1, manager2.rewardCredits.value)
        assertTrue(manager2.spendRewardCredit(1))
        assertFalse(manager2.spendRewardCredit(1))
        assertEquals(0, manager2.rewardCredits.value)
    }

    @Test
    fun bannerUnitId_matchesLiveProductionUnit() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = AdMobManager(context)
        assertEquals(AdMobConfig.PROD_BANNER_UNIT_ID, manager.bannerUnitId)
        assertTrue(manager.bannerUnitId.startsWith("ca-app-pub-9786472984542330/"))
    }

    @Test
    fun movableBottomAdBanner_survivesHideAndShowTransitionsWithoutCrashing() {
        var hidden by mutableStateOf(false)
        var sdkReady by mutableStateOf(false)
        var consentReady by mutableStateOf(false)

        composeTestRule.setContent {
            SogoChatTheme(darkTheme = true) {
                MovableBottomAdBanner(
                    bannerUnitId = AdMobConfig.PROD_BANNER_UNIT_ID,
                    isSdkReady = sdkReady,
                    canRequestAds = consentReady,
                    isHidden = hidden,
                    testBannerViewFactory = { ctx -> android.widget.FrameLayout(ctx) }
                )
            }
        }
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithTag("ad_banner_drag_handle").fetchSemanticsNodes().isEmpty())

        sdkReady = true
        consentReady = true
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithTag("ad_banner_drag_handle").fetchSemanticsNodes().isNotEmpty())

        hidden = true
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithTag("ad_banner_drag_handle").fetchSemanticsNodes().isEmpty())

        hidden = false
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithTag("ad_banner_drag_handle").fetchSemanticsNodes().isNotEmpty())

        // Consent revoked via privacy options must hide visual ad banner safely
        consentReady = false
        composeTestRule.waitForIdle()
        assertTrue(composeTestRule.onAllNodesWithTag("ad_banner_drag_handle").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun initializeIfConsented_leavesSdkUninitializedBeforeConsentGranted() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = AdMobManager(context)
        manager.initializeIfConsented()
        assertFalse(manager.canRequestAds.value)
        assertFalse(manager.isSdkInitialized.value)
    }

    @Test
    fun consentController_allowsAdsUnlessConsentExplicitlyRequired() {
        assertTrue(
            AdMobConsentController.shouldAllowAdRequestsForStatus(
                canRequestAdsFlag = true,
                consentStatus = com.google.android.ump.ConsentInformation.ConsentStatus.REQUIRED
            )
        )
        assertFalse(
            AdMobConsentController.shouldAllowAdRequestsForStatus(
                canRequestAdsFlag = false,
                consentStatus = com.google.android.ump.ConsentInformation.ConsentStatus.REQUIRED
            )
        )
        assertTrue(
            AdMobConsentController.shouldAllowAdRequestsForStatus(
                canRequestAdsFlag = false,
                consentStatus = com.google.android.ump.ConsentInformation.ConsentStatus.NOT_REQUIRED
            )
        )
        assertTrue(
            AdMobConsentController.shouldAllowAdRequestsForStatus(
                canRequestAdsFlag = false,
                consentStatus = com.google.android.ump.ConsentInformation.ConsentStatus.UNKNOWN
            )
        )
        assertTrue(
            AdMobConsentController.shouldAllowAdRequestsForStatus(
                canRequestAdsFlag = false,
                consentStatus = com.google.android.ump.ConsentInformation.ConsentStatus.OBTAINED
            )
        )
    }

    @Test
    fun movableBottomAdBanner_startsHiddenBeforeConsentThenBecomesVisibleAfterConsent() {
        var sdkReady by mutableStateOf(false)
        var consentReady by mutableStateOf(false)
        var createdView: android.view.View? = null

        composeTestRule.setContent {
            SogoChatTheme(darkTheme = true) {
                MovableBottomAdBanner(
                    bannerUnitId = AdMobConfig.PROD_BANNER_UNIT_ID,
                    isSdkReady = sdkReady,
                    canRequestAds = consentReady,
                    isHidden = false,
                    isNetworkOnline = true,
                    testBannerViewFactory = { ctx ->
                        android.widget.FrameLayout(ctx).also { createdView = it }
                    }
                )
            }
        }

        composeTestRule.waitForIdle()
        assertEquals(android.view.View.GONE, createdView?.visibility)
        assertTrue(composeTestRule.onAllNodesWithTag("ad_banner_drag_handle").fetchSemanticsNodes().isEmpty())

        consentReady = true
        sdkReady = true
        composeTestRule.waitForIdle()
        assertEquals(android.view.View.VISIBLE, createdView?.visibility)
        assertTrue(composeTestRule.onAllNodesWithTag("ad_banner_drag_handle").fetchSemanticsNodes().isNotEmpty())
    }

    @Test
    fun movableBottomAdBanner_keepsNonZeroBottomSpaceAcrossPaddingTransitions() {
        var bottomPadding by mutableStateOf(82.dp)
        var createdView: android.view.View? = null

        composeTestRule.setContent {
            SogoChatTheme(darkTheme = true) {
                Box(
                    modifier = Modifier
                        .size(width = 360.dp, height = 640.dp)
                        .testTag("banner_test_root")
                ) {
                    MovableBottomAdBanner(
                        bannerUnitId = AdMobConfig.PROD_BANNER_UNIT_ID,
                        isSdkReady = true,
                        canRequestAds = true,
                        isHidden = false,
                        isNetworkOnline = true,
                        defaultBottomPadding = bottomPadding,
                        testBannerViewFactory = { ctx ->
                            android.widget.FrameLayout(ctx).also { createdView = it }
                        }
                    )
                }
            }
        }

        composeTestRule.waitForIdle()
        val rootBounds = composeTestRule.onAllNodesWithTag("banner_test_root").fetchSemanticsNodes().first().boundsInRoot
        val initialBounds = composeTestRule.onAllNodesWithTag("movable_ad_banner").fetchSemanticsNodes().first().boundsInRoot
        assertTrue(initialBounds.width > 0f)
        assertTrue(initialBounds.height > 0f)
        assertEquals(android.view.View.VISIBLE, createdView?.visibility)

        bottomPadding = 0.dp
        composeTestRule.waitForIdle()
        val chatBounds = composeTestRule.onAllNodesWithTag("movable_ad_banner").fetchSemanticsNodes().first().boundsInRoot
        assertTrue(chatBounds.width > 0f)
        assertTrue(chatBounds.height > 0f)
        assertTrue(
            "Expected chatBottom (${chatBounds.bottom}) > initialBottom (${initialBounds.bottom}), " +
                "root=$rootBounds, initial=$initialBounds, chat=$chatBounds",
            chatBounds.bottom > initialBounds.bottom
        )
    }
}
