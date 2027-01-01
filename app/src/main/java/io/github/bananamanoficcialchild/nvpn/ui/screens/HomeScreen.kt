package io.github.bananamanoficcialchild.nvpn.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bananamanoficcialchild.nvpn.R
import io.github.bananamanoficcialchild.nvpn.core.AppRoutingPolicy
import io.github.bananamanoficcialchild.nvpn.core.NvpnStrategies
import io.github.bananamanoficcialchild.nvpn.nekoray.NekoRepository
import io.github.bananamanoficcialchild.nvpn.nekoray.ProfileType
import io.github.bananamanoficcialchild.nvpn.ui.UiPrefsSnapshot
import io.github.bananamanoficcialchild.nvpn.ui.components.NvpnBrandMark
import io.github.bananamanoficcialchild.nvpn.ui.theme.LocalNvpnVisuals
import io.github.bananamanoficcialchild.nvpn.update.UpdateManifestParser
import io.github.bananamanoficcialchild.nvpn.vpn.NvpnState

@Composable
fun HomeScreen(
    vpnState: NvpnState.Snapshot,
    prefs: UiPrefsSnapshot,
    nekoStore: NekoRepository.StoreSnapshot,
    updateInfo: UpdateManifestParser.UpdateInfo?,
    updateProgress: Float?,
    onToggleVpn: () -> Unit,
    onScanStrategies: () -> Unit,
    onOpenProfilesTab: () -> Unit,
    onOpenAppsTab: () -> Unit,
    onOpenSettingsTab: () -> Unit,
    onInstallUpdate: () -> Unit,
    contentPadding: PaddingValues
) {
    val cs = MaterialTheme.colorScheme
    val visuals = LocalNvpnVisuals.current
    val isConnected = vpnState.connectionState == NvpnState.ConnectionState.CONNECTED
    val isBusy = vpnState.connectionState == NvpnState.ConnectionState.CONNECTING ||
        vpnState.connectionState == NvpnState.ConnectionState.RELOADING
    val activeProfile = nekoStore.activeProfile()
    val isBuiltIn = activeProfile.type == ProfileType.BUILTIN_ANTIDPI
    val activeStrategy = NvpnStrategies.byId(vpnState.activeStrategyId)
    val activeGroup = nekoStore.groups.firstOrNull { it.id == activeProfile.groupId }
    val shielded = !isBuiltIn && (activeProfile.shieldWithAntiDpi || nekoStore.coreSettings.shieldAllImportedWithAntiDpi)

    val buttonColor by animateColorAsState(
        targetValue = when {
            isConnected -> cs.primary
            isBusy -> cs.primary.copy(alpha = 0.7f)
            else -> cs.surfaceVariant
        },
        animationSpec = tween(visuals.durationMs(1.0f), easing = visuals.easing()),
        label = "connect_btn_color"
    )

    val pulseTransition = rememberInfiniteTransition(label = "connect_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 1.0f,
        targetValue = if (isConnected || isBusy) 1.18f else 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_scale"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 96.dp,
            start = 20.dp,
            end = 20.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header with minimalistic TUBR-style NVPN 'N' brand mark (NewTUBE 3D morph on tap)
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(RoundedCornerShape(13.dp))
                            .background(if (visuals.isDark) Color(0xFF1F1F26) else Color.White)
                            .border(
                                1.dp,
                                cs.outline.copy(alpha = 0.35f),
                                RoundedCornerShape(13.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        NvpnBrandMark(size = 30.dp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.home_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(
                            if (isConnected) cs.primary.copy(alpha = 0.16f)
                            else cs.surfaceVariant
                        )
                        .padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Text(
                        text = when (vpnState.connectionState) {
                            NvpnState.ConnectionState.CONNECTED -> stringResource(R.string.status_connected)
                            NvpnState.ConnectionState.CONNECTING -> stringResource(R.string.status_connecting)
                            NvpnState.ConnectionState.RELOADING -> stringResource(R.string.status_reloading)
                            NvpnState.ConnectionState.ERROR -> stringResource(R.string.status_error)
                            NvpnState.ConnectionState.DISCONNECTED -> stringResource(R.string.status_disconnected)
                        },
                        color = if (isConnected) cs.primary else cs.onSurfaceVariant,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // GitHub Update Banner if available
        if (updateInfo != null) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = cs.primaryContainer)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Download, null, tint = cs.primary)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.update_available_title, updateInfo.versionName),
                                    fontWeight = FontWeight.Bold,
                                    color = cs.onPrimaryContainer
                                )
                            }
                            if (updateProgress == null) {
                                Button(onClick = onInstallUpdate, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)) {
                                    Text(stringResource(R.string.action_update))
                                }
                            }
                        }
                        if (updateProgress != null) {
                            LinearProgressIndicator(
                                progress = { updateProgress },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }

        // Hero Power Toggle
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                if (isConnected || isBusy) {
                    Box(
                        modifier = Modifier
                            .size(190.dp)
                            .scale(pulseScale)
                            .clip(CircleShape)
                            .background(
                                Brush.radialGradient(
                                    listOf(cs.primary.copy(alpha = 0.28f), Color.Transparent)
                                )
                            )
                    )
                }
                Box(
                    modifier = Modifier
                        .size(156.dp)
                        .clip(CircleShape)
                        .then(
                            if (isConnected) Modifier.background(visuals.accentGradientBrush(cs.primary))
                            else Modifier.background(buttonColor)
                        )
                        .border(
                            width = 2.dp,
                            color = if (isConnected) cs.primary.copy(alpha = 0.85f) else cs.outline.copy(alpha = 0.4f),
                            shape = CircleShape
                        )
                        .clickable(onClick = onToggleVpn),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                color = cs.onPrimary,
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(44.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.PowerSettingsNew,
                                contentDescription = if (isConnected) stringResource(R.string.action_disconnect)
                                else stringResource(R.string.action_connect),
                                tint = if (isConnected) cs.onPrimary else cs.onSurface,
                                modifier = Modifier.size(54.dp)
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (isConnected) stringResource(R.string.action_disconnect)
                            else stringResource(R.string.action_connect),
                            color = if (isConnected || isBusy) cs.onPrimary else cs.onSurface,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }

        // Error card if present
        if (!vpnState.lastError.isNullOrBlank()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = cs.error.copy(alpha = 0.14f))
                ) {
                    Text(
                        text = vpnState.lastError,
                        color = cs.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        // Active Profile / Engine Card (Built-in Anti-Block OR Imported Mavix/NekoRay Server)
        item {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = cs.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenProfilesTab)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(cs.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isBuiltIn) Icons.Rounded.Shield else Icons.Rounded.Hub,
                                contentDescription = null,
                                tint = cs.primary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.card_active_profile),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = cs.onSurfaceVariant
                                )
                                BadgePill(text = activeProfile.displayBadge, highlight = true)
                                if (shielded) {
                                    BadgePill(text = "+ANTI-DPI", highlight = false)
                                }
                            }
                            Text(
                                text = if (isBuiltIn) activeStrategy.shortName else activeProfile.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = when {
                                    isBuiltIn && vpnState.scan.active -> stringResource(
                                        R.string.scan_progress_fmt,
                                        vpnState.scan.index.coerceAtLeast(1),
                                        vpnState.scan.total.coerceAtLeast(1),
                                        vpnState.scan.label
                                    )
                                    isBuiltIn -> vpnState.scan.completedBanner ?: activeStrategy.benchmarkSummary
                                    else -> buildString {
                                        append(activeProfile.endpointLabel)
                                        if (activeProfile.lastPingMs >= 0) {
                                            append(" · ${activeProfile.lastPingMs} ms")
                                        }
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.SwapHoriz,
                            contentDescription = stringResource(R.string.nav_profiles),
                            tint = cs.primary,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    // Show subscription traffic bar right on Home when active profile is from Mavix / subscription
                    val subInfo = activeGroup?.subscriptionInfo
                    if (!isBuiltIn && subInfo != null && subInfo.totalBytes > 0L) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = activeGroup.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.onSurfaceVariant
                                )
                                Text(
                                    text = "${formatBytes(subInfo.usedBytes)} / ${formatBytes(subInfo.totalBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = cs.primary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            LinearProgressIndicator(
                                progress = { subInfo.usedFraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(4.dp))
                            )
                        }
                    }
                }
            }
        }

        // Split Tunneling + Network Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val appSummary = if (prefs.tunnelMode == AppRoutingPolicy.TunnelMode.EXCLUDE_SELECTED) {
                    stringResource(R.string.home_excluded_count, prefs.directApps.size)
                } else {
                    stringResource(R.string.home_included_count, prefs.includedApps.size)
                }
                val modeLabel = if (prefs.tunnelMode == AppRoutingPolicy.TunnelMode.EXCLUDE_SELECTED) {
                    stringResource(R.string.mode_exclude_short)
                } else {
                    stringResource(R.string.mode_include_short)
                }
                CompactMetricCard(
                    icon = Icons.Rounded.Apps,
                    title = stringResource(R.string.card_split_tunnel),
                    value = appSummary,
                    subtitle = modeLabel,
                    onClick = onOpenAppsTab,
                    modifier = Modifier.weight(1f)
                )
                CompactMetricCard(
                    icon = Icons.Rounded.NetworkCheck,
                    title = stringResource(R.string.card_network),
                    value = vpnState.currentNetworkLabel.ifBlank { stringResource(R.string.network_unknown) },
                    subtitle = if (isBuiltIn) {
                        if (prefs.autoAdapt) stringResource(R.string.auto_adapt_on)
                        else stringResource(R.string.auto_adapt_off)
                    } else {
                        nekoStore.coreSettings.routingPreset.key.replace("_", " ").uppercase()
                    },
                    onClick = if (isBuiltIn) onOpenSettingsTab else onOpenAppsTab,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Live Traffic Stats when connected
        if (isConnected) {
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = cs.surface)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = stringResource(R.string.stats_downloaded),
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant
                            )
                            Text(
                                text = formatBytes(vpnState.stats.rxBytes),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = cs.primary
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = stringResource(R.string.stats_uploaded),
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant
                            )
                            Text(
                                text = formatBytes(vpnState.stats.txBytes),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = stringResource(R.string.stats_engine),
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant
                            )
                            Text(
                                text = when (vpnState.engineMode) {
                                    NvpnState.EngineMode.BUILTIN_ANTIDPI -> "Anti-DPI"
                                    NvpnState.EngineMode.SINGBOX_VPN -> "sing-box"
                                    NvpnState.EngineMode.HYBRID_SHIELDED -> "Hybrid"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // Quick Action: Auto-Scan Anti-DPI (when on Built-in) OR Manage Profiles & Subscriptions
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onScanStrategies,
                    enabled = !vpnState.scan.active,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Icon(
                        imageVector = if (vpnState.scan.active) Icons.Rounded.Radar else Icons.Rounded.Bolt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (vpnState.scan.active) {
                            stringResource(R.string.action_scanning)
                        } else {
                            stringResource(R.string.action_scan_fastest)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                OutlinedButton(
                    onClick = onOpenProfilesTab,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.height(50.dp)
                ) {
                    Icon(Icons.Rounded.Hub, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "${nekoStore.profiles.size}",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
internal fun BadgePill(text: String, highlight: Boolean) {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(if (highlight) cs.primary.copy(alpha = 0.16f) else cs.surfaceVariant)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            color = if (highlight) cs.primary else cs.onSurfaceVariant,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
private fun CompactMetricCard(
    icon: ImageVector,
    title: String,
    value: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = cs.surface),
        modifier = modifier.clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(icon, null, tint = cs.primary, modifier = Modifier.size(20.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

internal fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format("%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format("%.2f MB", mb)
    return String.format("%.2f GB", mb / 1024.0)
}
