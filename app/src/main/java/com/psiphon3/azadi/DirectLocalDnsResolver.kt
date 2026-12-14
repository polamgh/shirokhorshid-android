package com.psiphon3.azadi

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.LinkedHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Resolves raw DNS queries for bypassed Iranian domains directly outside the VPN tunnel
 * using a `VpnService.protect(DatagramSocket)`-protected UDP socket to Iranian public DNS servers.
 *
 * Returns `null` if Iranian DNS servers are unreachable (e.g. user is outside Iran), allowing
 * [LocalSocksDnsProxy] to fall back transparently to Psiphon's tunneled DNS.
 */
object DirectLocalDnsResolver {
    private val iranDnsServers = listOf(
        "217.218.127.127", // TIC / Iran Telecom primary
        "178.22.122.100",  // Shecan / Iran local
        "185.51.200.2",    // 403 / Iran local
        "78.157.42.100"    // Electro / Iran local
    )

    private const val PER_SERVER_TIMEOUT_MS = 750
    private const val MAX_SERVERS_PER_QUERY = 2
    private const val CACHE_MAX_ENTRIES = 256
    private const val CACHE_TTL_MS = 90_000L

    private data class CacheEntry(
        val responseWire: ByteArray,
        val expiresAtMs: Long
    )

    private val preferredServerIndex = AtomicInteger(0)
    private val cacheLock = Any()
    private val cache = object : LinkedHashMap<String, CacheEntry>(CACHE_MAX_ENTRIES + 1, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CacheEntry>?): Boolean {
            return size > CACHE_MAX_ENTRIES
        }
    }

    fun resolve(
        queryWire: ByteArray,
        question: DnsWire.Question,
        protectSocket: (DatagramSocket) -> Boolean
    ): ByteArray? {
        val cacheKey = "${question.domain}|${question.qtype}"
        val now = System.currentTimeMillis()
        synchronized(cacheLock) {
            val cached = cache[cacheKey]
            if (cached != null) {
                if (cached.expiresAtMs > now) {
                    return DnsWire.withTransactionId(cached.responseWire, question.id)
                } else {
                    cache.remove(cacheKey)
                }
            }
        }

        val startIdx = Math.floorMod(preferredServerIndex.get(), iranDnsServers.size)
        for (attempt in 0 until MAX_SERVERS_PER_QUERY) {
            val idx = (startIdx + attempt) % iranDnsServers.size
            val serverIp = iranDnsServers[idx]
            val response = queryUdp(serverIp, queryWire, question.id, protectSocket)
            if (response != null) {
                preferredServerIndex.set(idx)
                synchronized(cacheLock) {
                    cache[cacheKey] = CacheEntry(response, System.currentTimeMillis() + CACHE_TTL_MS)
                }
                return response
            }
        }
        return null
    }

    fun clearCache() {
        synchronized(cacheLock) {
            cache.clear()
        }
    }

    private fun queryUdp(
        serverIp: String,
        queryWire: ByteArray,
        expectedId: Int,
        protectSocket: (DatagramSocket) -> Boolean
    ): ByteArray? {
        var socket: DatagramSocket? = null
        return try {
            socket = DatagramSocket()
            if (!protectSocket(socket)) {
                return null
            }
            socket.soTimeout = PER_SERVER_TIMEOUT_MS
            val addr = InetAddress.getByName(serverIp)
            val sendPacket = DatagramPacket(queryWire, queryWire.size, addr, 53)
            socket.send(sendPacket)

            val recvBuf = ByteArray(1400)
            val recvPacket = DatagramPacket(recvBuf, recvBuf.size)
            socket.receive(recvPacket)

            val len = recvPacket.length
            if (len < 12) return null
            val out = recvBuf.copyOf(len)
            if (!DnsWire.isValidResponse(out, expectedId)) return null
            out
        } catch (_: Exception) {
            null
        } finally {
            try {
                socket?.close()
            } catch (_: Exception) {
            }
        }
    }
}
