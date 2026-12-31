package io.github.bananamanoficcialchild.nvpn.vpn

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.os.Build
import android.telephony.TelephonyManager
import android.util.Log
import io.github.bananamanoficcialchild.nvpn.core.NetworkSignaturePolicy
import io.github.bananamanoficcialchild.nvpn.core.NvpnPrefs
import java.net.Inet4Address
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Monitors underlying PHYSICAL network changes (`NET_CAPABILITY_NOT_VPN` + `NET_CAPABILITY_INTERNET`)
 * so NVPN accurately detects Wi-Fi <-> Cellular switches, carrier changes, and different Wi-Fi routers
 * even while NVPN's own `VpnService` is active.
 *
 * On network change:
 * 1. Immediately pre-applies any remembered winning strategy for that network signature.
 * 2. Launches an isolated `:probe` background rescan of the Top 5 strategies without interrupting
 *    active connections, and switches cleanly if a faster working strategy wins.
 */
object PhysicalNetworkMonitor {
    private const val TAG = "NVPN-NetMon"
    private const val DEBOUNCE_MS = 1_800L

    private val registered = AtomicBoolean(false)
    private val scheduler = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "nvpn-netmon").apply { isDaemon = true }
    }

    @Volatile
    private var pendingCheck: ScheduledFuture<*>? = null

    @Volatile
    private var lastPhysicalNetwork: Network? = null

    fun register(context: Context) {
        if (!registered.compareAndSet(false, true)) return
        val app = context.applicationContext ?: context
        try {
            val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            if (cm == null) {
                registered.set(false)
                return
            }
            val request = NetworkRequest.Builder()
                .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
                .build()

            cm.registerNetworkCallback(request, object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    lastPhysicalNetwork = network
                    scheduleEvaluate(app)
                }

                override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                    lastPhysicalNetwork = network
                    scheduleEvaluate(app)
                }

                override fun onLinkPropertiesChanged(network: Network, lp: LinkProperties) {
                    lastPhysicalNetwork = network
                    scheduleEvaluate(app)
                }
            })
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to register physical network callback: ${t.message}")
            registered.set(false)
        }
    }

    fun captureCurrentSignature(context: Context): String {
        val app = context.applicationContext ?: context
        return try {
            val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return ""

            // Find the active physical (non-VPN) network.
            val physical: Network = findPhysicalNetwork(cm) ?: return ""
            val caps = cm.getNetworkCapabilities(physical) ?: return ""
            val transport = when {
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WIFI"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "CELLULAR"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "ETHERNET"
                else -> "OTHER"
            }

            var opCode = ""
            var opName = ""
            var wifiSsid = ""
            if (transport == "CELLULAR") {
                try {
                    val tm = app.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
                    opCode = tm?.networkOperator ?: ""
                    opName = tm?.networkOperatorName ?: ""
                } catch (_: Throwable) {
                }
            } else if (transport == "WIFI") {
                try {
                    @Suppress("DEPRECATION")
                    val wm = app.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                    @Suppress("DEPRECATION")
                    wifiSsid = wm?.connectionInfo?.ssid ?: ""
                } catch (_: Throwable) {
                }
            }

            var iface = ""
            var gateway = ""
            var dhcpServer = ""
            val dnsList = mutableListOf<String>()
            try {
                val lp = cm.getLinkProperties(physical)
                if (lp != null) {
                    iface = lp.interfaceName ?: ""
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        dhcpServer = lp.dhcpServerAddress?.hostAddress ?: ""
                    }
                    var gwV4 = ""
                    var gwAny = ""
                    for (ri in lp.routes) {
                        if (ri.isDefaultRoute && ri.gateway != null) {
                            val addr = ri.gateway?.hostAddress ?: continue
                            if (addr.isEmpty() || addr == "0.0.0.0" || addr == "::") continue
                            if (ri.gateway is Inet4Address && gwV4.isEmpty()) gwV4 = addr
                            else if (gwAny.isEmpty()) gwAny = addr
                        }
                    }
                    gateway = gwV4.ifEmpty { gwAny }
                    for (d in lp.dnsServers) {
                        d.hostAddress?.let { dnsList.add(it) }
                    }
                }
            } catch (_: Throwable) {
            }

            NetworkSignaturePolicy.buildSignature(
                transport = transport,
                operatorCode = opCode,
                operatorName = opName,
                wifiSsid = wifiSsid,
                dhcpServer = dhcpServer,
                interfaceName = iface,
                defaultGateway = gateway,
                dnsServers = dnsList
            )
        } catch (_: Throwable) {
            ""
        }
    }

    private fun findPhysicalNetwork(cm: ConnectivityManager): Network? {
        val cached = lastPhysicalNetwork
        if (cached != null) {
            val caps = cm.getNetworkCapabilities(cached)
            if (caps != null &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            ) {
                return cached
            }
        }
        val active = cm.activeNetwork
        if (active != null) {
            val caps = cm.getNetworkCapabilities(active)
            if (caps != null &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            ) {
                return active
            }
        }
        @Suppress("DEPRECATION")
        for (net in cm.allNetworks) {
            val caps = cm.getNetworkCapabilities(net) ?: continue
            if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            ) {
                return net
            }
        }
        return null
    }

    private fun scheduleEvaluate(app: Context) {
        pendingCheck?.cancel(false)
        pendingCheck = scheduler.schedule({ evaluateNow(app) }, DEBOUNCE_MS, TimeUnit.MILLISECONDS)
    }

    private fun evaluateNow(app: Context) {
        try {
            val currentSig = captureCurrentSignature(app)
            if (currentSig.isEmpty()) return

            NvpnState.update {
                it.copy(
                    currentNetworkSig = currentSig,
                    currentNetworkLabel = NetworkSignaturePolicy.formatDisplayLabel(currentSig)
                )
            }

            val connected = NvpnState.state.value.connectionState == NvpnState.ConnectionState.CONNECTED
            val autoAdapt = NvpnPrefs.isAutoAdaptEnabled(app)
            val lastSig = NvpnPrefs.getLastNetworkSig(app)

            if (lastSig.isEmpty()) {
                if (connected) {
                    NvpnPrefs.saveStrategyForNetwork(app, currentSig, NvpnPrefs.getStrategyId(app))
                }
                return
            }

            if (!NetworkSignaturePolicy.shouldTriggerRescan(connected, autoAdapt, lastSig, currentSig)) {
                return
            }

            Log.i(TAG, "Physical network changed: $lastSig -> $currentSig; triggering zero-interruption background rescan")

            // 1. Pre-apply remembered strategy for this network immediately if known.
            val remembered = NvpnPrefs.getSavedStrategyForNetwork(app, currentSig)
            if (remembered != null && remembered != NvpnPrefs.getStrategyId(app)) {
                NvpnVpnService.switchStrategyIfRunning(app, remembered)
            }

            // 2. Run isolated :probe background scan across Top 5 without interrupting active tunnel.
            if (!StrategyScannerService.isScanning()) {
                StrategyScannerService.startScan(
                    context = app,
                    preferredStrategyId = remembered ?: NvpnPrefs.getStrategyId(app),
                    singleStrategyOnly = false,
                    scanAll = true,
                    targetNetworkSig = currentSig
                )
            }
        } catch (t: Throwable) {
            Log.w(TAG, "evaluateNow error: ${t.message}")
        }
    }
}
