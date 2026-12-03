package com.example.ads

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AdMobManagerTest {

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
}
