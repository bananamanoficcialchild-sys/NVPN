package io.github.bananamanoficcialchild.nvpn.ui

import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.bananamanoficcialchild.nvpn.core.AppRoutingPolicy
import io.github.bananamanoficcialchild.nvpn.core.NativeCiadpi
import io.github.bananamanoficcialchild.nvpn.core.NvpnPrefs
import io.github.bananamanoficcialchild.nvpn.core.NvpnStrategies
import io.github.bananamanoficcialchild.nvpn.dns.NvpnDnsResolver
import io.github.bananamanoficcialchild.nvpn.update.UpdateChecker
import io.github.bananamanoficcialchild.nvpn.update.UpdateManifestParser
import io.github.bananamanoficcialchild.nvpn.vpn.NvpnState
import io.github.bananamanoficcialchild.nvpn.vpn.NvpnVpnService
import io.github.bananamanoficcialchild.nvpn.vpn.StrategyScannerService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class InstalledAppItem(
    val packageName: String,
    val label: String,
    val isSystem: Boolean,
    val isRussianService: Boolean
)

data class DiagnosticReport(
    val running: Boolean = false,
    val dohResult: String? = null,
    val tcpDnsResult: String? = null,
    val icmpTtl: Int? = null
)

data class UiPrefsSnapshot(
    val strategyId: String,
    val tunnelMode: AppRoutingPolicy.TunnelMode,
    val directApps: Set<String>,
    val includedApps: Set<String>,
    val autoAdapt: Boolean,
    val startOnBoot: Boolean,
    val accentPreset: NvpnPrefs.AccentPreset,
    val darkMode: NvpnPrefs.DarkModePref,
    val developerUpdates: Boolean,
    val showSystemApps: Boolean
)

class NvpnViewModel(application: Application) : AndroidViewModel(application) {
    private val appCtx = application.applicationContext

    val vpnState: StateFlow<NvpnState.Snapshot> = NvpnState.state

    private val _prefs = MutableStateFlow(loadPrefs())
    val prefs: StateFlow<UiPrefsSnapshot> = _prefs.asStateFlow()

    private val _installedApps = MutableStateFlow<List<InstalledAppItem>>(emptyList())
    val installedApps: StateFlow<List<InstalledAppItem>> = _installedApps.asStateFlow()

    private val _appsLoading = MutableStateFlow(true)
    val appsLoading: StateFlow<Boolean> = _appsLoading.asStateFlow()

    private val _iconCache = MutableStateFlow<Map<String, ImageBitmap>>(emptyMap())
    val iconCache: StateFlow<Map<String, ImageBitmap>> = _iconCache.asStateFlow()

    private val _updateInfo = MutableStateFlow<UpdateManifestParser.UpdateInfo?>(null)
    val updateInfo: StateFlow<UpdateManifestParser.UpdateInfo?> = _updateInfo.asStateFlow()

    private val _updateChecking = MutableStateFlow(false)
    val updateChecking: StateFlow<Boolean> = _updateChecking.asStateFlow()

    private val _updateDownloadProgress = MutableStateFlow<Float?>(null)
    val updateDownloadProgress: StateFlow<Float?> = _updateDownloadProgress.asStateFlow()

    private val _statusToast = MutableStateFlow<String?>(null)
    val statusToast: StateFlow<String?> = _statusToast.asStateFlow()

    private val _diagnostics = MutableStateFlow(DiagnosticReport())
    val diagnostics: StateFlow<DiagnosticReport> = _diagnostics.asStateFlow()

    init {
        refreshInstalledApps()
        checkForUpdates(silent = true)
    }

    private fun loadPrefs(): UiPrefsSnapshot = UiPrefsSnapshot(
        strategyId = NvpnPrefs.getStrategyId(appCtx),
        tunnelMode = NvpnPrefs.getTunnelMode(appCtx),
        directApps = NvpnPrefs.getDirectApps(appCtx),
        includedApps = NvpnPrefs.getIncludedApps(appCtx),
        autoAdapt = NvpnPrefs.isAutoAdaptEnabled(appCtx),
        startOnBoot = NvpnPrefs.isStartOnBootEnabled(appCtx),
        accentPreset = NvpnPrefs.getAccentPreset(appCtx),
        darkMode = NvpnPrefs.getDarkMode(appCtx),
        developerUpdates = NvpnPrefs.isDeveloperUpdatesEnabled(appCtx),
        showSystemApps = NvpnPrefs.isShowSystemApps(appCtx)
    )

    fun clearToast() {
        _statusToast.value = null
    }

    fun showToast(msg: String) {
        _statusToast.value = msg
    }

    fun refreshInstalledApps() {
        viewModelScope.launch(Dispatchers.IO) {
            _appsLoading.value = true
            val pm = appCtx.packageManager
            val selfPkg = appCtx.packageName
            val rawApps = try {
                pm.getInstalledApplications(PackageManager.GET_META_DATA)
            } catch (_: Throwable) {
                emptyList()
            }
            val items = rawApps
                .asSequence()
                .filter { it.packageName != selfPkg }
                .map { info ->
                    val isSys = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                        (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0
                    val label = try {
                        pm.getApplicationLabel(info)?.toString()?.takeIf { it.isNotBlank() }
                            ?: info.packageName
                    } catch (_: Throwable) {
                        info.packageName
                    }
                    InstalledAppItem(
                        packageName = info.packageName,
                        label = label,
                        isSystem = isSys,
                        isRussianService = AppRoutingPolicy.isRussianServicePackage(info.packageName)
                    )
                }
                .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
                .toList()
            _installedApps.value = items
            _appsLoading.value = false
        }
    }

    fun ensureAppIconLoaded(packageName: String) {
        if (_iconCache.value.containsKey(packageName)) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val drawable = appCtx.packageManager.getApplicationIcon(packageName)
                val bmp = drawableToBitmap(drawable, 72)
                _iconCache.update { it + (packageName to bmp.asImageBitmap()) }
            } catch (_: Throwable) {
            }
        }
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return Bitmap.createScaledBitmap(drawable.bitmap, sizePx, sizePx, true)
        }
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bmp
    }

    fun setTunnelMode(mode: AppRoutingPolicy.TunnelMode) {
        NvpnPrefs.setTunnelMode(appCtx, mode)
        _prefs.value = loadPrefs()
        NvpnVpnService.reloadVpnIfRunning(appCtx)
    }

    fun setShowSystemApps(show: Boolean) {
        NvpnPrefs.setShowSystemApps(appCtx, show)
        _prefs.value = loadPrefs()
    }

    /**
     * Toggles whether [packageName] routes through NVPN Bypass or Direct depending on the active
     * [AppRoutingPolicy.TunnelMode], and automatically reloads the active VPN tunnel.
     */
    fun setAppRoutedViaNvpn(packageName: String, routeViaNvpn: Boolean) {
        val currentMode = _prefs.value.tunnelMode
        if (currentMode == AppRoutingPolicy.TunnelMode.EXCLUDE_SELECTED) {
            val next = _prefs.value.directApps.toMutableSet()
            if (routeViaNvpn) next.remove(packageName) else next.add(packageName)
            NvpnPrefs.setDirectApps(appCtx, next)
        } else {
            val next = _prefs.value.includedApps.toMutableSet()
            if (routeViaNvpn) next.add(packageName) else next.remove(packageName)
            NvpnPrefs.setIncludedApps(appCtx, next)
        }
        _prefs.value = loadPrefs()
        NvpnVpnService.reloadVpnIfRunning(appCtx)
    }

    /**
     * One-tap "Exclude Russian Apps" preset: auto-detects installed Russian banking, government,
     * marketplace, Yandex, VK, and carrier apps and routes them 100% directly.
     */
    fun applyExcludeRussianAppsPreset(): Int {
        val installed = _installedApps.value.map { it.packageName }
        val detected = AppRoutingPolicy.detectInstalledRussianApps(installed, appCtx.packageName)
        if (_prefs.value.tunnelMode == AppRoutingPolicy.TunnelMode.EXCLUDE_SELECTED) {
            val merged = _prefs.value.directApps + detected
            NvpnPrefs.setDirectApps(appCtx, merged)
        } else {
            // In Include-only mode, remove any Russian apps from the included list.
            val cleaned = _prefs.value.includedApps - detected
            NvpnPrefs.setIncludedApps(appCtx, cleaned)
        }
        _prefs.value = loadPrefs()
        NvpnVpnService.reloadVpnIfRunning(appCtx)
        return detected.size
    }

    fun clearPerAppRules() {
        if (_prefs.value.tunnelMode == AppRoutingPolicy.TunnelMode.EXCLUDE_SELECTED) {
            NvpnPrefs.setDirectApps(appCtx, emptySet())
        } else {
            NvpnPrefs.setIncludedApps(appCtx, emptySet())
        }
        _prefs.value = loadPrefs()
        NvpnVpnService.reloadVpnIfRunning(appCtx)
    }

    fun selectStrategy(strategyId: String) {
        val valid = NvpnStrategies.byId(strategyId).id
        NvpnVpnService.switchStrategyIfRunning(appCtx, valid)
        _prefs.value = loadPrefs()
    }

    fun scanAllStrategies() {
        StrategyScannerService.startScan(
            context = appCtx,
            preferredStrategyId = _prefs.value.strategyId,
            singleStrategyOnly = false,
            scanAll = true
        ) { result ->
            _prefs.value = loadPrefs()
            if (result.ok) {
                showToast("${result.strategyName} (${result.latencyMs} ms · ${result.speedKbps} KB/s)")
            } else {
                showToast(result.errorDetail ?: "Strategy scan failed")
            }
        }
    }

    fun testSingleStrategy(strategyId: String) {
        StrategyScannerService.startScan(
            context = appCtx,
            preferredStrategyId = strategyId,
            singleStrategyOnly = true,
            scanAll = false
        ) { result ->
            _prefs.value = loadPrefs()
            if (result.ok) {
                showToast("${result.strategyName}: OK (${result.latencyMs} ms · ${result.speedKbps} KB/s)")
            } else {
                showToast("${result.strategyName}: ${result.errorDetail ?: "Failed"}")
            }
        }
    }

    fun setAutoAdapt(enabled: Boolean) {
        NvpnPrefs.setAutoAdaptEnabled(appCtx, enabled)
        _prefs.value = loadPrefs()
    }

    fun setStartOnBoot(enabled: Boolean) {
        NvpnPrefs.setStartOnBootEnabled(appCtx, enabled)
        _prefs.value = loadPrefs()
    }

    fun setAccentPreset(preset: NvpnPrefs.AccentPreset) {
        NvpnPrefs.setAccentPreset(appCtx, preset)
        _prefs.value = loadPrefs()
    }

    fun setDarkMode(mode: NvpnPrefs.DarkModePref) {
        NvpnPrefs.setDarkMode(appCtx, mode)
        _prefs.value = loadPrefs()
    }

    fun setDeveloperUpdates(enabled: Boolean) {
        NvpnPrefs.setDeveloperUpdatesEnabled(appCtx, enabled)
        _prefs.value = loadPrefs()
    }

    fun runDnsAndTtlDiagnostics() {
        if (_diagnostics.value.running) return
        viewModelScope.launch {
            _diagnostics.value = DiagnosticReport(running = true)
            val result = withContext(Dispatchers.IO) {
                val resolver = NvpnDnsResolver()
                val doh = try {
                    val t0 = System.nanoTime()
                    val ips = resolver.probeDoh(NvpnDnsResolver.DOH_ENDPOINTS.first(), "www.youtube.com")
                    val ms = (System.nanoTime() - t0) / 1_000_000L
                    if (ips.isNotEmpty()) "OK (${ms} ms · ${ips.first().hostAddress})" else "Empty"
                } catch (e: Exception) {
                    "Err (${e.javaClass.simpleName})"
                }
                val tcp = try {
                    val t0 = System.nanoTime()
                    val ips = resolver.probeTcpDns(NvpnDnsResolver.TCP_DNS_SERVERS.first(), "www.youtube.com")
                    val ms = (System.nanoTime() - t0) / 1_000_000L
                    if (ips.isNotEmpty()) "OK (${ms} ms · ${ips.first().hostAddress})" else "Empty"
                } catch (e: Exception) {
                    "Err (${e.javaClass.simpleName})"
                }
                val ttl = NativeCiadpi.probeInboundTtl("94.140.14.14").takeIf { it > 0 }
                DiagnosticReport(running = false, dohResult = doh, tcpDnsResult = tcp, icmpTtl = ttl)
            }
            _diagnostics.value = result
        }
    }

    fun checkForUpdates(silent: Boolean) {
        if (_updateChecking.value) return
        viewModelScope.launch {
            _updateChecking.value = true
            val res = UpdateChecker.checkForUpdate(appCtx)
            _updateChecking.value = false
            res.onSuccess { info ->
                _updateInfo.value = info
                if (!silent && info == null) {
                    showToast("NVPN is up to date")
                }
            }.onFailure { err ->
                if (!silent) {
                    showToast("Update check failed: ${err.message}")
                }
            }
        }
    }

    fun installAvailableUpdate() {
        val info = _updateInfo.value ?: return
        if (_updateDownloadProgress.value != null) return
        viewModelScope.launch {
            _updateDownloadProgress.value = 0.02f
            val res = UpdateChecker.downloadAndLaunchInstaller(appCtx, info) { p ->
                _updateDownloadProgress.value = p
            }
            _updateDownloadProgress.value = null
            res.onFailure { err ->
                showToast("Download failed: ${err.message}")
            }
        }
    }
}
