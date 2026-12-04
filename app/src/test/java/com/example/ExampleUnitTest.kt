package com.example

import com.example.ads.AdMobConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SogoProductionConfigTest {

    @Test
    fun adMobProductionIds_belongToLivePublisherAccountAndAreDistinct() {
        val allUnits = listOf(
            AdMobConfig.PROD_INTERSTITIAL_PRIMARY_UNIT_ID,
            AdMobConfig.PROD_INTERSTITIAL_SECONDARY_UNIT_ID,
            AdMobConfig.PROD_REWARDED_UNIT_ID,
            AdMobConfig.PROD_BANNER_UNIT_ID
        )

        assertEquals("ca-app-pub-9786472984542330~4017093946", AdMobConfig.PROD_APP_ID)
        assertEquals(4, allUnits.distinct().size)
        allUnits.forEach { unitId ->
            assertTrue(unitId.startsWith("ca-app-pub-9786472984542330/"))
        }
    }
}
