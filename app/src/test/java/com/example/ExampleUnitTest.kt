package com.example

import com.example.ads.AdMobConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SogoProductionConfigTest {

    @Test
    fun adMobProductionIds_areValidAndExcludeGoogleTestIds() {
        val allIds = listOf(
            AdMobConfig.PROD_APP_ID,
            AdMobConfig.PROD_INTERSTITIAL_PRIMARY_UNIT_ID,
            AdMobConfig.PROD_INTERSTITIAL_SECONDARY_UNIT_ID,
            AdMobConfig.PROD_REWARDED_UNIT_ID,
            AdMobConfig.PROD_BANNER_UNIT_ID
        )

        assertTrue(AdMobConfig.PROD_APP_ID.startsWith("ca-app-pub-9786472984542330~"))
        assertEquals(5, allIds.distinct().size)
        allIds.forEach { id ->
            assertFalse("Production config must never contain Google test ID", id.contains("3940256099942544"))
        }
    }
}
