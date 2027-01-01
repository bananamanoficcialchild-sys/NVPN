package io.github.bananamanoficcialchild.nvpn.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SystemUpdate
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bananamanoficcialchild.nvpn.BuildConfig
import io.github.bananamanoficcialchild.nvpn.R
import io.github.bananamanoficcialchild.nvpn.core.NvpnPrefs
import io.github.bananamanoficcialchild.nvpn.core.NvpnStrategies
import io.github.bananamanoficcialchild.nvpn.nekoray.NekoCoreSettings
import io.github.bananamanoficcialchild.nvpn.ui.DiagnosticReport
import io.github.bananamanoficcialchild.nvpn.ui.UiPrefsSnapshot
import io.github.bananamanoficcialchild.nvpn.ui.theme.NvpnPalettes
import io.github.bananamanoficcialchild.nvpn.update.UpdateManifestParser
import io.github.bananamanoficcialchild.nvpn.vpn.NvpnState
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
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
    val cs = MaterialTheme.colorScheme
    var showDnsDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 96.dp,
            start = 16.dp,
            end = 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = stringResource(R.string.settings_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
        }

        // 1. Top 5 Proven Russian Cellular Anti-DPI Strategies
        item {
            SectionTitle(stringResource(R.string.section_strategies))
            Spacer(Modifier.height(6.dp))
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = cs.surface)
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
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
                    Spacer(Modifier.height(8.dp))

                    NvpnStrategies.ALL.forEachIndexed { idx, strategy ->
                        if (idx > 0) HorizontalDivider(color = cs.outline.copy(alpha = 0.25f))
                        val selected = strategy.id == prefs.strategyId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectStrategy(strategy.id) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = selected,
                                onClick = { onSelectStrategy(strategy.id) }
                            )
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
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = stringResource(R.string.action_test_strategy),
                                    tint = cs.primary
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. VPN Core Engine (sing-box 1.14 — Mavix / V2Ray / WireGuard / Hysteria2)
        item {
            SectionTitle(stringResource(R.string.section_vpn_core))
            Spacer(Modifier.height(6.dp))
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = cs.surface)
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    ToggleSettingRow(
                        title = stringResource(R.string.pref_turbo_low_latency_title),
                        summary = stringResource(R.string.pref_turbo_low_latency_summary),
                        checked = coreSettings.turboLowLatency,
                        onCheckedChange = { v -> onUpdateCoreSettings { it.copy(turboLowLatency = v) } }
                    )
                    HorizontalDivider(color = cs.outline.copy(alpha = 0.25f))
                    ToggleSettingRow(
                        title = stringResource(R.string.pref_global_shield_title),
                        summary = stringResource(R.string.pref_global_shield_summary),
                        checked = coreSettings.shieldAllImportedWithAntiDpi,
                        onCheckedChange = { v -> onUpdateCoreSettings { it.copy(shieldAllImportedWithAntiDpi = v) } }
                    )
                    HorizontalDivider(color = cs.outline.copy(alpha = 0.25f))
                    ToggleSettingRow(
                        title = stringResource(R.string.pref_tls_fragment_title),
                        summary = stringResource(R.string.pref_tls_fragment_summary),
                        checked = coreSettings.tlsFragment,
                        onCheckedChange = { v -> onUpdateCoreSettings { it.copy(tlsFragment = v) } }
                    )
                    HorizontalDivider(color = cs.outline.copy(alpha = 0.25f))
                    ToggleSettingRow(
                        title = stringResource(R.string.pref_mux_title),
                        summary = stringResource(R.string.pref_mux_summary),
                        checked = coreSettings.muxEnabled,
                        onCheckedChange = { v -> onUpdateCoreSettings { it.copy(muxEnabled = v) } }
                    )
                    HorizontalDivider(color = cs.outline.copy(alpha = 0.25f))
                    ToggleSettingRow(
                        title = stringResource(R.string.pref_sniff_title),
                        summary = stringResource(R.string.pref_sniff_summary),
                        checked = coreSettings.sniffEnabled,
                        onCheckedChange = { v -> onUpdateCoreSettings { it.copy(sniffEnabled = v) } }
                    )
                    HorizontalDivider(color = cs.outline.copy(alpha = 0.25f))
                    ToggleSettingRow(
                        title = stringResource(R.string.pref_allow_lan_title),
                        summary = stringResource(R.string.pref_allow_lan_summary, coreSettings.lanPort),
                        checked = coreSettings.allowLan,
                        onCheckedChange = { v -> onUpdateCoreSettings { it.copy(allowLan = v) } }
                    )
                    HorizontalDivider(color = cs.outline.copy(alpha = 0.25f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showDnsDialog = true }
                            .padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.pref_custom_dns_title),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = "Remote: ${coreSettings.remoteDns}\nDirect: ${coreSettings.directDns}",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }
                    HorizontalDivider(color = cs.outline.copy(alpha = 0.25f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onExportBackup,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Save, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.action_backup_export), fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = onRestoreBackup,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.UploadFile, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.action_backup_restore), fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        // 3. NewTUBE Appearance (All 9 Color Themes, Light/Dark, Liquid Glassiness, Calm Frosted Look, UI Scale)
        item {
            SectionTitle(stringResource(R.string.section_appearance))
            Spacer(Modifier.height(6.dp))
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = cs.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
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

                    Text(
                        text = stringResource(R.string.pref_accent_color),
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurfaceVariant
                    )
                    // All 9 NewTUBE color themes with named pills & Google 4-color gradient dot
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (palette in NvpnPalettes.ALL) {
                            val selected = palette.preset == prefs.accentPreset
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (selected) cs.primary.copy(alpha = 0.16f) else cs.surfaceVariant)
                                    .border(
                                        width = if (selected) 1.5.dp else 1.dp,
                                        color = if (selected) cs.primary else cs.outline.copy(alpha = 0.3f),
                                        shape = RoundedCornerShape(999.dp)
                                    )
                                    .clickable { onSetAccentPreset(palette.preset) }
                                    .padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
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
                                        Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(11.dp))
                                    }
                                }
                                Text(
                                    text = palette.preset.displayName,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) cs.primary else cs.onSurface
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = cs.outline.copy(alpha = 0.25f))

                    // Liquid Glassiness slider (0%..100%)
                    SliderSettingRow(
                        title = stringResource(R.string.pref_glassiness_title),
                        summary = stringResource(R.string.pref_glassiness_summary),
                        valueLabel = "${(prefs.glassiness * 100f).roundToInt()}%",
                        value = prefs.glassiness,
                        valueRange = 0f..1f,
                        onValueChange = onSetGlassiness
                    )

                    HorizontalDivider(color = cs.outline.copy(alpha = 0.25f))

                    ToggleSettingRow(
                        title = stringResource(R.string.pref_calm_frosted_title),
                        summary = stringResource(R.string.pref_calm_frosted_summary),
                        checked = prefs.calmFrostedLook,
                        onCheckedChange = onSetCalmFrostedLook
                    )

                    HorizontalDivider(color = cs.outline.copy(alpha = 0.25f))

                    // UI Scale slider (85%..115%)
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
        }

        // 4. NewTUBE Motion & Effects (Animation Style, Strength, Huygens Ripples, Launch Intro, Visual Effects Tier)
        item {
            SectionTitle(stringResource(R.string.section_motion_effects))
            Spacer(Modifier.height(6.dp))
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = cs.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.pref_anim_style_title),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = stringResource(R.string.pref_anim_style_summary),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        for (style in NvpnPrefs.AnimationStyle.entries) {
                            FilterChip(
                                selected = prefs.animationStyle == style,
                                onClick = { onSetAnimationStyle(style) },
                                label = { Text(style.label, fontSize = 12.sp) }
                            )
                        }
                    }

                    HorizontalDivider(color = cs.outline.copy(alpha = 0.25f))

                    SliderSettingRow(
                        title = stringResource(R.string.pref_anim_strength_title),
                        summary = stringResource(R.string.pref_anim_strength_summary),
                        valueLabel = "${(prefs.animationStrength * 100f).roundToInt()}%",
                        value = prefs.animationStrength,
                        valueRange = 0f..1.5f,
                        onValueChange = onSetAnimationStrength
                    )

                    HorizontalDivider(color = cs.outline.copy(alpha = 0.25f))

                    ToggleSettingRow(
                        title = stringResource(R.string.pref_ripples_title),
                        summary = stringResource(R.string.pref_ripples_summary),
                        checked = prefs.ripplesEnabled,
                        onCheckedChange = onSetRipplesEnabled
                    )

                    HorizontalDivider(color = cs.outline.copy(alpha = 0.25f))

                    ToggleSettingRow(
                        title = stringResource(R.string.pref_intro_title),
                        summary = stringResource(R.string.pref_intro_summary),
                        checked = prefs.introEnabled,
                        onCheckedChange = onSetIntroEnabled
                    )
                    OutlinedButton(
                        onClick = onPreviewIntro,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_preview_intro))
                    }

                    HorizontalDivider(color = cs.outline.copy(alpha = 0.25f))

                    Text(
                        text = stringResource(R.string.pref_perf_tier_title),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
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

        // 5. Smart Network Adaptation & Boot
        item {
            SectionTitle(stringResource(R.string.section_smart_behavior))
            Spacer(Modifier.height(6.dp))
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = cs.surface)
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    ToggleSettingRow(
                        title = stringResource(R.string.pref_auto_adapt_title),
                        summary = stringResource(R.string.pref_auto_adapt_summary),
                        checked = prefs.autoAdapt,
                        onCheckedChange = onSetAutoAdapt
                    )
                    HorizontalDivider(color = cs.outline.copy(alpha = 0.25f))
                    ToggleSettingRow(
                        title = stringResource(R.string.pref_boot_title),
                        summary = stringResource(R.string.pref_boot_summary),
                        checked = prefs.startOnBoot,
                        onCheckedChange = onSetStartOnBoot
                    )
                }
            }
        }

        // 6. Verified Russian DNS & ICMP AutoTTL Diagnostics
        item {
            SectionTitle(stringResource(R.string.section_dns_diagnostics))
            Spacer(Modifier.height(6.dp))
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = cs.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "DoH: 94.140.14.14 → 8.8.8.8 → 208.67.222.222 → 1.1.1.1",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                    Text(
                        text = "DoT :853: 94.140.14.14 · 9.9.9.9 · 8.8.8.8 · 1.1.1.1",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                    Text(
                        text = "TCP :53: 8.8.8.8 · 94.140.14.14 · 9.9.9.9 · 1.1.1.1 (IPv4-only)",
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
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
        }

        // 7. GitHub Auto-Updates & About
        item {
            SectionTitle(stringResource(R.string.section_updates_about))
            Spacer(Modifier.height(6.dp))
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = cs.surface)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "NVPN v${BuildConfig.VERSION_NAME}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "ciadpi 306b65d4 · hev-tunnel 2.21.0 · sing-box 1.14.13",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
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
                    HorizontalDivider(color = cs.outline.copy(alpha = 0.25f))
                    ToggleSettingRow(
                        title = stringResource(R.string.pref_dev_updates_title),
                        summary = stringResource(R.string.pref_dev_updates_summary),
                        checked = prefs.developerUpdates,
                        onCheckedChange = onSetDeveloperUpdates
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

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 4.dp)
    )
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
