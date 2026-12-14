package com.psiphon3.azadi

import android.content.Context
import net.grandcentrix.tray.AppPreferences
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Arrays
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

/**
 * Pure, lock-free domain matcher backed by sorted 64-bit FNV-1a hash tables.
 * Uses 8 bytes per domain (~515 KB RAM for 64k OISD domains) with O(log N) lookup.
 */
class AdBlockMatcher(
    val enabled: Boolean,
    val blockTrackers: Boolean,
    val downloadedHashes: LongArray = LongArray(0),
    allowlistBlob: String = "",
    customBlocklistBlob: String = ""
) {
    private val allowlistHashes: LongArray = buildSortedHashes(parseUserDomainList(allowlistBlob))
    private val customBlockHashes: LongArray = buildSortedHashes(parseUserDomainList(customBlocklistBlob))

    val activeRuleCount: Int
        get() {
            var count = BundledAdBlockDomains.adDomains.size + downloadedHashes.size + customBlockHashes.size
            if (blockTrackers) count += BundledAdBlockDomains.trackerDomains.size
            return count
        }

    fun shouldBlock(rawDomain: String): Boolean {
        if (!enabled) return false
        val domain = normalizeDomain(rawDomain)
        if (domain.isEmpty()) return false

        // 1. Essential infrastructure (exact match so e.g. google.com is safe while adservice.google.com blocks)
        if (BundledAdBlockDomains.protectedDomains.contains(domain)) {
            return false
        }

        // 2. User allowlist always wins (exact or subdomain)
        if (allowlistHashes.isNotEmpty() && matchesAnySuffix(domain, allowlistHashes)) {
            return false
        }

        // 3. User custom blocklist
        if (customBlockHashes.isNotEmpty() && matchesAnySuffix(domain, customBlockHashes)) {
            return true
        }

        // 4. Built-in ad domains
        if (matchesAnySuffix(domain, BUNDLED_AD_HASHES)) {
            return true
        }

        // 5. Built-in tracker domains
        if (blockTrackers && matchesAnySuffix(domain, BUNDLED_TRACKER_HASHES)) {
            return true
        }

        // 6. Downloaded OISD/AdGuard hash table
        if (downloadedHashes.isNotEmpty() && matchesAnySuffix(domain, downloadedHashes)) {
            return true
        }

        return false
    }

    companion object {
        private const val FNV_OFFSET_BASIS: Long = -3750763034362895579L // 0xcbf29ce484222325
        private const val FNV_PRIME: Long = 1099511628211L              // 0x100000001b3

        val BUNDLED_AD_HASHES: LongArray by lazy { buildSortedHashes(BundledAdBlockDomains.adDomains) }
        val BUNDLED_TRACKER_HASHES: LongArray by lazy { buildSortedHashes(BundledAdBlockDomains.trackerDomains) }

        fun fnv1a64(domain: String): Long {
            var h = FNV_OFFSET_BASIS
            for (i in 0 until domain.length) {
                h = h xor (domain[i].code.toLong() and 0xFFL)
                h *= FNV_PRIME
            }
            return h
        }

        fun normalizeDomain(raw: String): String {
            var s = raw.trim().lowercase(Locale.US)
            if (s.startsWith("https://")) s = s.substring(8)
            else if (s.startsWith("http://")) s = s.substring(7)
            val slash = s.indexOf('/')
            if (slash >= 0) s = s.substring(0, slash)
            val colon = s.indexOf(':')
            if (colon >= 0) s = s.substring(0, colon)
            if (s.startsWith("*.")) s = s.substring(2)
            while (s.startsWith(".")) s = s.substring(1)
            while (s.endsWith(".")) s = s.substring(0, s.length - 1)
            return s
        }

        fun parseUserDomainList(blob: String): List<String> {
            if (blob.isBlank()) return emptyList()
            val out = ArrayList<String>()
            for (line in blob.split('\n', '\r', ',', ' ', '\t')) {
                val trimmed = line.trim()
                if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("!")) continue
                val norm = normalizeDomain(trimmed)
                if (isValidDomain(norm)) out.add(norm)
            }
            return out
        }

        /**
         * Parses OISD (`domainswild2`), AdGuard DNS filter (`||domain^`), hosts (`0.0.0.0 domain`),
         * or plain-domain lists into a sorted deduplicated [LongArray] of FNV-1a 64-bit hashes.
         */
        fun parseBlocklistText(text: String): LongArray {
            val raw = LongArray(maxOf(1024, text.length / 22))
            var count = 0
            var buf = raw

            text.lineSequence().forEach { line ->
                val domain = extractDomainFromRuleLine(line) ?: return@forEach
                if (BundledAdBlockDomains.protectedDomains.contains(domain)) return@forEach
                if (count == buf.size) {
                    buf = buf.copyOf(buf.size * 2)
                }
                buf[count++] = fnv1a64(domain)
            }

            if (count == 0) return LongArray(0)
            val trimmed = buf.copyOf(count)
            Arrays.sort(trimmed)
            return deduplicateSorted(trimmed)
        }

        private fun extractDomainFromRuleLine(rawLine: String): String? {
            var line = rawLine.trim()
            if (line.isEmpty()) return null
            val first = line[0]
            if (first == '#' || first == '!' || first == '[' || first == '@' || first == '/') return null

            // Strip inline comments
            val hashIdx = line.indexOf('#')
            if (hashIdx >= 0) line = line.substring(0, hashIdx).trim()
            if (line.isEmpty()) return null

            // AdGuard / ABP syntax: ||domain.com^
            if (line.startsWith("||")) {
                line = line.substring(2)
                val caret = line.indexOf('^')
                if (caret >= 0) {
                    // Ignore complex rules with paths or modifiers after ^
                    val tail = line.substring(caret + 1)
                    if (tail.isNotEmpty() && !tail.startsWith("$")) return null
                    line = line.substring(0, caret)
                } else {
                    return null
                }
                if (line.contains('/') || line.contains('*') || line.contains('$')) return null
            } else if (line.startsWith("*.")) {
                // OISD domainswild2
                line = line.substring(2)
            } else if (line.startsWith("0.0.0.0 ") || line.startsWith("0.0.0.0\t") ||
                line.startsWith("127.0.0.1 ") || line.startsWith("127.0.0.1\t")
            ) {
                // Hosts file line
                val parts = line.split(' ', '\t').filter { it.isNotEmpty() }
                if (parts.size < 2) return null
                line = parts[1]
            }

            val norm = normalizeDomain(line)
            if (!isValidDomain(norm)) return null
            return norm
        }

        private fun isValidDomain(domain: String): Boolean {
            if (domain.length < 4 || domain.length > 253) return false
            if (!domain.contains('.')) return false
            if (domain == "localhost" || domain == "localhost.localdomain") return false
            for (i in 0 until domain.length) {
                val c = domain[i]
                val ok = (c in 'a'..'z') || (c in '0'..'9') || c == '.' || c == '-' || c == '_'
                if (!ok) return false
            }
            return true
        }

        fun buildSortedHashes(domains: Collection<String>): LongArray {
            if (domains.isEmpty()) return LongArray(0)
            val arr = LongArray(domains.size)
            var idx = 0
            for (d in domains) {
                val norm = normalizeDomain(d)
                if (norm.isNotEmpty()) {
                    arr[idx++] = fnv1a64(norm)
                }
            }
            if (idx == 0) return LongArray(0)
            val sliced = if (idx == arr.size) arr else arr.copyOf(idx)
            Arrays.sort(sliced)
            return deduplicateSorted(sliced)
        }

        private fun deduplicateSorted(sorted: LongArray): LongArray {
            if (sorted.size <= 1) return sorted
            var write = 1
            for (read in 1 until sorted.size) {
                if (sorted[read] != sorted[read - 1]) {
                    sorted[write++] = sorted[read]
                }
            }
            return if (write == sorted.size) sorted else sorted.copyOf(write)
        }

        private fun matchesAnySuffix(domain: String, sortedHashes: LongArray): Boolean {
            var start = 0
            while (start < domain.length) {
                val sub = if (start == 0) domain else domain.substring(start)
                if (Arrays.binarySearch(sortedHashes, fnv1a64(sub)) >= 0) {
                    return true
                }
                val dot = domain.indexOf('.', start)
                if (dot < 0) break
                start = dot + 1
            }
            return false
        }
    }
}

/**
 * Runtime Ad Blocker singleton shared cleanly across UI and VPN service processes
 * via `AppPreferences` (`:tray`) and atomic packed binary hash cache in `filesDir`.
 */
object AdBlockerEngine {
    const val HASH_CACHE_FILENAME = "adblock-hashes.bin"
    const val PREF_BLOCKED_SESSION = "ad_blocker_blocked_session"
    const val PREF_BLOCKED_TOTAL = "ad_blocker_blocked_total"
    const val PREF_LIST_COUNT = "ad_blocker_list_count"
    const val PREF_LIST_UPDATED_AT = "ad_blocker_list_updated_at"
    const val PREF_LIST_SOURCE = "ad_blocker_list_source"
    const val PREF_REVISION = "ad_blocker_revision"

    private const val REFRESH_INTERVAL_MS = 2_000L
    private const val COUNTER_FLUSH_INTERVAL_MS = 2_000L

    @Volatile
    private var matcher: AdBlockMatcher = AdBlockMatcher(enabled = false, blockTrackers = true)

    @Volatile
    private var cachedDownloadedHashes: LongArray = LongArray(0)

    @Volatile
    private var cachedFileMtime: Long = -1L

    @Volatile
    private var cachedFileLength: Long = -1L

    @Volatile
    private var lastSettingsKey: String = ""

    private val lastRefreshMs = AtomicLong(0L)
    private val lastFlushMs = AtomicLong(0L)
    private val sessionBlocked = AtomicLong(0L)
    private val pendingDelta = AtomicLong(0L)
    private val lastLogMs = AtomicLong(0L)

    fun cacheFile(context: Context): File = File(context.applicationContext.filesDir, HASH_CACHE_FILENAME)

    fun saveHashTable(context: Context, hashes: LongArray) {
        val file = cacheFile(context)
        val tmp = File(file.parentFile, "$HASH_CACHE_FILENAME.tmp")
        val bytes = ByteArray(hashes.size * 8)
        val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        for (h in hashes) bb.putLong(h)
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(file)) {
            file.writeBytes(bytes)
            tmp.delete()
        }
        synchronized(this) {
            cachedDownloadedHashes = hashes
            cachedFileMtime = file.lastModified()
            cachedFileLength = file.length()
        }
    }

    fun loadHashTableFromDisk(context: Context): LongArray {
        val file = cacheFile(context)
        if (!file.exists()) return LongArray(0)
        val mtime = file.lastModified()
        val len = file.length()
        if (mtime == cachedFileMtime && len == cachedFileLength) {
            return cachedDownloadedHashes
        }
        if (len <= 0L || len % 8L != 0L) return LongArray(0)
        return try {
            val bytes = file.readBytes()
            val count = bytes.size / 8
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            val out = LongArray(count)
            for (i in 0 until count) out[i] = bb.long
            synchronized(this) {
                cachedDownloadedHashes = out
                cachedFileMtime = mtime
                cachedFileLength = len
            }
            out
        } catch (_: Exception) {
            LongArray(0)
        }
    }

    fun reload(context: Context) {
        val appCtx = context.applicationContext
        val settings = AzadiSettingsStore(appCtx).load()
        val hashes = loadHashTableFromDisk(appCtx)
        val sig = "${settings.adBlockerEnabled}|${settings.adBlockerBlockTrackers}|" +
            "${settings.adBlockerAllowlist}|${settings.adBlockerCustomBlocklist}|${hashes.size}|$cachedFileMtime"
        synchronized(this) {
            if (sig != lastSettingsKey) {
                matcher = AdBlockMatcher(
                    enabled = settings.adBlockerEnabled,
                    blockTrackers = settings.adBlockerBlockTrackers,
                    downloadedHashes = hashes,
                    allowlistBlob = settings.adBlockerAllowlist,
                    customBlocklistBlob = settings.adBlockerCustomBlocklist
                )
                lastSettingsKey = sig
            }
        }
        lastRefreshMs.set(System.currentTimeMillis())
    }

    fun maybeRefresh(context: Context) {
        val now = System.currentTimeMillis()
        val prev = lastRefreshMs.get()
        if (now - prev >= REFRESH_INTERVAL_MS && lastRefreshMs.compareAndSet(prev, now)) {
            try {
                reload(context)
            } catch (_: Exception) {
            }
        }
    }

    fun shouldBlock(context: Context, domain: String): Boolean {
        maybeRefresh(context)
        val blocked = matcher.shouldBlock(domain)
        if (blocked) {
            recordBlocked(context, domain)
        }
        return blocked
    }

    private fun recordBlocked(context: Context, domain: String) {
        val session = sessionBlocked.incrementAndGet()
        pendingDelta.incrementAndGet()

        val now = System.currentTimeMillis()
        val prevLog = lastLogMs.get()
        if (now - prevLog >= 5_000L && lastLogMs.compareAndSet(prevLog, now)) {
            AzadiEventLogger.logSync("ADBLOCK_BLOCKED", "domain=$domain session=$session")
        }

        val prevFlush = lastFlushMs.get()
        if (now - prevFlush >= COUNTER_FLUSH_INTERVAL_MS && lastFlushMs.compareAndSet(prevFlush, now)) {
            flushCounters(context)
        }
    }

    fun flushCounters(context: Context) {
        val delta = pendingDelta.getAndSet(0L)
        if (delta <= 0L) return
        try {
            val prefs = AppPreferences(context.applicationContext)
            val total = prefs.getLong(PREF_BLOCKED_TOTAL, 0L) + delta
            prefs.put(PREF_BLOCKED_SESSION, sessionBlocked.get())
            prefs.put(PREF_BLOCKED_TOTAL, total)
        } catch (_: Exception) {
        }
    }

    fun resetSessionCounter(context: Context) {
        sessionBlocked.set(0L)
        pendingDelta.set(0L)
        try {
            AppPreferences(context.applicationContext).put(PREF_BLOCKED_SESSION, 0L)
        } catch (_: Exception) {
        }
    }

    fun resetAllCounters(context: Context) {
        sessionBlocked.set(0L)
        pendingDelta.set(0L)
        try {
            val prefs = AppPreferences(context.applicationContext)
            prefs.put(PREF_BLOCKED_SESSION, 0L)
            prefs.put(PREF_BLOCKED_TOTAL, 0L)
        } catch (_: Exception) {
        }
    }

    fun sessionBlockedCount(context: Context): Long =
        try {
            AppPreferences(context.applicationContext).getLong(PREF_BLOCKED_SESSION, 0L)
        } catch (_: Exception) {
            0L
        }

    fun totalBlockedCount(context: Context): Long =
        try {
            AppPreferences(context.applicationContext).getLong(PREF_BLOCKED_TOTAL, 0L)
        } catch (_: Exception) {
            0L
        }

    fun bumpRevision(context: Context) {
        try {
            val prefs = AppPreferences(context.applicationContext)
            prefs.put(PREF_REVISION, prefs.getLong(PREF_REVISION, 0L) + 1L)
        } catch (_: Exception) {
        }
    }
}
