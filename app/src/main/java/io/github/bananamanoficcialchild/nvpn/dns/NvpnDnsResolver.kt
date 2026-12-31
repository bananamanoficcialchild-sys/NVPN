package io.github.bananamanoficcialchild.nvpn.dns

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.Socket
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorCompletionService
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.atomic.AtomicInteger
import javax.net.SocketFactory
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * Verified Russian DNS resolver & wire-format DNS forwarder (ported from TUBR's DoHResolver).
 *
 * Strict verified Russian DNS order:
 * 1. DoH (RFC 8484): AdGuard 94.140.14.14, Google 8.8.8.8, OpenDNS 208.67.222.222,
 *    AdGuard2 94.140.15.15, Google2 8.8.4.4, OpenDNS2 208.67.220.220, Cloudflare 1.1.1.1, 1.0.0.1
 *    (excludes Quad9 DoH [HTTP 505] and Mullvad [blocked]).
 * 2. DoT (RFC 7858 TCP:853): 94.140.14.14, 9.9.9.9, 8.8.8.8, 1.1.1.1.
 * 3. TCP:53 fallback (fastest measured 123-133 ms): 8.8.8.8, 94.140.14.14, 9.9.9.9, 1.1.1.1.
 */
class NvpnDnsResolver(
    private val socketProtector: ((Socket) -> Boolean)? = null
) {
    companion object {
        const val QTYPE_A = 1
        const val QTYPE_AAAA = 28
        const val QTYPE_HTTPS = 65

        private const val MAX_CACHE_ENTRIES = 512
        private const val MIN_TTL_MS = 30_000L
        private const val MAX_TTL_MS = 300_000L
        private const val CONNECT_TIMEOUT_MS = 1_200
        private const val READ_TIMEOUT_MS = 1_500
        private const val DOT_TIMEOUT_MS = 1_800
        private const val DOT_PORT = 853
        private const val TCP_DNS_PORT = 53
        private const val TCP_DNS_TIMEOUT_MS = 1_800
        private const val MAX_RESPONSE_BYTES = 16_384
        private const val RACE_BATCH_SIZE = 3

        val DOH_ENDPOINTS: List<String> = listOf(
            "https://94.140.14.14/dns-query",
            "https://8.8.8.8/dns-query",
            "https://208.67.222.222/dns-query",
            "https://94.140.15.15/dns-query",
            "https://8.8.4.4/dns-query",
            "https://208.67.220.220/dns-query",
            "https://1.1.1.1/dns-query",
            "https://1.0.0.1/dns-query"
        )

        val DOT_SERVERS: List<String> = listOf(
            "94.140.14.14",
            "9.9.9.9",
            "8.8.8.8",
            "1.1.1.1"
        )

        val TCP_DNS_SERVERS: List<String> = listOf(
            "8.8.8.8",
            "94.140.14.14",
            "9.9.9.9",
            "1.1.1.1"
        )

        private val RACE_POOL = Executors.newFixedThreadPool(6) { r ->
            Thread(r, "nvpn-dns-race").apply { isDaemon = true }
        }

        private val preferredDohIndex = AtomicInteger(0)

        @Volatile
        private var preferredDohConfirmed = false

        data class QuestionInfo(
            val txId: Int,
            val qname: String,
            val qtype: Int,
            val qclass: Int,
            val questionEndOffset: Int
        )

        data class ParsedResponse(
            val addresses: List<InetAddress>,
            val ttlSeconds: Long
        )

        /** Parses the first DNS question from a raw DNS wire packet. */
        fun parseQuestion(packet: ByteArray): QuestionInfo? {
            if (packet.size < 12) return null
            val txId = readU16(packet, 0)
            val qdCount = readU16(packet, 4)
            if (qdCount < 1) return null
            val nameSb = StringBuilder()
            var pos = 12
            var jumps = 0
            while (pos < packet.size && jumps < 64) {
                val len = packet[pos].toInt() and 0xFF
                if (len == 0) {
                    pos++
                    break
                }
                if ((len and 0xC0) != 0 || len > 63 || pos + 1 + len > packet.size) {
                    return null
                }
                if (nameSb.isNotEmpty()) nameSb.append('.')
                nameSb.append(String(packet, pos + 1, len, StandardCharsets.US_ASCII))
                pos += 1 + len
                jumps++
            }
            if (pos + 4 > packet.size) return null
            val qtype = readU16(packet, pos)
            val qclass = readU16(packet, pos + 2)
            return QuestionInfo(txId, nameSb.toString().lowercase(), qtype, qclass, pos + 4)
        }

        /**
         * Builds a clean NOERROR empty DNS response for suppressed query types (AAAA / HTTPS)
         * so apps stay strictly IPv4 + TCP without IPv6 or QUIC leaks.
         */
        fun buildEmptyNoErrorResponse(query: ByteArray, question: QuestionInfo): ByteArray {
            val out = ByteArray(question.questionEndOffset)
            System.arraycopy(query, 0, out, 0, question.questionEndOffset)
            // Flags: QR=1 (0x8000), RD copied from query (0x0100), RA=1 (0x0080), RCODE=0
            val rd = query[2].toInt() and 0x01
            out[2] = (0x80 or rd).toByte()
            out[3] = 0x80.toByte()
            // QDCOUNT=1, ANCOUNT=0, NSCOUNT=0, ARCOUNT=0
            out[4] = 0; out[5] = 1
            out[6] = 0; out[7] = 0
            out[8] = 0; out[9] = 0
            out[10] = 0; out[11] = 0
            return out
        }

        /** Builds a SERVFAIL response when all upstream transports fail. */
        fun buildServFailResponse(query: ByteArray): ByteArray {
            if (query.size < 12) return ByteArray(0)
            val q = parseQuestion(query)
            val len = q?.questionEndOffset ?: 12
            val out = ByteArray(len)
            System.arraycopy(query, 0, out, 0, len)
            val rd = query[2].toInt() and 0x01
            out[2] = (0x80 or rd).toByte()
            out[3] = 0x82.toByte() // RA=1, RCODE=2 (SERVFAIL)
            out[6] = 0; out[7] = 0
            out[8] = 0; out[9] = 0
            out[10] = 0; out[11] = 0
            return out
        }

        /** Rewrites the 2-byte transaction ID of a DNS wire packet. */
        fun withTransactionId(wireResp: ByteArray, txId: Int): ByteArray {
            if (wireResp.size < 2) return wireResp
            val copy = wireResp.copyOf()
            copy[0] = ((txId ushr 8) and 0xFF).toByte()
            copy[1] = (txId and 0xFF).toByte()
            return copy
        }

        fun encodeDnsQuery(host: String, qtype: Int): ByteArray {
            val baos = ByteArrayOutputStream(64)
            val dos = DataOutputStream(baos)
            dos.writeShort(0x0000) // ID=0 per RFC 8484
            dos.writeShort(0x0100) // RD=1
            dos.writeShort(1)      // QDCOUNT=1
            dos.writeShort(0)
            dos.writeShort(0)
            dos.writeShort(0)

            val trimmed = host.trim().trimEnd('.')
            for (label in trimmed.split('.')) {
                val bytes = label.toByteArray(StandardCharsets.US_ASCII)
                if (bytes.isEmpty() || bytes.size > 63) {
                    throw IOException("Invalid DNS label: $label")
                }
                dos.writeByte(bytes.size)
                dos.write(bytes)
            }
            dos.writeByte(0)
            dos.writeShort(qtype)
            dos.writeShort(1) // QCLASS IN
            dos.flush()
            return baos.toByteArray()
        }

        fun parseDnsResponse(resp: ByteArray?, expectedQtype: Int): ParsedResponse? {
            if (resp == null || resp.size < 12) return null
            val flags = readU16(resp, 2)
            val rcode = flags and 0x0F
            if (rcode != 0) return null
            val qdCount = readU16(resp, 4)
            val anCount = readU16(resp, 6)
            var pos = 12
            for (i in 0 until qdCount) {
                pos = skipDnsName(resp, pos)
                if (pos < 0 || pos + 4 > resp.size) return null
                pos += 4
            }
            val addrs = mutableListOf<InetAddress>()
            var minTtl = MAX_TTL_MS / 1000L
            for (i in 0 until anCount) {
                pos = skipDnsName(resp, pos)
                if (pos < 0 || pos + 10 > resp.size) break
                val type = readU16(resp, pos)
                val clazz = readU16(resp, pos + 2)
                val ttl = readU32(resp, pos + 4)
                val rdLen = readU16(resp, pos + 8)
                pos += 10
                if (pos + rdLen > resp.size) break
                if (clazz == 1 && type == expectedQtype) {
                    val expectedLen = if (expectedQtype == QTYPE_A) 4 else 16
                    if (rdLen == expectedLen) {
                        val raw = resp.copyOfRange(pos, pos + rdLen)
                        try {
                            addrs.add(InetAddress.getByAddress(raw))
                            if (ttl < minTtl) minTtl = ttl
                        } catch (_: Exception) {
                        }
                    }
                }
                pos += rdLen
            }
            if (addrs.isEmpty()) return null
            val clamped = minTtl.coerceIn(MIN_TTL_MS / 1000L, MAX_TTL_MS / 1000L)
            return ParsedResponse(addrs, clamped)
        }

        fun filterIpv4Only(addrs: List<InetAddress>): List<InetAddress> {
            val v4 = addrs.filterIsInstance<Inet4Address>()
            return v4.ifEmpty { addrs }
        }

        fun isIpLiteral(s: String): Boolean {
            if (s.contains(':')) return true
            var hasDigit = false
            for (c in s) {
                if (c in '0'..'9') hasDigit = true
                else if (c != '.') return false
            }
            return hasDigit
        }

        private fun skipDnsName(buf: ByteArray, start: Int): Int {
            var pos = start
            var jumps = 0
            while (pos < buf.size && jumps < 32) {
                val len = buf[pos].toInt() and 0xFF
                if (len == 0) return pos + 1
                if ((len and 0xC0) == 0xC0) {
                    return if (pos + 2 <= buf.size) pos + 2 else -1
                }
                if (len > 63) return -1
                pos += 1 + len
                jumps++
            }
            return -1
        }

        private fun readU16(buf: ByteArray, off: Int): Int =
            ((buf[off].toInt() and 0xFF) shl 8) or (buf[off + 1].toInt() and 0xFF)

        private fun readU32(buf: ByteArray, off: Int): Long =
            ((buf[off].toInt() and 0xFF).toLong() shl 24) or
                ((buf[off + 1].toInt() and 0xFF).toLong() shl 16) or
                ((buf[off + 2].toInt() and 0xFF).toLong() shl 8) or
                (buf[off + 3].toInt() and 0xFF).toLong()
    }

    private data class WireCacheEntry(
        val response: ByteArray,
        val expiresAtMs: Long
    )

    private val wireCache = ConcurrentHashMap<String, WireCacheEntry>()
    private val protectedSslFactory: SSLSocketFactory = createProtectedSslFactory()

    fun clearCache() {
        wireCache.clear()
        preferredDohConfirmed = false
    }

    /**
     * Resolves a raw DNS wire query packet from the VPN tunnel.
     * Suppresses AAAA and HTTPS (SVCB) queries cleanly to enforce IPv4 + TCP (zero IPv6/QUIC leaks).
     */
    fun resolveWireQuery(rawQuery: ByteArray): ByteArray {
        val q = parseQuestion(rawQuery) ?: return buildServFailResponse(rawQuery)

        // Suppress AAAA and HTTPS/SVCB to eliminate carrier IPv6 latency (+90ms) and QUIC hints.
        if (q.qtype == QTYPE_AAAA || q.qtype == QTYPE_HTTPS) {
            return buildEmptyNoErrorResponse(rawQuery, q)
        }

        val cacheKey = "${q.qname}|${q.qtype}|${q.qclass}"
        val now = System.currentTimeMillis()
        val cached = wireCache[cacheKey]
        if (cached != null && now < cached.expiresAtMs) {
            return withTransactionId(cached.response, q.txId)
        }

        val normalizedQuery = withTransactionId(rawQuery, 0)
        val wireResp = queryDohWithFailover(normalizedQuery)
            ?: queryDotWithFailover(normalizedQuery)
            ?: queryTcpDnsWithFailover(normalizedQuery)

        if (wireResp != null && wireResp.size >= 12) {
            val ttlMs = extractMinTtlMs(wireResp, q.qtype)
            if (wireCache.size >= MAX_CACHE_ENTRIES) {
                wireCache.clear()
            }
            wireCache[cacheKey] = WireCacheEntry(wireResp, now + ttlMs)
            return withTransactionId(wireResp, q.txId)
        }

        return buildServFailResponse(rawQuery)
    }

    /** Resolves an IPv4 hostname via the verified DoH -> DoT -> TCP:53 cascade. */
    fun resolveIpv4(hostname: String): List<InetAddress> {
        val trimmed = hostname.trim()
        if (isIpLiteral(trimmed)) {
            return listOf(InetAddress.getByName(trimmed))
        }
        val query = encodeDnsQuery(trimmed.lowercase(), QTYPE_A)
        val wire = resolveWireQuery(query)
        val parsed = parseDnsResponse(wire, QTYPE_A)
        if (parsed != null && parsed.addresses.isNotEmpty()) {
            return filterIpv4Only(parsed.addresses)
        }
        return filterIpv4Only(InetAddress.getAllByName(trimmed).toList())
    }

    private fun extractMinTtlMs(resp: ByteArray, qtype: Int): Long {
        val parsed = parseDnsResponse(resp, qtype)
        val sec = parsed?.ttlSeconds ?: 60L
        return (sec * 1000L).coerceIn(MIN_TTL_MS, MAX_TTL_MS)
    }

    private data class DohWinner(val index: Int, val resp: ByteArray)

    private fun queryDohWithFailover(query: ByteArray): ByteArray? {
        val n = DOH_ENDPOINTS.size
        val preferred = (preferredDohIndex.get() and 0x7fffffff) % n

        if (preferredDohConfirmed) {
            try {
                val resp = postDnsMessage(DOH_ENDPOINTS[preferred], query)
                if (isUsableDnsReply(resp)) return resp
            } catch (_: IOException) {
                preferredDohConfirmed = false
            }
        }

        val order = List(n) { (preferred + it) % n }
        var start = 0
        while (start < order.size) {
            val end = minOf(order.size, start + RACE_BATCH_SIZE)
            val ecs = ExecutorCompletionService<DohWinner?>(RACE_POOL)
            val futures = mutableListOf<Future<DohWinner?>>()
            for (i in start until end) {
                val idx = order[i]
                futures.add(ecs.submit {
                    try {
                        val resp = postDnsMessage(DOH_ENDPOINTS[idx], query)
                        if (isUsableDnsReply(resp)) DohWinner(idx, resp) else null
                    } catch (_: Exception) {
                        null
                    }
                })
            }
            var winner: DohWinner? = null
            for (i in futures.indices) {
                try {
                    val r = ecs.take().get()
                    if (r != null) {
                        winner = r
                        break
                    }
                } catch (_: Exception) {
                }
            }
            for (f in futures) {
                if (!f.isDone) f.cancel(true)
            }
            if (winner != null) {
                preferredDohIndex.set(winner.index)
                preferredDohConfirmed = true
                return winner.resp
            }
            start = end
        }
        return null
    }

    private fun queryDotWithFailover(query: ByteArray): ByteArray? {
        val ecs = ExecutorCompletionService<ByteArray?>(RACE_POOL)
        val futures = DOT_SERVERS.map { server ->
            ecs.submit {
                try {
                    val resp = queryDnsOverTls(server, query, DOT_TIMEOUT_MS)
                    if (isUsableDnsReply(resp)) resp else null
                } catch (_: Exception) {
                    null
                }
            }
        }
        var winner: ByteArray? = null
        for (i in futures.indices) {
            try {
                val r = ecs.take().get()
                if (r != null) {
                    winner = r
                    break
                }
            } catch (_: Exception) {
            }
        }
        for (f in futures) {
            if (!f.isDone) f.cancel(true)
        }
        return winner
    }

    private fun queryTcpDnsWithFailover(query: ByteArray): ByteArray? {
        val ecs = ExecutorCompletionService<ByteArray?>(RACE_POOL)
        val futures = TCP_DNS_SERVERS.map { server ->
            ecs.submit {
                try {
                    val resp = queryDnsOverTcp(server, TCP_DNS_PORT, query, TCP_DNS_TIMEOUT_MS)
                    if (isUsableDnsReply(resp)) resp else null
                } catch (_: Exception) {
                    null
                }
            }
        }
        var winner: ByteArray? = null
        for (i in futures.indices) {
            try {
                val r = ecs.take().get()
                if (r != null) {
                    winner = r
                    break
                }
            } catch (_: Exception) {
            }
        }
        for (f in futures) {
            if (!f.isDone) f.cancel(true)
        }
        return winner
    }

    private fun isUsableDnsReply(resp: ByteArray?): Boolean {
        if (resp == null || resp.size < 12) return false
        val rcode = resp[3].toInt() and 0x0F
        // Accept NOERROR (0) and NXDOMAIN (3); retry on SERVFAIL (2) or REFUSED (5).
        return rcode == 0 || rcode == 3
    }

    fun probeDoh(endpointUrl: String, host: String, timeoutMs: Int = 2_000): List<InetAddress> {
        val q = encodeDnsQuery(host, QTYPE_A)
        val resp = postDnsMessage(endpointUrl, q, timeoutMs, timeoutMs)
        return parseDnsResponse(resp, QTYPE_A)?.addresses ?: emptyList()
    }

    fun probeDot(serverIp: String, host: String, timeoutMs: Int = 2_000): List<InetAddress> {
        val q = encodeDnsQuery(host, QTYPE_A)
        val resp = queryDnsOverTls(serverIp, q, timeoutMs)
        return parseDnsResponse(resp, QTYPE_A)?.addresses ?: emptyList()
    }

    fun probeTcpDns(serverIp: String, host: String, timeoutMs: Int = 2_000): List<InetAddress> {
        val q = encodeDnsQuery(host, QTYPE_A)
        val resp = queryDnsOverTcp(serverIp, TCP_DNS_PORT, q, timeoutMs)
        return parseDnsResponse(resp, QTYPE_A)?.addresses ?: emptyList()
    }

    private fun createProtectedTcpSocket(): Socket {
        val s = Socket()
        socketProtector?.invoke(s)
        return s
    }

    private fun postDnsMessage(
        endpoint: String,
        query: ByteArray,
        connectTimeoutMs: Int = CONNECT_TIMEOUT_MS,
        readTimeoutMs: Int = READ_TIMEOUT_MS
    ): ByteArray {
        val conn = (URL(endpoint).openConnection(Proxy.NO_PROXY) as HttpsURLConnection)
        try {
            conn.sslSocketFactory = protectedSslFactory
            conn.requestMethod = "POST"
            conn.connectTimeout = connectTimeoutMs
            conn.readTimeout = readTimeoutMs
            conn.useCaches = false
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/dns-message")
            conn.setRequestProperty("Accept", "application/dns-message")
            conn.setFixedLengthStreamingMode(query.size)
            conn.outputStream.use { out ->
                out.write(query)
                out.flush()
            }
            val code = conn.responseCode
            if (code != 200) throw IOException("DoH HTTP $code")
            conn.inputStream.use { input ->
                val buf = ByteArrayOutputStream()
                val tmp = ByteArray(1024)
                var total = 0
                while (true) {
                    val n = input.read(tmp)
                    if (n == -1) break
                    total += n
                    if (total > MAX_RESPONSE_BYTES) throw IOException("DoH response too large")
                    buf.write(tmp, 0, n)
                }
                return buf.toByteArray()
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun queryDnsOverTls(serverIp: String, query: ByteArray, timeoutMs: Int): ByteArray {
        val tcp = createProtectedTcpSocket()
        tcp.soTimeout = timeoutMs
        try {
            tcp.connect(InetSocketAddress(serverIp, DOT_PORT), timeoutMs)
            val base = SSLSocketFactory.getDefault() as SSLSocketFactory
            (base.createSocket(tcp, serverIp, DOT_PORT, true) as SSLSocket).use { tls ->
                tls.soTimeout = timeoutMs
                tls.startHandshake()
                val dos = DataOutputStream(tls.outputStream)
                dos.writeShort(query.size)
                dos.write(query)
                dos.flush()

                val dis = DataInputStream(tls.inputStream)
                val respLen = dis.readUnsignedShort()
                if (respLen <= 0 || respLen > MAX_RESPONSE_BYTES) {
                    throw IOException("Invalid DoT response length: $respLen")
                }
                val resp = ByteArray(respLen)
                dis.readFully(resp)
                return resp
            }
        } finally {
            try {
                tcp.close()
            } catch (_: IOException) {
            }
        }
    }

    private fun queryDnsOverTcp(serverIp: String, port: Int, query: ByteArray, timeoutMs: Int): ByteArray {
        createProtectedTcpSocket().use { tcp ->
            tcp.soTimeout = timeoutMs
            tcp.connect(InetSocketAddress(serverIp, port), timeoutMs)
            tcp.tcpNoDelay = true
            val dos = DataOutputStream(tcp.outputStream)
            dos.writeShort(query.size)
            dos.write(query)
            dos.flush()

            val dis = DataInputStream(tcp.inputStream)
            val respLen = dis.readUnsignedShort()
            if (respLen <= 0 || respLen > MAX_RESPONSE_BYTES) {
                throw IOException("Invalid TCP DNS response length: $respLen")
            }
            val resp = ByteArray(respLen)
            dis.readFully(resp)
            return resp
        }
    }

    private fun createProtectedSslFactory(): SSLSocketFactory {
        val base = SSLSocketFactory.getDefault() as SSLSocketFactory
        val protector = socketProtector ?: return base
        return object : SSLSocketFactory() {
            override fun getDefaultCipherSuites(): Array<String> = base.defaultCipherSuites
            override fun getSupportedCipherSuites(): Array<String> = base.supportedCipherSuites
            override fun createSocket(s: Socket, host: String, port: Int, autoClose: Boolean): Socket =
                base.createSocket(s, host, port, autoClose)

            override fun createSocket(host: String, port: Int): Socket =
                wrap(host, port, null, 0)

            override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int): Socket =
                wrap(host, port, localHost, localPort)

            override fun createSocket(host: InetAddress, port: Int): Socket =
                wrap(host.hostAddress ?: "", port, null, 0)

            override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress, localPort: Int): Socket =
                wrap(address.hostAddress ?: "", port, localAddress, localPort)

            private fun wrap(host: String, port: Int, localAddr: InetAddress?, localPort: Int): Socket {
                val tcp = SocketFactory.getDefault().createSocket()
                protector(tcp)
                try {
                    if (localAddr != null) tcp.bind(InetSocketAddress(localAddr, localPort))
                    tcp.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
                    return base.createSocket(tcp, host, port, true)
                } catch (e: IOException) {
                    try { tcp.close() } catch (_: IOException) {}
                    throw e
                }
            }
        }
    }
}
