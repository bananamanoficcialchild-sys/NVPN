package io.github.bananamanoficcialchild.nvpn.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Search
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
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bananamanoficcialchild.nvpn.R
import io.github.bananamanoficcialchild.nvpn.core.AppRoutingPolicy
import io.github.bananamanoficcialchild.nvpn.core.SmartAppClassifier
import io.github.bananamanoficcialchild.nvpn.ui.InstalledAppItem
import io.github.bananamanoficcialchild.nvpn.ui.UiPrefsSnapshot

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
    onApplyAiPlan: (SmartAppClassifier.AiPlan) -> Unit,
    onExportAppList: () -> String,
    onCopyToast: (String) -> Unit,
    onClearRules: () -> Unit,
    contentPadding: PaddingValues
) {
    var searchQuery by remember { mutableStateOf("") }
    var showAiDialog by remember { mutableStateOf(false) }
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
            top = contentPadding.calculateTopPadding() + 8.dp,
            bottom = contentPadding.calculateBottomPadding() + 98.dp,
            start = 16.dp,
            end = 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilledTonalButton(
                        onClick = { showAiDialog = true },
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = stringResource(R.string.action_ai_scan),
                            maxLines = 1,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    FilledTonalButton(
                        onClick = onExcludeRussianApps,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.AutoFixHigh, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = stringResource(R.string.action_exclude_russian_apps),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontSize = 12.5.sp
                        )
                    }
                    OutlinedButton(
                        onClick = onClearRules,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 10.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = stringResource(R.string.action_clear_all), modifier = Modifier.size(18.dp))
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(stringResource(R.string.apps_search_hint), fontSize = 13.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Rounded.Clear, null, modifier = Modifier.size(18.dp))
                                }
                            }
                        },
                        singleLine = true,
                        shape = CircleShape,
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = prefs.showSystemApps,
                        onClick = { onSetShowSystemApps(!prefs.showSystemApps) },
                        label = { Text("Sys", fontSize = 12.sp) }
                    )
                }
            }
        }

        if (appsLoading) {
            item {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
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

    if (showAiDialog) {
        AiAppAssistantDialog(
            apps = apps,
            includeSystemApps = prefs.showSystemApps,
            onDismiss = { showAiDialog = false },
            onApplyPlan = { plan ->
                onApplyAiPlan(plan)
                showAiDialog = false
            },
            onExportAppList = onExportAppList,
            onCopyToast = onCopyToast
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiAppAssistantDialog(
    apps: List<InstalledAppItem>,
    includeSystemApps: Boolean,
    onDismiss: () -> Unit,
    onApplyPlan: (SmartAppClassifier.AiPlan) -> Unit,
    onExportAppList: () -> String,
    onCopyToast: (String) -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current
    val metas = remember(apps) { apps.map { it.toMetadata() } }
    var prompt by remember { mutableStateOf("") }
    var activePreset by remember { mutableStateOf<SmartAppClassifier.QuickPreset?>(SmartAppClassifier.QuickPreset.SMART_RU_OPTIMIZE) }

    val plan = remember(prompt, activePreset, metas, includeSystemApps) {
        if (prompt.isNotBlank()) {
            SmartAppClassifier.interpretPrompt(prompt, metas, includeSystemApps)
        } else {
            SmartAppClassifier.buildPresetPlan(
                activePreset ?: SmartAppClassifier.QuickPreset.SMART_RU_OPTIMIZE,
                metas,
                includeSystemApps
            )
        }
    }

    val copiedToast = stringResource(R.string.toast_app_list_copied)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = cs.primary, modifier = Modifier.size(20.dp))
                Text(stringResource(R.string.ai_assistant_title), fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = prompt,
                    onValueChange = {
                        prompt = it
                        if (it.isNotBlank()) activePreset = null
                    },
                    placeholder = { Text(stringResource(R.string.ai_assistant_hint), fontSize = 13.sp) },
                    trailingIcon = {
                        if (prompt.isNotEmpty()) {
                            IconButton(onClick = { prompt = "" }) {
                                Icon(Icons.Rounded.Clear, null, modifier = Modifier.size(18.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth()
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = prompt.isBlank() && activePreset == SmartAppClassifier.QuickPreset.SMART_RU_OPTIMIZE,
                        onClick = {
                            prompt = ""
                            activePreset = SmartAppClassifier.QuickPreset.SMART_RU_OPTIMIZE
                        },
                        label = { Text(stringResource(R.string.ai_preset_smart_ru), fontSize = 12.sp) }
                    )
                    FilterChip(
                        selected = prompt.isBlank() && activePreset == SmartAppClassifier.QuickPreset.DESELECT_ALL_GAMES,
                        onClick = {
                            prompt = ""
                            activePreset = SmartAppClassifier.QuickPreset.DESELECT_ALL_GAMES
                        },
                        label = { Text(stringResource(R.string.ai_preset_no_games), fontSize = 12.sp) }
                    )
                    FilterChip(
                        selected = prompt.isBlank() && activePreset == SmartAppClassifier.QuickPreset.DESELECT_UNCHANGED_IN_RU,
                        onClick = {
                            prompt = ""
                            activePreset = SmartAppClassifier.QuickPreset.DESELECT_UNCHANGED_IN_RU
                        },
                        label = { Text(stringResource(R.string.ai_preset_unchanged_ru), fontSize = 12.sp) }
                    )
                }

                // Live Preview
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = cs.surfaceVariant.copy(alpha = 0.55f))
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = plan.summary,
                            style = MaterialTheme.typography.labelLarge,
                            color = cs.primary,
                            fontWeight = FontWeight.Bold
                        )
                        plan.groups.take(6).forEach { grp ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${grp.label} (${grp.packages.size})",
                                    fontSize = 12.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                BadgePill(
                                    text = if (grp.routeViaNvpn) "NVPN" else "DIRECT",
                                    highlight = grp.routeViaNvpn
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = cs.outline.copy(alpha = 0.22f))

                OutlinedButton(
                    onClick = {
                        val exported = onExportAppList()
                        clipboard.setText(AnnotatedString(exported))
                        onCopyToast(copiedToast)
                    },
                    shape = CircleShape,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_copy_app_list), fontSize = 12.5.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onApplyPlan(plan) },
                enabled = !plan.isEmpty,
                shape = CircleShape
            ) {
                Text(stringResource(R.string.action_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        }
    )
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
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(cs.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (iconBitmap != null) {
                    Image(bitmap = iconBitmap, contentDescription = null, modifier = Modifier.fillMaxSize())
                } else {
                    Icon(Icons.Rounded.Android, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.width(12.dp))
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = item.label,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (item.isRussianService) {
                    BadgePill(text = "RU", highlight = false)
                } else if (item.isGameFlag || item.smartCategory == SmartAppClassifier.AppCategory.GAME_UNBLOCKED ||
                    item.smartCategory == SmartAppClassifier.AppCategory.GAME_GEO_BLOCKED
                ) {
                    BadgePill(text = "GAME", highlight = false)
                }
            }
            Spacer(Modifier.width(8.dp))
            Switch(checked = routedViaNvpn, onCheckedChange = onToggle)
        }
    }
}
