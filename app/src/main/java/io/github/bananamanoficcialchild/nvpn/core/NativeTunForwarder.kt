package io.github.bananamanoficcialchild.nvpn.core

import java.io.File

/**
 * JNI wrapper for libhev-socks5-tunnel.so (heiher/hev-socks5-tunnel @ 2.21.0, MIT) patched
 * with NVPN's async UDP:53 / virtual TCP:53 local DNS intercept and clean QUIC UDP:443 drop.
 *
 * Native method names are registered via JNI_OnLoad in patched src/hev-jni.c.
 */
object NativeTunForwarder {
    private const val TAG = "NVPN-tun"

    @Volatile
    private var available: Boolean = false

    init {
        available = try {
            System.loadLibrary("hev-socks5-tunnel")
            true
        } catch (e: UnsatisfiedLinkError) {
            safeLog("libhev-socks5-tunnel.so unavailable: ${e.message}")
            false
        }
    }

    @JvmStatic
    private external fun TProxyStartService(configPath: String, fd: Int): Boolean

    @JvmStatic
    private external fun TProxyStopService(): Boolean

    @JvmStatic
    private external fun TProxyIsRunning(): Boolean

    @JvmStatic
    private external fun TProxyGetStats(): LongArray

    @JvmStatic
    private external fun TProxySetDnsPort(port: Int)

    @JvmStatic
    private external fun TProxySetDropNonDnsUdp(drop: Boolean)

    data class TrafficStats(
        val txPackets: Long,
        val txBytes: Long,
        val rxPackets: Long,
        val rxBytes: Long
    )

    fun isAvailable(): Boolean = available

    fun isRunning(): Boolean {
        if (!available) return false
        return try {
            TProxyIsRunning()
        } catch (_: Throwable) {
            false
        }
    }

    fun setLocalDnsPort(dnsPort: Int) {
        if (!available) return
        try {
            TProxySetDnsPort(dnsPort)
        } catch (t: Throwable) {
            safeLog("TProxySetDnsPort failed: ${t.message}")
        }
    }

    fun buildTunnelConfigYaml(
        mtu: Int,
        tunIpv4: String,
        socksHost: String,
        socksPort: Int
    ): String = """
tunnel:
  mtu: $mtu
  ipv4: $tunIpv4
  icmp: 'reply'

socks5:
  port: $socksPort
  address: $socksHost
  udp: 'udp'
  pipeline: false

misc:
  task-stack-size: 81920
  tcp-buffer-size: 65536
  connect-timeout: 8000
  tcp-read-write-timeout: 300000
  log-level: warn
""".trimIndent() + "\n"

    @Synchronized
    fun start(configFile: File, tunFd: Int, dnsPort: Int, dropNonDnsUdp: Boolean = true): Boolean {
        if (!available || tunFd < 0) return false
        return try {
            TProxySetDnsPort(dnsPort)
            TProxySetDropNonDnsUdp(dropNonDnsUdp)
            val ok = TProxyStartService(configFile.absolutePath, tunFd)
            safeLog("hev-socks5-tunnel started=$ok (fd=$tunFd, dnsPort=$dnsPort, dropNonDnsUdp=$dropNonDnsUdp)")
            ok
        } catch (t: Throwable) {
            safeLog("TProxyStartService failed: ${t.message}")
            false
        }
    }

    @Synchronized
    fun stop(): Boolean {
        if (!available) return false
        return try {
            val ok = TProxyStopService()
            TProxySetDnsPort(0)
            TProxySetDropNonDnsUdp(false)
            safeLog("hev-socks5-tunnel stopped=$ok")
            ok
        } catch (t: Throwable) {
            safeLog("TProxyStopService failed: ${t.message}")
            false
        }
    }

    fun getStats(): TrafficStats {
        if (!available) return TrafficStats(0, 0, 0, 0)
        return try {
            val arr = TProxyGetStats()
            if (arr.size >= 4) {
                TrafficStats(arr[0], arr[1], arr[2], arr[3])
            } else {
                TrafficStats(0, 0, 0, 0)
            }
        } catch (_: Throwable) {
            TrafficStats(0, 0, 0, 0)
        }
    }

    private fun safeLog(msg: String) {
        try {
            android.util.Log.i(TAG, msg)
        } catch (_: Throwable) {
            println("[$TAG] $msg")
        }
    }
}
