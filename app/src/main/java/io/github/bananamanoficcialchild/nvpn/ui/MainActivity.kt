package io.github.bananamanoficcialchild.nvpn.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions
import io.github.bananamanoficcialchild.nvpn.R
import io.github.bananamanoficcialchild.nvpn.ui.components.LiquidGlassNavBar
import io.github.bananamanoficcialchild.nvpn.ui.components.NavTabItem
import io.github.bananamanoficcialchild.nvpn.ui.components.NewTubeLaunchIntroOverlay
import io.github.bananamanoficcialchild.nvpn.ui.components.VpnEdgeLightingOverlay
import io.github.bananamanoficcialchild.nvpn.ui.screens.AppsAndRulesScreen
import io.github.bananamanoficcialchild.nvpn.ui.screens.HomeScreen
import io.github.bananamanoficcialchild.nvpn.ui.screens.ProfilesScreen
import io.github.bananamanoficcialchild.nvpn.ui.screens.SettingsScreen
import io.github.bananamanoficcialchild.nvpn.ui.theme.LocalNvpnVisuals
import io.github.bananamanoficcialchild.nvpn.ui.theme.NvpnTheme
import io.github.bananamanoficcialchild.nvpn.vpn.NvpnState
import io.github.bananamanoficcialchild.nvpn.vpn.NvpnVpnService

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_AUTO_CONNECT = "auto_connect"
    }

    private val viewModel: NvpnViewModel by viewModels()
    private val selectedTabState = mutableIntStateOf(0)

    private val vpnConsentLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK) {
            NvpnVpnService.startVpn(this)
        } else {
            viewModel.showToast(getString(R.string.error_vpn_permission_denied))
        }
    }

    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        proceedToConnectVpn()
    }

    private val qrScanLauncher = registerForActivityResult(ScanContract()) { result ->
        val contents = result?.contents
        if (!contents.isNullOrBlank()) {
            viewModel.importFromText(contents)
            selectedTabState.intValue = 1
        }
    }

    private val importFileLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val text = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                viewModel.importFromText(text)
                selectedTabState.intValue = 1
            } catch (t: Throwable) {
                viewModel.showToast("Failed to read file: ${t.message}")
            }
        }
    }

    private val restoreBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val text = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (!viewModel.importBackupJson(text)) {
                    viewModel.showToast("Invalid NVPN backup JSON file")
                }
            } catch (t: Throwable) {
                viewModel.showToast("Restore failed: ${t.message}")
            }
        }
    }

    private val exportBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            try {
                contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(viewModel.exportBackupJson().toByteArray(Charsets.UTF_8))
                }
                viewModel.showToast("Backup exported")
            } catch (t: Throwable) {
                viewModel.showToast("Export failed: ${t.message}")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val launchedViaDeepLink = intent?.action == Intent.ACTION_VIEW && !intent?.dataString.isNullOrBlank()
        handleIncomingIntent(intent)

        setContent {
            val vpnState by viewModel.vpnState.collectAsState()
            val prefs by viewModel.prefs.collectAsState()
            val nekoStore by viewModel.nekoStore.collectAsState()
            val selectedGroupId by viewModel.selectedGroupId.collectAsState()
            val nekoBusy by viewModel.nekoBusy.collectAsState()
            val latencyTesting by viewModel.latencyTesting.collectAsState()
            val liveConnections by viewModel.liveConnections.collectAsState()
            val coreLogs by viewModel.coreLogs.collectAsState()
            val apps by viewModel.installedApps.collectAsState()
            val appsLoading by viewModel.appsLoading.collectAsState()
            val iconCache by viewModel.iconCache.collectAsState()
            val updateInfo by viewModel.updateInfo.collectAsState()
            val updateChecking by viewModel.updateChecking.collectAsState()
            val updateProgress by viewModel.updateDownloadProgress.collectAsState()
            val diagnostics by viewModel.diagnostics.collectAsState()
            val toastMsg by viewModel.statusToast.collectAsState()

            var selectedTab by remember { selectedTabState }
            var showIntro by remember { mutableStateOf(prefs.introEnabled && !launchedViaDeepLink) }
            var orbCenterPx by remember { mutableStateOf(Offset.Unspecified) }
            var orbRadiusPx by remember { mutableFloatStateOf(0f) }
            val snackbarHostState = remember { SnackbarHostState() }

            LaunchedEffect(toastMsg) {
                if (!toastMsg.isNullOrBlank()) {
                    snackbarHostState.showSnackbar(toastMsg!!)
                    viewModel.clearToast()
                }
            }

            NvpnTheme(
                accentPreset = prefs.accentPreset,
                darkModePref = prefs.darkMode,
                glassiness = prefs.glassiness,
                calmFrostedLook = prefs.calmFrostedLook,
                animationStyle = prefs.animationStyle,
                animationStrength = prefs.animationStrength,
                performanceTier = prefs.performanceTier,
                uiScale = prefs.uiScale
            ) {
                val visuals = LocalNvpnVisuals.current
                val tabs = listOf(
                    NavTabItem(0, stringResource(R.string.nav_home), Icons.Rounded.Shield),
                    NavTabItem(1, stringResource(R.string.nav_profiles), Icons.Rounded.Hub),
                    NavTabItem(2, stringResource(R.string.nav_apps), Icons.Rounded.Apps),
                    NavTabItem(3, stringResource(R.string.nav_settings), Icons.Rounded.Tune)
                )

                Box(modifier = Modifier.fillMaxSize()) {
                    Scaffold(
                        snackbarHost = {
                            SnackbarHost(
                                hostState = snackbarHostState,
                                modifier = Modifier.padding(bottom = 86.dp)
                            )
                        }
                    ) { innerPadding ->
                        Box(modifier = Modifier.fillMaxSize()) {
                            AnimatedContent(
                                targetState = selectedTab,
                                transitionSpec = {
                                    val dir = if (targetState > initialState) 1 else -1
                                    val dur = visuals.durationMs(0.9f)
                                    val ease = visuals.easing()
                                    (fadeIn(tween(dur, easing = ease)) +
                                        slideInHorizontally(tween(dur, easing = ease)) { it / 14 * dir } +
                                        scaleIn(tween(dur, easing = ease), initialScale = 0.985f))
                                        .togetherWith(
                                            fadeOut(tween((dur * 0.7f).toInt().coerceAtLeast(16), easing = ease)) +
                                                slideOutHorizontally(tween(dur, easing = ease)) { -it / 16 * dir }
                                        )
                                },
                                label = "newtube_tab_transition"
                            ) { tabIdx ->
                                when (tabIdx) {
                                    0 -> HomeScreen(
                                        vpnState = vpnState,
                                        prefs = prefs,
                                        nekoStore = nekoStore,
                                        updateInfo = updateInfo,
                                        updateProgress = updateProgress,
                                        onToggleVpn = { toggleVpn() },
                                        onScanStrategies = { viewModel.scanAllStrategies() },
                                        onOpenProfilesTab = { selectedTab = 1 },
                                        onOpenAppsTab = { selectedTab = 2 },
                                        onOpenSettingsTab = { selectedTab = 3 },
                                        onInstallUpdate = { viewModel.installAvailableUpdate() },
                                        onOrbBoundsChanged = { center, radius ->
                                            orbCenterPx = center
                                            orbRadiusPx = radius
                                        },
                                        contentPadding = innerPadding
                                    )
                                    1 -> ProfilesScreen(
                                        nekoStore = nekoStore,
                                        selectedGroupId = selectedGroupId,
                                        nekoBusy = nekoBusy,
                                        latencyTesting = latencyTesting,
                                        onSelectGroup = { viewModel.selectGroupFilter(it) },
                                        onSelectProfile = { viewModel.selectProfile(it) },
                                        onImportClipboard = { viewModel.importFromText(it) },
                                        onAddSubscription = { name, url -> viewModel.addOrUpdateSubscription(name, url) },
                                        onRefreshSubscription = { viewModel.refreshSubscription(it) },
                                        onRefreshAllSubscriptions = { viewModel.refreshAllSubscriptions() },
                                        onDeleteGroup = { viewModel.deleteGroup(it) },
                                        onScanQrCode = { launchQrScanner() },
                                        onImportFile = { importFileLauncher.launch(arrayOf("*/*")) },
                                        onExportBackup = { exportBackupLauncher.launch("nvpn-backup.json") },
                                        onRestoreBackup = { restoreBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                                        onSaveProfile = { viewModel.saveProfile(it) },
                                        onDeleteProfile = { viewModel.deleteProfile(it) },
                                        onToggleProfileShield = { viewModel.toggleProfileShield(it) },
                                        onTestSingleProfile = { id, urlTest -> viewModel.testSingleProfileLatency(id, urlTest) },
                                        onTestGroupLatency = { gid, urlTest -> viewModel.testVisibleProfilesLatency(gid, urlTest) },
                                        onSortByLatency = { viewModel.sortProfilesByLatency() },
                                        onSelectFastest = { viewModel.selectFastestProfile(it) },
                                        onRemoveDuplicates = { viewModel.removeDuplicateProfiles() },
                                        onClearUnavailable = { viewModel.clearUnavailableProfiles() },
                                        onCreateAutoFastest = { viewModel.createAutoFastestProfileForGroup(it) },
                                        onCopyToast = { viewModel.showToast(it) },
                                        contentPadding = innerPadding
                                    )
                                    2 -> AppsAndRulesScreen(
                                        apps = apps,
                                        appsLoading = appsLoading,
                                        iconCache = iconCache,
                                        prefs = prefs,
                                        nekoStore = nekoStore,
                                        liveConnections = liveConnections,
                                        coreLogs = coreLogs,
                                        onEnsureIcon = { viewModel.ensureAppIconLoaded(it) },
                                        onSetTunnelMode = { viewModel.setTunnelMode(it) },
                                        onSetShowSystemApps = { viewModel.setShowSystemApps(it) },
                                        onToggleAppBypass = { pkg, viaNvpn -> viewModel.setAppRoutedViaNvpn(pkg, viaNvpn) },
                                        onExcludeRussianApps = {
                                            val count = viewModel.applyExcludeRussianAppsPreset()
                                            viewModel.showToast(getString(R.string.toast_russian_apps_excluded, count))
                                        },
                                        onApplyAiPlan = { plan -> viewModel.applyAiPlan(plan) },
                                        onExportAppList = { viewModel.exportInstalledAppsList() },
                                        onClearPerAppRules = { viewModel.clearPerAppRules() },
                                        onUpdateCoreSettings = { viewModel.updateCoreSettings(it) },
                                        onAddCustomRule = { mt, v, a -> viewModel.addCustomRule(mt, v, a) },
                                        onToggleCustomRule = { viewModel.toggleCustomRule(it) },
                                        onDeleteCustomRule = { viewModel.deleteCustomRule(it) },
                                        onRefreshConnections = { viewModel.refreshLiveConnections() },
                                        onCloseAllConnections = { viewModel.closeAllLiveConnections() },
                                        onClearLogs = { viewModel.clearCoreLogs() },
                                        onCopyToast = { viewModel.showToast(it) },
                                        contentPadding = innerPadding
                                    )
                                    else -> SettingsScreen(
                                        vpnState = vpnState,
                                        prefs = prefs,
                                        coreSettings = nekoStore.coreSettings,
                                        diagnostics = diagnostics,
                                        updateInfo = updateInfo,
                                        updateChecking = updateChecking,
                                        onSelectStrategy = { viewModel.selectStrategy(it) },
                                        onTestSingleStrategy = { viewModel.testSingleStrategy(it) },
                                        onScanAllStrategies = { viewModel.scanAllStrategies() },
                                        onSetAutoAdapt = { viewModel.setAutoAdapt(it) },
                                        onSetStartOnBoot = { viewModel.setStartOnBoot(it) },
                                        onSetAccentPreset = { viewModel.setAccentPreset(it) },
                                        onSetDarkMode = { viewModel.setDarkMode(it) },
                                        onSetGlassiness = { viewModel.setGlassiness(it) },
                                        onSetCalmFrostedLook = { viewModel.setCalmFrostedLook(it) },
                                        onSetAnimationStyle = { viewModel.setAnimationStyle(it) },
                                        onSetAnimationStrength = { viewModel.setAnimationStrength(it) },
                                        onSetIntroEnabled = { viewModel.setIntroEnabled(it) },
                                        onPreviewIntro = { showIntro = true },
                                        onSetPerformanceTier = { viewModel.setPerformanceTier(it) },
                                        onSetUiScale = { viewModel.setUiScale(it) },
                                        onSetDeveloperUpdates = { viewModel.setDeveloperUpdates(it) },
                                        onUpdateCoreSettings = { viewModel.updateCoreSettings(it) },
                                        onExportBackup = { exportBackupLauncher.launch("nvpn-backup.json") },
                                        onRestoreBackup = { restoreBackupLauncher.launch(arrayOf("application/json", "*/*")) },
                                        onRunDiagnostics = { viewModel.runDnsAndTtlDiagnostics() },
                                        onCheckUpdates = { viewModel.checkForUpdates(silent = false) },
                                        onInstallUpdate = { viewModel.installAvailableUpdate() },
                                        contentPadding = innerPadding
                                    )
                                }
                            }

                            LiquidGlassNavBar(
                                tabs = tabs,
                                selectedTab = selectedTab,
                                scanProgress = vpnState.scan,
                                onSelectTab = { selectedTab = it },
                                modifier = Modifier.align(Alignment.BottomCenter)
                            )
                        }
                    }

                    VpnEdgeLightingOverlay(
                        connectionState = vpnState.connectionState,
                        orbCenterPx = if (selectedTab == 0) orbCenterPx else Offset.Unspecified,
                        orbRadiusPx = if (selectedTab == 0) orbRadiusPx else 0f
                    )

                    if (showIntro) {
                        NewTubeLaunchIntroOverlay(onFinished = { showIntro = false })
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(EXTRA_AUTO_CONNECT, false)) {
            requestConnectVpn()
        }
        if (intent.action == Intent.ACTION_VIEW) {
            val dataStr = intent.dataString
            if (!dataStr.isNullOrBlank()) {
                viewModel.importFromText(dataStr, autoSelectFirst = true)
                selectedTabState.intValue = 1
            }
        }
    }

    private fun launchQrScanner() {
        val opts = ScanOptions().apply {
            setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            setPrompt(getString(R.string.action_scan_qr))
            setBeepEnabled(false)
            setOrientationLocked(false)
        }
        qrScanLauncher.launch(opts)
    }

    private fun toggleVpn() {
        if (NvpnState.isDisconnecting()) return
        if (NvpnState.isConnectedOrConnecting()) {
            NvpnVpnService.stopVpn(this)
        } else {
            requestConnectVpn()
        }
    }

    private fun requestConnectVpn() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        proceedToConnectVpn()
    }

    private fun proceedToConnectVpn() {
        val prepareIntent = VpnService.prepare(this)
        if (prepareIntent != null) {
            vpnConsentLauncher.launch(prepareIntent)
        } else {
            NvpnVpnService.startVpn(this)
        }
    }
}
