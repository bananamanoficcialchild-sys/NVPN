package io.github.bananamanoficcialchild.nvpn.vpn

import io.github.bananamanoficcialchild.nvpn.core.NativeCiadpi
import io.github.bananamanoficcialchild.nvpn.core.NvpnStrategies
import io.github.bananamanoficcialchild.nvpn.dns.NvpnDnsResolver
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketAddress
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import javax.net.SocketFactory

/**
 * Benchmarks NVPN's Top 5 Russian TSPU strategies across real endpoints (ported from TUBR's
 * AntiBlockTester): YouTube web, Innertube API, thumbnail CDN, live GGC video node handshake,
 * and a 64 KiB POST crossing the 16-20 KiB TSPU behavioural freeze wall.
 *
 * Designed to run inside isolated [StrategyScannerService] (`android:process=":probe"`) so
 * its own `libciadpi.so` instance NEVER interrupts the live VPN tunnel in the main process.
 */
object StrategyProbeEngine {
    const val PROBE_LATENCY_URL = "https://www.youtube.com/generate_204"
    const val PROBE_API_URL = "https://youtubei.googleapis.com/generate_204"
    const val PROBE_MEDIA_URL = "https://i.ytimg.com/vi/aqz-KE-bpKQ/hqdefault.jpg"
    const val WATCH_DISCOVERY_URL = "https://www.youtube.com/watch?v=jNQXAC9IVRw"
    const val VIDEO_HOST_FALLBACK = "redirector.googlevideo.com"
    const val VIDEO_PROBE_POST_BYTES = 65_536

    private const val WATCH_MAX_READ_BYTES = 300_000
    private const val MAX_LATENCY_MS = 8_000L
    private const val MAX_MEDIA_ELAPSED_MS = 10_000L
    private const val MIN_SPEED_KBPS = 15L
    private const val FAST_SPEED_KBPS = 250L
    private const val FAST_LATENCY_MS = 1_500L
    private const val FAST_STARTUP_THRESHOLD_MS = 2_500L
    private const val MOBILE_UA =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    private val VIDEO_PROBE_PAYLOAD = ByteArray(VIDEO_PROBE_POST_BYTES)
    private val OCTET_STREAM = "application/octet-stream".toMediaType()

    data class ProbeResult(
        val ok: Boolean,
        val tooSlow: Boolean,
        val latencyMs: Long,
        val speedKbps: Long,
        val errorDetail: String?,
        val strategyId: String,
        val strategyName: String,
        val testedCount: Int = 1
    )

    fun interface ProgressListener {
        fun onProgress(index: Int, total: Int, strategyName: String)
    }

    /** Extracts live GGC hostnames (`rrN---sn-*.googlevideo.com`) from a watch page body. */
    fun extractGoogleVideoHost(body: String?): String? {
        if (body.isNullOrEmpty()) return null
        val mark = "---sn-"
        val suffix = ".googlevideo.com"
        var from = 0
        while (from < body.length) {
            val at = body.indexOf(mark, from)
            if (at < 0) return null
            var digitsStart = at
            while (digitsStart > 0 && body[digitsStart - 1] in '0'..'9') {
                digitsStart--
            }
            var end = at + mark.length
            while (end < body.length && isHostChar(body[end])) {
                end++
            }
            if (digitsStart < at && digitsStart >= 2) {
                if (body[digitsStart - 2].lowercaseChar() == 'r' &&
                    body[digitsStart - 1].lowercaseChar() == 'r'
                ) {
                    val candidate = body.substring(digitsStart - 2, end).lowercase()
                    if (candidate.endsWith(suffix)) return candidate
                }
            }
            from = at + mark.length
        }
        return null
    }

    private fun isHostChar(c: Char): Boolean =
        c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == '-' || c == '.'

    object Policy {
        fun isFastWinner(r: ProbeResult?): Boolean =
            r != null && r.ok && r.speedKbps >= FAST_SPEED_KBPS && r.latencyMs <= FAST_LATENCY_MS

        fun isBetter(candidate: ProbeResult?, currentBest: ProbeResult?): Boolean {
            if (candidate == null) return false
            if (currentBest == null) return true
            if (candidate.ok != currentBest.ok) return candidate.ok
            if (candidate.ok) {
                val candFast = candidate.latencyMs <= FAST_STARTUP_THRESHOLD_MS
                val bestFast = currentBest.latencyMs <= FAST_STARTUP_THRESHOLD_MS
                if (candFast != bestFast) return candFast
                if (candidate.speedKbps != currentBest.speedKbps) {
                    return candidate.speedKbps > currentBest.speedKbps
                }
                return candidate.latencyMs < currentBest.latencyMs
            }
            if (candidate.tooSlow != currentBest.tooSlow) return candidate.tooSlow
            return candidate.speedKbps > currentBest.speedKbps
        }

        fun selectWinner(
            candidates: List<NvpnStrategies.Strategy>,
            scanAll: Boolean,
            progress: ProgressListener?,
            probe: (NvpnStrategies.Strategy) -> ProbeResult
        ): ProbeResult {
            val total = candidates.size
            var best: ProbeResult? = null
            var tested = 0
            var lastErr = "No candidates"
            var anyTooSlow = false

            for (i in candidates.indices) {
                val s = candidates[i]
                progress?.onProgress(i + 1, total, s.shortName)
                val r = probe(s)
                tested++
                if (r.tooSlow) anyTooSlow = true
                if (!r.errorDetail.isNullOrBlank()) {
                    lastErr = r.errorDetail
                }
                if (isBetter(r, best)) {
                    best = r
                }
                if (!scanAll && isFastWinner(r)) {
                    return r.copy(testedCount = tested)
                }
            }

            if (best != null && best.ok) {
                return best.copy(testedCount = tested)
            }
            val fallback = candidates.firstOrNull() ?: NvpnStrategies.defaultStrategy()
            return ProbeResult(
                ok = false,
                tooSlow = anyTooSlow,
                latencyMs = best?.latencyMs ?: 0L,
                speedKbps = best?.speedKbps ?: 0L,
                errorDetail = lastErr,
                strategyId = fallback.id,
                strategyName = fallback.shortName,
                testedCount = tested
            )
        }
    }

    /**
     * Probes either a single strategy or all Top 5 strategies (preferred first) using this
     * process's local `libciadpi.so` instance and stops `libciadpi.so` cleanly when finished.
     */
    fun scanStrategies(
        preferredStrategyId: String?,
        singleStrategyOnly: Boolean,
        scanAll: Boolean,
        progress: ProgressListener? = null
    ): ProbeResult {
        val resolver = NvpnDnsResolver()
        val discoveredVideoHost = AtomicReference<String?>(null)
        val candidates = if (singleStrategyOnly && !preferredStrategyId.isNullOrBlank()) {
            listOf(NvpnStrategies.byId(preferredStrategyId))
        } else {
            NvpnStrategies.orderedWithPreferredFirst(preferredStrategyId)
        }
        return try {
            Policy.selectWinner(candidates, scanAll = scanAll, progress = progress) { strategy ->
                probeSingleStrategy(strategy, resolver, discoveredVideoHost)
            }
        } finally {
            NativeCiadpi.stop()
        }
    }

    private fun probeSingleStrategy(
        strategy: NvpnStrategies.Strategy,
        dnsResolver: NvpnDnsResolver,
        discoveredVideoHost: AtomicReference<String?>
    ): ProbeResult {
        val port = NativeCiadpi.startStrategy(strategy.id)
        if (port <= 0) {
            return ProbeResult(
                ok = false,
                tooSlow = false,
                latencyMs = 0L,
                speedKbps = 0L,
                errorDetail = "Native engine failed to start",
                strategyId = strategy.id,
                strategyName = strategy.shortName
            )
        }
        val client = createSocks5ProbeClient(port, dnsResolver)
        return runFiveEndpointProbe(client, strategy, discoveredVideoHost)
    }

    private fun createSocks5ProbeClient(ciadpiPort: Int, dnsResolver: NvpnDnsResolver): OkHttpClient {
        val okDns = object : Dns {
            override fun lookup(hostname: String): List<InetAddress> =
                dnsResolver.resolveIpv4(hostname)
        }
        return OkHttpClient.Builder()
            .dns(okDns)
            .socketFactory(Socks5LoopbackSocketFactory(ciadpiPort))
            .connectTimeout(5_000, TimeUnit.MILLISECONDS)
            .readTimeout(6_000, TimeUnit.MILLISECONDS)
            .writeTimeout(6_000, TimeUnit.MILLISECONDS)
            .callTimeout(11_000, TimeUnit.MILLISECONDS)
            .build()
    }

    private fun runFiveEndpointProbe(
        client: OkHttpClient,
        strategy: NvpnStrategies.Strategy,
        discoveredVideoHost: AtomicReference<String?>
    ): ProbeResult {
        val hasAuto = strategy.hasAutoGroups()
        var latencyMs = 0L
        var webErr: String? = null
        var webOk = false
        val webAttempts = if (hasAuto) 2 else 1

        // 1. Web probe
        for (a in 0 until webAttempts) {
            val t0 = System.nanoTime()
            try {
                val req = Request.Builder().url(PROBE_LATENCY_URL).get().build()
                client.newCall(req).execute().use { resp ->
                    latencyMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                    if (resp.code == 204 || resp.code == 200) {
                        webOk = true
                    } else {
                        webErr = "Web HTTP ${resp.code}"
                    }
                }
                if (webOk) break
            } catch (e: IOException) {
                latencyMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                webErr = "Web ${e.javaClass.simpleName}"
            }
        }
        if (!webOk) {
            return ProbeResult(false, false, latencyMs, 0L, webErr ?: "Web failed", strategy.id, strategy.shortName)
        }
        if (latencyMs > MAX_LATENCY_MS) {
            return ProbeResult(false, true, latencyMs, 0L, "Latency $latencyMs ms", strategy.id, strategy.shortName)
        }

        // 2. Innertube API probe
        try {
            client.newCall(Request.Builder().url(PROBE_API_URL).get().build()).execute().use { resp ->
                if (resp.code != 204 && resp.code != 200) {
                    return ProbeResult(false, false, latencyMs, 0L, "API HTTP ${resp.code}", strategy.id, strategy.shortName)
                }
            }
        } catch (e: IOException) {
            return ProbeResult(false, false, latencyMs, 0L, "API ${e.javaClass.simpleName}", strategy.id, strategy.shortName)
        }

        // 3. Thumbnail CDN throughput probe
        val m0 = System.nanoTime()
        var totalBytes = 0L
        val thumbElapsedMs: Long
        try {
            client.newCall(Request.Builder().url(PROBE_MEDIA_URL).get().build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    return ProbeResult(false, false, latencyMs, 0L, "Media HTTP ${resp.code}", strategy.id, strategy.shortName)
                }
                val body = resp.body
                    ?: return ProbeResult(false, false, latencyMs, 0L, "Empty media body", strategy.id, strategy.shortName)
                val buf = ByteArray(8192)
                body.byteStream().use { input ->
                    while (true) {
                        val n = input.read(buf)
                        if (n == -1) break
                        totalBytes += n
                        val elapsed = (System.nanoTime() - m0) / 1_000_000L
                        if (elapsed > MAX_MEDIA_ELAPSED_MS) {
                            val kbps = (totalBytes * 1000L) / (elapsed.coerceAtLeast(1L) * 1024L)
                            return ProbeResult(false, true, latencyMs, kbps, "Media timeout", strategy.id, strategy.shortName)
                        }
                    }
                }
            }
            thumbElapsedMs = ((System.nanoTime() - m0) / 1_000_000L).coerceAtLeast(1L)
        } catch (e: IOException) {
            return ProbeResult(false, false, latencyMs, 0L, "Media ${e.javaClass.simpleName}", strategy.id, strategy.shortName)
        }
        if (totalBytes <= 0L) {
            return ProbeResult(false, false, latencyMs, 0L, "Zero bytes", strategy.id, strategy.shortName)
        }
        val thumbSpeedKbps = (totalBytes * 1000L) / (thumbElapsedMs * 1024L)
        if (thumbElapsedMs > MAX_MEDIA_ELAPSED_MS || thumbSpeedKbps < MIN_SPEED_KBPS) {
            return ProbeResult(false, true, latencyMs, thumbSpeedKbps, "Too slow: $thumbSpeedKbps KB/s", strategy.id, strategy.shortName)
        }

        // 4. Live GGC discovery + handshake probe
        var videoHost = discoveredVideoHost.get()
        if (videoHost.isNullOrBlank()) {
            videoHost = discoverVideoHost(client)
            discoveredVideoHost.compareAndSet(null, videoHost)
            videoHost = discoveredVideoHost.get() ?: VIDEO_HOST_FALLBACK
        }
        val ggcAttempts = if (hasAuto) 3 else 1
        var ggcOk = false
        var ggcErr: String? = null
        val ggcStart = System.nanoTime()
        for (a in 0 until ggcAttempts) {
            try {
                client.newCall(Request.Builder().url("https://$videoHost/generate_204").get().build())
                    .execute().use { resp ->
                        if (resp.code in 200..499) {
                            ggcOk = true
                        } else {
                            ggcErr = "Video CDN HTTP ${resp.code}"
                        }
                    }
                if (ggcOk) break
            } catch (e: IOException) {
                ggcErr = "Video CDN ${e.javaClass.simpleName}"
            }
        }
        val ggcPingMs = ((System.nanoTime() - ggcStart) / 1_000_000L).coerceAtLeast(1L)
        if (!ggcOk) {
            return ProbeResult(false, false, maxOf(latencyMs, ggcPingMs), 0L, ggcErr ?: "Video CDN failed", strategy.id, strategy.shortName)
        }
        val effectiveLatency = maxOf(latencyMs, ggcPingMs)

        // 5. 64 KiB POST crossing the 16-20 KiB TSPU behavioural freeze wall
        val postAttempts = if (hasAuto) 2 else 1
        var postOk = false
        var postErr: String? = null
        var videoElapsedMs = 1L
        for (a in 0 until postAttempts) {
            val v0 = System.nanoTime()
            try {
                val payload = VIDEO_PROBE_PAYLOAD.toRequestBody(OCTET_STREAM)
                client.newCall(Request.Builder().url("https://$videoHost/videoplayback").post(payload).build())
                    .execute().use { resp ->
                        videoElapsedMs = ((System.nanoTime() - v0) / 1_000_000L).coerceAtLeast(1L)
                        if (resp.code in 200..499) {
                            postOk = true
                        } else {
                            postErr = "Video CDN POST HTTP ${resp.code}"
                        }
                    }
                if (postOk) break
            } catch (e: IOException) {
                videoElapsedMs = ((System.nanoTime() - v0) / 1_000_000L).coerceAtLeast(1L)
                postErr = "Video CDN POST ${e.javaClass.simpleName}"
            }
        }
        if (!postOk) {
            return ProbeResult(false, false, effectiveLatency, 0L, postErr ?: "Video CDN POST failed", strategy.id, strategy.shortName)
        }
        val videoSpeedKbps = (VIDEO_PROBE_POST_BYTES * 1000L) / (videoElapsedMs * 1024L)
        if (videoElapsedMs > MAX_MEDIA_ELAPSED_MS || videoSpeedKbps < MIN_SPEED_KBPS) {
            return ProbeResult(false, true, effectiveLatency, videoSpeedKbps, "Video CDN slow: $videoSpeedKbps KB/s", strategy.id, strategy.shortName)
        }

        val effectiveSpeed = minOf(thumbSpeedKbps, videoSpeedKbps)
        return ProbeResult(true, false, effectiveLatency, effectiveSpeed, null, strategy.id, strategy.shortName)
    }

    private fun discoverVideoHost(client: OkHttpClient): String {
        return try {
            val req = Request.Builder()
                .url(WATCH_DISCOVERY_URL)
                .header("User-Agent", MOBILE_UA)
                .get()
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body ?: return VIDEO_HOST_FALLBACK
                val buf = ByteArray(8192)
                val out = ByteArrayOutputStream()
                body.byteStream().use { input ->
                    while (out.size() < WATCH_MAX_READ_BYTES) {
                        val n = input.read(buf)
                        if (n == -1) break
                        out.write(buf, 0, minOf(n, WATCH_MAX_READ_BYTES - out.size()))
                    }
                }
                extractGoogleVideoHost(String(out.toByteArray(), StandardCharsets.ISO_8859_1))
                    ?: VIDEO_HOST_FALLBACK
            }
        } catch (_: IOException) {
            VIDEO_HOST_FALLBACK
        }
    }

    /** Minimal IP-addressed SOCKS5 SocketFactory routing probe sockets to local ciadpi. */
    private class Socks5LoopbackSocketFactory(private val proxyPort: Int) : SocketFactory() {
        override fun createSocket(): Socket = Socks5Socket(proxyPort)
        override fun createSocket(host: String, port: Int): Socket =
            Socks5Socket(proxyPort).apply { connect(InetSocketAddress(host, port)) }

        override fun createSocket(host: String, port: Int, localHost: InetAddress, localPort: Int): Socket =
            Socks5Socket(proxyPort).apply {
                bind(InetSocketAddress(localHost, localPort))
                connect(InetSocketAddress(host, port))
            }

        override fun createSocket(host: InetAddress, port: Int): Socket =
            Socks5Socket(proxyPort).apply { connect(InetSocketAddress(host, port)) }

        override fun createSocket(address: InetAddress, port: Int, localAddress: InetAddress, localPort: Int): Socket =
            Socks5Socket(proxyPort).apply {
                bind(InetSocketAddress(localAddress, localPort))
                connect(InetSocketAddress(address, port))
            }
    }

    private class Socks5Socket(private val proxyPort: Int) : Socket() {
        override fun connect(endpoint: SocketAddress) = connect(endpoint, 0)

        override fun connect(endpoint: SocketAddress, timeout: Int) {
            val isa = endpoint as? InetSocketAddress ?: run {
                super.connect(endpoint, timeout)
                return
            }
            val targetAddr = isa.address ?: InetAddress.getByName(isa.hostString)
            val ip = targetAddr.address
            super.connect(InetSocketAddress(InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)), proxyPort), timeout)
            val savedTimeout = soTimeout
            soTimeout = 5_000
            try {
                val out = outputStream
                val input = inputStream
                out.write(byteArrayOf(0x05, 0x01, 0x00))
                out.flush()
                val greet = ByteArray(2)
                readFully(input, greet)
                if (greet[0] != 0x05.toByte() || greet[1] != 0x00.toByte()) {
                    throw IOException("SOCKS5 greeting rejected")
                }
                val atyp: Byte = if (ip.size == 4) 0x01 else 0x04
                val req = ByteArray(4 + ip.size + 2)
                req[0] = 0x05
                req[1] = 0x01
                req[2] = 0x00
                req[3] = atyp
                System.arraycopy(ip, 0, req, 4, ip.size)
                req[4 + ip.size] = ((isa.port ushr 8) and 0xFF).toByte()
                req[5 + ip.size] = (isa.port and 0xFF).toByte()
                out.write(req)
                out.flush()
                val hdr = ByteArray(4)
                readFully(input, hdr)
                if (hdr[0] != 0x05.toByte() || hdr[1] != 0x00.toByte()) {
                    throw IOException("SOCKS5 CONNECT failed: rep=${hdr[1].toInt() and 0xFF}")
                }
                val skipLen = when (hdr[3].toInt() and 0xFF) {
                    0x01 -> 4 + 2
                    0x04 -> 16 + 2
                    0x03 -> {
                        val b = ByteArray(1)
                        readFully(input, b)
                        (b[0].toInt() and 0xFF) + 2
                    }
                    else -> throw IOException("SOCKS5 unknown ATYP")
                }
                readFully(input, ByteArray(skipLen))
            } finally {
                soTimeout = savedTimeout
            }
        }

        private fun readFully(input: InputStream, buf: ByteArray) {
            var total = 0
            while (total < buf.size) {
                val n = input.read(buf, total, buf.size - total)
                if (n < 0) throw EOFException("Unexpected EOF during SOCKS5 handshake")
                total += n
            }
        }
    }
}
