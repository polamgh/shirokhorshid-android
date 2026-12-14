package com.psiphon3.azadi

data class BypassRoute(
    val address: String,
    val mask: String,
    val prefix: Int
) {
    val cidr: String get() = "$address/$prefix"
}

object BypassRoutes {
    fun tokenize(blob: String): List<String> =
        blob.split('\n', '\r', ',', ' ', '\t')
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }

    fun parse(entry: String): BypassRoute? {
        val trimmed = entry.trim()
        if (trimmed.isEmpty()) return null
        val parts = trimmed.split('/', limit = 2)
        val ipPart = parts[0]
        val prefix = if (parts.size == 2) {
            parts[1].toIntOrNull()?.takeIf { it in 0..32 } ?: return null
        } else {
            32
        }
        val octets = ipv4Octets(ipPart) ?: return null
        val raw = (octets[0].toLong() shl 24) or
                (octets[1].toLong() shl 16) or
                (octets[2].toLong() shl 8) or
                octets[3].toLong()
        val maskValue = prefixToMask(prefix)
        val network = raw and maskValue
        return BypassRoute(
            address = dotted(network),
            mask = dotted(maskValue),
            prefix = prefix
        )
    }

    fun parseList(entries: List<String>): List<BypassRoute> {
        val seen = mutableSetOf<BypassRoute>()
        val result = mutableListOf<BypassRoute>()
        for (entry in entries) {
            val route = parse(entry) ?: continue
            if (seen.add(route)) result.add(route)
        }
        return result
    }

    @JvmStatic
    fun parseBlob(blob: String): List<BypassRoute> = parseList(tokenize(blob))

    /**
     * Exact, lossless IPv4 CIDR aggregation: merges overlapping and contiguous networks into the
     * minimal set of power-of-two CIDR blocks covering the exact same set of IPv4 addresses.
     */
    @JvmStatic
    fun aggregate(routes: List<BypassRoute>): List<BypassRoute> {
        if (routes.size <= 1) return routes

        val intervals = ArrayList<LongArray>(routes.size)
        for (r in routes) {
            val octets = ipv4Octets(r.address) ?: continue
            val raw = (octets[0].toLong() shl 24) or
                (octets[1].toLong() shl 16) or
                (octets[2].toLong() shl 8) or
                octets[3].toLong()
            val mask = prefixToMask(r.prefix)
            val start = raw and mask
            val size = if (r.prefix == 0) 0x1_0000_0000L else (1L shl (32 - r.prefix))
            val end = start + size - 1L
            intervals.add(longArrayOf(start, end))
        }
        if (intervals.isEmpty()) return emptyList()

        intervals.sortWith(compareBy<LongArray> { it[0] }.thenBy { it[1] })

        val merged = ArrayList<LongArray>(intervals.size)
        var curStart = intervals[0][0]
        var curEnd = intervals[0][1]
        for (i in 1 until intervals.size) {
            val nextStart = intervals[i][0]
            val nextEnd = intervals[i][1]
            if (nextStart <= curEnd + 1L) {
                if (nextEnd > curEnd) curEnd = nextEnd
            } else {
                merged.add(longArrayOf(curStart, curEnd))
                curStart = nextStart
                curEnd = nextEnd
            }
        }
        merged.add(longArrayOf(curStart, curEnd))

        val out = ArrayList<BypassRoute>(merged.size)
        for (iv in merged) {
            var pos = iv[0]
            val end = iv[1]
            while (pos <= end) {
                val remaining = end - pos + 1L
                val maxAlign = if (pos == 0L) 32 else java.lang.Long.numberOfTrailingZeros(pos).coerceAtMost(32)
                var hostBits = maxAlign
                while (hostBits > 0 && (1L shl hostBits) > remaining) {
                    hostBits--
                }
                val prefix = 32 - hostBits
                val mask = prefixToMask(prefix)
                out.add(BypassRoute(address = dotted(pos), mask = dotted(mask), prefix = prefix))
                val step = if (hostBits == 32) 0x1_0000_0000L else (1L shl hostBits)
                pos += step
            }
        }
        return out
    }

    private fun ipv4Octets(ip: String): List<Int>? {
        val comps = ip.split('.')
        if (comps.size != 4) return null
        val octets = mutableListOf<Int>()
        for (c in comps) {
            val v = c.toIntOrNull() ?: return null
            if (v !in 0..255) return null
            octets.add(v)
        }
        return octets
    }

    private fun dotted(value: Long): String {
        return "${(value shr 24) and 0xFF}.${(value shr 16) and 0xFF}.${(value shr 8) and 0xFF}.${value and 0xFF}"
    }

    private fun prefixToMask(prefix: Int): Long {
        if (prefix == 0) return 0L
        if (prefix == 32) return 0xFFFFFFFFL
        return (0xFFFFFFFFL shl (32 - prefix))
    }
}
