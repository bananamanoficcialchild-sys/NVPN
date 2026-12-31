package io.github.bananamanoficcialchild.nvpn.ui.screens

import androidx.compose.foundation.Image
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
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bananamanoficcialchild.nvpn.R
import io.github.bananamanoficcialchild.nvpn.core.AppRoutingPolicy
import io.github.bananamanoficcialchild.nvpn.ui.InstalledAppItem
import io.github.bananamanoficcialchild.nvpn.ui.UiPrefsSnapshot

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppsScreen(
    apps: List<InstalledAppItem>,
    appsLoading: Boolean,
    iconCache: Map<String, ImageBitmap>,
    prefs: UiPrefsSnapshot,
    onEnsureIcon: (String) -> Unit,
    onSetTunnelMode: (AppRoutingPolicy.TunnelMode) -> Unit,
    onSetShowSystemApps: (Boolean) -> Unit,
    onToggleAppBypass: (String, Boolean) -> Unit,
    onExcludeRussianApps: () -> Unit,
    onClearRules: () -> Unit,
    contentPadding: PaddingValues
) {
    val cs = MaterialTheme.colorScheme
    var searchQuery by remember { mutableStateOf("") }
    val isExcludeMode = prefs.tunnelMode == AppRoutingPolicy.TunnelMode.EXCLUDE_SELECTED

    val filtered = remember(apps, searchQuery, prefs.showSystemApps, prefs.directApps, prefs.includedApps, prefs.tunnelMode) {
        val q = searchQuery.trim().lowercase()
        apps.asSequence()
            .filter { prefs.showSystemApps || !it.isSystem }
            .filter {
                q.isEmpty() ||
                    it.label.lowercase().contains(q) ||
                    it.packageName.lowercase().contains(q)
            }
            .sortedWith(
                compareByDescending<InstalledAppItem> { item ->
                    if (isExcludeMode) item.packageName in prefs.directApps
                    else item.packageName in prefs.includedApps
                }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.label }
            )
            .toList()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 96.dp,
            start = 16.dp,
            end = 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.apps_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isExcludeMode) {
                        stringResource(R.string.apps_desc_exclude)
                    } else {
                        stringResource(R.string.apps_desc_include)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant
                )

                // Exclude vs Include-Only Segmented Control
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = isExcludeMode,
                        onClick = { onSetTunnelMode(AppRoutingPolicy.TunnelMode.EXCLUDE_SELECTED) },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                    ) {
                        Text(
                            text = stringResource(R.string.mode_exclude_tab, prefs.directApps.size),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    SegmentedButton(
                        selected = !isExcludeMode,
                        onClick = { onSetTunnelMode(AppRoutingPolicy.TunnelMode.INCLUDE_ONLY) },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                    ) {
                        Text(
                            text = stringResource(R.string.mode_include_tab, prefs.includedApps.size),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // One-tap Exclude Russian Apps preset + Clear
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = onExcludeRussianApps,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.AutoFixHigh, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.action_exclude_russian_apps),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = onClearRules,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = stringResource(R.string.action_clear_all), modifier = Modifier.size(18.dp))
                    }
                }

                // Search bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(stringResource(R.string.apps_search_hint)) },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Clear, null)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                // System apps toggle chip + count
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = prefs.showSystemApps,
                        onClick = { onSetShowSystemApps(!prefs.showSystemApps) },
                        label = { Text(stringResource(R.string.apps_show_system)) }
                    )
                    Text(
                        text = stringResource(R.string.apps_count_fmt, filtered.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = cs.onSurfaceVariant
                    )
                }
            }
        }

        if (appsLoading) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
        } else {
            items(filtered, key = { it.packageName }) { app ->
                val routedViaNvpn = if (isExcludeMode) {
                    app.packageName !in prefs.directApps
                } else {
                    app.packageName in prefs.includedApps
                }
                LaunchedEffect(app.packageName) {
                    onEnsureIcon(app.packageName)
                }
                AppRouteRow(
                    item = app,
                    iconBitmap = iconCache[app.packageName],
                    routedViaNvpn = routedViaNvpn,
                    onToggle = { next -> onToggleAppBypass(app.packageName, next) }
                )
            }
        }
    }
}

@Composable
private fun AppRouteRow(
    item: InstalledAppItem,
    iconBitmap: ImageBitmap?,
    routedViaNvpn: Boolean,
    onToggle: (Boolean) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = cs.surface),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!routedViaNvpn) }
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(cs.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (iconBitmap != null) {
                    Image(
                        bitmap = iconBitmap,
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(Icons.Rounded.Android, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(24.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = item.label,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (item.isRussianService) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(cs.surfaceVariant)
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = "RU",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = cs.onSurfaceVariant
                            )
                        }
                    }
                }
                Text(
                    text = item.packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (routedViaNvpn) {
                        stringResource(R.string.app_route_nvpn)
                    } else {
                        stringResource(R.string.app_route_direct)
                    },
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (routedViaNvpn) cs.primary else cs.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            Switch(
                checked = routedViaNvpn,
                onCheckedChange = onToggle
            )
        }
    }
}
