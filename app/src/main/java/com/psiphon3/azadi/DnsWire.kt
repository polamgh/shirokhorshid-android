package com.psiphon3.azadi

/**
 * Minimal RFC 1035 DNS wire parser & synthesizer used by [LocalSocksDnsProxy]
 * for Ad Blocker NXDOMAIN replies and Bypass Iran AAAA NODATA suppression.
 */
object DnsWire {
    const val RCODE_NOERROR = 0
    const val RCODE_NXDOMAIN = 3
    const val QTYPE_A = 1
    const val QTYPE_AAAA = 28

    data class Question(
        val id: Int,
        val domain: String,
        val qtype: Int,
        val qclass: Int,
        val questionEndOffset: Int
    )

    /**
     * Parses the first question of a DNS query packet.
     * Returns null if malformed, truncated, not a query (QR=1), or QDCOUNT == 0.
     */
    fun parseQuestion(packet: ByteArray): Question? {
        if (packet.size < 12) return null
        val flagsHi = packet[2].toInt() and 0xFF
        if ((flagsHi and 0x80) != 0) return null // response, not query
        val qdCount = ((packet[4].toInt() and 0xFF) shl 8) or (packet[5].toInt() and 0xFF)
        if (qdCount < 1) return null

        val id = ((packet[0].toInt() and 0xFF) shl 8) or (packet[1].toInt() and 0xFF)

        val sb = StringBuilder(64)
        var pos = 12
        var hops = 0
        var endAfterName = -1

        while (pos < packet.size && hops < 64) {
            val len = packet[pos].toInt() and 0xFF
            if (len == 0) {
                if (endAfterName == -1) endAfterName = pos + 1
                break
            }
            if ((len and 0xC0) == 0xC0) {
                if (pos + 1 >= packet.size) return null
                val ptr = ((len and 0x3F) shl 8) or (packet[pos + 1].toInt() and 0xFF)
                if (ptr >= packet.size) return null
                if (endAfterName == -1) endAfterName = pos + 2
                pos = ptr
                hops++
                continue
            }
            if ((len and 0xC0) != 0) return null // invalid label type
            pos++
            if (pos + len > packet.size) return null
            if (sb.isNotEmpty()) sb.append('.')
            for (i in 0 until len) {
                val c = packet[pos + i].toInt() and 0xFF
                sb.append(
                    if (c in 'A'.code..'Z'.code) (c + 32).toChar() else c.toChar()
                )
            }
            pos += len
            hops++
        }

        if (endAfterName == -1 || endAfterName + 4 > packet.size) return null
        val qtype = ((packet[endAfterName].toInt() and 0xFF) shl 8) or (packet[endAfterName + 1].toInt() and 0xFF)
        val qclass = ((packet[endAfterName + 2].toInt() and 0xFF) shl 8) or (packet[endAfterName + 3].toInt() and 0xFF)
        val domain = sb.toString().trimEnd('.')
        if (domain.isEmpty()) return null

        return Question(
            id = id,
            domain = domain,
            qtype = qtype,
            qclass = qclass,
            questionEndOffset = endAfterName + 4
        )
    }

    /**
     * Synthesizes a minimal RFC 1035 DNS response (QR=1, RA=1, ANCOUNT=0, NSCOUNT=0, ARCOUNT=0)
     * echoing the query's transaction ID, RD bit, and question section with the requested [rcode].
     */
    fun errorResponse(query: ByteArray, rcode: Int): ByteArray? {
        val q = parseQuestion(query) ?: return null
        val out = ByteArray(q.questionEndOffset)
        // Copy transaction ID
        out[0] = query[0]
        out[1] = query[1]
        // Flags: QR=1 (0x80), copy OPCODE & RD from query[2]
        val rd = query[2].toInt() and 0x01
        val opcode = query[2].toInt() and 0x78
        out[2] = (0x80 or opcode or rd).toByte()
        // RA=1 (0x80), RCODE in low 4 bits
        out[3] = (0x80 or (rcode and 0x0F)).toByte()
        // QDCOUNT = 1
        out[4] = 0
        out[5] = 1
        // ANCOUNT = NSCOUNT = ARCOUNT = 0
        out[6] = 0; out[7] = 0
        out[8] = 0; out[9] = 0
        out[10] = 0; out[11] = 0
        // Copy question section verbatim
        System.arraycopy(query, 12, out, 12, q.questionEndOffset - 12)
        return out
    }

    fun isValidResponse(packet: ByteArray, expectedId: Int): Boolean {
        if (packet.size < 12) return false
        val id = ((packet[0].toInt() and 0xFF) shl 8) or (packet[1].toInt() and 0xFF)
        if (id != expectedId) return false
        val flagsHi = packet[2].toInt() and 0xFF
        return (flagsHi and 0x80) != 0
    }

    /** Returns a copy of [cachedResponse] with its 2-byte transaction ID replaced by [newId]. */
    fun withTransactionId(cachedResponse: ByteArray, newId: Int): ByteArray {
        val copy = cachedResponse.copyOf()
        if (copy.size >= 2) {
            copy[0] = ((newId ushr 8) and 0xFF).toByte()
            copy[1] = (newId and 0xFF).toByte()
        }
        return copy
    }
}
