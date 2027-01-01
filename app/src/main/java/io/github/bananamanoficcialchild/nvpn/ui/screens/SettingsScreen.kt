package io.github.bananamanoficcialchild.nvpn.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bananamanoficcialchild.nvpn.BuildConfig
import io.github.bananamanoficcialchild.nvpn.R
import io.github.bananamanoficcialchild.nvpn.core.NvpnPrefs
import io.github.bananamanoficcialchild.nvpn.core.NvpnStrategies
import io.github.bananamanoficcialchild.nvpn.nekoray.NekoCoreSettings
import io.github.bananamanoficcialchild.nvpn.ui.DiagnosticReport
import io.github.bananamanoficcialchild.nvpn.ui.UiPrefsSnapshot
import io.github.bananamanoficcialchild.nvpn.ui.theme.LocalNvpnVisuals
import io.github.bananamanoficcialchild.nvpn.ui.theme.NvpnPalettes
import io.github.bananamanoficcialchild.nvpn.update.UpdateManifestParser
import io.github.bananamanoficcialchild.nvpn.vpn.NvpnState
import kotlin.math.roundToInt

private enum class SettingsPage {
    APPEARANCE,
    MOTION,
    STRATEGIES,
    VPN_CORE,
    NETWORK_DIAGNOSTICS,
    ABOUT
}

/**
 * Clean, categorized NewTUBE-style Settings screen (`settings.css` + `SettingsView.js` hierarchy):
 * - Root view shows only 6 calm, searchable category rows grouped into Look & feel, Tunnel & engine,
 *   and App, each summarizing its active value in one line.
 * - Tapping any category smoothly transitions into its dedicated focused subpage with a back bar.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    vpnState: NvpnState.Snapshot,
    prefs: UiPrefsSnapshot,
    coreSettings: NekoCoreSettings,
    diagnostics: DiagnosticReport,
    updateInfo: UpdateManifestParser.UpdateInfo?,
    updateChecking: Boolean,
    onSelectStrategy: (String) -> Unit,
    onTestSingleStrategy: (String) -> Unit,
    onScanAllStrategies: () -> Unit,
    onSetAutoAdapt: (Boolean) -> Unit,
    onSetStartOnBoot: (Boolean) -> Unit,
    onSetAccentPreset: (NvpnPrefs.AccentPreset) -> Unit,
    onSetDarkMode: (NvpnPrefs.DarkModePref) -> Unit,
    onSetGlassiness: (Float) -> Unit,
    onSetCalmFrostedLook: (Boolean) -> Unit,
    onSetAnimationStyle: (NvpnPrefs.AnimationStyle) -> Unit,
    onSetAnimationStrength: (Float) -> Unit,
    onSetRipplesEnabled: (Boolean) -> Unit,
    onSetIntroEnabled: (Boolean) -> Unit,
    onPreviewIntro: () -> Unit,
    onSetPerformanceTier: (NvpnPrefs.PerformanceTier) -> Unit,
    onSetUiScale: (Float) -> Unit,
    onSetDeveloperUpdates: (Boolean) -> Unit,
    onUpdateCoreSettings: ((NekoCoreSettings) -> NekoCoreSettings) -> Unit,
    onExportBackup: () -> Unit,
    onRestoreBackup: () -> Unit,
    onRunDiagnostics: () -> Unit,
    onCheckUpdates: () -> Unit,
    onInstallUpdate: () -> Unit,
    contentPadding: PaddingValues
) {
    val visuals = LocalNvpnVisuals.current
    var activePageName by rememberSaveable { mutableStateOf<String?>(null) }
    val activePage = activePageName?.let { runCatching { SettingsPage.valueOf(it) }.getOrNull() }
    var searchQuery by remember { mutableStateOf("") }
    var showDnsDialog by remember { mutableStateOf(false) }

    BackHandler(enabled = activePage != null) {
        activePageName = null
    }

    AnimatedContent(
        targetState = activePage,
        transitionSpec = {
            val forward = targetState != null && initialState == null
            val dur = visuals.durationMs(0.85f)
            val ease = visuals.easing()
            (fadeIn(tween(dur, easing = ease)) +
                slideInHorizontally(tween(dur, easing = ease)) { if (forward) it / 8 else -it / 10 })
                .togetherWith(
                    fadeOut(tween((dur * 0.7f).toInt().coerceAtLeast(16), easing = ease)) +
                        slideOutHorizontally(tween(dur, easing = ease)) { if (forward) -it / 10 else it / 8 }
                )
        },
        label = "settings_drilldown"
    ) { page ->
        if (page == null) {
            SettingsRootMenu(
                prefs = prefs,
                coreSettings = coreSettings,
                updateInfo = updateInfo,
                searchQuery = searchQuery,
                onSearchChange = { searchQuery = it },
                onOpenPage = { activePageName = it.name },
                contentPadding = contentPadding
            )
        } else {
            SettingsSubPageShell(
                title = when (page) {
                    SettingsPage.APPEARANCE -> stringResource(R.string.section_appearance)
                    SettingsPage.MOTION -> stringResource(R.string.section_motion_effects)
                    SettingsPage.STRATEGIES -> stringResource(R.string.section_strategies)
                    SettingsPage.VPN_CORE -> stringResource(R.string.section_vpn_core)
                    SettingsPage.NETWORK_DIAGNOSTICS -> stringResource(R.string.section_smart_behavior)
                    SettingsPage.ABOUT -> stringResource(R.string.section_updates_about)
                },
                onBack = { activePageName = null },
                contentPadding = contentPadding
            ) {
                when (page) {
                    SettingsPage.APPEARANCE -> AppearanceSubPage(
                        prefs = prefs,
                        onSetDarkMode = onSetDarkMode,
                        onSetAccentPreset = onSetAccentPreset,
                        onSetGlassiness = onSetGlassiness,
                        onSetCalmFrostedLook = onSetCalmFrostedLook,
                        onSetUiScale = onSetUiScale
                    )
                    SettingsPage.MOTION -> MotionSubPage(
                        prefs = prefs,
                        onSetAnimationStyle = onSetAnimationStyle,
                        onSetAnimationStrength = onSetAnimationStrength,
                        onSetRipplesEnabled = onSetRipplesEnabled,
                        onSetIntroEnabled = onSetIntroEnabled,
                        onPreviewIntro = onPreviewIntro,
                        onSetPerformanceTier = onSetPerformanceTier
                    )
                    SettingsPage.STRATEGIES -> StrategiesSubPage(
                        vpnState = vpnState,
                        prefs = prefs,
                        onSelectStrategy = onSelectStrategy,
                        onTestSingleStrategy = onTestSingleStrategy,
                        onScanAllStrategies = onScanAllStrategies
                    )
                    SettingsPage.VPN_CORE -> VpnCoreSubPage(
                        coreSettings = coreSettings,
                        onUpdateCoreSettings = onUpdateCoreSettings,
                        onOpenDnsDialog = { showDnsDialog = true },
                        onExportBackup = onExportBackup,
                        onRestoreBackup = onRestoreBackup
                    )
                    SettingsPage.NETWORK_DIAGNOSTICS -> NetworkDiagnosticsSubPage(
                        prefs = prefs,
                        diagnostics = diagnostics,
                        onSetAutoAdapt = onSetAutoAdapt,
                        onSetStartOnBoot = onSetStartOnBoot,
                        onRunDiagnostics = onRunDiagnostics
                    )
                    SettingsPage.ABOUT -> AboutSubPage(
                        prefs = prefs,
                        updateInfo = updateInfo,
                        updateChecking = updateChecking,
                        onSetDeveloperUpdates = onSetDeveloperUpdates,
                        onCheckUpdates = onCheckUpdates,
                        onInstallUpdate = onInstallUpdate
                    )
                }
            }
        }
    }

    if (showDnsDialog) {
        var remote by remember { mutableStateOf(coreSettings.remoteDns) }
        var direct by remember { mutableStateOf(coreSettings.directDns) }
        var lanPort by remember { mutableStateOf(coreSettings.lanPort.toString()) }
        AlertDialog(
            onDismissRequest = { showDnsDialog = false },
            title = { Text(stringResource(R.string.pref_custom_dns_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = remote,
                        onValueChange = { remote = it },
                        label = { Text("Remote DNS (DoH / DoT / TCP)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = direct,
                        onValueChange = { direct = it },
                        label = { Text("Direct DNS (RU / Bypass)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = lanPort,
                        onValueChange = { lanPort = it.filter { c -> c.isDigit() } },
                        label = { Text("LAN Mixed Proxy Port") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateCoreSettings {
                        it.copy(
                            remoteDns = remote.trim().ifBlank { "https://94.140.14.14/dns-query" },
                            directDns = direct.trim().ifBlank { "https://8.8.8.8/dns-query" },
                            lanPort = lanPort.toIntOrNull()?.coerceIn(1024, 65535) ?: 20808
                        )
                    }
                    showDnsDialog = false
                }) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDnsDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }
}

private data class SettingsCategoryItem(
    val page: SettingsPage,
    val icon: ImageVector,
    val title: String,
    val summary: String,
    val keywords: String
)

@Composable
private fun SettingsRootMenu(
    prefs: UiPrefsSnapshot,
    coreSettings: NekoCoreSettings,
    updateInfo: UpdateManifestParser.UpdateInfo?,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onOpenPage: (SettingsPage) -> Unit,
    contentPadding: PaddingValues
) {
    val cs = MaterialTheme.colorScheme
    val activeStrategy = NvpnStrategies.byId(prefs.strategyId)
    val q = searchQuery.trim().lowercase()

    val lookFeel = listOf(
        SettingsCategoryItem(
            page = SettingsPage.APPEARANCE,
            icon = Icons.Rounded.Palette,
            title = stringResource(R.string.section_appearance),
            summary = "${prefs.accentPreset.displayName} · ${(prefs.glassiness * 100).roundToInt()}% glass · ${(prefs.uiScale * 100).roundToInt()}%",
            keywords = "theme color dark light gold google glass frosted scale appearance"
        ),
        SettingsCategoryItem(
            page = SettingsPage.MOTION,
            icon = Icons.Rounded.AutoAwesome,
            title = stringResource(R.string.section_motion_effects),
            summary = "${prefs.animationStyle.label} · ${(prefs.animationStrength * 100).roundToInt()}% · ${if (prefs.ripplesEnabled) "Ripples ON" else "Ripples OFF"}",
            keywords = "animation ripple huygens wake intro tier motion silky snappy playful liquid"
        )
    ).filter { q.isEmpty() || it.title.lowercase().contains(q) || it.summary.lowercase().contains(q) || it.keywords.contains(q) }

    val tunnelEngine = listOf(
        SettingsCategoryItem(
            page = SettingsPage.STRATEGIES,
            icon = Icons.Rounded.Bolt,
            title = stringResource(R.string.section_strategies),
            summary = activeStrategy.shortName,
            keywords = "dpi bypass strategy step split oob mss scan russia cellular"
        ),
        SettingsCategoryItem(
            page = SettingsPage.VPN_CORE,
            icon = Icons.Rounded.Hub,
            title = stringResource(R.string.section_vpn_core),
            summary = "${if (coreSettings.turboLowLatency) "Turbo ON" else "Standard"} · ${coreSettings.routingPreset.key.replace("_", " ")}",
            keywords = "sing-box mavix v2ray turbo tcp fast open shield tls fragment mux lan dns backup restore"
        ),
        SettingsCategoryItem(
            page = SettingsPage.NETWORK_DIAGNOSTICS,
            icon = Icons.Rounded.Dns,
            title = stringResource(R.string.section_smart_behavior),
            summary = "${if (prefs.autoAdapt) stringResource(R.string.auto_adapt_on) else stringResource(R.string.auto_adapt_off)} · DoH / DoT / ICMP",
            keywords = "network adapt boot dns doh dot tcp icmp ttl diagnostics"
        )
    ).filter { q.isEmpty() || it.title.lowercase().contains(q) || it.summary.lowercase().contains(q) || it.keywords.contains(q) }

    val appSection = listOf(
        SettingsCategoryItem(
            page = SettingsPage.ABOUT,
            icon = Icons.Rounded.Info,
            title = stringResource(R.string.section_updates_about),
            summary = if (updateInfo != null) stringResource(R.string.update_available_title, updateInfo.versionName)
            else "NVPN v${BuildConfig.VERSION_NAME}",
            keywords = "update version github about developer release"
        )
    ).filter { q.isEmpty() || it.title.lowercase().contains(q) || it.summary.lowercase().contains(q) || it.keywords.contains(q) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 14.dp,
            bottom = contentPadding.calculateBottomPadding() + 98.dp,
            start = 18.dp,
            end = 18.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = stringResource(R.string.nav_settings),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text(stringResource(R.string.settings_search_hint), fontSize = 14.sp) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null, modifier = Modifier.size(20.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { onSearchChange("") }) {
                                Icon(Icons.Rounded.Clear, null, modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        if (lookFeel.isNotEmpty()) {
            item {
                CategoryGroupCard(
                    header = stringResource(R.string.settings_group_look_feel),
                    items = lookFeel,
                    onOpen = onOpenPage
                )
            }
        }
        if (tunnelEngine.isNotEmpty()) {
            item {
                CategoryGroupCard(
                    header = stringResource(R.string.settings_group_tunnel),
                    items = tunnelEngine,
                    onOpen = onOpenPage
                )
            }
        }
        if (appSection.isNotEmpty()) {
            item {
                CategoryGroupCard(
                    header = stringResource(R.string.settings_group_app),
                    items = appSection,
                    onOpen = onOpenPage
                )
            }
        }
    }
}

@Composable
private fun CategoryGroupCard(
    header: String,
    items: List<SettingsCategoryItem>,
    onOpen: (SettingsPage) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = header.uppercase(),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = cs.onSurfaceVariant,
            modifier = Modifier.padding(start = 10.dp)
        )
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = cs.surface),
            modifier = Modifier.border(1.dp, cs.outline.copy(alpha = 0.22f), RoundedCornerShape(22.dp))
        ) {
            Column {
                items.forEachIndexed { idx, item ->
                    if (idx > 0) {
                        HorizontalDivider(
                            color = cs.outline.copy(alpha = 0.22f),
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpen(item.page) }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(cs.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(item.icon, null, tint = cs.primary, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = cs.onSurfaceVariant.copy(alpha = 0.7f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsSubPageShell(
    title: String,
    onBack: () -> Unit,
    contentPadding: PaddingValues,
    content: @Composable () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 98.dp,
            start = 18.dp,
            end = 18.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = cs.surface),
                modifier = Modifier.border(1.dp, cs.outline.copy(alpha = 0.22f), RoundedCornerShape(22.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    content()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AppearanceSubPage(
    prefs: UiPrefsSnapshot,
    onSetDarkMode: (NvpnPrefs.DarkModePref) -> Unit,
    onSetAccentPreset: (NvpnPrefs.AccentPreset) -> Unit,
    onSetGlassiness: (Float) -> Unit,
    onSetCalmFrostedLook: (Boolean) -> Unit,
    onSetUiScale: (Float) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            val modes = listOf(
                NvpnPrefs.DarkModePref.SYSTEM to stringResource(R.string.theme_system),
                NvpnPrefs.DarkModePref.DARK to stringResource(R.string.theme_dark),
                NvpnPrefs.DarkModePref.LIGHT to stringResource(R.string.theme_light)
            )
            modes.forEachIndexed { idx, (mode, label) ->
                SegmentedButton(
                    selected = prefs.darkMode == mode,
                    onClick = { onSetDarkMode(mode) },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = modes.size)
                ) {
                    Text(label, maxLines = 1)
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.pref_accent_color),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold
            )
            // Exact NewTUBE .theme-swatches wrapping pill grid (all 9 themes visible at once!)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (palette in NvpnPalettes.ALL) {
                    val selected = palette.preset == prefs.accentPreset
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) cs.surface else cs.surfaceVariant)
                            .border(
                                width = if (selected) 2.dp else 1.dp,
                                color = if (selected) cs.primary else Color.Transparent,
                                shape = CircleShape
                            )
                            .clickable { onSetAccentPreset(palette.preset) }
                            .padding(horizontal = 13.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .then(
                                    when {
                                        palette.isGoogleGradient -> Modifier.background(Brush.sweepGradient(NvpnPalettes.GOOGLE_COLORS))
                                        palette.isGold -> Modifier.background(Brush.linearGradient(listOf(Color(0xFFF0C869), Color(0xFFC5962B))))
                                        else -> Modifier.background(palette.primary)
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (selected) {
                                Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(10.dp))
                            }
                        }
                        Text(
                            text = palette.preset.displayName,
                            fontSize = 12.5.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                        )
                    }
                }
            }
        }

        Hairline()
        SliderSettingRow(
            title = stringResource(R.string.pref_glassiness_title),
            summary = stringResource(R.string.pref_glassiness_summary),
            valueLabel = "${(prefs.glassiness * 100f).roundToInt()}%",
            value = prefs.glassiness,
            valueRange = 0f..1f,
            onValueChange = onSetGlassiness
        )

        Hairline()
        ToggleSettingRow(
            title = stringResource(R.string.pref_calm_frosted_title),
            summary = stringResource(R.string.pref_calm_frosted_summary),
            checked = prefs.calmFrostedLook,
            onCheckedChange = onSetCalmFrostedLook
        )

        Hairline()
        SliderSettingRow(
            title = stringResource(R.string.pref_ui_scale_title),
            summary = stringResource(R.string.pref_ui_scale_summary),
            valueLabel = "${(prefs.uiScale * 100f).roundToInt()}%",
            value = prefs.uiScale,
            valueRange = 0.85f..1.15f,
            onValueChange = onSetUiScale
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MotionSubPage(
    prefs: UiPrefsSnapshot,
    onSetAnimationStyle: (NvpnPrefs.AnimationStyle) -> Unit,
    onSetAnimationStrength: (Float) -> Unit,
    onSetRipplesEnabled: (Boolean) -> Unit,
    onSetIntroEnabled: (Boolean) -> Unit,
    onPreviewIntro: () -> Unit,
    onSetPerformanceTier: (NvpnPrefs.PerformanceTier) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.pref_anim_style_title), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.pref_anim_style_summary), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (style in NvpnPrefs.AnimationStyle.entries) {
                    FilterChip(
                        selected = prefs.animationStyle == style,
                        onClick = { onSetAnimationStyle(style) },
                        label = { Text(style.label, fontSize = 12.sp) }
                    )
                }
            }
        }

        Hairline()
        SliderSettingRow(
            title = stringResource(R.string.pref_anim_strength_title),
            summary = stringResource(R.string.pref_anim_strength_summary),
            valueLabel = "${(prefs.animationStrength * 100f).roundToInt()}%",
            value = prefs.animationStrength,
            valueRange = 0f..1.5f,
            onValueChange = onSetAnimationStrength
        )

        Hairline()
        ToggleSettingRow(
            title = stringResource(R.string.pref_ripples_title),
            summary = stringResource(R.string.pref_ripples_summary),
            checked = prefs.ripplesEnabled,
            onCheckedChange = onSetRipplesEnabled
        )

        Hairline()
        ToggleSettingRow(
            title = stringResource(R.string.pref_intro_title),
            summary = stringResource(R.string.pref_intro_summary),
            checked = prefs.introEnabled,
            onCheckedChange = onSetIntroEnabled
        )
        OutlinedButton(
            onClick = onPreviewIntro,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.action_preview_intro))
        }

        Hairline()
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.pref_perf_tier_title), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                for (tier in NvpnPrefs.PerformanceTier.entries) {
                    FilterChip(
                        selected = prefs.performanceTier == tier,
                        onClick = { onSetPerformanceTier(tier) },
                        label = { Text(tier.label, fontSize = 12.sp) }
                    )
                }
            }
        }
    }
}

@Composable
private fun StrategiesSubPage(
    vpnState: NvpnState.Snapshot,
    prefs: UiPrefsSnapshot,
    onSelectStrategy: (String) -> Unit,
    onTestSingleStrategy: (String) -> Unit,
    onScanAllStrategies: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        FilledTonalButton(
            onClick = onScanAllStrategies,
            enabled = !vpnState.scan.active,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.Bolt, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                text = if (vpnState.scan.active) {
                    stringResource(
                        R.string.scan_progress_fmt,
                        vpnState.scan.index.coerceAtLeast(1),
                        vpnState.scan.total.coerceAtLeast(1),
                        vpnState.scan.label
                    )
                } else {
                    stringResource(R.string.action_auto_find_strategy)
                },
                fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(Modifier.height(4.dp))
        NvpnStrategies.ALL.forEachIndexed { idx, strategy ->
            if (idx > 0) Hairline()
            val selected = strategy.id == prefs.strategyId
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectStrategy(strategy.id) }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = selected, onClick = { onSelectStrategy(strategy.id) })
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strategy.shortName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                    Text(
                        text = strategy.benchmarkSummary,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { onTestSingleStrategy(strategy.id) },
                    enabled = !vpnState.scan.active
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(R.string.action_test_strategy), tint = cs.primary)
                }
            }
        }
    }
}

@Composable
private fun VpnCoreSubPage(
    coreSettings: NekoCoreSettings,
    onUpdateCoreSettings: ((NekoCoreSettings) -> NekoCoreSettings) -> Unit,
    onOpenDnsDialog: () -> Unit,
    onExportBackup: () -> Unit,
    onRestoreBackup: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column {
        ToggleSettingRow(
            title = stringResource(R.string.pref_turbo_low_latency_title),
            summary = stringResource(R.string.pref_turbo_low_latency_summary),
            checked = coreSettings.turboLowLatency,
            onCheckedChange = { v -> onUpdateCoreSettings { it.copy(turboLowLatency = v) } }
        )
        Hairline()
        ToggleSettingRow(
            title = stringResource(R.string.pref_global_shield_title),
            summary = stringResource(R.string.pref_global_shield_summary),
            checked = coreSettings.shieldAllImportedWithAntiDpi,
            onCheckedChange = { v -> onUpdateCoreSettings { it.copy(shieldAllImportedWithAntiDpi = v) } }
        )
        Hairline()
        ToggleSettingRow(
            title = stringResource(R.string.pref_tls_fragment_title),
            summary = stringResource(R.string.pref_tls_fragment_summary),
            checked = coreSettings.tlsFragment,
            onCheckedChange = { v -> onUpdateCoreSettings { it.copy(tlsFragment = v) } }
        )
        Hairline()
        ToggleSettingRow(
            title = stringResource(R.string.pref_mux_title),
            summary = stringResource(R.string.pref_mux_summary),
            checked = coreSettings.muxEnabled,
            onCheckedChange = { v -> onUpdateCoreSettings { it.copy(muxEnabled = v) } }
        )
        Hairline()
        ToggleSettingRow(
            title = stringResource(R.string.pref_sniff_title),
            summary = stringResource(R.string.pref_sniff_summary),
            checked = coreSettings.sniffEnabled,
            onCheckedChange = { v -> onUpdateCoreSettings { it.copy(sniffEnabled = v) } }
        )
        Hairline()
        ToggleSettingRow(
            title = stringResource(R.string.pref_allow_lan_title),
            summary = stringResource(R.string.pref_allow_lan_summary, coreSettings.lanPort),
            checked = coreSettings.allowLan,
            onCheckedChange = { v -> onUpdateCoreSettings { it.copy(allowLan = v) } }
        )
        Hairline()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenDnsDialog)
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.pref_custom_dns_title), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(
                    text = "${coreSettings.remoteDns} · ${coreSettings.directDns}",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(Icons.Rounded.Tune, null, tint = cs.primary, modifier = Modifier.size(18.dp))
        }
        Hairline()
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onExportBackup, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.Save, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_backup_export), fontSize = 12.sp)
            }
            OutlinedButton(onClick = onRestoreBackup, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.UploadFile, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_backup_restore), fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun NetworkDiagnosticsSubPage(
    prefs: UiPrefsSnapshot,
    diagnostics: DiagnosticReport,
    onSetAutoAdapt: (Boolean) -> Unit,
    onSetStartOnBoot: (Boolean) -> Unit,
    onRunDiagnostics: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ToggleSettingRow(
            title = stringResource(R.string.pref_auto_adapt_title),
            summary = stringResource(R.string.pref_auto_adapt_summary),
            checked = prefs.autoAdapt,
            onCheckedChange = onSetAutoAdapt
        )
        Hairline()
        ToggleSettingRow(
            title = stringResource(R.string.pref_boot_title),
            summary = stringResource(R.string.pref_boot_summary),
            checked = prefs.startOnBoot,
            onCheckedChange = onSetStartOnBoot
        )
        Hairline()
        Spacer(Modifier.height(4.dp))
        Text("DoH: 94.140.14.14 → 8.8.8.8 → 208.67.222.222 → 1.1.1.1", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        Text("DoT :853: 94.140.14.14 · 9.9.9.9 · 8.8.8.8 · 1.1.1.1", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        Text("TCP :53: 8.8.8.8 · 94.140.14.14 · 9.9.9.9 · 1.1.1.1 (IPv4-only)", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        if (diagnostics.dohResult != null || diagnostics.tcpDnsResult != null) {
            Text(
                text = "DoH: ${diagnostics.dohResult ?: "-"}  |  TCP:53: ${diagnostics.tcpDnsResult ?: "-"}  |  ICMP TTL: ${diagnostics.icmpTtl ?: "N/A"}",
                style = MaterialTheme.typography.bodySmall,
                color = cs.primary,
                fontWeight = FontWeight.Medium
            )
        }
        OutlinedButton(
            onClick = onRunDiagnostics,
            enabled = !diagnostics.running,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (diagnostics.running) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
            } else {
                Icon(Icons.Rounded.Dns, null, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.action_run_dns_diagnostics))
        }
    }
}

@Composable
private fun AboutSubPage(
    prefs: UiPrefsSnapshot,
    updateInfo: UpdateManifestParser.UpdateInfo?,
    updateChecking: Boolean,
    onSetDeveloperUpdates: (Boolean) -> Unit,
    onCheckUpdates: () -> Unit,
    onInstallUpdate: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("NVPN v${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("ciadpi 306b65d4 · hev-tunnel 2.21.0 · sing-box 1.14.13", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            if (updateInfo != null) {
                FilledTonalButton(onClick = onInstallUpdate) {
                    Text(stringResource(R.string.action_update))
                }
            } else {
                OutlinedButton(onClick = onCheckUpdates, enabled = !updateChecking) {
                    Icon(Icons.Rounded.SystemUpdate, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_check_updates))
                }
            }
        }
        Hairline()
        ToggleSettingRow(
            title = stringResource(R.string.pref_dev_updates_title),
            summary = stringResource(R.string.pref_dev_updates_summary),
            checked = prefs.developerUpdates,
            onCheckedChange = onSetDeveloperUpdates
        )
    }
}

@Composable
private fun Hairline() {
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.20f))
}

@Composable
private fun ToggleSettingRow(
    title: String,
    summary: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(text = summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SliderSettingRow(
    title: String,
    summary: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
        }
        Text(text = summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier.fillMaxWidth()
        )
    }
}
