package io.github.bananamanoficcialchild.nvpn.nekoray

import android.content.Context
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.util.concurrent.TimeUnit

/**
 * Manages the bundled official `libsingbox.so` (SagerNet/sing-box 1.14+) executable binary
 * extracted by Android into `applicationInfo.nativeLibraryDir`.
 *
 * Features:
 * - Pre-flight `sing-box check -c <config>` validation before launching.
 * - Live thread-safe ring buffer of core stdout/stderr logs (`logs` StateFlow, max 300 lines).
 * - Readiness wait until local mixed SOCKS5 port accepts connections.
 * - Clash API client (`127.0.0.1:<clashPort>/connections`) for NekoRay's Live Connections tab.
 */
object SingBoxEngine {
    private const val TAG = "NVPN-SingBox"
    private const val MAX_LOG_LINES = 300

    private val lock = Any()
    private var process: Process? = null
    private var logThread: Thread? = null

    private val logLines = ArrayDeque<String>(MAX_LOG_LINES)
    private val _logs = MutableStateFlow<List<String>>(emptyList())
    val logs: StateFlow<List<String>> = _logs.asStateFlow()

    fun resolveBinary(context: Context): File? {
        val nativeDir = context.applicationInfo?.nativeLibraryDir ?: return null
        val file = File(nativeDir, "libsingbox.so")
        return if (file.exists() && file.canExecute()) file else null
    }

    fun isAvailable(context: Context): Boolean = resolveBinary(context) != null

    fun appendLog(line: String) {
        synchronized(logLines) {
            if (logLines.size >= MAX_LOG_LINES) {
                logLines.removeFirst()
            }
            logLines.addLast(line)
            _logs.value = logLines.toList()
        }
    }

    fun clearLogs() {
        synchronized(logLines) {
            logLines.clear()
            _logs.value = emptyList()
        }
    }

    fun checkConfig(binary: File, configFile: File): Pair<Boolean, String> {
        return try {
            val proc = ProcessBuilder(binary.absolutePath, "check", "-c", configFile.absolutePath)
                .redirectErrorStream(true)
                .start()
            val output = proc.inputStream.bufferedReader().use { it.readText() }.trim()
            val finished = proc.waitFor(8, TimeUnit.SECONDS)
            if (!finished) {
                proc.destroyForcibly()
                false to "sing-box check timed out"
            } else {
                (proc.exitValue() == 0) to output
            }
        } catch (t: Throwable) {
            false to (t.message ?: "sing-box check error")
        }
    }

    fun start(
        context: Context,
        configJson: String,
        socksPort: Int
    ): Pair<Boolean, String?> {
        val binary = resolveBinary(context)
            ?: return false to "libsingbox.so binary is missing or not executable on this device"

        val cfgFile = File(context.cacheDir, "nvpn-singbox.json")
        cfgFile.writeText(configJson)

        val (valid, checkOut) = checkConfig(binary, cfgFile)
        if (!valid) {
            appendLog("[check FAILED] $checkOut")
            Log.e(TAG, "sing-box config check failed: $checkOut")
            return false to "Invalid sing-box config: ${checkOut.take(240)}"
        }

        synchronized(lock) {
            stopLocked()
            appendLog("[NVPN] Starting sing-box on 127.0.0.1:$socksPort...")
            val proc = ProcessBuilder(
                binary.absolutePath,
                "run",
                "-c",
                cfgFile.absolutePath,
                "--disable-color"
            )
                .directory(context.filesDir)
                .redirectErrorStream(true)
                .start()
            process = proc

            val reader = Thread({
                try {
                    BufferedReader(InputStreamReader(proc.inputStream)).use { br ->
                        var line: String?
                        while (br.readLine().also { line = it } != null) {
                            val text = line!!.trim()
                            if (text.isNotEmpty()) {
                                appendLog(text)
                                Log.d(TAG, text)
                            }
                        }
                    }
                } catch (_: Throwable) {
                }
            }, "nvpn-singbox-logs").apply { isDaemon = true }
            logThread = reader
            reader.start()
        }

        // Wait up to 4 seconds for sing-box's mixed SOCKS5 inbound to start listening.
        val deadline = System.currentTimeMillis() + 4000L
        while (System.currentTimeMillis() < deadline) {
            val p = synchronized(lock) { process }
            if (p == null || !p.isAlive) {
                val tail = _logs.value.takeLast(5).joinToString(" | ")
                return false to "sing-box exited early: ${tail.ifBlank { "exit code ${p?.exitValue()}" }}"
            }
            if (isTcpListening("127.0.0.1", socksPort)) {
                appendLog("[NVPN] sing-box listening on 127.0.0.1:$socksPort")
                return true to null
            }
            try {
                Thread.sleep(60)
            } catch (_: InterruptedException) {
                break
            }
        }
        stop()
        return false to "Timed out waiting for sing-box SOCKS5 port $socksPort"
    }

    fun isRunning(): Boolean = synchronized(lock) { process?.isAlive == true }

    fun stop() {
        synchronized(lock) {
            stopLocked()
        }
    }

    private fun stopLocked() {
        val p = process
        process = null
        if (p != null) {
            try {
                p.destroy()
                if (!p.waitFor(1200, TimeUnit.MILLISECONDS)) {
                    p.destroyForcibly()
                }
            } catch (_: Throwable) {
                try {
                    p.destroyForcibly()
                } catch (_: Throwable) {
                }
            }
            appendLog("[NVPN] sing-box stopped")
        }
        logThread = null
    }

    fun fetchLiveConnections(clashApiPort: Int): List<LiveConnectionInfo> {
        if (clashApiPort <= 0) return emptyList()
        return try {
            val conn = (URL("http://127.0.0.1:$clashApiPort/connections").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 1500
                readTimeout = 1500
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                conn.disconnect()
                return emptyList()
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            parseClashConnectionsJson(body)
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun parseClashConnectionsJson(json: String): List<LiveConnectionInfo> {
        val root = JSONObject(json)
        val arr = root.optJSONArray("connections") ?: return emptyList()
        val out = mutableListOf<LiveConnectionInfo>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val meta = o.optJSONObject("metadata") ?: JSONObject()
            val host = meta.optString("host").ifBlank { meta.optString("destinationIP") }
            val dstPort = meta.optString("destinationPort")
            val dest = if (dstPort.isNotBlank()) "$host:$dstPort" else host
            val chains = o.optJSONArray("chains")
            val outbound = if (chains != null && chains.length() > 0) chains.optString(0) else ""
            out.add(
                LiveConnectionInfo(
                    id = o.optString("id"),
                    destination = dest.ifBlank { "unknown" },
                    network = meta.optString("network", "tcp").uppercase(),
                    rule = o.optString("rule", ""),
                    outbound = outbound,
                    uploadBytes = o.optLong("upload", 0L),
                    downloadBytes = o.optLong("download", 0L)
                )
            )
        }
        return out
    }

    fun closeAllConnections(clashApiPort: Int): Boolean {
        if (clashApiPort <= 0) return false
        return try {
            val conn = (URL("http://127.0.0.1:$clashApiPort/connections").openConnection() as HttpURLConnection).apply {
                requestMethod = "DELETE"
                connectTimeout = 1500
                readTimeout = 1500
            }
            val ok = conn.responseCode in 200..299
            conn.disconnect()
            ok
        } catch (_: Throwable) {
            false
        }
    }

    private fun isTcpListening(host: String, port: Int): Boolean {
        return try {
            Socket().use { s ->
                s.connect(InetSocketAddress(host, port), 150)
                true
            }
        } catch (_: Throwable) {
            false
        }
    }
}
