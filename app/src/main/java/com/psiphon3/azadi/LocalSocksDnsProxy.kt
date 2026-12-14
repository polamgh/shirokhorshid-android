package com.psiphon3.azadi

import android.content.Context
import com.psiphon3.log.MyLog
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/**
 * Codec for badvpn's `PacketProto` + `udpgw` framing used between `tun2socks` and Psiphon's udpgw.
 *
 * Frame layout:
 * - `[2B little-endian uint16 len]`
 * - `uint8 flags` (`0x01`=KEEPALIVE, `0x02`=REBIND, `0x04`=DNS, `0x08`=IPV6)
 * - `uint16 conid` (2 bytes LE)
 * - If not KEEPALIVE:
 *   - IPv4 (`flags & 0x08 == 0`): 4B addr + 2B BE port + payload
 *   - IPv6 (`flags & 0x08 != 0`): 16B addr + 2B BE port + payload
 */
object UdpgwCodec {
    const val FLAG_KEEPALIVE = 0x01
    const val FLAG_REBIND = 0x02
    const val FLAG_DNS = 0x04
    const val FLAG_IPV6 = 0x08

    data class ParsedFrame(
        val rawBody: ByteArray,
        val flags: Int,
        val isKeepAlive: Boolean,
        val isIpv6: Boolean,
        val headerAndAddrLen: Int,
        val dstPort: Int,
        val payload: ByteArray
    ) {
        val isDns: Boolean
            get() = !isKeepAlive && (dstPort == 53 || (flags and FLAG_DNS) != 0)
    }

    fun parseFrameBody(body: ByteArray): ParsedFrame? {
        if (body.size < 3) return null
        val flags = body[0].toInt() and 0xFF
        val isKeepAlive = (flags and FLAG_KEEPALIVE) != 0
        if (isKeepAlive) {
            return ParsedFrame(
                rawBody = body,
                flags = flags,
                isKeepAlive = true,
                isIpv6 = false,
                headerAndAddrLen = 3,
                dstPort = 0,
                payload = ByteArray(0)
            )
        }
        val isIpv6 = (flags and FLAG_IPV6) != 0
        val addrLen = if (isIpv6) 16 else 4
        val headerAndAddrLen = 3 + addrLen + 2
        if (body.size < headerAndAddrLen) return null
        val portOffset = 3 + addrLen
        val dstPort = ((body[portOffset].toInt() and 0xFF) shl 8) or (body[portOffset + 1].toInt() and 0xFF)
        val payload = body.copyOfRange(headerAndAddrLen, body.size)
        return ParsedFrame(
            rawBody = body,
            flags = flags,
            isKeepAlive = false,
            isIpv6 = isIpv6,
            headerAndAddrLen = headerAndAddrLen,
            dstPort = dstPort,
            payload = payload
        )
    }

    /**
     * Builds a server-to-client udpgw frame echoing [requestFrame]'s conid & remote address
     * with [responsePayload].
     */
    fun buildReplyFrame(requestFrame: ParsedFrame, responsePayload: ByteArray): ByteArray {
        val bodyLen = requestFrame.headerAndAddrLen + responsePayload.size
        val out = ByteArray(2 + bodyLen)
        // PacketProto 2-byte little-endian length prefix
        out[0] = (bodyLen and 0xFF).toByte()
        out[1] = ((bodyLen ushr 8) and 0xFF).toByte()
        // Copy udpgw header + addr + port verbatim, clearing client-only flags
        System.arraycopy(requestFrame.rawBody, 0, out, 2, requestFrame.headerAndAddrLen)
        out[2] = (requestFrame.flags and FLAG_IPV6).toByte()
        // Append UDP payload
        System.arraycopy(responsePayload, 0, out, 2 + requestFrame.headerAndAddrLen, responsePayload.size)
        return out
    }

    /** Wraps an unmodified [rawBody] with its 2-byte little-endian PacketProto length header. */
    fun wrapRawBody(rawBody: ByteArray): ByteArray {
        val len = rawBody.size
        val out = ByteArray(2 + len)
        out[0] = (len and 0xFF).toByte()
        out[1] = ((len ushr 8) and 0xFF).toByte()
        System.arraycopy(rawBody, 0, out, 2, len)
        return out
    }
}

/**
 * Lightweight local loopback SOCKS5 proxy placed between `badvpn-tun2socks` and Psiphon's
 * local SOCKS5 port.
 *
 * - Normal TCP SOCKS5 connections are spliced raw straight to Psiphon (zero inspection overhead).
 * - The `127.0.0.1:7300` `udpgw` connection has DNS frames inspected for:
 *   1. **DNS Ad Blocker** (`NXDOMAIN` instant reply, live-reloadable without VPN reconnect)
 *   2. **Bypass Iran DNS** (`AAAA` -> `NODATA`, IPv4 queries resolved directly via protected UDP/53
 *      socket to Iranian DNS with seamless fallback to Psiphon if unreachable).
 */
class LocalSocksDnsProxy(
    private val appContext: Context,
    private val upstreamSocksPort: Int,
    private val udpgwPort: Int,
    private val socketProtector: (DatagramSocket) -> Boolean
) {
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private val connectionPool: ExecutorService = Executors.newCachedThreadPool()
    private val dnsWorkerPool: ExecutorService = Executors.newFixedThreadPool(4)

    @Volatile
    private var bypassIranEnabled: Boolean = false

    @Volatile
    private var bypassDomainsBlob: String = ""

    private val lastBypassRefreshMs = AtomicLong(0L)

    val localPort: Int
        get() = serverSocket?.localPort ?: -1

    @Throws(IOException::class)
    fun start(): Int {
        if (!running.compareAndSet(false, true)) {
            return localPort
        }
        refreshSettingsSnapshot()
        AdBlockerEngine.resetSessionCounter(appContext)
        AdBlockerEngine.reload(appContext)

        val ss = ServerSocket(0, 64, InetAddress.getByName("127.0.0.1"))
        serverSocket = ss
        val port = ss.localPort

        acceptThread = Thread({
            while (running.get()) {
                try {
                    val client = ss.accept()
                    client.tcpNoDelay = true
                    connectionPool.execute { handleClient(client) }
                } catch (_: IOException) {
                    if (!running.get()) break
                }
            }
        }, "AzadiLocalSocksDnsProxy").apply {
            isDaemon = true
            start()
        }

        MyLog.i("LocalSocksDnsProxy started on 127.0.0.1:$port -> upstream 127.0.0.1:$upstreamSocksPort")
        return port
    }

    fun stop() {
        if (!running.compareAndSet(true, false)) return
        AdBlockerEngine.flushCounters(appContext)
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
        connectionPool.shutdownNow()
        dnsWorkerPool.shutdownNow()
        MyLog.i("LocalSocksDnsProxy stopped")
    }

    private fun refreshSettingsSnapshot() {
        try {
            val s = AzadiSettingsStore(appContext).load()
            bypassIranEnabled = s.bypassIranIPsEnabled
            bypassDomainsBlob = s.bypassDomains
        } catch (_: Exception) {
        }
        lastBypassRefreshMs.set(System.currentTimeMillis())
    }

    private fun maybeRefreshBypassSettings() {
        val now = System.currentTimeMillis()
        val prev = lastBypassRefreshMs.get()
        if (now - prev >= 2_500L && lastBypassRefreshMs.compareAndSet(prev, now)) {
            refreshSettingsSnapshot()
        }
    }

    private fun handleClient(client: Socket) {
        var upstream: Socket? = null
        try {
            upstream = Socket("127.0.0.1", upstreamSocksPort).apply {
                tcpNoDelay = true
            }
            val cIn = DataInputStream(BufferedInputStream(client.getInputStream()))
            val cOut = client.getOutputStream()
            val uIn = DataInputStream(BufferedInputStream(upstream.getInputStream()))
            val uOut = upstream.getOutputStream()

            // 1. SOCKS5 method negotiation
            val ver = cIn.readUnsignedByte()
            if (ver != 0x05) {
                return
            }
            val nMethods = cIn.readUnsignedByte()
            val methods = ByteArray(nMethods)
            cIn.readFully(methods)

            val greeting = ByteArray(2 + nMethods)
            greeting[0] = 0x05
            greeting[1] = nMethods.toByte()
            System.arraycopy(methods, 0, greeting, 2, nMethods)
            uOut.write(greeting)
            uOut.flush()

            val methodReply = ByteArray(2)
            uIn.readFully(methodReply)
            cOut.write(methodReply)
            cOut.flush()
            if (methodReply[1].toInt() != 0x00) {
                return
            }

            // 2. SOCKS5 CONNECT request
            val reqHead = ByteArray(4)
            cIn.readFully(reqHead)
            val cmd = reqHead[1].toInt() and 0xFF
            val atyp = reqHead[3].toInt() and 0xFF

            val addrBytes: ByteArray
            val isLoopbackIpv4: Boolean
            when (atyp) {
                0x01 -> { // IPv4
                    addrBytes = ByteArray(4)
                    cIn.readFully(addrBytes)
                    isLoopbackIpv4 = (addrBytes[0].toInt() and 0xFF) == 127 &&
                        (addrBytes[1].toInt() and 0xFF) == 0 &&
                        (addrBytes[2].toInt() and 0xFF) == 0 &&
                        (addrBytes[3].toInt() and 0xFF) == 1
                }
                0x03 -> { // Domain
                    val dLen = cIn.readUnsignedByte()
                    val domain = ByteArray(dLen)
                    cIn.readFully(domain)
                    addrBytes = ByteArray(1 + dLen)
                    addrBytes[0] = dLen.toByte()
                    System.arraycopy(domain, 0, addrBytes, 1, dLen)
                    val host = String(domain)
                    isLoopbackIpv4 = host == "127.0.0.1" || host.equals("localhost", ignoreCase = true)
                }
                0x04 -> { // IPv6
                    addrBytes = ByteArray(16)
                    cIn.readFully(addrBytes)
                    isLoopbackIpv4 = false
                }
                else -> return
            }
            val portBytes = ByteArray(2)
            cIn.readFully(portBytes)
            val targetPort = ((portBytes[0].toInt() and 0xFF) shl 8) or (portBytes[1].toInt() and 0xFF)

            val fullReq = ByteArray(4 + addrBytes.size + 2)
            System.arraycopy(reqHead, 0, fullReq, 0, 4)
            System.arraycopy(addrBytes, 0, fullReq, 4, addrBytes.size)
            System.arraycopy(portBytes, 0, fullReq, 4 + addrBytes.size, 2)
            uOut.write(fullReq)
            uOut.flush()

            // Relay SOCKS5 CONNECT reply
            val repHead = ByteArray(4)
            uIn.readFully(repHead)
            val repAtyp = repHead[3].toInt() and 0xFF
            val repAddr = when (repAtyp) {
                0x01 -> ByteArray(4).also { uIn.readFully(it) }
                0x03 -> {
                    val l = uIn.readUnsignedByte()
                    ByteArray(1 + l).also {
                        it[0] = l.toByte()
                        uIn.readFully(it, 1, l)
                    }
                }
                0x04 -> ByteArray(16).also { uIn.readFully(it) }
                else -> return
            }
            val repPort = ByteArray(2).also { uIn.readFully(it) }
            val fullRep = ByteArray(4 + repAddr.size + 2)
            System.arraycopy(repHead, 0, fullRep, 0, 4)
            System.arraycopy(repAddr, 0, fullRep, 4, repAddr.size)
            System.arraycopy(repPort, 0, fullRep, 4 + repAddr.size, 2)
            cOut.write(fullRep)
            cOut.flush()

            if (repHead[1].toInt() != 0x00) {
                return
            }

            val isUdpgw = cmd == 0x01 && isLoopbackIpv4 && targetPort == udpgwPort
            if (isUdpgw) {
                handleUdpgwStream(client, upstream, cIn, cOut, uIn, uOut)
            } else {
                spliceBidirectional(client, upstream, cIn, cOut, uIn, uOut)
            }
        } catch (_: EOFException) {
        } catch (_: IOException) {
        } finally {
            try { client.close() } catch (_: Exception) {}
            try { upstream?.close() } catch (_: Exception) {}
        }
    }

    private fun spliceBidirectional(
        client: Socket,
        upstream: Socket,
        cIn: InputStream,
        cOut: OutputStream,
        uIn: InputStream,
        uOut: OutputStream
    ) {
        val downstreamTask = connectionPool.submit {
            try {
                val buf = ByteArray(16_384)
                while (true) {
                    val n = uIn.read(buf)
                    if (n <= 0) break
                    cOut.write(buf, 0, n)
                    cOut.flush()
                }
            } catch (_: IOException) {
            } finally {
                try { client.shutdownOutput() } catch (_: Exception) {}
            }
        }

        try {
            val buf = ByteArray(16_384)
            while (true) {
                val n = cIn.read(buf)
                if (n <= 0) break
                uOut.write(buf, 0, n)
                uOut.flush()
            }
        } catch (_: IOException) {
        } finally {
            try { upstream.shutdownOutput() } catch (_: Exception) {}
            try { downstreamTask.get() } catch (_: Exception) {}
        }
    }

    private fun handleUdpgwStream(
        client: Socket,
        upstream: Socket,
        cIn: DataInputStream,
        cOut: OutputStream,
        uIn: DataInputStream,
        uOut: OutputStream
    ) {
        val clientOutLock = Any()
        val upstreamOutLock = Any()
        val alive = AtomicBoolean(true)

        fun writeToClient(framedBytes: ByteArray) {
            if (!alive.get()) return
            synchronized(clientOutLock) {
                try {
                    cOut.write(framedBytes)
                    cOut.flush()
                } catch (_: IOException) {
                    alive.set(false)
                }
            }
        }

        fun writeToUpstream(framedBytes: ByteArray) {
            if (!alive.get()) return
            synchronized(upstreamOutLock) {
                try {
                    uOut.write(framedBytes)
                    uOut.flush()
                } catch (_: IOException) {
                    alive.set(false)
                }
            }
        }

        // Upstream -> Client frame-preserving relay
        val upstreamReader = connectionPool.submit {
            try {
                while (alive.get()) {
                    val lenLo = uIn.read()
                    if (lenLo < 0) break
                    val lenHi = uIn.read()
                    if (lenHi < 0) break
                    val len = (lenHi shl 8) or lenLo
                    val frame = ByteArray(2 + len)
                    frame[0] = lenLo.toByte()
                    frame[1] = lenHi.toByte()
                    uIn.readFully(frame, 2, len)
                    writeToClient(frame)
                }
            } catch (_: IOException) {
            } finally {
                alive.set(false)
                try { client.close() } catch (_: Exception) {}
            }
        }

        // Client -> Upstream frame parser & DNS interceptor
        try {
            while (alive.get()) {
                val lenLo = cIn.read()
                if (lenLo < 0) break
                val lenHi = cIn.read()
                if (lenHi < 0) break
                val len = (lenHi shl 8) or lenLo
                val body = ByteArray(len)
                cIn.readFully(body)

                val parsed = UdpgwCodec.parseFrameBody(body)
                if (parsed == null || !parsed.isDns) {
                    writeToUpstream(UdpgwCodec.wrapRawBody(body))
                    continue
                }

                val question = DnsWire.parseQuestion(parsed.payload)
                if (question == null) {
                    writeToUpstream(UdpgwCodec.wrapRawBody(body))
                    continue
                }

                // 1. Ad Blocker check (fast, synchronous, live-reloadable)
                if (AdBlockerEngine.shouldBlock(appContext, question.domain)) {
                    val nx = DnsWire.errorResponse(parsed.payload, DnsWire.RCODE_NXDOMAIN)
                    if (nx != null) {
                        writeToClient(UdpgwCodec.buildReplyFrame(parsed, nx))
                        continue
                    }
                }

                // 2. Bypass Iran DNS check
                maybeRefreshBypassSettings()
                if (IranBypassDomains.shouldBypassDns(question.domain, bypassIranEnabled, bypassDomainsBlob)) {
                    if (question.qtype == DnsWire.QTYPE_AAAA) {
                        // Suppress AAAA so Iranian apps stay on IPv4 and hit Android excludeRoute
                        val nodata = DnsWire.errorResponse(parsed.payload, DnsWire.RCODE_NOERROR)
                        if (nodata != null) {
                            writeToClient(UdpgwCodec.buildReplyFrame(parsed, nodata))
                            continue
                        }
                    }

                    // Resolve directly outside VPN asynchronously so udpgw stream never stalls
                    val rawCopy = body
                    dnsWorkerPool.execute {
                        if (!alive.get()) return@execute
                        val directResp = DirectLocalDnsResolver.resolve(parsed.payload, question, socketProtector)
                        if (directResp != null) {
                            writeToClient(UdpgwCodec.buildReplyFrame(parsed, directResp))
                        } else {
                            // Seamless fallback to Psiphon tunnel DNS (e.g. user outside Iran)
                            writeToUpstream(UdpgwCodec.wrapRawBody(rawCopy))
                        }
                    }
                    continue
                }

                // 3. Default: forward DNS frame straight through Psiphon tunnel
                writeToUpstream(UdpgwCodec.wrapRawBody(body))
            }
        } catch (_: IOException) {
        } finally {
            alive.set(false)
            try { upstream.close() } catch (_: Exception) {}
            try { upstreamReader.cancel(true) } catch (_: Exception) {}
        }
    }
}
