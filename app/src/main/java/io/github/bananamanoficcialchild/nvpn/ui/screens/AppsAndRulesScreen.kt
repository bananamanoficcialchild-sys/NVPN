package io.github.bananamanoficcialchild.nvpn.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bananamanoficcialchild.nvpn.R
import io.github.bananamanoficcialchild.nvpn.core.AppRoutingPolicy
import io.github.bananamanoficcialchild.nvpn.nekoray.LiveConnectionInfo
import io.github.bananamanoficcialchild.nvpn.nekoray.NekoCoreSettings
import io.github.bananamanoficcialchild.nvpn.nekoray.NekoRepository
import io.github.bananamanoficcialchild.nvpn.nekoray.RouteAction
import io.github.bananamanoficcialchild.nvpn.nekoray.RouteMatchType
import io.github.bananamanoficcialchild.nvpn.nekoray.RoutingPreset
import io.github.bananamanoficcialchild.nvpn.ui.InstalledAppItem
import io.github.bananamanoficcialchild.nvpn.ui.UiPrefsSnapshot
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppsAndRulesScreen(
    apps: List<InstalledAppItem>,
    appsLoading: Boolean,
    iconCache: Map<String, ImageBitmap>,
    prefs: UiPrefsSnapshot,
    nekoStore: NekoRepository.StoreSnapshot,
    liveConnections: List<LiveConnectionInfo>,
    coreLogs: List<String>,
    onEnsureIcon: (String) -> Unit,
    onSetTunnelMode: (AppRoutingPolicy.TunnelMode) -> Unit,
    onSetShowSystemApps: (Boolean) -> Unit,
    onToggleAppBypass: (String, Boolean) -> Unit,
    onExcludeRussianApps: () -> Unit,
    onClearPerAppRules: () -> Unit,
    onUpdateCoreSettings: ((NekoCoreSettings) -> NekoCoreSettings) -> Unit,
    onAddCustomRule: (RouteMatchType, String, RouteAction) -> Unit,
    onToggleCustomRule: (String) -> Unit,
    onDeleteCustomRule: (String) -> Unit,
    onRefreshConnections: () -> Unit,
    onCloseAllConnections: () -> Unit,
    onClearLogs: () -> Unit,
    onCopyToast: (String) -> Unit,
    contentPadding: PaddingValues
) {
    var subTab by rememberSaveable { mutableIntStateOf(0) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = contentPadding.calculateTopPadding() + 10.dp)
    ) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            val labels = listOf(
                stringResource(R.string.subtab_apps),
                stringResource(R.string.subtab_routing),
                stringResource(R.string.subtab_logs)
            )
            labels.forEachIndexed { idx, label ->
                SegmentedButton(
                    selected = subTab == idx,
                    onClick = { subTab = idx },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = labels.size)
                ) {
                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
                }
            }
        }

        val childPadding = PaddingValues(
            top = 0.dp,
            bottom = contentPadding.calculateBottomPadding()
        )

        when (subTab) {
            0 -> AppsScreen(
                apps = apps,
                appsLoading = appsLoading,
                iconCache = iconCache,
                prefs = prefs,
                onEnsureIcon = onEnsureIcon,
                onSetTunnelMode = onSetTunnelMode,
                onSetShowSystemApps = onSetShowSystemApps,
                onToggleAppBypass = onToggleAppBypass,
                onExcludeRussianApps = onExcludeRussianApps,
                onClearRules = onClearPerAppRules,
                contentPadding = childPadding
            )
            1 -> RoutingRulesPane(
                nekoStore = nekoStore,
                onUpdateCoreSettings = onUpdateCoreSettings,
                onAddCustomRule = onAddCustomRule,
                onToggleCustomRule = onToggleCustomRule,
                onDeleteCustomRule = onDeleteCustomRule,
                contentPadding = childPadding
            )
            else -> ConnectionsAndLogsPane(
                connections = liveConnections,
                logs = coreLogs,
                onRefreshConnections = onRefreshConnections,
                onCloseAllConnections = onCloseAllConnections,
                onClearLogs = onClearLogs,
                onCopyToast = onCopyToast,
                contentPadding = childPadding
            )
        }
    }
}

@Composable
private fun RoutingRulesPane(
    nekoStore: NekoRepository.StoreSnapshot,
    onUpdateCoreSettings: ((NekoCoreSettings) -> NekoCoreSettings) -> Unit,
    onAddCustomRule: (RouteMatchType, String, RouteAction) -> Unit,
    onToggleCustomRule: (String) -> Unit,
    onDeleteCustomRule: (String) -> Unit,
    contentPadding: PaddingValues
) {
    val cs = MaterialTheme.colorScheme
    var showAddRule by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = 10.dp,
            bottom = contentPadding.calculateBottomPadding() + 96.dp,
            start = 16.dp,
            end = 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = cs.surface)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.routing_preset_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    val presets = listOf(
                        Triple(RoutingPreset.BYPASS_RU_AND_LAN, stringResource(R.string.preset_bypass_ru_title), stringResource(R.string.preset_bypass_ru_desc)),
                        Triple(RoutingPreset.GLOBAL_PROXY, stringResource(R.string.preset_global_title), stringResource(R.string.preset_global_desc)),
                        Triple(RoutingPreset.DIRECT_ALL, stringResource(R.string.preset_direct_title), stringResource(R.string.preset_direct_desc))
                    )
                    presets.forEachIndexed { idx, (preset, title, desc) ->
                        if (idx > 0) HorizontalDivider(color = cs.outline.copy(alpha = 0.2f))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onUpdateCoreSettings { it.copy(routingPreset = preset) } }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = nekoStore.coreSettings.routingPreset == preset,
                                onClick = { onUpdateCoreSettings { it.copy(routingPreset = preset) } }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(title, fontWeight = FontWeight.Medium)
                                Text(desc, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                            }
                        }
                    }
                    HorizontalDivider(color = cs.outline.copy(alpha = 0.2f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onUpdateCoreSettings { it.copy(blockAds = !it.blockAds) } }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(stringResource(R.string.routing_block_ads_title), fontWeight = FontWeight.Medium)
                            Text(stringResource(R.string.routing_block_ads_desc), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        }
                        Switch(
                            checked = nekoStore.coreSettings.blockAds,
                            onCheckedChange = { v -> onUpdateCoreSettings { it.copy(blockAds = v) } }
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.routing_custom_rules, nekoStore.customRules.size),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                FilledTonalButton(
                    onClick = { showAddRule = true },
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.action_add_rule))
                }
            }
        }

        if (nekoStore.customRules.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = cs.surface)
                ) {
                    Text(
                        text = stringResource(R.string.routing_custom_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(nekoStore.customRules, key = { it.id }) { rule ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = cs.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                BadgePill(text = rule.action.key.uppercase(), highlight = rule.action == RouteAction.PROXY)
                                BadgePill(text = rule.matchType.key, highlight = false)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(rule.value, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Switch(checked = rule.enabled, onCheckedChange = { onToggleCustomRule(rule.id) })
                        IconButton(onClick = { onDeleteCustomRule(rule.id) }) {
                            Icon(Icons.Rounded.Delete, contentDescription = null, tint = cs.error)
                        }
                    }
                }
            }
        }
    }

    if (showAddRule) {
        var matchType by remember { mutableStateOf(RouteMatchType.DOMAIN_SUFFIX) }
        var action by remember { mutableStateOf(RouteAction.DIRECT) }
        var value by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddRule = false },
            title = { Text(stringResource(R.string.action_add_rule)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (a in RouteAction.entries) {
                            FilterChip(
                                selected = action == a,
                                onClick = { action = a },
                                label = { Text(a.key.uppercase(), fontSize = 11.sp) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (mt in listOf(RouteMatchType.DOMAIN_SUFFIX, RouteMatchType.DOMAIN, RouteMatchType.IP_CIDR)) {
                            FilterChip(
                                selected = matchType == mt,
                                onClick = { matchType = mt },
                                label = { Text(mt.key.replace("_", " "), fontSize = 11.sp) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = value,
                        onValueChange = { value = it },
                        label = { Text("Domain or CIDR (e.g. youtube.com / 192.168.0.0/16)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onAddCustomRule(matchType, value, action)
                        showAddRule = false
                    },
                    enabled = value.isNotBlank()
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddRule = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }
}

@Composable
private fun ConnectionsAndLogsPane(
    connections: List<LiveConnectionInfo>,
    logs: List<String>,
    onRefreshConnections: () -> Unit,
    onCloseAllConnections: () -> Unit,
    onClearLogs: () -> Unit,
    onCopyToast: (String) -> Unit,
    contentPadding: PaddingValues
) {
    val cs = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current

    LaunchedEffect(Unit) {
        while (true) {
            onRefreshConnections()
            delay(2500L)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = 10.dp,
            bottom = contentPadding.calculateBottomPadding() + 96.dp,
            start = 16.dp,
            end = 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Live Clash API Connections
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.connections_title, connections.size),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row {
                    IconButton(onClick = onRefreshConnections) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null)
                    }
                    IconButton(onClick = onCloseAllConnections) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_close_all), tint = cs.error)
                    }
                }
            }
        }

        if (connections.isEmpty()) {
            item {
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = cs.surface)) {
                    Text(
                        text = stringResource(R.string.connections_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(connections.take(30), key = { it.id }) { conn ->
                Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = cs.surface)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(conn.destination, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = "${conn.network} · ${conn.outbound.ifBlank { "direct" }} · ↑${formatBytes(conn.uploadBytes)} ↓${formatBytes(conn.downloadBytes)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // Core Logs Header
        item {
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.logs_title, logs.size),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(logs.joinToString("\n")))
                            onCopyToast("Logs copied to clipboard")
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(R.string.action_copy), fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = onClearLogs,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, null, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(cs.surfaceVariant.copy(alpha = 0.65f))
                    .padding(12.dp)
            ) {
                Text(
                    text = if (logs.isEmpty()) stringResource(R.string.logs_empty) else logs.takeLast(120).joinToString("\n"),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = cs.onSurface
                )
            }
        }
    }
}
