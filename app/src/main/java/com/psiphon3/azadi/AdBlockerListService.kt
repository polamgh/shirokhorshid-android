package com.psiphon3.azadi

import android.content.Context
import net.grandcentrix.tray.AppPreferences
import java.net.HttpURLConnection
import java.net.URL

/**
 * Downloads and updates the DNS ad-block list (OISD Small primary + AdGuard DNS filter fallbacks),
 * stores compact 64-bit sorted hashes in `filesDir`, and triggers live reload in [AdBlockerEngine].
 */
object AdBlockerListService {
    private const val TTL_MS = 24L * 60L * 60L * 1000L

    private val remoteSources = listOf(
        "OISD Small" to "https://small.oisd.nl/domainswild2",
        "AdGuard DNS" to "https://cdn.jsdelivr.net/gh/AdguardTeam/FiltersRegistry@master/filters/filter_15_DnsFilter/filter.txt",
        "AdGuard Mirror" to "https://adguardteam.github.io/AdGuardSDNSFilter/Filters/filter.txt"
    )

    data class RefreshResult(
        val downloadedCount: Int,
        val totalRuleCount: Int,
        val sourceName: String,
        val fromCache: Boolean,
        val success: Boolean
    )

    fun downloadedCount(context: Context): Int =
        try {
            AppPreferences(context.applicationContext).getInt(AdBlockerEngine.PREF_LIST_COUNT, 0)
        } catch (_: Exception) {
            0
        }

    fun effectiveRuleCount(context: Context, includeTrackers: Boolean = true): Int {
        val base = BundledAdBlockDomains.adDomains.size +
            (if (includeTrackers) BundledAdBlockDomains.trackerDomains.size else 0)
        return base + downloadedCount(context)
    }

    fun lastUpdatedAt(context: Context): Long =
        try {
            AppPreferences(context.applicationContext).getLong(AdBlockerEngine.PREF_LIST_UPDATED_AT, 0L)
        } catch (_: Exception) {
            0L
        }

    fun sourceName(context: Context): String =
        try {
            AppPreferences(context.applicationContext).getString(AdBlockerEngine.PREF_LIST_SOURCE, "").orEmpty()
        } catch (_: Exception) {
            ""
        }

    fun refresh(context: Context, force: Boolean): RefreshResult {
        val appCtx = context.applicationContext
        val prefs = AppPreferences(appCtx)
        val last = prefs.getLong(AdBlockerEngine.PREF_LIST_UPDATED_AT, 0L)
        val cachedCount = prefs.getInt(AdBlockerEngine.PREF_LIST_COUNT, 0)

        if (!force && last > 0L && cachedCount > 0 &&
            AdBlockerEngine.cacheFile(appCtx).exists() &&
            System.currentTimeMillis() - last < TTL_MS
        ) {
            return RefreshResult(
                downloadedCount = cachedCount,
                totalRuleCount = effectiveRuleCount(appCtx),
                sourceName = sourceName(appCtx),
                fromCache = true,
                success = true
            )
        }

        AzadiEventLogger.logSync("ADBLOCK_LIST_FETCH_STARTED", "force=$force")
        for ((name, url) in remoteSources) {
            try {
                val body = httpGet(url)
                if (body.length < 1000) continue
                val hashes = AdBlockMatcher.parseBlocklistText(body)
                if (hashes.size >= 1000) {
                    AdBlockerEngine.saveHashTable(appCtx, hashes)
                    prefs.put(AdBlockerEngine.PREF_LIST_COUNT, hashes.size)
                    prefs.put(AdBlockerEngine.PREF_LIST_UPDATED_AT, System.currentTimeMillis())
                    prefs.put(AdBlockerEngine.PREF_LIST_SOURCE, name)
                    AdBlockerEngine.bumpRevision(appCtx)
                    AdBlockerEngine.reload(appCtx)
                    AzadiEventLogger.logSync("ADBLOCK_LIST_FETCH_OK", "source=$name count=${hashes.size}")
                    return RefreshResult(
                        downloadedCount = hashes.size,
                        totalRuleCount = hashes.size + BundledAdBlockDomains.totalBuiltInCount,
                        sourceName = name,
                        fromCache = false,
                        success = true
                    )
                }
            } catch (e: Exception) {
                AzadiEventLogger.logSync("ADBLOCK_LIST_FETCH_FAILED", "source=$name error=${e.message}")
            }
        }

        return RefreshResult(
            downloadedCount = cachedCount,
            totalRuleCount = effectiveRuleCount(appCtx),
            sourceName = sourceName(appCtx),
            fromCache = true,
            success = false
        )
    }

    private fun httpGet(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 25_000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "AzadiTunnel/1.0")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) return ""
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
