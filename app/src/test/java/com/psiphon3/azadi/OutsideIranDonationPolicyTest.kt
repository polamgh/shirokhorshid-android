package com.psiphon3.azadi

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OutsideIranDonationPolicyTest {

    @Test
    fun promptsOnlyForConfirmedNonIranNonSupporters() {
        assertTrue(OutsideIranDonationPolicy.shouldPrompt("US", SupportStoreManager.PurchaseState.NOT_PURCHASED))
        assertTrue(OutsideIranDonationPolicy.shouldPrompt("de", SupportStoreManager.PurchaseState.NOT_PURCHASED))
        assertTrue(OutsideIranDonationPolicy.shouldPrompt("CA", SupportStoreManager.PurchaseState.EXPIRED))
        assertTrue(OutsideIranDonationPolicy.shouldPrompt("GB", SupportStoreManager.PurchaseState.UNKNOWN))
    }

    @Test
    fun neverPromptsInsideIranOrWhenUnknown() {
        assertFalse(OutsideIranDonationPolicy.shouldPrompt("IR", SupportStoreManager.PurchaseState.NOT_PURCHASED))
        assertFalse(OutsideIranDonationPolicy.shouldPrompt("ir", SupportStoreManager.PurchaseState.NOT_PURCHASED))
        assertFalse(OutsideIranDonationPolicy.shouldPrompt(null, SupportStoreManager.PurchaseState.NOT_PURCHASED))
        assertFalse(OutsideIranDonationPolicy.shouldPrompt("", SupportStoreManager.PurchaseState.NOT_PURCHASED))
        assertFalse(OutsideIranDonationPolicy.shouldPrompt("ZZZ", SupportStoreManager.PurchaseState.NOT_PURCHASED))
    }

    @Test
    fun neverPromptsActiveSupporters() {
        assertFalse(OutsideIranDonationPolicy.shouldPrompt("US", SupportStoreManager.PurchaseState.PURCHASED))
        assertFalse(OutsideIranDonationPolicy.shouldPrompt("US", SupportStoreManager.PurchaseState.SUBSCRIBED))
    }
}
