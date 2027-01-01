package io.github.bananamanoficcialchild.nvpn.nekoray

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * NekoRay-style latency tester supporting:
 * 1. Fast TCP Ping (`testTcpPing`) — direct TCP connect RTT to server:port.
 * 2. Real URL Test (`testUrlLatency`) — spins up a short-lived ephemeral `libsingbox.so` instance
 *    and performs an HTTP `generate_204` request through the actual proxy protocol (VLESS/REALITY,
 *    Hysteria2, WireGuard, Trojan, Chains, etc.) to measure real end-to-end RTT.
 */
object NekoLatencyTester {
    const val RESULT_FAILED = -2

    fun testTcpPing(profile: ProxyProfile, timeoutMs: Int = 3500): Int {
        if (profile.type == ProfileType.BUILTIN_ANTIDPI) {
            return testTcpHostPort("94.140.14.14", 443, timeoutMs)
        }
        if (profile.server.isBlank() || profile.port !in 1..65535) return RESULT_FAILED
        return testTcpHostPort(profile.server, profile.port, timeoutMs)
    }

    private fun testTcpHostPort(host: String, port: Int, timeoutMs: Int): Int {
        val start = System.nanoTime()
        return try {
            Socket().use { s ->
                s.connect(InetSocketAddress(host, port), timeoutMs)
            }
            val elapsedMs = ((System.nanoTime() - start) / 1_000_000L).toInt().coerceAtLeast(1)
            elapsedMs
        } catch (_: Throwable) {
            RESULT_FAILED
        }
    }

    fun testUrlLatency(
        context: Context,
        profile: ProxyProfile,
        allProfiles: List<ProxyProfile>,
        coreSettings: NekoCoreSettings,
        timeoutMs: Int = 6000
    ): Int {
        if (profile.type == ProfileType.BUILTIN_ANTIDPI) {
            return testDirectHttpUrl(coreSettings.urlTestUrl, timeoutMs)
        }
        val binary = SingBoxEngine.resolveBinary(context)
            ?: return testTcpPing(profile, timeoutMs)

        val ephemeralPort = allocateFreePort()
        if (ephemeralPort <= 0) return RESULT_FAILED

        val cfgFile = File(context.cacheDir, "nvpn-urltest-${profile.id.take(8)}-$ephemeralPort.json")
        var proc: Process? = null
        return try {
            val json = SingBoxConfigGenerator.generate(
                profile = profile,
                options = SingBoxConfigGenerator.BuildOptions(
                    socksPort = ephemeralPort,
                    dnsPort = 0,
                    clashApiPort = 0,
                    antiDpiSocksPort = 0,
                    allProfiles = allProfiles,
                    coreSettings = coreSettings,
                    logLevel = "error",
                    urlTestOnly = true
                )
            )
            cfgFile.writeText(json)

            proc = ProcessBuilder(binary.absolutePath, "run", "-c", cfgFile.absolutePath, "--disable-color")
                .directory(context.filesDir)
                .redirectErrorStream(true)
                .start()

            // Wait up to 2.5s for ephemeral port to listen
            val waitDeadline = System.currentTimeMillis() + 2500L
            var ready = false
            while (System.currentTimeMillis() < waitDeadline) {
                if (!proc.isAlive) break
                try {
                    Socket().use { s ->
                        s.connect(InetSocketAddress("127.0.0.1", ephemeralPort), 100)
                        ready = true
                    }
                    break
                } catch (_: Throwable) {
                    Thread.sleep(40)
                }
            }
            if (!ready) return RESULT_FAILED

            val testUrl = coreSettings.urlTestUrl.ifBlank { "https://www.gstatic.com/generate_204" }
            val proxy = Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", ephemeralPort))
            val start = System.nanoTime()
            val conn = (URL(testUrl).openConnection(proxy) as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "NVPN/2.0")
            }
            val code = conn.responseCode
            conn.disconnect()
            if (code in 200..399) {
                ((System.nanoTime() - start) / 1_000_000L).toInt().coerceAtLeast(1)
            } else {
                RESULT_FAILED
            }
        } catch (_: Throwable) {
            RESULT_FAILED
        } finally {
            try {
                proc?.destroy()
                if (proc != null && !proc.waitFor(400, TimeUnit.MILLISECONDS)) {
                    proc.destroyForcibly()
                }
            } catch (_: Throwable) {
            }
            cfgFile.delete()
        }
    }

    private fun testDirectHttpUrl(url: String, timeoutMs: Int): Int {
        val target = url.ifBlank { "https://www.gstatic.com/generate_204" }
        val start = System.nanoTime()
        return try {
            val conn = (URL(target).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = false
            }
            val code = conn.responseCode
            conn.disconnect()
            if (code in 200..399) {
                ((System.nanoTime() - start) / 1_000_000L).toInt().coerceAtLeast(1)
            } else {
                RESULT_FAILED
            }
        } catch (_: Throwable) {
            RESULT_FAILED
        }
    }

    suspend fun batchTest(
        context: Context,
        targets: List<ProxyProfile>,
        allProfiles: List<ProxyProfile>,
        coreSettings: NekoCoreSettings,
        useUrlTest: Boolean,
        concurrency: Int = if (useUrlTest) 3 else 8,
        onResult: (profileId: String, latencyMs: Int) -> Unit
    ) = withContext(Dispatchers.IO) {
        val sem = Semaphore(concurrency.coerceAtLeast(1))
        coroutineScope {
            targets.map { profile ->
                async {
                    sem.withPermit {
                        val ms = if (useUrlTest) {
                            testUrlLatency(context, profile, allProfiles, coreSettings)
                        } else {
                            testTcpPing(profile)
                        }
                        onResult(profile.id, ms)
                    }
                }
            }.awaitAll()
        }
    }

    fun allocateFreePort(): Int {
        return try {
            ServerSocket(0).use { it.localPort }
        } catch (_: Throwable) {
            -1
        }
    }
}
