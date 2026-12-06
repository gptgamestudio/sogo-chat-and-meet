package com.example

import android.content.res.TypedArray
import android.view.ViewGroup
import androidx.compose.ui.platform.ComposeView
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class MainActivityLaunchTest {

    private fun verifyActivityWindowAndContent(activity: MainActivity) {
        val content = activity.findViewById<ViewGroup>(android.R.id.content)
        assertNotNull("android.R.id.content container must exist", content)
        assertTrue("ComposeView must be attached inside android.R.id.content", content.childCount > 0)
        assertTrue(
            "Root child in content container must be ComposeView",
            content.getChildAt(0) is ComposeView
        )

        val windowAttrs: TypedArray = activity.obtainStyledAttributes(
            intArrayOf(
                android.R.attr.windowNoTitle,
                android.R.attr.windowActionBar
            )
        )
        try {
            assertTrue("Theme must specify android:windowNoTitle=true", windowAttrs.getBoolean(0, false))
            assertFalse("Theme must specify android:windowActionBar=false", windowAttrs.getBoolean(1, true))
        } finally {
            windowAttrs.recycle()
        }
    }

    @Test
    @Config(sdk = [35], qualifiers = "en-rUS-port-night")
    fun mainActivity_launchesCleanly_inNightModeApi35() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).create().start().resume()
        verifyActivityWindowAndContent(controller.get())
        controller.pause().stop().destroy()
    }

    @Test
    @Config(sdk = [35], qualifiers = "en-rUS-port-notnight")
    fun mainActivity_launchesCleanly_inDayModeApi35() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).create().start().resume()
        verifyActivityWindowAndContent(controller.get())
        controller.pause().stop().destroy()
    }

    @Test
    @Config(sdk = [35], qualifiers = "en-rUS-sw600dp-land-night")
    fun mainActivity_launchesCleanly_inNightModeTabletLandscapeApi35() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).create().start().resume()
        verifyActivityWindowAndContent(controller.get())
        controller.pause().stop().destroy()
    }
}
