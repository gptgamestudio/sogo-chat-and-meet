package com.example.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.example.R
import com.example.call.DeviceNetworkSnapshot
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.RequestConfiguration
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class AdUnitIds(
    val interstitialPrimaryId: String,
    val interstitialSecondaryId: String,
    val rewardedId: String,
    val bannerId: String = ""
)

object AdMobConfig {
    // Production SOGO CHAT AND MEET AdMob unit IDs (active across all builds)
    const val PROD_APP_ID = "ca-app-pub-9786472984542330~4017093946"
    const val PROD_INTERSTITIAL_PRIMARY_UNIT_ID = "ca-app-pub-9786472984542330/7764767269"
    const val PROD_INTERSTITIAL_SECONDARY_UNIT_ID = "ca-app-pub-9786472984542330/2624296233"
    const val PROD_REWARDED_UNIT_ID = "ca-app-pub-9786472984542330/7930474134"
    const val PROD_BANNER_UNIT_ID = "ca-app-pub-9786472984542330/7035475658"

    const val MIN_SESSION_WARMUP_MS = 20_000L
    const val MIN_INTERSTITIAL_INTERVAL_MS = 90_000L
    const val MAX_AD_CACHE_AGE_MS = 55 * 60 * 1000L

    fun resolveUnitIds(context: Context): AdUnitIds {
        return AdUnitIds(
            interstitialPrimaryId = context.getString(R.string.admob_interstitial_primary_unit_id)
                .trim()
                .ifBlank { PROD_INTERSTITIAL_PRIMARY_UNIT_ID },
            interstitialSecondaryId = context.getString(R.string.admob_interstitial_secondary_unit_id)
                .trim()
                .ifBlank { PROD_INTERSTITIAL_SECONDARY_UNIT_ID },
            rewardedId = context.getString(R.string.admob_rewarded_unit_id)
                .trim()
                .ifBlank { PROD_REWARDED_UNIT_ID },
            bannerId = context.getString(R.string.admob_banner_unit_id)
                .trim()
                .ifBlank { PROD_BANNER_UNIT_ID }
        )
    }

    fun canShowInterstitial(
        sessionStartMs: Long,
        lastShownMs: Long,
        nowMs: Long
    ): Boolean {
        if (nowMs - sessionStartMs < MIN_SESSION_WARMUP_MS) return false
        if (lastShownMs > 0L && nowMs - lastShownMs < MIN_INTERSTITIAL_INTERVAL_MS) return false
        return true
    }

    fun isCachedAdFresh(loadedAtMs: Long, nowMs: Long): Boolean {
        if (loadedAtMs <= 0L) return false
        val ageMs = nowMs - loadedAtMs
        return ageMs in 0L until MAX_AD_CACHE_AGE_MS
    }

    fun canPresentInActivity(activity: Activity?): Boolean {
        if (activity == null || activity.isFinishing || activity.isDestroyed) return false
        if (activity is LifecycleOwner) {
            return activity.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        }
        return true
    }

    fun clampBannerOffsetY(rawOffsetY: Float, maxDragUpPx: Float): Float {
        val upperLimit = if (maxDragUpPx > 0f) 0f else maxDragUpPx
        return rawOffsetY.coerceIn(upperLimit, 0f)
    }
}

class AdMobManager(
    context: Context,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val enableNetworkMonitoring: Boolean = true
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val unitIds: AdUnitIds = AdMobConfig.resolveUnitIds(appContext)
    val bannerUnitId: String get() = unitIds.bannerId

    private val networkMonitor = AllNetworkConnectionMonitor(
        context = appContext,
        scope = scope,
        onNetworkStateChanged = { snapshot ->
            if (!snapshot.isNetworkAvailable) {
                cancelPendingLoadRetries()
            }
        },
        onValidatedInternetReady = { snapshot, isHandoff ->
            onNetworkReadyForAds(snapshot, isHandoff)
        },
        onUsableNetworkReady = { snapshot, isHandoff ->
            onNetworkReadyForAds(snapshot, isHandoff)
        }
    )

    val networkState: StateFlow<DeviceNetworkSnapshot> get() = networkMonitor.networkState
    val networkReconnectEpoch: StateFlow<Long> get() = networkMonitor.reconnectEpoch
    internal val isUsableNetworkAvailable: Boolean get() = networkMonitor.isNetworkReachable

    private val sessionStartMs: Long = clockMs()
    private var lastInterstitialShownMs: Long = 0L
    private var preferPrimaryInterstitial: Boolean = true

    @Volatile
    private var isInitializeRequested: Boolean = false

    @Volatile
    private var isGatheringConsent: Boolean = false
    private var consentGatherStartedAtMs: Long = 0L
    private var consentGatherActivityRef: java.lang.ref.WeakReference<Activity>? = null
    private var sdkInitWatchdogJob: Job? = null

    private var primaryInterstitial: InterstitialAd? = null
    private var secondaryInterstitial: InterstitialAd? = null
    private var rewardedAd: RewardedAd? = null
    private var primaryLoadedAtMs: Long = 0L
    private var secondaryLoadedAtMs: Long = 0L
    private var rewardedLoadedAtMs: Long = 0L

    private var isLoadingPrimaryInterstitial = false
    private var isLoadingSecondaryInterstitial = false
    private var isLoadingRewarded = false
    private var primaryRetryCount = 0
    private var secondaryRetryCount = 0
    private var rewardedRetryCount = 0
    private var primaryRetryJob: Job? = null
    private var secondaryRetryJob: Job? = null
    private var rewardedRetryJob: Job? = null

    private val _isSdkInitialized = MutableStateFlow(false)
    val isSdkInitialized: StateFlow<Boolean> = _isSdkInitialized.asStateFlow()

    private val _canRequestAds = MutableStateFlow(false)
    val canRequestAds: StateFlow<Boolean> = _canRequestAds.asStateFlow()

    private val _isPrivacyOptionsRequired = MutableStateFlow(false)
    val isPrivacyOptionsRequired: StateFlow<Boolean> = _isPrivacyOptionsRequired.asStateFlow()

    private val _isInterstitialReady = MutableStateFlow(false)
    val isInterstitialReady: StateFlow<Boolean> = _isInterstitialReady.asStateFlow()

    private val _isRewardedReady = MutableStateFlow(false)
    val isRewardedReady: StateFlow<Boolean> = _isRewardedReady.asStateFlow()

    private val _rewardCredits = MutableStateFlow(prefs.getInt(KEY_REWARD_CREDITS, 0).coerceAtLeast(0))
    val rewardCredits: StateFlow<Int> = _rewardCredits.asStateFlow()

    private val _adStatusMessage = MutableStateFlow<String?>(null)
    val adStatusMessage: StateFlow<String?> = _adStatusMessage.asStateFlow()

    init {
        if (enableNetworkMonitoring) {
            networkMonitor.start()
        }
    }

    fun startNetworkMonitoring() {
        networkMonitor.start()
    }

    fun stopNetworkMonitoring() {
        networkMonitor.stop()
    }

    fun refreshNetworkState() {
        networkMonitor.refreshSnapshot()
    }

    internal fun applyNetworkSnapshotForTest(snapshot: DeviceNetworkSnapshot) {
        networkMonitor.applySnapshot(snapshot)
    }

    private fun cancelPendingLoadRetries() {
        primaryRetryJob?.cancel()
        primaryRetryJob = null
        secondaryRetryJob?.cancel()
        secondaryRetryJob = null
        rewardedRetryJob?.cancel()
        rewardedRetryJob = null
    }

    private fun resetRetryStateForReconnect() {
        primaryRetryCount = 0
        secondaryRetryCount = 0
        rewardedRetryCount = 0
        cancelPendingLoadRetries()
    }

    private fun onNetworkReadyForAds(snapshot: DeviceNetworkSnapshot, isNetworkHandoff: Boolean) {
        scope.launch {
            Log.d(
                TAG,
                "Network ready for ads (${snapshot.transportType.label}, validated=${snapshot.hasValidatedInternet}, handoff=$isNetworkHandoff)"
            )
            resetRetryStateForReconnect()
            if (!_canRequestAds.value) {
                val activeConsentActivity = consentGatherActivityRef?.get()
                if (activeConsentActivity != null && AdMobConfig.canPresentInActivity(activeConsentActivity)) {
                    gatherConsentAndInitialize(activeConsentActivity)
                } else {
                    initializeIfConsented()
                }
            } else if (!isInitializeRequested) {
                initialize()
            } else if (_isSdkInitialized.value) {
                preloadAll()
            }
        }
    }

    fun initialize() {
        if (isInitializeRequested) return
        isInitializeRequested = true
        // MobileAds.initialize & setRequestConfiguration must run on the main thread;
        // OPTIMIZE_INITIALIZATION in AndroidManifest automatically offloads heavy SDK init work.
        scope.launch {
            sdkInitWatchdogJob?.cancel()
            sdkInitWatchdogJob = scope.launch {
                delay(SDK_INIT_WATCHDOG_MS)
                if (isInitializeRequested && !_isSdkInitialized.value) {
                    Log.w(TAG, "MobileAds init watchdog triggered; proceeding with ad requests")
                    _isSdkInitialized.value = true
                    if (_canRequestAds.value && isUsableNetworkAvailable) {
                        preloadAll()
                    }
                }
            }
            try {
                val requestConfig = RequestConfiguration.Builder()
                    .setTagForChildDirectedTreatment(RequestConfiguration.TAG_FOR_CHILD_DIRECTED_TREATMENT_FALSE)
                    .setTagForUnderAgeOfConsent(RequestConfiguration.TAG_FOR_UNDER_AGE_OF_CONSENT_FALSE)
                    .build()
                MobileAds.setRequestConfiguration(requestConfig)
                MobileAds.initialize(appContext) {
                    scope.launch {
                        sdkInitWatchdogJob?.cancel()
                        sdkInitWatchdogJob = null
                        _isSdkInitialized.value = true
                        if (_canRequestAds.value) {
                            preloadAll()
                        }
                    }
                }
            } catch (t: Throwable) {
                sdkInitWatchdogJob?.cancel()
                sdkInitWatchdogJob = null
                isInitializeRequested = false
                Log.w(TAG, "MobileAds initialization skipped (${t::class.java.simpleName})")
            }
        }
    }

    fun initializeIfConsented() {
        val alreadyConsented = runCatching {
            UserMessagingPlatform.getConsentInformation(appContext).canRequestAds()
        }.getOrDefault(false)
        if (alreadyConsented) {
            _canRequestAds.value = true
            initialize()
        }
    }

    private var consentFallbackJob: Job? = null

    fun gatherConsentAndInitialize(activity: Activity, forceRefresh: Boolean = false) {
        if (!AdMobConfig.canPresentInActivity(activity)) {
            initializeIfConsented()
            return
        }
        if (!forceRefresh && _canRequestAds.value) {
            if (!isInitializeRequested) {
                initialize()
            } else if (_isSdkInitialized.value) {
                preloadAll()
            }
            return
        }
        val activeAttemptValid = isGatheringConsent &&
            (clockMs() - consentGatherStartedAtMs) in 0L until CONSENT_IN_FLIGHT_DEBOUNCE_MS &&
            AdMobConfig.canPresentInActivity(consentGatherActivityRef?.get())
        if (!forceRefresh && activeAttemptValid) {
            return
        }

        isGatheringConsent = true
        consentGatherStartedAtMs = clockMs()
        consentGatherActivityRef = java.lang.ref.WeakReference(activity)

        consentFallbackJob?.cancel()
        consentFallbackJob = scope.launch {
            delay(CONSENT_TIMEOUT_FALLBACK_MS)
            isGatheringConsent = false
            if (!_canRequestAds.value) {
                val consentInfo = runCatching { UserMessagingPlatform.getConsentInformation(appContext) }.getOrNull()
                val consentStatus = consentInfo?.consentStatus
                if (consentInfo?.canRequestAds() == true ||
                    consentStatus != com.google.android.ump.ConsentInformation.ConsentStatus.REQUIRED
                ) {
                    _canRequestAds.value = true
                    if (!isInitializeRequested) {
                        initialize()
                    } else if (_isSdkInitialized.value) {
                        preloadAll()
                    }
                }
            }
        }
        AdMobConsentController.gatherConsent(activity) { canRequest, privacyOptionsRequired ->
            scope.launch {
                isGatheringConsent = false
                consentFallbackJob?.cancel()
                _isPrivacyOptionsRequired.value = privacyOptionsRequired
                _canRequestAds.value = canRequest
                if (canRequest) {
                    if (!isInitializeRequested) {
                        initialize()
                    } else if (_isSdkInitialized.value) {
                        preloadAll()
                    }
                }
            }
        }
    }

    fun showPrivacyOptionsForm(activity: Activity) {
        AdMobConsentController.showPrivacyOptionsForm(activity) {
            gatherConsentAndInitialize(activity, forceRefresh = true)
        }
    }

    fun preloadAll() {
        scope.launch {
            if (!_isSdkInitialized.value || !_canRequestAds.value || !isUsableNetworkAvailable) return@launch
            evictExpiredAdsIfNeeded()
            if (!isLoadingPrimaryInterstitial) primaryRetryCount = 0
            if (!isLoadingSecondaryInterstitial) secondaryRetryCount = 0
            if (!isLoadingRewarded) rewardedRetryCount = 0
            loadPrimaryInterstitial()
            loadSecondaryInterstitial()
            loadRewardedAd()
        }
    }

    fun ensureAdsLoaded(activity: Activity? = null) {
        networkMonitor.refreshSnapshot()
        scope.launch {
            if (!isUsableNetworkAvailable) return@launch
            resetRetryStateForReconnect()
            if (!_canRequestAds.value) {
                if (activity != null && AdMobConfig.canPresentInActivity(activity)) {
                    gatherConsentAndInitialize(activity)
                } else {
                    initializeIfConsented()
                }
            } else if (!isInitializeRequested) {
                initialize()
            } else if (_isSdkInitialized.value) {
                preloadAll()
            }
        }
    }

    fun spendRewardCredit(amount: Int = 1): Boolean {
        if (amount <= 0) return false
        val current = _rewardCredits.value
        if (current < amount) return false
        val updated = (current - amount).coerceAtLeast(0)
        _rewardCredits.value = updated
        prefs.edit().putInt(KEY_REWARD_CREDITS, updated).apply()
        return true
    }

    fun clearStatusMessage() {
        _adStatusMessage.value = null
    }

    private fun evictExpiredAdsIfNeeded() {
        val now = clockMs()
        if (primaryInterstitial != null && !AdMobConfig.isCachedAdFresh(primaryLoadedAtMs, now)) {
            primaryInterstitial = null
            primaryLoadedAtMs = 0L
        }
        if (secondaryInterstitial != null && !AdMobConfig.isCachedAdFresh(secondaryLoadedAtMs, now)) {
            secondaryInterstitial = null
            secondaryLoadedAtMs = 0L
        }
        if (rewardedAd != null && !AdMobConfig.isCachedAdFresh(rewardedLoadedAtMs, now)) {
            rewardedAd = null
            rewardedLoadedAtMs = 0L
            _isRewardedReady.value = false
        }
        updateInterstitialReadyFlag()
    }

    private fun updateInterstitialReadyFlag() {
        _isInterstitialReady.value = primaryInterstitial != null || secondaryInterstitial != null
    }

    fun loadPrimaryInterstitial() {
        scope.launch {
            if (!_isSdkInitialized.value || !_canRequestAds.value || !isUsableNetworkAvailable) return@launch
            if (primaryInterstitial != null && AdMobConfig.isCachedAdFresh(primaryLoadedAtMs, clockMs())) {
                return@launch
            }
            if (isLoadingPrimaryInterstitial) return@launch
            primaryInterstitial = null
            primaryLoadedAtMs = 0L
            updateInterstitialReadyFlag()
            primaryRetryJob?.cancel()
            isLoadingPrimaryInterstitial = true
            try {
                InterstitialAd.load(
                    appContext,
                    unitIds.interstitialPrimaryId,
                    AdRequest.Builder().build(),
                    object : InterstitialAdLoadCallback() {
                        override fun onAdLoaded(ad: InterstitialAd) {
                            scope.launch {
                                isLoadingPrimaryInterstitial = false
                                primaryRetryCount = 0
                                primaryInterstitial = ad
                                primaryLoadedAtMs = clockMs()
                                updateInterstitialReadyFlag()
                            }
                        }

                        override fun onAdFailedToLoad(error: LoadAdError) {
                            scope.launch {
                                isLoadingPrimaryInterstitial = false
                                primaryInterstitial = null
                                primaryLoadedAtMs = 0L
                                updateInterstitialReadyFlag()
                                Log.w(TAG, "Primary interstitial failed to load: code=${error.code}, message=${error.message}")
                                if (primaryRetryCount < MAX_LOAD_RETRIES && isUsableNetworkAvailable) {
                                    primaryRetryCount++
                                    val backoffMs = RETRY_DELAY_MS * primaryRetryCount
                                    primaryRetryJob?.cancel()
                                    primaryRetryJob = scope.launch {
                                        delay(backoffMs)
                                        loadPrimaryInterstitial()
                                    }
                                }
                            }
                        }
                    }
                )
            } catch (t: Throwable) {
                isLoadingPrimaryInterstitial = false
                Log.w(TAG, "Primary interstitial load error (${t::class.java.simpleName})")
                if (primaryRetryCount < MAX_LOAD_RETRIES && isUsableNetworkAvailable) {
                    primaryRetryCount++
                    val backoffMs = RETRY_DELAY_MS * primaryRetryCount
                    primaryRetryJob?.cancel()
                    primaryRetryJob = scope.launch {
                        delay(backoffMs)
                        loadPrimaryInterstitial()
                    }
                }
            }
        }
    }

    fun loadSecondaryInterstitial() {
        scope.launch {
            if (!_isSdkInitialized.value || !_canRequestAds.value || !isUsableNetworkAvailable) return@launch
            if (secondaryInterstitial != null && AdMobConfig.isCachedAdFresh(secondaryLoadedAtMs, clockMs())) {
                return@launch
            }
            if (isLoadingSecondaryInterstitial) return@launch
            secondaryInterstitial = null
            secondaryLoadedAtMs = 0L
            updateInterstitialReadyFlag()
            secondaryRetryJob?.cancel()
            isLoadingSecondaryInterstitial = true
            try {
                InterstitialAd.load(
                    appContext,
                    unitIds.interstitialSecondaryId,
                    AdRequest.Builder().build(),
                    object : InterstitialAdLoadCallback() {
                        override fun onAdLoaded(ad: InterstitialAd) {
                            scope.launch {
                                isLoadingSecondaryInterstitial = false
                                secondaryRetryCount = 0
                                secondaryInterstitial = ad
                                secondaryLoadedAtMs = clockMs()
                                updateInterstitialReadyFlag()
                            }
                        }

                        override fun onAdFailedToLoad(error: LoadAdError) {
                            scope.launch {
                                isLoadingSecondaryInterstitial = false
                                secondaryInterstitial = null
                                secondaryLoadedAtMs = 0L
                                updateInterstitialReadyFlag()
                                Log.w(TAG, "Secondary interstitial failed to load: code=${error.code}, message=${error.message}")
                                if (secondaryRetryCount < MAX_LOAD_RETRIES && isUsableNetworkAvailable) {
                                    secondaryRetryCount++
                                    val backoffMs = RETRY_DELAY_MS * secondaryRetryCount
                                    secondaryRetryJob?.cancel()
                                    secondaryRetryJob = scope.launch {
                                        delay(backoffMs)
                                        loadSecondaryInterstitial()
                                    }
                                }
                            }
                        }
                    }
                )
            } catch (t: Throwable) {
                isLoadingSecondaryInterstitial = false
                Log.w(TAG, "Secondary interstitial load error (${t::class.java.simpleName})")
                if (secondaryRetryCount < MAX_LOAD_RETRIES && isUsableNetworkAvailable) {
                    secondaryRetryCount++
                    val backoffMs = RETRY_DELAY_MS * secondaryRetryCount
                    secondaryRetryJob?.cancel()
                    secondaryRetryJob = scope.launch {
                        delay(backoffMs)
                        loadSecondaryInterstitial()
                    }
                }
            }
        }
    }

    fun loadRewardedAd() {
        scope.launch {
            if (!_isSdkInitialized.value || !_canRequestAds.value || !isUsableNetworkAvailable) return@launch
            if (rewardedAd != null && AdMobConfig.isCachedAdFresh(rewardedLoadedAtMs, clockMs())) {
                return@launch
            }
            if (isLoadingRewarded) return@launch
            rewardedAd = null
            rewardedLoadedAtMs = 0L
            _isRewardedReady.value = false
            rewardedRetryJob?.cancel()
            isLoadingRewarded = true
            try {
                RewardedAd.load(
                    appContext,
                    unitIds.rewardedId,
                    AdRequest.Builder().build(),
                    object : RewardedAdLoadCallback() {
                        override fun onAdLoaded(ad: RewardedAd) {
                            scope.launch {
                                isLoadingRewarded = false
                                rewardedRetryCount = 0
                                rewardedAd = ad
                                rewardedLoadedAtMs = clockMs()
                                _isRewardedReady.value = true
                            }
                        }

                        override fun onAdFailedToLoad(error: LoadAdError) {
                            scope.launch {
                                isLoadingRewarded = false
                                rewardedAd = null
                                rewardedLoadedAtMs = 0L
                                _isRewardedReady.value = false
                                Log.w(TAG, "Rewarded ad failed to load: code=${error.code}, message=${error.message}")
                                if (rewardedRetryCount < MAX_LOAD_RETRIES && isUsableNetworkAvailable) {
                                    rewardedRetryCount++
                                    val backoffMs = RETRY_DELAY_MS * rewardedRetryCount
                                    rewardedRetryJob?.cancel()
                                    rewardedRetryJob = scope.launch {
                                        delay(backoffMs)
                                        loadRewardedAd()
                                    }
                                }
                            }
                        }
                    }
                )
            } catch (t: Throwable) {
                isLoadingRewarded = false
                Log.w(TAG, "Rewarded ad load error (${t::class.java.simpleName})")
                if (rewardedRetryCount < MAX_LOAD_RETRIES && isUsableNetworkAvailable) {
                    rewardedRetryCount++
                    val backoffMs = RETRY_DELAY_MS * rewardedRetryCount
                    rewardedRetryJob?.cancel()
                    rewardedRetryJob = scope.launch {
                        delay(backoffMs)
                        loadRewardedAd()
                    }
                }
            }
        }
    }

    /**
     * Shows a frequency-capped interstitial ad at natural screen transitions (never during auth,
     * onboarding, or safety actions). Always invokes [onCompleted] exactly once so navigation is never blocked.
     */
    fun showInterstitialIfEligible(activity: Activity?, onCompleted: () -> Unit) {
        val now = clockMs()
        if (!AdMobConfig.canPresentInActivity(activity) ||
            !AdMobConfig.canShowInterstitial(sessionStartMs, lastInterstitialShownMs, now)
        ) {
            onCompleted()
            return
        }

        evictExpiredAdsIfNeeded()

        val usePrimary = when {
            preferPrimaryInterstitial && primaryInterstitial != null -> true
            !preferPrimaryInterstitial && secondaryInterstitial != null -> false
            primaryInterstitial != null -> true
            secondaryInterstitial != null -> false
            else -> {
                ensureAdsLoaded(activity)
                onCompleted()
                return
            }
        }

        val selectedAd = if (usePrimary) primaryInterstitial else secondaryInterstitial
        val targetActivity = activity
        if (selectedAd == null || targetActivity == null) {
            ensureAdsLoaded(activity)
            onCompleted()
            return
        }

        if (usePrimary) {
            primaryInterstitial = null
            primaryLoadedAtMs = 0L
        } else {
            secondaryInterstitial = null
            secondaryLoadedAtMs = 0L
        }
        updateInterstitialReadyFlag()
        preferPrimaryInterstitial = !usePrimary
        lastInterstitialShownMs = now

        var callbackDelivered = false
        val deliverOnce = {
            if (!callbackDelivered) {
                callbackDelivered = true
                onCompleted()
            }
        }

        selectedAd.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                if (usePrimary) loadPrimaryInterstitial() else loadSecondaryInterstitial()
                deliverOnce()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                if (usePrimary) loadPrimaryInterstitial() else loadSecondaryInterstitial()
                deliverOnce()
            }
        }

        scope.launch {
            if (!AdMobConfig.canPresentInActivity(targetActivity)) {
                if (usePrimary) loadPrimaryInterstitial() else loadSecondaryInterstitial()
                deliverOnce()
                return@launch
            }
            try {
                selectedAd.show(targetActivity)
            } catch (t: Throwable) {
                Log.w(TAG, "Interstitial show error (${t::class.java.simpleName})")
                if (usePrimary) loadPrimaryInterstitial() else loadSecondaryInterstitial()
                deliverOnce()
            }
        }
    }

    /**
     * Shows the user-initiated Rewarded Ad ("Support SOGO CHAT") and grants the configured reward.
     */
    fun showRewardedAd(activity: Activity?, onRewardEarned: (Int) -> Unit = {}) {
        evictExpiredAdsIfNeeded()
        val ad = rewardedAd
        if (ad == null && !isUsableNetworkAvailable) {
            _adStatusMessage.value =
                "No internet connection (${networkMonitor.networkState.value.deviceStatusLabel}). " +
                    "Connect to Wi-Fi or mobile data and try again."
            return
        }
        if (!AdMobConfig.canPresentInActivity(activity) || ad == null) {
            rewardedRetryCount = 0
            if (!_canRequestAds.value || !_isSdkInitialized.value) {
                ensureAdsLoaded(activity)
            } else {
                loadRewardedAd()
            }
            _adStatusMessage.value = "Ad is still preparing. Please try again in a few seconds."
            return
        }
        val targetActivity = activity ?: return

        rewardedAd = null
        rewardedLoadedAtMs = 0L
        _isRewardedReady.value = false

        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                loadRewardedAd()
            }

            override fun onAdFailedToShowFullScreenContent(adError: AdError) {
                _adStatusMessage.value = "Could not display rewarded ad right now."
                loadRewardedAd()
            }
        }

        scope.launch {
            if (!AdMobConfig.canPresentInActivity(targetActivity)) {
                _adStatusMessage.value = "Could not display rewarded ad right now."
                loadRewardedAd()
                return@launch
            }
            try {
                ad.show(targetActivity) { rewardItem ->
                    val earned = rewardItem.amount.coerceAtLeast(1)
                    val updated = _rewardCredits.value + earned
                    _rewardCredits.value = updated
                    prefs.edit().putInt(KEY_REWARD_CREDITS, updated).apply()
                    _adStatusMessage.value = "Thank you for supporting SOGO CHAT! +$earned ⭐ earned (use it to Boost Profile!)."
                    onRewardEarned(earned)
                }
            } catch (t: Throwable) {
                Log.w(TAG, "Rewarded ad show error (${t::class.java.simpleName})")
                _adStatusMessage.value = "Could not display rewarded ad right now."
                loadRewardedAd()
            }
        }
    }

    companion object {
        private const val TAG = "AdMobManager"
        private const val PREFS_NAME = "sogo_admob_prefs"
        private const val KEY_REWARD_CREDITS = "reward_credits"
        private const val MAX_LOAD_RETRIES = 4
        private const val RETRY_DELAY_MS = 10_000L
        private const val CONSENT_TIMEOUT_FALLBACK_MS = 4_000L
        private const val CONSENT_IN_FLIGHT_DEBOUNCE_MS = 8_000L
        private const val SDK_INIT_WATCHDOG_MS = 3_500L
    }
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
