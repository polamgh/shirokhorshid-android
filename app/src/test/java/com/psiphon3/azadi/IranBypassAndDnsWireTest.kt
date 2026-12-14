package com.psiphon3.azadi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IranBypassAndDnsWireTest {

    @Test
    fun bypassRoutesAggregateMergesAdjacentAndOverlapping() {
        val routes = BypassRoutes.parseList(
            listOf(
                "5.52.0.0/24",
                "5.52.1.0/24",
                "5.52.0.128/25", // overlapping
                "10.0.0.0/24",
                "10.0.1.0/24",
                "10.0.2.0/23"
            )
        )
        val aggregated = BypassRoutes.aggregate(routes)
        assertEquals(listOf("5.52.0.0/23", "10.0.0.0/22"), aggregated.map { it.cidr })
    }

    @Test
    fun iranBypassDomainsMatchesIrAndNonIrWhileProtectingGlobal() {
        assertTrue(IranBypassDomains.shouldBypassDns("bankmellat.ir", true))
        assertTrue(IranBypassDomains.shouldBypassDns("shaparak.ir", true))
        assertTrue(IranBypassDomains.shouldBypassDns("www.digikala.com", true))
        assertTrue(IranBypassDomains.shouldBypassDns("api.snappfood.com", true))
        assertTrue(IranBypassDomains.shouldBypassDns("my-custom-bank.com", true, "my-custom-bank.com"))

        // Global services must never bypass
        assertFalse(IranBypassDomains.shouldBypassDns("youtube.com", true))
        assertFalse(IranBypassDomains.shouldBypassDns("instagram.com", true))
        assertFalse(IranBypassDomains.shouldBypassDns("telegram.org", true))
        assertFalse(IranBypassDomains.shouldBypassDns("google.com", true, "google.com"))

        // Disabled -> never bypass
        assertFalse(IranBypassDomains.shouldBypassDns("bankmellat.ir", false))
    }

    @Test
    fun dnsWireParsesQueryAndBuildsNxdomainAndNodata() {
        val query = buildDnsQuery(id = 0x1234, domain = "ads.yektanet.com", qtype = DnsWire.QTYPE_A)
        val q = DnsWire.parseQuestion(query)
        assertNotNull(q)
        assertEquals(0x1234, q!!.id)
        assertEquals("ads.yektanet.com", q.domain)
        assertEquals(DnsWire.QTYPE_A, q.qtype)

        val nx = DnsWire.errorResponse(query, DnsWire.RCODE_NXDOMAIN)
        assertNotNull(nx)
        assertTrue(DnsWire.isValidResponse(nx!!, 0x1234))
        assertEquals(DnsWire.RCODE_NXDOMAIN, nx[3].toInt() and 0x0F)

        val nodata = DnsWire.errorResponse(query, DnsWire.RCODE_NOERROR)
        assertNotNull(nodata)
        assertEquals(DnsWire.RCODE_NOERROR, nodata!![3].toInt() and 0x0F)
    }

    @Test
    fun udpgwCodecParsesDnsFrameAndBuildsReplyFrame() {
        val dnsPayload = buildDnsQuery(id = 0x4321, domain = "doubleclick.net", qtype = DnsWire.QTYPE_A)
        // Build udpgw IPv4 DNS frame body: flags(1) + conid(2) + ipv4(4) + port(2 BE) + payload
        val body = ByteArray(9 + dnsPayload.size)
        body[0] = (UdpgwCodec.FLAG_DNS or UdpgwCodec.FLAG_REBIND).toByte()
        body[1] = 0x2A
        body[2] = 0x00
        body[3] = 8; body[4] = 8; body[5] = 8; body[6] = 8 // 8.8.8.8
        body[7] = 0; body[8] = 53 // port 53 BE
        System.arraycopy(dnsPayload, 0, body, 9, dnsPayload.size)

        val parsed = UdpgwCodec.parseFrameBody(body)
        assertNotNull(parsed)
        assertTrue(parsed!!.isDns)
        assertEquals(53, parsed.dstPort)
        assertFalse(parsed.isIpv6)

        val nx = DnsWire.errorResponse(parsed.payload, DnsWire.RCODE_NXDOMAIN)!!
        val replyFrame = UdpgwCodec.buildReplyFrame(parsed, nx)
        val expectedBodyLen = 9 + nx.size
        val encodedLen = (replyFrame[0].toInt() and 0xFF) or ((replyFrame[1].toInt() and 0xFF) shl 8)
        assertEquals(expectedBodyLen, encodedLen)
        // Client-only flags cleared
        assertEquals(0, replyFrame[2].toInt() and 0xFF)
        // conid preserved
        assertEquals(0x2A, replyFrame[3].toInt() and 0xFF)
        assertEquals(0x00, replyFrame[4].toInt() and 0xFF)
    }

    private fun buildDnsQuery(id: Int, domain: String, qtype: Int): ByteArray {
        val labels = domain.split('.')
        val nameLen = labels.sumOf { 1 + it.length } + 1
        val buf = ByteArray(12 + nameLen + 4)
        buf[0] = ((id ushr 8) and 0xFF).toByte()
        buf[1] = (id and 0xFF).toByte()
        buf[2] = 0x01 // RD=1
        buf[5] = 0x01 // QDCOUNT=1
        var p = 12
        for (l in labels) {
            buf[p++] = l.length.toByte()
            for (ch in l) buf[p++] = ch.code.toByte()
        }
        buf[p++] = 0
        buf[p++] = ((qtype ushr 8) and 0xFF).toByte()
        buf[p++] = (qtype and 0xFF).toByte()
        buf[p++] = 0
        buf[p] = 1 // IN
        return buf
    }
}
