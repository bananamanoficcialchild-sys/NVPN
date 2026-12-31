package io.github.bananamanoficcialchild.nvpn.core

import java.util.concurrent.atomic.AtomicReference

/**
 * JNI lifecycle wrapper for the embedded native libciadpi.so (hufrea/byedpi @ 306b65d4, MIT)
 * DPI bypass engine. Binds strictly to ephemeral loopback (127.0.0.1:0) and invokes the
 * registered SocketProtector (VpnService.protect(fd)) on every outbound socket before connect()
 * so routing loops can never occur even under Always-on / Lockdown VPN.
 */
object NativeCiadpi {
    private const val TAG = "NVPN-ciadpi"

    fun interface SocketProtector {
        fun protect(fd: Int): Boolean
    }

    private val protectorRef = AtomicReference<SocketProtector?>(null)

    @Volatile
    private var available: Boolean = false

    @Volatile
    private var activePort: Int = -1

    @Volatile
    private var activeStrategyId: String = NvpnStrategies.defaultStrategy().id

    @Volatile
    private var activeArgs: Array<String> = NvpnStrategies.defaultStrategy().toArgsArray()

    private var loopThread: Thread? = null

    init {
        available = try {
            System.loadLibrary("ciadpi")
            true
        } catch (e: UnsatisfiedLinkError) {
            safeLog("libciadpi.so unavailable: ${e.message}")
            false
        }
    }

    @JvmStatic
    private external fun nativeSetProtectEnabled(enabled: Boolean)

    @JvmStatic
    private external fun nativeCreateSocket(args: Array<String>): Int

    @JvmStatic
    private external fun nativeStartLoop(): Int

    @JvmStatic
    private external fun nativeStop()

    @JvmStatic
    private external fun nativeProbeInboundTtl(ipv4: String): Int

    /** Called directly from native extend.c:socket_mod() via JNI_OnLoad cached method ID. */
    @JvmStatic
    fun protectSocketFromNative(fd: Int): Boolean {
        val protector = protectorRef.get() ?: return true
        return try {
            protector.protect(fd)
        } catch (t: Throwable) {
            safeLog("protectSocketFromNative(fd=$fd) failed: ${t.message}")
            false
        }
    }

    fun setSocketProtector(protector: SocketProtector?) {
        protectorRef.set(protector)
        if (available) {
            try {
                nativeSetProtectEnabled(protector != null)
            } catch (t: Throwable) {
                safeLog("nativeSetProtectEnabled failed: ${t.message}")
            }
        }
    }

    fun isAvailable(): Boolean = available

    fun getActivePort(): Int = activePort

    fun isRunning(): Boolean = activePort > 0

    fun getActiveStrategyId(): String = activeStrategyId

    fun probeInboundTtl(ipv4: String): Int {
        if (!available || ipv4.isBlank()) return -1
        return try {
            nativeProbeInboundTtl(ipv4)
        } catch (t: Throwable) {
            safeLog("probeInboundTtl failed: ${t.message}")
            -1
        }
    }

    @Synchronized
    fun startStrategy(strategyId: String): Int {
        val strategy = NvpnStrategies.byId(strategyId)
        activeStrategyId = strategy.id
        return startWithArgs(strategy.toArgsArray())
    }

    @Synchronized
    fun startWithArgs(args: Array<String>): Int {
        if (!available) return -1
        if (activePort > 0) {
            stopLocked()
        }
        val effective = if (args.isNotEmpty()) args else NvpnStrategies.defaultStrategy().toArgsArray()
        val port = try {
            nativeCreateSocket(effective)
        } catch (t: Throwable) {
            safeLog("nativeCreateSocket failed: ${t.message}")
            return -1
        }
        if (port <= 0) {
            safeLog("nativeCreateSocket returned invalid port: $port")
            return -1
        }
        activeArgs = effective.copyOf()
        activePort = port
        val t = Thread({
            try {
                nativeStartLoop()
            } catch (err: Throwable) {
                safeLog("nativeStartLoop error: ${err.message}")
            } finally {
                activePort = -1
            }
        }, "nvpn-ciadpi-loop")
        t.isDaemon = true
        loopThread = t
        t.start()
        safeLog("NativeCiadpi started on 127.0.0.1:$port (strategy=$activeStrategyId)")
        return port
    }

    @Synchronized
    fun stop() {
        stopLocked()
        safeLog("NativeCiadpi stopped")
    }

    private fun stopLocked() {
        val t = loopThread
        val port = activePort
        if (port <= 0 && (t == null || !t.isAlive)) {
            activePort = -1
            loopThread = null
            return
        }
        try {
            nativeStop()
        } catch (tErr: Throwable) {
            safeLog("nativeStop error: ${tErr.message}")
        }
        if (t != null && t !== Thread.currentThread()) {
            try {
                t.join(2500)
            } catch (ie: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }
        loopThread = null
        activePort = -1
    }

    private fun safeLog(msg: String) {
        try {
            android.util.Log.i(TAG, msg)
        } catch (_: Throwable) {
            println("[$TAG] $msg")
        }
    }
}
