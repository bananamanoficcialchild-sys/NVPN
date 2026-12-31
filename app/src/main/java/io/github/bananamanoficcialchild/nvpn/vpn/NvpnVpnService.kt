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
import io.github.bananamanoficcialchild.nvpn.ui.MainActivity
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit

/**
 * Zero-root Android VpnService for NVPN.
 *
 * Architecture:
 * - IPv4-only TUN interface (`10.111.222.1/30`, route `0.0.0.0/0`, DNS `10.111.222.2`, MTU 8500)
 *   without calling `allowFamily(AF_INET6)` so Android blocks carrier IPv6 leaks.
 * - OS-level per-app split tunneling via `addDisallowedApplication` (default Exclude mode,
 *   always excluding NVPN itself) or `addAllowedApplication` (Include-only mode).
 * - Embedded `libciadpi.so` running verified Russian cellular strategies on `127.0.0.1:0` with
 *   JNI `VpnService.protect(fd)` callback on every outbound socket before `connect()`.
 * - Local `NvpnDnsProxy` implementing the verified Russian DoH -> DoT (:853) -> TCP:53 cascade
 *   with strict AAAA/HTTPS suppression, fed by patched `libhev-socks5-tunnel.so`.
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

        fun startVpn(context: Context) {
            val intent = Intent(context, NvpnVpnService::class.java).setAction(ACTION_CONNECT)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopVpn(context: Context) {
            val intent = Intent(context, NvpnVpnService::class.java).setAction(ACTION_DISCONNECT)
            context.startService(intent)
        }

        fun reloadVpnIfRunning(context: Context) {
            if (!NvpnState.isConnectedOrConnecting()) return
            val intent = Intent(context, NvpnVpnService::class.java).setAction(ACTION_RELOAD)
            context.startService(intent)
        }

        fun switchStrategyIfRunning(context: Context, strategyId: String) {
            NvpnPrefs.setStrategyId(context, strategyId)
            NvpnState.update { it.copy(activeStrategyId = NvpnStrategies.byId(strategyId).id) }
            if (!NvpnState.isConnectedOrConnecting()) return
            val intent = Intent(context, NvpnVpnService::class.java)
                .setAction(ACTION_SWITCH_STRATEGY)
                .putExtra(EXTRA_STRATEGY_ID, strategyId)
            context.startService(intent)
        }
    }

    private val worker: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "nvpn-vpn-worker").apply { isDaemon = true }
    }
    private var tunInterface: ParcelFileDescriptor? = null
    private var dnsProxy: NvpnDnsProxy? = null
    private var statsTask: ScheduledFuture<*>? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: ACTION_CONNECT
        when (action) {
            ACTION_DISCONNECT -> {
                worker.execute {
                    stopTunnelInternal(updatePref = true)
                    stopSelf()
                }
                return START_NOT_STICKY
            }
            ACTION_RELOAD -> {
                worker.execute {
                    if (tunInterface != null || NvpnState.isConnectedOrConnecting()) {
                        startTunnelInternal(isReload = true)
                    }
                }
                return START_STICKY
            }
            ACTION_SWITCH_STRATEGY -> {
                val sid = intent?.getStringExtra(EXTRA_STRATEGY_ID)
                worker.execute {
                    if (!sid.isNullOrBlank()) {
                        NvpnPrefs.setStrategyId(this, sid)
                    }
                    if (tunInterface != null || NvpnState.isConnectedOrConnecting()) {
                        startTunnelInternal(isReload = true)
                    }
                }
                return START_STICKY
            }
            else -> {
                // Enter foreground immediately to satisfy Android 8+ startForegroundService 5s rule.
                promoteForeground(NvpnStrategies.byId(NvpnPrefs.getStrategyId(this)).shortName)
                worker.execute {
                    startTunnelInternal(isReload = false)
                }
                return START_STICKY
            }
        }
    }

    override fun onRevoke() {
        Log.i(TAG, "VPN permission revoked by system")
        worker.execute {
            stopTunnelInternal(updatePref = true)
            stopSelf()
        }
        super.onRevoke()
    }

    override fun onDestroy() {
        worker.execute {
            stopTunnelInternal(updatePref = false)
        }
        worker.shutdown()
        super.onDestroy()
    }

    private fun startTunnelInternal(isReload: Boolean) {
        val strategyId = NvpnPrefs.getStrategyId(this)
        val strategy = NvpnStrategies.byId(strategyId)
        NvpnState.update {
            it.copy(
                connectionState = if (isReload) NvpnState.ConnectionState.RELOADING else NvpnState.ConnectionState.CONNECTING,
                activeStrategyId = strategy.id,
                lastError = null
            )
        }
        promoteForeground(strategy.shortName)

        // Cleanly tear down previous native pipeline before rebuilding.
        teardownNativeComponentsOnly()

        try {
            if (!NativeCiadpi.isAvailable()) {
                throw IllegalStateException("Native libciadpi.so is unavailable on this device ABI")
            }
            if (!NativeTunForwarder.isAvailable()) {
                throw IllegalStateException("Native libhev-socks5-tunnel.so is unavailable on this device ABI")
            }

            // 1. Register VpnService.protect(fd) callback for every outbound ciadpi socket.
            NativeCiadpi.setSocketProtector { fd -> protect(fd) }

            // 2. Start local libciadpi.so SOCKS5 engine on 127.0.0.1:0.
            val ciadpiPort = NativeCiadpi.startStrategy(strategy.id)
            if (ciadpiPort <= 0) {
                throw IllegalStateException("Failed to start libciadpi.so for strategy ${strategy.id}")
            }

            // 3. Start local verified Russian DNS proxy (DoH -> DoT -> TCP:53) on 127.0.0.1:0.
            val dnsResolver = NvpnDnsResolver(socketProtector = { sock -> protect(sock) })
            val proxy = NvpnDnsProxy(dnsResolver)
            val dnsPort = proxy.start()
            dnsProxy = proxy
            if (dnsPort <= 0) {
                throw IllegalStateException("Failed to start local NvpnDnsProxy")
            }

            // 4. Configure and establish IPv4-only Android TUN interface with per-app split tunneling.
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
                        // Uninstalled app — safely skip.
                    }
                }
                for (pkg in appLists.allowedPackages) {
                    try {
                        builder.addAllowedApplication(pkg)
                    } catch (_: PackageManager.NameNotFoundException) {
                        // Uninstalled app — safely skip.
                    }
                }
            }

            val pfd = builder.establish()
                ?: throw IllegalStateException("VpnService.Builder.establish() returned null (VPN permission missing or revoked)")
            tunInterface = pfd

            // 5. Write hev-socks5-tunnel YAML config pointing to 127.0.0.1:<ciadpiPort> and start forwarder.
            val cfgFile = File(cacheDir, "nvpn-hev-tunnel.yml")
            cfgFile.writeText(
                NativeTunForwarder.buildTunnelConfigYaml(
                    mtu = TUN_MTU,
                    tunIpv4 = TUN_IPV4,
                    socksHost = "127.0.0.1",
                    socksPort = ciadpiPort
                )
            )
            val started = NativeTunForwarder.start(cfgFile, pfd.fd, dnsPort)
            if (!started) {
                throw IllegalStateException("Failed to start libhev-socks5-tunnel.so")
            }

            NvpnPrefs.setWasConnected(this, true)
            val currentSig = PhysicalNetworkMonitor.captureCurrentSignature(this)
            if (currentSig.isNotEmpty() && NvpnPrefs.getLastNetworkSig(this).isEmpty()) {
                NvpnPrefs.saveStrategyForNetwork(this, currentSig, strategy.id)
            }

            NvpnState.update {
                it.copy(
                    connectionState = NvpnState.ConnectionState.CONNECTED,
                    activeStrategyId = strategy.id,
                    activeCiadpiPort = ciadpiPort,
                    activeDnsPort = dnsPort,
                    currentNetworkSig = currentSig,
                    currentNetworkLabel = NetworkSignaturePolicy.formatDisplayLabel(currentSig),
                    connectedSinceMs = if (isReload && it.connectedSinceMs > 0L) it.connectedSinceMs else SystemClock.elapsedRealtime(),
                    lastError = null
                )
            }
            promoteForeground(strategy.shortName)
            NvpnTileService.requestListeningState(this)
            startStatsPolling()
            Log.i(TAG, "NVPN tunnel CONNECTED (strategy=${strategy.id}, ciadpi=127.0.0.1:$ciadpiPort, dns=127.0.0.1:$dnsPort, mode=${tunnelMode.key}, disallowed=${appLists.disallowedPackages.size}, allowed=${appLists.allowedPackages.size})")
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to establish NVPN tunnel: ${t.message}", t)
            teardownNativeComponentsOnly()
            NvpnPrefs.setWasConnected(this, false)
            NvpnState.update {
                it.copy(
                    connectionState = NvpnState.ConnectionState.ERROR,
                    activeCiadpiPort = -1,
                    activeDnsPort = -1,
                    lastError = t.message ?: "VPN start failed"
                )
            }
            NvpnTileService.requestListeningState(this)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun stopTunnelInternal(updatePref: Boolean) {
        teardownNativeComponentsOnly()
        if (updatePref) {
            NvpnPrefs.setWasConnected(this, false)
        }
        NvpnState.update {
            it.copy(
                connectionState = NvpnState.ConnectionState.DISCONNECTED,
                activeCiadpiPort = -1,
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
        Log.i(TAG, "NVPN tunnel DISCONNECTED")
    }

    private fun teardownNativeComponentsOnly() {
        statsTask?.cancel(false)
        statsTask = null

        try {
            NativeTunForwarder.stop()
        } catch (_: Throwable) {
        }

        try {
            tunInterface?.close()
        } catch (_: Throwable) {
        }
        tunInterface = null

        try {
            dnsProxy?.stop()
        } catch (_: Throwable) {
        }
        dnsProxy = null

        try {
            NativeCiadpi.stop()
            NativeCiadpi.setSocketProtector(null)
        } catch (_: Throwable) {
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

    private fun promoteForeground(strategyName: String) {
        val notification = buildNotification(strategyName)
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

    private fun buildNotification(strategyName: String): Notification {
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
            getString(R.string.notif_body_exclude, strategyName, count)
        } else {
            getString(R.string.notif_body_include, strategyName, count)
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
