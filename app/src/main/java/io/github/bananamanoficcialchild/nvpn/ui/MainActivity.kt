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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import io.github.bananamanoficcialchild.nvpn.R
import io.github.bananamanoficcialchild.nvpn.ui.components.LiquidGlassNavBar
import io.github.bananamanoficcialchild.nvpn.ui.components.NavTabItem
import io.github.bananamanoficcialchild.nvpn.ui.screens.AppsScreen
import io.github.bananamanoficcialchild.nvpn.ui.screens.HomeScreen
import io.github.bananamanoficcialchild.nvpn.ui.screens.SettingsScreen
import io.github.bananamanoficcialchild.nvpn.ui.theme.NvpnTheme
import io.github.bananamanoficcialchild.nvpn.vpn.NvpnState
import io.github.bananamanoficcialchild.nvpn.vpn.NvpnVpnService

class MainActivity : ComponentActivity() {
    companion object {
        const val EXTRA_AUTO_CONNECT = "auto_connect"
    }

    private val viewModel: NvpnViewModel by viewModels()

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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (intent?.getBooleanExtra(EXTRA_AUTO_CONNECT, false) == true) {
            requestConnectVpn()
        }

        setContent {
            val vpnState by viewModel.vpnState.collectAsState()
            val prefs by viewModel.prefs.collectAsState()
            val apps by viewModel.installedApps.collectAsState()
            val appsLoading by viewModel.appsLoading.collectAsState()
            val iconCache by viewModel.iconCache.collectAsState()
            val updateInfo by viewModel.updateInfo.collectAsState()
            val updateChecking by viewModel.updateChecking.collectAsState()
            val updateProgress by viewModel.updateDownloadProgress.collectAsState()
            val diagnostics by viewModel.diagnostics.collectAsState()
            val toastMsg by viewModel.statusToast.collectAsState()

            var selectedTab by rememberSaveable { mutableIntStateOf(0) }
            val snackbarHostState = remember { SnackbarHostState() }

            LaunchedEffect(toastMsg) {
                if (!toastMsg.isNullOrBlank()) {
                    snackbarHostState.showSnackbar(toastMsg!!)
                    viewModel.clearToast()
                }
            }

            NvpnTheme(
                accentPreset = prefs.accentPreset,
                darkModePref = prefs.darkMode
            ) {
                val tabs = listOf(
                    NavTabItem(0, stringResource(R.string.nav_home), Icons.Rounded.Shield),
                    NavTabItem(1, stringResource(R.string.nav_apps), Icons.Rounded.Apps),
                    NavTabItem(2, stringResource(R.string.nav_settings), Icons.Rounded.Tune)
                )

                Scaffold(
                    snackbarHost = {
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier.padding(bottom = 84.dp)
                        )
                    }
                ) { innerPadding ->
                    Box(modifier = Modifier.fillMaxSize()) {
                        when (selectedTab) {
                            0 -> HomeScreen(
                                vpnState = vpnState,
                                prefs = prefs,
                                updateInfo = updateInfo,
                                updateProgress = updateProgress,
                                onToggleVpn = { toggleVpn() },
                                onScanStrategies = { viewModel.scanAllStrategies() },
                                onOpenAppsTab = { selectedTab = 1 },
                                onOpenSettingsTab = { selectedTab = 2 },
                                onInstallUpdate = { viewModel.installAvailableUpdate() },
                                contentPadding = innerPadding
                            )
                            1 -> AppsScreen(
                                apps = apps,
                                appsLoading = appsLoading,
                                iconCache = iconCache,
                                prefs = prefs,
                                onEnsureIcon = { viewModel.ensureAppIconLoaded(it) },
                                onSetTunnelMode = { viewModel.setTunnelMode(it) },
                                onSetShowSystemApps = { viewModel.setShowSystemApps(it) },
                                onToggleAppBypass = { pkg, viaNvpn -> viewModel.setAppRoutedViaNvpn(pkg, viaNvpn) },
                                onExcludeRussianApps = {
                                    val count = viewModel.applyExcludeRussianAppsPreset()
                                    viewModel.showToast(getString(R.string.toast_russian_apps_excluded, count))
                                },
                                onClearRules = { viewModel.clearPerAppRules() },
                                contentPadding = innerPadding
                            )
                            else -> SettingsScreen(
                                vpnState = vpnState,
                                prefs = prefs,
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
                                onSetDeveloperUpdates = { viewModel.setDeveloperUpdates(it) },
                                onRunDiagnostics = { viewModel.runDnsAndTtlDiagnostics() },
                                onCheckUpdates = { viewModel.checkForUpdates(silent = false) },
                                onInstallUpdate = { viewModel.installAvailableUpdate() },
                                contentPadding = innerPadding
                            )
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
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra(EXTRA_AUTO_CONNECT, false)) {
            requestConnectVpn()
        }
    }

    private fun toggleVpn() {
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
