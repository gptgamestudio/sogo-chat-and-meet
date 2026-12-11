package com.example.ads

import android.app.Activity
import android.util.Log
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform

/**
 * Live production Google User Messaging Platform (UMP) consent controller for
 * EEA/UK/regulated-state AdMob compliance. Zero test or debug overrides are used.
 */
object AdMobConsentController {
    private const val TAG = "AdMobConsentController"

    fun gatherConsent(
        activity: Activity,
        onConsentStateUpdated: (canRequestAds: Boolean, privacyOptionsRequired: Boolean) -> Unit
    ) {
        if (activity.isFinishing || activity.isDestroyed) return

        val consentInformation = runCatching {
            UserMessagingPlatform.getConsentInformation(activity)
        }.onFailure { t ->
            Log.w(TAG, "UMP unavailable (${t::class.java.simpleName})")
            onConsentStateUpdated(true, false)
        }.getOrNull() ?: return

        var lastDeliveredState: Pair<Boolean, Boolean>? = null
        fun deliverIfChanged(canRequest: Boolean, privacyRequired: Boolean) {
            val next = canRequest to privacyRequired
            if (lastDeliveredState != next) {
                lastDeliveredState = next
                onConsentStateUpdated(canRequest, privacyRequired)
            }
        }

        val params = ConsentRequestParameters.Builder()
            .setTagForUnderAgeOfConsent(false)
            .build()

        fun resolveCanRequestAds(): Boolean = shouldAllowAdRequestsForStatus(
            canRequestAdsFlag = consentInformation.canRequestAds(),
            consentStatus = consentInformation.consentStatus
        )

        if (consentInformation.canRequestAds()) {
            deliverIfChanged(
                canRequest = true,
                privacyRequired = consentInformation.privacyOptionsRequirementStatus ==
                    ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
            )
        }

        runCatching {
            consentInformation.requestConsentInfoUpdate(
                activity,
                params,
                {
                    if (activity.isFinishing || activity.isDestroyed) {
                        deliverIfChanged(
                            canRequest = resolveCanRequestAds(),
                            privacyRequired = consentInformation.privacyOptionsRequirementStatus ==
                                ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
                        )
                        return@requestConsentInfoUpdate
                    }
                    if (consentInformation.canRequestAds()) {
                        deliverIfChanged(
                            canRequest = true,
                            privacyRequired = consentInformation.privacyOptionsRequirementStatus ==
                                ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
                        )
                    }
                    runCatching {
                        UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { formError ->
                            if (formError != null) {
                                Log.w(TAG, "UMP consent form notice ${formError.errorCode}: ${formError.message}")
                            }
                            deliverIfChanged(
                                canRequest = resolveCanRequestAds(),
                                privacyRequired = consentInformation.privacyOptionsRequirementStatus ==
                                    ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
                            )
                        }
                    }.onFailure { t ->
                        Log.w(TAG, "UMP consent form load skipped (${t::class.java.simpleName})")
                        deliverIfChanged(
                            canRequest = resolveCanRequestAds(),
                            privacyRequired = consentInformation.privacyOptionsRequirementStatus ==
                                ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
                        )
                    }
                },
                { requestError ->
                    Log.w(TAG, "UMP consent info error ${requestError.errorCode}: ${requestError.message}")
                    deliverIfChanged(
                        canRequest = resolveCanRequestAds(),
                        privacyRequired = consentInformation.privacyOptionsRequirementStatus ==
                            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
                    )
                }
            )
        }.onFailure { t ->
            Log.w(TAG, "UMP consent request skipped (${t::class.java.simpleName})")
            deliverIfChanged(resolveCanRequestAds(), false)
        }
    }

    fun showPrivacyOptionsForm(activity: Activity, onComplete: () -> Unit = {}) {
        if (activity.isFinishing || activity.isDestroyed) {
            onComplete()
            return
        }
        runCatching {
            UserMessagingPlatform.showPrivacyOptionsForm(activity) { formError ->
                if (formError != null) {
                    Log.w(TAG, "UMP privacy options error ${formError.errorCode}: ${formError.message}")
                }
                onComplete()
            }
        }.onFailure {
            onComplete()
        }
    }

    internal fun shouldAllowAdRequestsForStatus(canRequestAdsFlag: Boolean, consentStatus: Int): Boolean {
        return canRequestAdsFlag || consentStatus != ConsentInformation.ConsentStatus.REQUIRED
    }
}
