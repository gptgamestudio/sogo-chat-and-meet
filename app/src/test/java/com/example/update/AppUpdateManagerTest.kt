package com.example.update

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.R
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppUpdateManagerTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun stringsXml_containsValidGitHubReleaseUpdateUrls() {
        val metaUrl = context.getString(R.string.app_update_metadata_url)
        val apkUrl = context.getString(R.string.app_update_fallback_url)
        assertTrue(metaUrl.startsWith("https://github.com/gptgamestudio/sogo-chat-and-meet/"))
        assertTrue(AppUpdateParser.isTrustedDownloadUrl(apkUrl))
    }

    @Test
    fun parseMetadata_validPublishedRelease_returnsParsedInfo() {
        val raw = """
            {
              "applicationId": "com.sogo.chatandmeet",
              "versionCode": 2,
              "versionName": "1.1.0",
              "apkSizeBytes": 26214400,
              "sha256": "abc123",
              "apkUrl": "https://github.com/gptgamestudio/sogo-chat-and-meet/releases/latest/download/SOGO-CHAT-AND-MEET.apk",
              "releaseTag": "v1.1.0",
              "releasePublished": true,
              "updatedAtUtc": "2026-12-02T12:00:00Z",
              "releaseNotes": "Live ads and security fixes."
            }
        """.trimIndent()

        val parsed = AppUpdateParser.parseMetadata(
            rawJson = raw,
            fallbackDownloadUrl = "https://github.com/gptgamestudio/sogo-chat-and-meet/releases/latest/download/SOGO-CHAT-AND-MEET.apk"
        )

        assertNotNull(parsed)
        assertEquals(2, parsed!!.versionCode)
        assertEquals("1.1.0", parsed.versionName)
        assertEquals("25.0 MB", AppUpdateParser.formatApkSize(parsed.apkSizeBytes))
    }

    @Test
    fun parseMetadata_rejectsWrongPackageOrUnpublishedTemplate_andFallsBackUntrustedApkUrl() {
        val wrongPkg = """{"applicationId":"com.other.app","versionCode":2,"versionName":"1.1","releasePublished":true}"""
        val unpublished = """{"applicationId":"com.sogo.chatandmeet","versionCode":2,"versionName":"1.1","releasePublished":false}"""
        assertNull(AppUpdateParser.parseMetadata(wrongPkg, "https://github.com/gptgamestudio/sogo-chat-and-meet/releases/latest/download/SOGO-CHAT-AND-MEET.apk"))
        assertNull(AppUpdateParser.parseMetadata(unpublished, "https://github.com/gptgamestudio/sogo-chat-and-meet/releases/latest/download/SOGO-CHAT-AND-MEET.apk"))

        val untrustedUrl = """
            {
              "applicationId": "com.sogo.chatandmeet",
              "versionCode": 3,
              "versionName": "1.2",
              "apkUrl": "https://evil.example.com/fake.apk",
              "releasePublished": true
            }
        """.trimIndent()
        val fallback = "https://github.com/gptgamestudio/sogo-chat-and-meet/releases/latest/download/SOGO-CHAT-AND-MEET.apk"
        val parsed = AppUpdateParser.parseMetadata(untrustedUrl, fallback)
        assertNotNull(parsed)
        assertEquals(fallback, parsed!!.apkUrl)
    }

    @Test
    fun isNewerRelease_comparesVersionCodeAndSemverCorrectly() {
        val base = AppUpdateInfo(
            applicationId = "com.sogo.chatandmeet",
            versionCode = 2,
            versionName = "1.0",
            apkSizeBytes = 1000L,
            sha256 = "",
            apkUrl = "https://github.com/gptgamestudio/sogo-chat-and-meet/releases/latest/download/SOGO-CHAT-AND-MEET.apk",
            releaseTag = "latest",
            releasePublished = true,
            updatedAtUtc = "",
            releaseNotes = ""
        )
        assertTrue(AppUpdateParser.isNewerRelease(base, currentVersionCode = 1, currentVersionName = "1.0"))
        assertFalse(AppUpdateParser.isNewerRelease(base.copy(versionCode = 1, versionName = "1.0"), 1, "1.0"))
        assertTrue(AppUpdateParser.isNewerRelease(base.copy(versionCode = 1, versionName = "1.0.1"), 1, "1.0"))
        assertFalse(AppUpdateParser.isNewerRelease(base.copy(versionCode = 1, versionName = "1.0"), 2, "2.0"))
    }

    @Test
    fun checkForUpdate_automaticRunsOnceAndSuppressesErrors_manualSurfacesUpdateAndUpToDate() = runTest {
        var failNetwork = true
        val manager = AppUpdateManager(
            context = context,
            metadataFetcher = {
                if (failNetwork) error("offline")
                """
                {
                  "applicationId": "com.sogo.chatandmeet",
                  "versionCode": 2,
                  "versionName": "1.1",
                  "apkSizeBytes": 10485760,
                  "apkUrl": "https://github.com/gptgamestudio/sogo-chat-and-meet/releases/latest/download/SOGO-CHAT-AND-MEET.apk",
                  "releasePublished": true
                }
                """.trimIndent()
            },
            currentVersionCode = 1,
            currentVersionName = "1.0"
        )

        manager.checkForUpdate(manual = false)
        assertEquals(AppUpdateCheckState.Idle, manager.state.value)

        failNetwork = false
        // Automatic check does not re-run once already attempted
        manager.checkForUpdate(manual = false)
        assertEquals(AppUpdateCheckState.Idle, manager.state.value)

        // Manual check discovers update and resets dismissed state
        manager.dismissBanner()
        assertTrue(manager.isBannerDismissed.value)
        manager.checkForUpdate(manual = true)
        assertFalse(manager.isBannerDismissed.value)
        val state = manager.state.value
        assertTrue(state is AppUpdateCheckState.UpdateAvailable)
        assertEquals("1.1", (state as AppUpdateCheckState.UpdateAvailable).info.versionName)
    }

    @Test
    fun checkForUpdate_fallsBackToGitHubPagesMetadataWhenReleaseDownloadFails() = runTest {
        val requestedUrls = mutableListOf<String>()
        val manager = AppUpdateManager(
            context = context,
            metadataFetcher = { url ->
                requestedUrls += url
                if (url.contains("/releases/latest/download/")) {
                    error("transient release redirect timeout")
                }
                """
                {
                  "applicationId": "com.sogo.chatandmeet",
                  "versionCode": 3,
                  "versionName": "2.1.0",
                  "apkSizeBytes": 28311552,
                  "apkUrl": "https://github.com/gptgamestudio/sogo-chat-and-meet/releases/latest/download/SOGO-CHAT-AND-MEET.apk",
                  "releaseTag": "latest",
                  "releasePublished": true
                }
                """.trimIndent()
            },
            currentVersionCode = 2,
            currentVersionName = "2.0.0"
        )

        manager.checkForUpdate(manual = true)

        assertEquals(2, requestedUrls.size)
        assertTrue(requestedUrls[1] == AppUpdateManager.GITHUB_PAGES_METADATA_URL)
        val state = manager.state.value
        assertTrue(state is AppUpdateCheckState.UpdateAvailable)
        assertEquals("2.1.0", (state as AppUpdateCheckState.UpdateAvailable).info.versionName)
    }

    @Test
    fun isTrustedDownloadUrl_acceptsGitHubReleasesAndPagesMirror_rejectsUntrustedUrls() {
        assertTrue(
            AppUpdateParser.isTrustedDownloadUrl(
                "https://github.com/gptgamestudio/sogo-chat-and-meet/releases/latest/download/SOGO-CHAT-AND-MEET.apk"
            )
        )
        assertTrue(
            AppUpdateParser.isTrustedDownloadUrl(
                "https://gptgamestudio.github.io/sogo-chat-and-meet/SOGO-CHAT-AND-MEET.apk"
            )
        )
        assertFalse(
            AppUpdateParser.isTrustedDownloadUrl(
                "http://gptgamestudio.github.io/sogo-chat-and-meet/SOGO-CHAT-AND-MEET.apk"
            )
        )
        assertFalse(
            AppUpdateParser.isTrustedDownloadUrl(
                "https://gptgamestudio.github.io/sogo-chat-and-meet/index.html"
            )
        )
        assertFalse(
            AppUpdateParser.isTrustedDownloadUrl(
                "https://evil.example.com/SOGO-CHAT-AND-MEET.apk"
            )
        )
    }
}
