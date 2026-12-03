package com.example.ads

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import com.example.BuildConfig
import com.example.R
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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

    fun clampBannerOffsetY(rawOffsetY: Float, maxDragUpPx: Float): Float {
        val upperLimit = if (maxDragUpPx > 0f) 0f else maxDragUpPx
        return rawOffsetY.coerceIn(upperLimit, 0f)
    }
}

class AdMobManager(
    context: Context,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val unitIds: AdUnitIds = AdMobConfig.resolveUnitIds(appContext)
    val bannerUnitId: String get() = unitIds.bannerId

    private val sessionStartMs: Long = clockMs()
    private var lastInterstitialShownMs: Long = 0L
    private var preferPrimaryInterstitial: Boolean = true
    @Volatile
    private var isInitializeRequested: Boolean = false

    private var primaryInterstitial: InterstitialAd? = null
    private var secondaryInterstitial: InterstitialAd? = null
    private var rewardedAd: RewardedAd? = null

    private var isLoadingPrimaryInterstitial = false
    private var isLoadingSecondaryInterstitial = false
    private var isLoadingRewarded = false
    private var primaryRetryCount = 0
    private var secondaryRetryCount = 0
    private var rewardedRetryCount = 0

    private val _isSdkInitialized = MutableStateFlow(false)
    val isSdkInitialized: StateFlow<Boolean> = _isSdkInitialized.asStateFlow()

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

    fun initialize() {
        if (isInitializeRequested) return
        isInitializeRequested = true
        ioScope.launch {
            try {
                // Strictly live production adult-only Mobile Ads configuration
                val requestConfig = RequestConfiguration.Builder()
                    .setTagForChildDirectedTreatment(RequestConfiguration.TAG_FOR_CHILD_DIRECTED_TREATMENT_FALSE)
                    .setTagForUnderAgeOfConsent(RequestConfiguration.TAG_FOR_UNDER_AGE_OF_CONSENT_FALSE)
                    .build()
                MobileAds.setRequestConfiguration(requestConfig)
                MobileAds.initialize(appContext) {
                    _isSdkInitialized.value = true
                    scope.launch {
                        preloadAll()
                    }
                }
            } catch (t: Throwable) {
                Log.w(TAG, "MobileAds initialization skipped (${t::class.java.simpleName})")
            }
        }
    }

    fun gatherConsentAndInitialize(activity: Activity) {
        AdMobConsentController.gatherConsent(activity) { canRequestAds, privacyOptionsRequired ->
            _isPrivacyOptionsRequired.value = privacyOptionsRequired
            if (canRequestAds) {
                ensureAdsLoaded()
            }
        }
    }

    fun showPrivacyOptionsForm(activity: Activity) {
        AdMobConsentController.showPrivacyOptionsForm(activity) {
            ensureAdsLoaded()
        }
    }

    fun preloadAll() {
        scope.launch {
            loadPrimaryInterstitial()
            loadSecondaryInterstitial()
            loadRewardedAd()
        }
    }

    fun ensureAdsLoaded() {
        scope.launch {
            primaryRetryCount = 0
            secondaryRetryCount = 0
            rewardedRetryCount = 0
            if (!isInitializeRequested) {
                initialize()
            } else {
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

    private fun updateInterstitialReadyFlag() {
        _isInterstitialReady.value = primaryInterstitial != null || secondaryInterstitial != null
    }

    fun loadPrimaryInterstitial() {
        scope.launch {
            if (primaryInterstitial != null || isLoadingPrimaryInterstitial) return@launch
            isLoadingPrimaryInterstitial = true
            try {
                InterstitialAd.load(
                    appContext,
                    unitIds.interstitialPrimaryId,
                    AdRequest.Builder().build(),
                    object : InterstitialAdLoadCallback() {
                        override fun onAdLoaded(ad: InterstitialAd) {
                            isLoadingPrimaryInterstitial = false
                            primaryRetryCount = 0
                            primaryInterstitial = ad
                            updateInterstitialReadyFlag()
                        }

                        override fun onAdFailedToLoad(error: LoadAdError) {
                            isLoadingPrimaryInterstitial = false
                            primaryInterstitial = null
                            updateInterstitialReadyFlag()
                            Log.d(TAG, "Primary interstitial failed to load: code=${error.code}")
                            if (primaryRetryCount < MAX_LOAD_RETRIES) {
                                primaryRetryCount++
                                val backoffMs = RETRY_DELAY_MS * primaryRetryCount
                                scope.launch {
                                    delay(backoffMs)
                                    loadPrimaryInterstitial()
                                }
                            }
                        }
                    }
                )
            } catch (t: Throwable) {
                isLoadingPrimaryInterstitial = false
                Log.w(TAG, "Primary interstitial load error (${t::class.java.simpleName})")
            }
        }
    }

    fun loadSecondaryInterstitial() {
        scope.launch {
            if (secondaryInterstitial != null || isLoadingSecondaryInterstitial) return@launch
            isLoadingSecondaryInterstitial = true
            try {
                InterstitialAd.load(
                    appContext,
                    unitIds.interstitialSecondaryId,
                    AdRequest.Builder().build(),
                    object : InterstitialAdLoadCallback() {
                        override fun onAdLoaded(ad: InterstitialAd) {
                            isLoadingSecondaryInterstitial = false
                            secondaryRetryCount = 0
                            secondaryInterstitial = ad
                            updateInterstitialReadyFlag()
                        }

                        override fun onAdFailedToLoad(error: LoadAdError) {
                            isLoadingSecondaryInterstitial = false
                            secondaryInterstitial = null
                            updateInterstitialReadyFlag()
                            Log.d(TAG, "Secondary interstitial failed to load: code=${error.code}")
                            if (secondaryRetryCount < MAX_LOAD_RETRIES) {
                                secondaryRetryCount++
                                val backoffMs = RETRY_DELAY_MS * secondaryRetryCount
                                scope.launch {
                                    delay(backoffMs)
                                    loadSecondaryInterstitial()
                                }
                            }
                        }
                    }
                )
            } catch (t: Throwable) {
                isLoadingSecondaryInterstitial = false
                Log.w(TAG, "Secondary interstitial load error (${t::class.java.simpleName})")
            }
        }
    }

    fun loadRewardedAd() {
        scope.launch {
            if (rewardedAd != null || isLoadingRewarded) return@launch
            isLoadingRewarded = true
            try {
                RewardedAd.load(
                    appContext,
                    unitIds.rewardedId,
                    AdRequest.Builder().build(),
                    object : RewardedAdLoadCallback() {
                        override fun onAdLoaded(ad: RewardedAd) {
                            isLoadingRewarded = false
                            rewardedRetryCount = 0
                            rewardedAd = ad
                            _isRewardedReady.value = true
                        }

                        override fun onAdFailedToLoad(error: LoadAdError) {
                            isLoadingRewarded = false
                            rewardedAd = null
                            _isRewardedReady.value = false
                            Log.d(TAG, "Rewarded ad failed to load: code=${error.code}")
                            if (rewardedRetryCount < MAX_LOAD_RETRIES) {
                                rewardedRetryCount++
                                val backoffMs = RETRY_DELAY_MS * rewardedRetryCount
                                scope.launch {
                                    delay(backoffMs)
                                    loadRewardedAd()
                                }
                            }
                        }
                    }
                )
            } catch (t: Throwable) {
                isLoadingRewarded = false
                Log.w(TAG, "Rewarded ad load error (${t::class.java.simpleName})")
            }
        }
    }

    /**
     * Shows a frequency-capped interstitial ad at natural screen transitions (never during auth,
     * onboarding, or safety actions). Always invokes [onCompleted] exactly once so navigation is never blocked.
     */
    fun showInterstitialIfEligible(activity: Activity?, onCompleted: () -> Unit) {
        val now = clockMs()
        if (activity == null ||
            activity.isFinishing ||
            activity.isDestroyed ||
            !AdMobConfig.canShowInterstitial(sessionStartMs, lastInterstitialShownMs, now)
        ) {
            onCompleted()
            return
        }

        val usePrimary = when {
            preferPrimaryInterstitial && primaryInterstitial != null -> true
            !preferPrimaryInterstitial && secondaryInterstitial != null -> false
            primaryInterstitial != null -> true
            secondaryInterstitial != null -> false
            else -> {
                preloadAll()
                onCompleted()
                return
            }
        }

        val selectedAd = if (usePrimary) primaryInterstitial else secondaryInterstitial
        if (selectedAd == null) {
            preloadAll()
            onCompleted()
            return
        }

        if (usePrimary) {
            primaryInterstitial = null
        } else {
            secondaryInterstitial = null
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

        try {
            selectedAd.show(activity)
        } catch (t: Throwable) {
            Log.w(TAG, "Interstitial show error (${t::class.java.simpleName})")
            if (usePrimary) loadPrimaryInterstitial() else loadSecondaryInterstitial()
            deliverOnce()
        }
    }

    /**
     * Shows the user-initiated Rewarded Ad ("Support SOGO CHAT") and grants the configured reward.
     */
    fun showRewardedAd(activity: Activity?, onRewardEarned: (Int) -> Unit = {}) {
        val ad = rewardedAd
        if (activity == null || activity.isFinishing || activity.isDestroyed || ad == null) {
            rewardedRetryCount = 0
            loadRewardedAd()
            _adStatusMessage.value = "Ad is still preparing. Please try again in a few seconds."
            return
        }

        rewardedAd = null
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

        try {
            ad.show(activity) { rewardItem ->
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

    companion object {
        private const val TAG = "AdMobManager"
        private const val PREFS_NAME = "sogo_admob_prefs"
        private const val KEY_REWARD_CREDITS = "reward_credits"
        private const val MAX_LOAD_RETRIES = 3
        private const val RETRY_DELAY_MS = 15_000L
    }
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
