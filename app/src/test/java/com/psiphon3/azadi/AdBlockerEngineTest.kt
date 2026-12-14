package com.psiphon3.azadi

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AdBlockerEngineTest {

    @Test
    fun blocksGlobalAndIranianAdsAndSubdomains() {
        val matcher = AdBlockMatcher(enabled = true, blockTrackers = true)
        assertTrue(matcher.shouldBlock("doubleclick.net"))
        assertTrue(matcher.shouldBlock("stats.g.doubleclick.net"))
        assertTrue(matcher.shouldBlock("yektanet.com"))
        assertTrue(matcher.shouldBlock("ua.yektanet.com"))
        assertTrue(matcher.shouldBlock("api.tapsell.ir"))
        assertTrue(matcher.shouldBlock("adivery.com"))
        assertTrue(matcher.shouldBlock("adservice.google.com"))
        assertFalse(matcher.shouldBlock("example.com"))
    }

    @Test
    fun disabledMatcherAllowsEverything() {
        val matcher = AdBlockMatcher(enabled = false, blockTrackers = true)
        assertFalse(matcher.shouldBlock("doubleclick.net"))
        assertFalse(matcher.shouldBlock("yektanet.com"))
    }

    @Test
    fun protectedDomainsUseExactMatch() {
        val matcher = AdBlockMatcher(enabled = true, blockTrackers = true)
        assertFalse(matcher.shouldBlock("google.com"))
        assertFalse(matcher.shouldBlock("www.google.com"))
        assertFalse(matcher.shouldBlock("psiphon3.com"))
        assertFalse(matcher.shouldBlock("whatsapp.com"))
        // Subdomain ad host on google.com is still blocked
        assertTrue(matcher.shouldBlock("adservice.google.com"))
    }

    @Test
    fun trackerToggleAndUserListsWork() {
        val noTrackers = AdBlockMatcher(
            enabled = true,
            blockTrackers = false,
            allowlistBlob = "yektanet.com",
            customBlocklistBlob = "custom-ads.example.org"
        )
        assertFalse(noTrackers.shouldBlock("google-analytics.com"))
        assertFalse(noTrackers.shouldBlock("cdn.yektanet.com")) // allowlisted
        assertTrue(noTrackers.shouldBlock("sub.custom-ads.example.org")) // custom blocked

        val withTrackers = AdBlockMatcher(enabled = true, blockTrackers = true)
        assertTrue(withTrackers.shouldBlock("www.google-analytics.com"))
    }

    @Test
    fun parsesOisdAdGuardAndHostsFormats() {
        val text = """
            # comment
            ! adguard comment
            *.ads-oisd.example.net
            ||tracker-adguard.example.com^
            @@||exception.example.com^
            0.0.0.0 hosts-ad.example.org
            127.0.0.1 localhost
            google.com
        """.trimIndent()
        val hashes = AdBlockMatcher.parseBlocklistText(text)
        val matcher = AdBlockMatcher(enabled = true, blockTrackers = true, downloadedHashes = hashes)

        assertTrue(matcher.shouldBlock("ads-oisd.example.net"))
        assertTrue(matcher.shouldBlock("cdn.ads-oisd.example.net"))
        assertTrue(matcher.shouldBlock("tracker-adguard.example.com"))
        assertTrue(matcher.shouldBlock("hosts-ad.example.org"))
        assertFalse(matcher.shouldBlock("exception.example.com"))
        assertFalse(matcher.shouldBlock("google.com"))
    }
}
