package io.github.bananamanoficcialchild.nvpn.vpn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import io.github.bananamanoficcialchild.nvpn.R
import io.github.bananamanoficcialchild.nvpn.core.AppRoutingPolicy
import io.github.bananamanoficcialchild.nvpn.core.NativeCiadpi
import io.github.bananamanoficcialchild.nvpn.core.NativeTunForwarder
import io.github.bananamanoficcialchild.nvpn.core.NetworkSignaturePolicy
import io.github.bananamanoficcialchild.nvpn.core.NvpnPrefs
import io.github.bananamanoficcialchild.nvpn.core.NvpnStrategies
import io.github.bananamanoficcialchild.nvpn.dns.NvpnDnsProxy
import io.github.bananamanoficcialchild.nvpn.dns.NvpnDnsResolver
import io.github.bananamanoficcialchild.nvpn.nekoray.NekoLatencyTester
import io.github.bananamanoficcialchild.nvpn.nekoray.NekoRepository
import io.github.bananamanoficcialchild.nvpn.nekoray.ProfileType
import io.github.bananamanoficcialchild.nvpn.nekoray.SingBoxConfigGenerator
import io.github.bananamanoficcialchild.nvpn.nekoray.SingBoxEngine
import io.github.bananamanoficcialchild.nvpn.ui.MainActivity
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Zero-root Android VpnService for NVPN supporting three seamless tunnel engines:
 *
 * 1. **Built-in Anti-Block (Zero-Server DPI Bypass)**:
 *    - `libciadpi.so` (verified Russian cellular strategies, `VpnService.protect(fd)` per outbound socket)
 *    - `NvpnDnsProxy` (DoH -> DoT -> TCP:53 cascade, AAAA/HTTPS suppressed)
 *    - `libhev-socks5-tunnel.so` with `dropNonDnsUdp = true` (clean QUIC drop for `ciadpi -U`).
 *
 * 2. **NekoRay / NekoBox Full VPN (`libsingbox.so` 1.14+)**:
 *    - VLESS/REALITY, VMess, Trojan, Shadowsocks, Hysteria2, TUIC, WireGuard, AnyTLS, SOCKS, HTTP,
 *      SSH, Proxy Chains, Mavix VPN & Telegram bot subscriptions, Custom Outbounds/Configs.
 *    - Full TCP + UDP relay via `libhev-socks5-tunnel.so` with `dropNonDnsUdp = false`, split DNS
 *      via `sing-box` `dns-in`, and live Clash API connection inspector.
 *    - NVPN itself is always excluded via `addDisallowedApplication(packageName)` so child
 *      `libsingbox.so` outbound sockets bypass the TUN automatically with zero loops.
 *
 * 3. **Hybrid Anti-DPI-Shielded VPN**:
 *    - Runs BOTH `libciadpi.so` AND `libsingbox.so`, detouring the imported VPN server through
 *      `127.0.0.1:<ciadpiPort>` so even DPI-throttled/blocked VPN servers connect cleanly!
 */
class NvpnVpnService : VpnService() {
    companion object {
        private const val TAG = "NVPN-VpnService"
        const val ACTION_CONNECT = "io.github.bananamanoficcialchild.nvpn.ACTION_CONNECT"
        const val ACTION_DISCONNECT = "io.github.bananamanoficcialchild.nvpn.ACTION_DISCONNECT"
        const val ACTION_RELOAD = "io.github.bananamanoficcialchild.nvpn.ACTION_RELOAD"
        const val ACTION_SWITCH_STRATEGY = "io.github.bananamanoficcialchild.nvpn.ACTION_SWITCH_STRATEGY"
        const val EXTRA_STRATEGY_ID = "strategy_id"

        private const val NOTIFICATION_CHANNEL_ID = "nvpn_tunnel_channel"
        private const val NOTIFICATION_ID = 7001

        private const val TUN_IPV4 = "10.111.222.1"
        private const val TUN_DNS_IPV4 = "10.111.222.2"
        private const val TUN_PREFIX = 30
        private const val TUN_MTU = 8500

        private val sessionGen = AtomicLong(0L)

        fun startVpn(context: Context) {
            val cur = NvpnState.state.value.connectionState
            if (cur == NvpnState.ConnectionState.DISCONNECTED || cur == NvpnState.ConnectionState.ERROR) {
                NvpnState.update { it.copy(connectionState = NvpnState.ConnectionState.CONNECTING, lastError = null) }
            }
            val intent = Intent(context, NvpnVpnService::class.java).setAction(ACTION_CONNECT)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopVpn(context: Context) {
            sessionGen.incrementAndGet()
            val cur = NvpnState.state.value.connectionState
            if (cur != NvpnState.ConnectionState.DISCONNECTED && cur != NvpnState.ConnectionState.ERROR) {
                NvpnState.update { it.copy(connectionState = NvpnState.ConnectionState.DISCONNECTING) }
            }
            val intent = Intent(context, NvpnVpnService::class.java).setAction(ACTION_DISCONNECT)
            context.startService(intent)
        }

        fun reloadVpnIfRunning(context: Context) {
            if (!NvpnState.isConnectedOrConnecting()) return
            NvpnState.update { it.copy(connectionState = NvpnState.ConnectionState.RELOADING, lastError = null) }
            val intent = Intent(context, NvpnVpnService::class.java).setAction(ACTION_RELOAD)
            context.startService(intent)
        }

        fun switchStrategyIfRunning(context: Context, strategyId: String) {
            NvpnPrefs.setStrategyId(context, strategyId)
            NvpnState.update { it.copy(activeStrategyId = NvpnStrategies.byId(strategyId).id) }
            if (!NvpnState.isConnectedOrConnecting()) return
            NvpnState.update { it.copy(connectionState = NvpnState.ConnectionState.RELOADING, lastError = null) }
            val intent = Intent(context, NvpnVpnService::class.java)
                .setAction(ACTION_SWITCH_STRATEGY)
                .putExtra(EXTRA_STRATEGY_ID, strategyId)
            context.startService(intent)
        }
    }

    private val worker: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "nvpn-vpn-worker").apply { isDaemon = true }
    }
    private val stopExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "nvpn-vpn-stop").apply { isDaemon = true }
    }
    private val stateLock = Any()
    @Volatile
    private var tunInterface: ParcelFileDescriptor? = null
    @Volatile
    private var dnsProxy: NvpnDnsProxy? = null
    @Volatile
    private var statsTask: ScheduledFuture<*>? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_CONNECT
        when (action) {
            ACTION_DISCONNECT -> {
                val gen = sessionGen.incrementAndGet()
                val cur = NvpnState.state.value.connectionState
                if (cur != NvpnState.ConnectionState.DISCONNECTED && cur != NvpnState.ConnectionState.ERROR) {
                    NvpnState.update { it.copy(connectionState = NvpnState.ConnectionState.DISCONNECTING) }
                }
                stopExecutor.execute {
                    stopTunnelInternal(updatePref = true, expectedGen = gen)
                    stopSelf()
                }
                return START_NOT_STICKY
            }
            ACTION_RELOAD -> {
                val gen = sessionGen.incrementAndGet()
                worker.execute {
                    if (gen != sessionGen.get()) return@execute
                    if (tunInterface != null || NvpnState.isConnectedOrConnecting()) {
                        startTunnelInternal(isReload = true, gen = gen)
                    }
                }
                return START_STICKY
            }
            ACTION_SWITCH_STRATEGY -> {
                val sid = intent?.getStringExtra(EXTRA_STRATEGY_ID)
                val gen = sessionGen.incrementAndGet()
                worker.execute {
                    if (gen != sessionGen.get()) return@execute
                    if (!sid.isNullOrBlank()) {
                        NvpnPrefs.setStrategyId(this, sid)
                    }
                    if (tunInterface != null || NvpnState.isConnectedOrConnecting()) {
                        startTunnelInternal(isReload = true, gen = gen)
                    }
                }
                return START_STICKY
            }
            else -> {
                val gen = sessionGen.incrementAndGet()
                val activeLabel = resolveForegroundLabel()
                promoteForeground(activeLabel)
                worker.execute {
                    if (gen != sessionGen.get()) return@execute
                    startTunnelInternal(isReload = false, gen = gen)
                }
                return START_STICKY
            }
        }
    }

    override fun onRevoke() {
        Log.i(TAG, "VPN permission revoked by system")
        val gen = sessionGen.incrementAndGet()
        NvpnState.update { it.copy(connectionState = NvpnState.ConnectionState.DISCONNECTING) }
        stopExecutor.execute {
            stopTunnelInternal(updatePref = true, expectedGen = gen)
            stopSelf()
        }
        super.onRevoke()
    }

    override fun onDestroy() {
        sessionGen.incrementAndGet()
        stopExecutor.execute {
            stopTunnelInternal(updatePref = false, expectedGen = sessionGen.get())
        }
        stopExecutor.shutdown()
        worker.shutdown()
        super.onDestroy()
    }

    private fun resolveForegroundLabel(): String {
        val store = NekoRepository.load(this)
        val profile = store.activeProfile()
        return if (profile.type == ProfileType.BUILTIN_ANTIDPI) {
            NvpnStrategies.byId(NvpnPrefs.getStrategyId(this)).shortName
        } else {
            profile.name
        }
    }

    private fun startTunnelInternal(isReload: Boolean, gen: Long) {
        if (gen != sessionGen.get()) return
        val store = NekoRepository.load(this)
        val profile = store.activeProfile()
        val strategy = NvpnStrategies.byId(NvpnPrefs.getStrategyId(this))
        val isBuiltIn = profile.type == ProfileType.BUILTIN_ANTIDPI
        val wantShield = !isBuiltIn &&
            (profile.shieldWithAntiDpi || store.coreSettings.shieldAllImportedWithAntiDpi) &&
            SingBoxConfigGenerator.supportsAntiDpiShield(profile, store.profiles)

        val engineMode = when {
            isBuiltIn -> NvpnState.EngineMode.BUILTIN_ANTIDPI
            wantShield -> NvpnState.EngineMode.HYBRID_SHIELDED
            else -> NvpnState.EngineMode.SINGBOX_VPN
        }
        val notifLabel = if (isBuiltIn) strategy.shortName else profile.name

        NvpnState.update {
            it.copy(
                connectionState = if (isReload) NvpnState.ConnectionState.RELOADING else NvpnState.ConnectionState.CONNECTING,
                engineMode = engineMode,
                activeProfileId = profile.id,
                activeProfileName = profile.name,
                activeProfileType = profile.type,
                activeStrategyId = strategy.id,
                lastError = null
            )
        }
        promoteForeground(notifLabel)

        // Cleanly tear down previous native pipeline before rebuilding.
        teardownNativeComponentsOnly()

        try {
            if (!NativeTunForwarder.isAvailable()) {
                throw IllegalStateException("Native libhev-socks5-tunnel.so is unavailable on this device ABI")
            }

            var ciadpiPort = -1
            var singBoxPort = -1
            var clashApiPort = -1
            val tunnelSocksPort: Int
            val tunnelDnsPort: Int
            val dropNonDnsUdp: Boolean

            if (isBuiltIn) {
                if (!NativeCiadpi.isAvailable()) {
                    throw IllegalStateException("Native libciadpi.so is unavailable on this device ABI")
                }
                NativeCiadpi.setSocketProtector { fd -> protect(fd) }
                ciadpiPort = NativeCiadpi.startStrategy(strategy.id)
                if (ciadpiPort <= 0) {
                    throw IllegalStateException("Failed to start libciadpi.so for strategy ${strategy.id}")
                }
                val dnsResolver = NvpnDnsResolver(socketProtector = { sock -> protect(sock) })
                val proxy = NvpnDnsProxy(dnsResolver)
                tunnelDnsPort = proxy.start()
                dnsProxy = proxy
                if (tunnelDnsPort <= 0) {
                    throw IllegalStateException("Failed to start local NvpnDnsProxy")
                }
                tunnelSocksPort = ciadpiPort
                dropNonDnsUdp = true
                SingBoxEngine.appendLog("[NVPN] Built-in Anti-Block started: strategy=${strategy.id}, ciadpi=127.0.0.1:$ciadpiPort, dns=127.0.0.1:$tunnelDnsPort")
            } else {
                // NekoRay / sing-box engine (with optional Hybrid Anti-DPI Shield detour!)
                if (wantShield && NativeCiadpi.isAvailable()) {
                    NativeCiadpi.setSocketProtector { fd -> protect(fd) }
                    ciadpiPort = NativeCiadpi.startStrategy(strategy.id)
                    if (ciadpiPort > 0) {
                        SingBoxEngine.appendLog("[NVPN] Hybrid Anti-DPI Shield active on 127.0.0.1:$ciadpiPort (${strategy.id})")
                    }
                }

                singBoxPort = NekoLatencyTester.allocateFreePort()
                tunnelDnsPort = NekoLatencyTester.allocateFreePort()
                clashApiPort = NekoLatencyTester.allocateFreePort()
                if (singBoxPort <= 0 || tunnelDnsPort <= 0) {
                    throw IllegalStateException("Failed to allocate local loopback ports for sing-box")
                }

                val cfgJson = SingBoxConfigGenerator.generate(
                    profile = profile,
                    options = SingBoxConfigGenerator.BuildOptions(
                        socksPort = singBoxPort,
                        dnsPort = tunnelDnsPort,
                        clashApiPort = clashApiPort,
                        antiDpiSocksPort = if (ciadpiPort > 0) ciadpiPort else 0,
                        allProfiles = store.profiles,
                        coreSettings = store.coreSettings,
                        customRules = store.customRules,
                        logLevel = "info"
                    )
                )
                val (startedSb, sbErr) = SingBoxEngine.start(this, cfgJson, singBoxPort)
                if (!startedSb) {
                    throw IllegalStateException(sbErr ?: "Failed to start sing-box core")
                }
                tunnelSocksPort = singBoxPort
                dropNonDnsUdp = false
            }

            // Configure and establish IPv4-only Android TUN interface with per-app split tunneling.
            val builder = Builder()
                .setSession("NVPN")
                .setMtu(TUN_MTU)
                .addAddress(TUN_IPV4, TUN_PREFIX)
                .addRoute("0.0.0.0", 0)
                .addDnsServer(TUN_DNS_IPV4)
                .setBlocking(false)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                builder.setMetered(false)
            }

            val tunnelMode = NvpnPrefs.getTunnelMode(this)
            val appLists = AppRoutingPolicy.resolveVpnAppLists(
                tunnelMode = tunnelMode,
                directPackages = NvpnPrefs.getDirectApps(this),
                includedPackages = NvpnPrefs.getIncludedApps(this),
                selfPackage = packageName
            )

            if (appLists.allowedPackages.isEmpty() && appLists.disallowedPackages.isEmpty()) {
                try {
                    builder.addDisallowedApplication(packageName)
                } catch (_: PackageManager.NameNotFoundException) {
                }
            } else {
                for (pkg in appLists.disallowedPackages) {
                    try {
                        builder.addDisallowedApplication(pkg)
                    } catch (_: PackageManager.NameNotFoundException) {
                    }
                }
                for (pkg in appLists.allowedPackages) {
                    try {
                        builder.addAllowedApplication(pkg)
                    } catch (_: PackageManager.NameNotFoundException) {
                    }
                }
            }

            if (gen != sessionGen.get()) {
                teardownNativeComponentsOnly()
                return
            }
            val pfd = builder.establish()
                ?: throw IllegalStateException("VpnService.Builder.establish() returned null (VPN permission missing or revoked)")
            if (gen != sessionGen.get()) {
                try { pfd.close() } catch (_: Throwable) {}
                teardownNativeComponentsOnly()
                return
            }
            synchronized(stateLock) {
                tunInterface = pfd
            }

            // Write hev-socks5-tunnel YAML config pointing to either libciadpi.so or libsingbox.so.
            val cfgFile = File(cacheDir, "nvpn-hev-tunnel.yml")
            cfgFile.writeText(
                NativeTunForwarder.buildTunnelConfigYaml(
                    mtu = TUN_MTU,
                    tunIpv4 = TUN_IPV4,
                    socksHost = "127.0.0.1",
                    socksPort = tunnelSocksPort
                )
            )
            val started = NativeTunForwarder.start(
                configFile = cfgFile,
                tunFd = pfd.fd,
                dnsPort = tunnelDnsPort,
                dropNonDnsUdp = dropNonDnsUdp
            )
            if (!started) {
                throw IllegalStateException("Failed to start libhev-socks5-tunnel.so")
            }
            if (gen != sessionGen.get()) {
                teardownNativeComponentsOnly()
                return
            }

            NvpnPrefs.setWasConnected(this, true)
            val currentSig = PhysicalNetworkMonitor.captureCurrentSignature(this)
            if (isBuiltIn && currentSig.isNotEmpty() && NvpnPrefs.getLastNetworkSig(this).isEmpty()) {
                NvpnPrefs.saveStrategyForNetwork(this, currentSig, strategy.id)
            }

            NvpnState.update {
                it.copy(
                    connectionState = NvpnState.ConnectionState.CONNECTED,
                    engineMode = engineMode,
                    activeProfileId = profile.id,
                    activeProfileName = profile.name,
                    activeProfileType = profile.type,
                    activeStrategyId = strategy.id,
                    activeCiadpiPort = ciadpiPort,
                    activeSingBoxPort = singBoxPort,
                    activeClashApiPort = clashApiPort,
                    activeDnsPort = tunnelDnsPort,
                    currentNetworkSig = currentSig,
                    currentNetworkLabel = NetworkSignaturePolicy.formatDisplayLabel(currentSig),
                    connectedSinceMs = if (isReload && it.connectedSinceMs > 0L) it.connectedSinceMs else SystemClock.elapsedRealtime(),
                    lastError = null
                )
            }
            promoteForeground(notifLabel)
            NvpnTileService.requestListeningState(this)
            startStatsPolling()
            Log.i(
                TAG,
                "NVPN CONNECTED (engine=$engineMode, profile=${profile.name} [${profile.type.key}], " +
                    "socks=127.0.0.1:$tunnelSocksPort, dns=127.0.0.1:$tunnelDnsPort, clash=$clashApiPort, " +
                    "ciadpi=$ciadpiPort, dropUdp=$dropNonDnsUdp)"
            )
        } catch (t: Throwable) {
            if (gen != sessionGen.get()) {
                teardownNativeComponentsOnly()
                return
            }
            Log.e(TAG, "Failed to establish NVPN tunnel: ${t.message}", t)
            SingBoxEngine.appendLog("[ERROR] ${t.message ?: "VPN start failed"}")
            teardownNativeComponentsOnly()
            NvpnPrefs.setWasConnected(this, false)
            NvpnState.update {
                it.copy(
                    connectionState = NvpnState.ConnectionState.ERROR,
                    activeCiadpiPort = -1,
                    activeSingBoxPort = -1,
                    activeClashApiPort = -1,
                    activeDnsPort = -1,
                    lastError = t.message ?: "VPN start failed"
                )
            }
            NvpnTileService.requestListeningState(this)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun stopTunnelInternal(updatePref: Boolean, expectedGen: Long) {
        teardownNativeComponentsOnly()
        if (updatePref) {
            NvpnPrefs.setWasConnected(this, false)
        }
        if (expectedGen == sessionGen.get()) {
            NvpnState.update {
                it.copy(
                    connectionState = NvpnState.ConnectionState.DISCONNECTED,
                    activeCiadpiPort = -1,
                    activeSingBoxPort = -1,
                    activeClashApiPort = -1,
                    activeDnsPort = -1,
                    connectedSinceMs = 0L,
                    stats = NativeTunForwarder.TrafficStats(0, 0, 0, 0)
                )
            }
            NvpnTileService.requestListeningState(this)
            try {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } catch (_: Throwable) {
            }
        }
        Log.i(TAG, "NVPN tunnel DISCONNECTED")
    }

    private fun teardownNativeComponentsOnly() {
        statsTask?.cancel(false)
        statsTask = null

        // Stop DNS proxy FIRST (instant socket close) so any blocked in-flight DNS queries
        // inside hev-socks5-tunnel unwind immediately instead of waiting on a 4s timeout.
        val dns = dnsProxy
        dnsProxy = null
        try {
            dns?.stop()
        } catch (_: Throwable) {
        }

        // Capture & detach TUN descriptor under lock.
        val tun = synchronized(stateLock) {
            val current = tunInterface
            tunInterface = null
            current
        }

        // Stop all three native engines in PARALLEL so total disconnect latency is max(t) not sum(t).
        val latch = CountDownLatch(3)
        Thread({
            try {
                NativeTunForwarder.stop()
            } catch (_: Throwable) {
            } finally {
                try {
                    tun?.close()
                } catch (_: Throwable) {
                }
                latch.countDown()
            }
        }, "nvpn-stop-tun").apply { isDaemon = true; start() }

        Thread({
            try {
                SingBoxEngine.stop()
            } catch (_: Throwable) {
            } finally {
                latch.countDown()
            }
        }, "nvpn-stop-singbox").apply { isDaemon = true; start() }

        Thread({
            try {
                NativeCiadpi.stop()
                NativeCiadpi.setSocketProtector(null)
            } catch (_: Throwable) {
            } finally {
                latch.countDown()
            }
        }, "nvpn-stop-ciadpi").apply { isDaemon = true; start() }

        try {
            latch.await(900, TimeUnit.MILLISECONDS)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    private fun startStatsPolling() {
        statsTask?.cancel(false)
        statsTask = worker.scheduleWithFixedDelay({
            try {
                if (NvpnState.state.value.connectionState == NvpnState.ConnectionState.CONNECTED) {
                    val stats = NativeTunForwarder.getStats()
                    NvpnState.update { it.copy(stats = stats) }
                }
            } catch (_: Throwable) {
            }
        }, 1, 1, TimeUnit.SECONDS)
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun promoteForeground(activeLabel: String) {
        val notification = buildNotification(activeLabel)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(activeLabel: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val disconnectIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, NvpnVpnService::class.java).setAction(ACTION_DISCONNECT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val mode = NvpnPrefs.getTunnelMode(this)
        val count = if (mode == AppRoutingPolicy.TunnelMode.EXCLUDE_SELECTED) {
            NvpnPrefs.getDirectApps(this).size
        } else {
            NvpnPrefs.getIncludedApps(this).size
        }
        val subtitle = if (mode == AppRoutingPolicy.TunnelMode.EXCLUDE_SELECTED) {
            getString(R.string.notif_body_exclude, activeLabel, count)
        } else {
            getString(R.string.notif_body_include, activeLabel, count)
        }

        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_nvpn_tile)
            .setContentTitle(getString(R.string.notif_title_active))
            .setContentText(subtitle)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.action_disconnect), disconnectIntent)
            .build()
    }
}
