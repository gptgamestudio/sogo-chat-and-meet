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

        val params = ConsentRequestParameters.Builder()
            .setTagForUnderAgeOfConsent(false)
            .build()

        if (consentInformation.canRequestAds()) {
            onConsentStateUpdated(
                true,
                consentInformation.privacyOptionsRequirementStatus ==
                    ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
            )
        }

        runCatching {
            consentInformation.requestConsentInfoUpdate(
                activity,
                params,
                {
                    if (consentInformation.canRequestAds()) {
                        onConsentStateUpdated(
                            true,
                            consentInformation.privacyOptionsRequirementStatus ==
                                ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
                        )
                    }
                    if (!activity.isFinishing && !activity.isDestroyed) {
                        UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) { formError ->
                            if (formError != null) {
                                Log.w(TAG, "UMP consent form notice ${formError.errorCode}: ${formError.message}")
                            }
                            onConsentStateUpdated(
                                consentInformation.canRequestAds(),
                                consentInformation.privacyOptionsRequirementStatus ==
                                    ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
                            )
                        }
                    }
                },
                { requestError ->
                    Log.w(TAG, "UMP consent info error ${requestError.errorCode}: ${requestError.message}")
                    onConsentStateUpdated(
                        consentInformation.canRequestAds(),
                        consentInformation.privacyOptionsRequirementStatus ==
                            ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
                    )
                }
            )
        }.onFailure { t ->
            Log.w(TAG, "UMP consent request skipped (${t::class.java.simpleName})")
            onConsentStateUpdated(consentInformation.canRequestAds(), false)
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
}
