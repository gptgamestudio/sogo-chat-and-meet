package com.example.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import com.example.BuildConfig
import com.example.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class AppUpdateInfo(
    val applicationId: String,
    val versionCode: Int,
    val versionName: String,
    val apkSizeBytes: Long,
    val sha256: String,
    val apkUrl: String,
    val releaseTag: String,
    val releasePublished: Boolean,
    val updatedAtUtc: String,
    val releaseNotes: String
)

sealed interface AppUpdateCheckState {
    data object Idle : AppUpdateCheckState
    data object Checking : AppUpdateCheckState
    data class UpdateAvailable(val info: AppUpdateInfo) : AppUpdateCheckState
    data class UpToDate(val currentVersionName: String, val currentVersionCode: Int) : AppUpdateCheckState
    data class Error(val message: String) : AppUpdateCheckState
}

object AppUpdateParser {
    private const val EXPECTED_APP_ID = "com.sogo.chatandmeet"
    private val TRUSTED_PREFIXES = listOf(
        "https://github.com/gptgamestudio/sogo-chat-and-meet/",
        "https://gptgamestudio.github.io/sogo-chat-and-meet/"
    )

    fun isTrustedDownloadUrl(url: String): Boolean {
        val normalized = url.trim()
        return TRUSTED_PREFIXES.any { normalized.startsWith(it) } &&
            (normalized.endsWith(".apk") || normalized.contains("/releases/"))
    }

    fun parseMetadata(rawJson: String, fallbackDownloadUrl: String): AppUpdateInfo? {
        if (rawJson.isBlank()) return null
        return runCatching {
            val obj = JSONObject(rawJson)
            val appId = obj.optString("applicationId", "").trim()
            if (appId != EXPECTED_APP_ID) return null

            val published = obj.optBoolean("releasePublished", false)
            if (!published) return null

            val versionCode = obj.optInt("versionCode", 0)
            val versionName = obj.optString("versionName", "").trim()
            if (versionCode <= 0 || versionName.isBlank()) return null

            val candidateUrl = obj.optString("apkUrl", "").trim().ifBlank { fallbackDownloadUrl }
            val safeUrl = if (isTrustedDownloadUrl(candidateUrl)) candidateUrl else fallbackDownloadUrl
            if (!isTrustedDownloadUrl(safeUrl)) return null

            AppUpdateInfo(
                applicationId = appId,
                versionCode = versionCode,
                versionName = versionName,
                apkSizeBytes = obj.optLong("apkSizeBytes", 0L).coerceAtLeast(0L),
                sha256 = obj.optString("sha256", "").trim(),
                apkUrl = safeUrl,
                releaseTag = obj.optString("releaseTag", "").trim(),
                releasePublished = published,
                updatedAtUtc = obj.optString("updatedAtUtc", "").trim(),
                releaseNotes = obj.optString("releaseNotes", "").trim()
            )
        }.getOrNull()
    }

    fun isNewerRelease(
        remote: AppUpdateInfo,
        currentVersionCode: Int,
        currentVersionName: String
    ): Boolean {
        if (!remote.releasePublished) return false
        if (remote.versionCode > currentVersionCode) return true
        if (remote.versionCode < currentVersionCode) return false
        return compareVersionNames(remote.versionName, currentVersionName) > 0
    }

    fun compareVersionNames(remoteName: String, currentName: String): Int {
        val remoteParts = parseNumericVersionParts(remoteName)
        val currentParts = parseNumericVersionParts(currentName)
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r != c) return r.compareTo(c)
        }
        return 0
    }

    private fun parseNumericVersionParts(versionName: String): List<Int> {
        val cleaned = versionName.trim().removePrefix("v").removePrefix("V")
        if (cleaned.isBlank()) return emptyList()
        return cleaned.split('.', '-', '_')
            .mapNotNull { token -> token.takeWhile { it.isDigit() }.toIntOrNull() }
    }

    fun formatApkSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f MB", mb)
    }
}

class AppUpdateManager(
    context: Context,
    private val metadataFetcher: suspend (String) -> String = ::fetchHttpsText,
    private val currentVersionCode: Int = BuildConfig.VERSION_CODE,
    private val currentVersionName: String = BuildConfig.VERSION_NAME
) {
    private val appContext = context.applicationContext
    private val metadataUrl: String = appContext.getString(R.string.app_update_metadata_url)
    private val fallbackMetadataUrl: String = GITHUB_PAGES_METADATA_URL
    private val fallbackDownloadUrl: String = appContext.getString(R.string.app_update_fallback_url)

    private val _state = MutableStateFlow<AppUpdateCheckState>(AppUpdateCheckState.Idle)
    val state: StateFlow<AppUpdateCheckState> = _state.asStateFlow()

    private val _isBannerDismissed = MutableStateFlow(false)
    val isBannerDismissed: StateFlow<Boolean> = _isBannerDismissed.asStateFlow()

    private var hasRunAutomaticCheck = false

    suspend fun checkForUpdate(manual: Boolean) {
        if (!manual && hasRunAutomaticCheck) return
        hasRunAutomaticCheck = true

        if (manual) {
            _isBannerDismissed.value = false
            _state.value = AppUpdateCheckState.Checking
        }

        val candidateUrls = listOf(metadataUrl, fallbackMetadataUrl)
            .map { it.trim() }
            .filter { it.startsWith("https://") }
            .distinct()

        var raw: String? = null
        for (url in candidateUrls) {
            val fetched = runCatching { metadataFetcher(url) }
                .onFailure { Log.d(TAG, "Update check failed for $url: ${it::class.java.simpleName}") }
                .getOrNull()
            if (!fetched.isNullOrBlank()) {
                raw = fetched
                break
            }
        }

        if (raw == null) {
            if (manual) {
                _state.value = AppUpdateCheckState.Error(
                    appContext.getString(R.string.app_update_check_failed)
                )
            }
            return
        }

        val parsed = AppUpdateParser.parseMetadata(raw, fallbackDownloadUrl)
        if (parsed == null) {
            if (manual) {
                _state.value = AppUpdateCheckState.UpToDate(currentVersionName, currentVersionCode)
            }
            return
        }

        if (AppUpdateParser.isNewerRelease(parsed, currentVersionCode, currentVersionName)) {
            _isBannerDismissed.value = false
            _state.value = AppUpdateCheckState.UpdateAvailable(parsed)
        } else if (manual) {
            _state.value = AppUpdateCheckState.UpToDate(currentVersionName, currentVersionCode)
        } else {
            _state.value = AppUpdateCheckState.Idle
        }
    }

    fun dismissBanner() {
        _isBannerDismissed.value = true
    }

    fun openDownloadInBrowser(context: Context, apkUrl: String): Boolean {
        val target = if (AppUpdateParser.isTrustedDownloadUrl(apkUrl)) apkUrl else fallbackDownloadUrl
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(target)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    companion object {
        private const val TAG = "AppUpdateManager"
        private const val MAX_REDIRECTS = 5
        const val GITHUB_PAGES_METADATA_URL =
            "https://gptgamestudio.github.io/sogo-chat-and-meet/app-update.json"

        suspend fun fetchHttpsText(targetUrl: String): String = withContext(Dispatchers.IO) {
            var currentUrl = targetUrl.trim()
            require(currentUrl.startsWith("https://")) { "Only HTTPS update metadata URLs are allowed" }

            for (hop in 0..MAX_REDIRECTS) {
                val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 7_000
                    readTimeout = 7_000
                    instanceFollowRedirects = false
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "SogoChatAndMeet-Android/${BuildConfig.VERSION_NAME}")
                }
                try {
                    val code = conn.responseCode
                    if (code in listOf(
                            HttpURLConnection.HTTP_MOVED_PERM,
                            HttpURLConnection.HTTP_MOVED_TEMP,
                            HttpURLConnection.HTTP_SEE_OTHER,
                            307,
                            308
                        )
                    ) {
                        val location = conn.getHeaderField("Location")?.trim()
                            ?: error("Redirect HTTP $code missing Location header")
                        val resolved = URL(URL(currentUrl), location).toString()
                        require(resolved.startsWith("https://")) { "Refusing non-HTTPS redirect: $resolved" }
                        currentUrl = resolved
                        continue
                    }
                    if (code !in 200..299) {
                        error("HTTP $code")
                    }
                    return@withContext conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                } finally {
                    conn.disconnect()
                }
            }
            error("Too many HTTP redirects while fetching update metadata")
        }
    }
}
