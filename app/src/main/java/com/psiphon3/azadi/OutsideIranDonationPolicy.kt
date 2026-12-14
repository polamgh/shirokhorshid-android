package com.psiphon3.azadi

import java.util.Locale

/**
 * Pure decision policy for showing the optional outside-Iran donation prompt before connecting.
 */
object OutsideIranDonationPolicy {
    /**
     * Returns true only when we have a confirmed non-Iranian 2-letter ISO country code
     * AND the user is not already an active supporter.
     * Unknown/empty country codes NEVER prompt so users inside Iran whose geo lookup timed out
     * are never interrupted.
     */
    fun shouldPrompt(
        originCountryCode: String?,
        purchaseState: SupportStoreManager.PurchaseState
    ): Boolean {
        if (purchaseState == SupportStoreManager.PurchaseState.PURCHASED ||
            purchaseState == SupportStoreManager.PurchaseState.SUBSCRIBED
        ) {
            return false
        }
        val code = originCountryCode?.trim()?.uppercase(Locale.US).orEmpty()
        if (code.length != 2 || !code.all { it in 'A'..'Z' }) {
            return false
        }
        return code != "IR"
    }
}
