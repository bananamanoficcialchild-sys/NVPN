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
                shape = RoundedCornerShape(20.dp),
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

        // 2. VPN Core Engine (sing-box 1.14 — V2Ray / Mavix / WireGuard / Hysteria2)
        item {
            SectionTitle(stringResource(R.string.section_vpn_core))
            Spacer(Modifier.height(6.dp))
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = cs.surface)
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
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

        // 3. Smart Network Adaptation & Boot
        item {
            SectionTitle(stringResource(R.string.section_smart_behavior))
            Spacer(Modifier.height(6.dp))
            Card(
                shape = RoundedCornerShape(20.dp),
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

        // 4. Appearance & TUBR Accent Themes
        item {
            SectionTitle(stringResource(R.string.section_appearance))
            Spacer(Modifier.height(6.dp))
            Card(
                shape = RoundedCornerShape(20.dp),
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
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        for (palette in NvpnPalettes.ALL) {
                            val selected = palette.preset == prefs.accentPreset
                            val swatchColor = if (palette.preset == NvpnPrefs.AccentPreset.WALLPAPER) {
                                Color(0xFF64748B)
                            } else {
                                palette.primaryBright
                            }
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(
                                        width = if (selected) 3.dp else 1.dp,
                                        color = if (selected) cs.onBackground else cs.outline.copy(alpha = 0.4f),
                                        shape = CircleShape
                                    )
                                    .clickable { onSetAccentPreset(palette.preset) },
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(20.dp))
                                } else if (palette.preset == NvpnPrefs.AccentPreset.WALLPAPER) {
                                    Text("M", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Verified Russian DNS & ICMP AutoTTL Diagnostics
        item {
            SectionTitle(stringResource(R.string.section_dns_diagnostics))
            Spacer(Modifier.height(6.dp))
            Card(
                shape = RoundedCornerShape(20.dp),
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

        // 6. GitHub Auto-Updates & About
        item {
            SectionTitle(stringResource(R.string.section_updates_about))
            Spacer(Modifier.height(6.dp))
            Card(
                shape = RoundedCornerShape(20.dp),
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
