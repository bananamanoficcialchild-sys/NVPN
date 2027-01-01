package io.github.bananamanoficcialchild.nvpn.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.MultiFormatWriter
import io.github.bananamanoficcialchild.nvpn.R
import io.github.bananamanoficcialchild.nvpn.nekoray.NekoLatencyTester
import io.github.bananamanoficcialchild.nvpn.nekoray.NekoRepository
import io.github.bananamanoficcialchild.nvpn.nekoray.NekoUriParser
import io.github.bananamanoficcialchild.nvpn.nekoray.ProfileGroup
import io.github.bananamanoficcialchild.nvpn.nekoray.ProfileType
import io.github.bananamanoficcialchild.nvpn.nekoray.ProxyProfile
import io.github.bananamanoficcialchild.nvpn.nekoray.SingBoxConfigGenerator
import io.github.bananamanoficcialchild.nvpn.ui.NvpnViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProfilesScreen(
    nekoStore: NekoRepository.StoreSnapshot,
    selectedGroupId: String,
    nekoBusy: Boolean,
    latencyTesting: Boolean,
    onSelectGroup: (String) -> Unit,
    onSelectProfile: (String) -> Unit,
    onImportClipboard: (String) -> Unit,
    onAddSubscription: (name: String, url: String) -> Unit,
    onRefreshSubscription: (String) -> Unit,
    onRefreshAllSubscriptions: () -> Unit,
    onDeleteGroup: (String) -> Unit,
    onScanQrCode: () -> Unit,
    onImportFile: () -> Unit,
    onExportBackup: () -> Unit,
    onRestoreBackup: () -> Unit,
    onSaveProfile: (ProxyProfile) -> Unit,
    onDeleteProfile: (String) -> Unit,
    onToggleProfileShield: (String) -> Unit,
    onTestSingleProfile: (String, Boolean) -> Unit,
    onTestGroupLatency: (String, Boolean) -> Unit,
    onSortByLatency: () -> Unit,
    onSelectFastest: (String) -> Unit,
    onRemoveDuplicates: () -> Unit,
    onClearUnavailable: () -> Unit,
    onCreateAutoFastest: (String) -> Unit,
    onCopyToast: (String) -> Unit,
    contentPadding: PaddingValues
) {
    val cs = MaterialTheme.colorScheme
    val clipboard = LocalClipboardManager.current

    var searchQuery by remember { mutableStateOf("") }
    var showImportDialog by remember { mutableStateOf(false) }
    var showSubDialog by remember { mutableStateOf(false) }
    var showChainDialog by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf<ProxyProfile?>(null) }
    var shareProfile by remember { mutableStateOf<ProxyProfile?>(null) }
    var showToolsMenu by remember { mutableStateOf(false) }
    var showTestMenu by remember { mutableStateOf(false) }

    val selectedGroup = nekoStore.groups.firstOrNull { it.id == selectedGroupId }
    val visibleProfiles = remember(nekoStore.profiles, selectedGroupId, searchQuery) {
        val q = searchQuery.trim().lowercase()
        nekoStore.profiles.filter { p ->
            val groupMatch = selectedGroupId == NvpnViewModel.GROUP_FILTER_ALL || p.groupId == selectedGroupId
            val queryMatch = q.isEmpty() ||
                p.name.lowercase().contains(q) ||
                p.server.lowercase().contains(q) ||
                p.displayBadge.lowercase().contains(q)
            groupMatch && queryMatch
        }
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
                // Header + Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.profiles_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = stringResource(R.string.profiles_subtitle, nekoStore.profiles.size),
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box {
                            IconButton(
                                onClick = { showTestMenu = true },
                                enabled = !latencyTesting
                            ) {
                                if (latencyTesting) {
                                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                                } else {
                                    Icon(Icons.Rounded.Speed, contentDescription = stringResource(R.string.action_url_test))
                                }
                            }
                            DropdownMenu(expanded = showTestMenu, onDismissRequest = { showTestMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_tcp_ping_all)) },
                                    leadingIcon = { Icon(Icons.Rounded.Bolt, null) },
                                    onClick = {
                                        showTestMenu = false
                                        onTestGroupLatency(selectedGroupId, false)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_url_test_all)) },
                                    leadingIcon = { Icon(Icons.Rounded.Speed, null) },
                                    onClick = {
                                        showTestMenu = false
                                        onTestGroupLatency(selectedGroupId, true)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_select_fastest)) },
                                    leadingIcon = { Icon(Icons.Rounded.CheckCircle, null) },
                                    onClick = {
                                        showTestMenu = false
                                        onSelectFastest(selectedGroupId)
                                    }
                                )
                            }
                        }

                        FilledTonalButton(
                            onClick = { showImportDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(stringResource(R.string.action_import))
                        }

                        Box {
                            IconButton(onClick = { showToolsMenu = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = null)
                            }
                            DropdownMenu(expanded = showToolsMenu, onDismissRequest = { showToolsMenu = false }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_update_all_subs)) },
                                    onClick = { showToolsMenu = false; onRefreshAllSubscriptions() }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_sort_by_ping)) },
                                    onClick = { showToolsMenu = false; onSortByLatency() }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_remove_duplicates)) },
                                    onClick = { showToolsMenu = false; onRemoveDuplicates() }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_clear_unavailable)) },
                                    onClick = { showToolsMenu = false; onClearUnavailable() }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_backup_export)) },
                                    onClick = { showToolsMenu = false; onExportBackup() }
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.action_backup_restore)) },
                                    onClick = { showToolsMenu = false; onRestoreBackup() }
                                )
                            }
                        }
                    }
                }

                if (nekoBusy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                // Group Chips (All, Built-in Anti-Block, Imported, Mavix / Subscriptions...)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedGroupId == NvpnViewModel.GROUP_FILTER_ALL,
                        onClick = { onSelectGroup(NvpnViewModel.GROUP_FILTER_ALL) },
                        label = { Text("${stringResource(R.string.group_all)} (${nekoStore.profiles.size})") }
                    )
                    for (group in nekoStore.groups) {
                        val count = nekoStore.profiles.count { it.groupId == group.id }
                        FilterChip(
                            selected = selectedGroupId == group.id,
                            onClick = { onSelectGroup(group.id) },
                            label = { Text("${group.name} ($count)") }
                        )
                    }
                }

                // Subscription Group Info Card (Mavix VPN / Marzban / 3X-UI traffic bar & expiry)
                if (selectedGroup != null && selectedGroup.isSubscription) {
                    SubscriptionBannerCard(
                        group = selectedGroup,
                        onRefresh = { onRefreshSubscription(selectedGroup.id) },
                        onAutoFastest = { onCreateAutoFastest(selectedGroup.id) },
                        onDelete = { onDeleteGroup(selectedGroup.id) }
                    )
                }

                // Quick Import Row (Paste Clipboard + Mavix/Sub URL + QR Scan)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val text = clipboard.getText()?.text.orEmpty()
                            onImportClipboard(text)
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Rounded.ContentPaste, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_import_clipboard), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { showSubDialog = true },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Rounded.Link, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_add_subscription), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = onScanQrCode,
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Icon(Icons.Rounded.QrCodeScanner, contentDescription = stringResource(R.string.action_scan_qr), modifier = Modifier.size(18.dp))
                    }
                }

                if (nekoStore.profiles.size > 4) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(stringResource(R.string.profiles_search_hint)) },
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
                }
            }
        }

        items(visibleProfiles, key = { it.id }) { profile ->
            val isActive = profile.id == nekoStore.activeProfileId
            val supportsShield = profile.type != ProfileType.BUILTIN_ANTIDPI &&
                SingBoxConfigGenerator.supportsAntiDpiShield(profile, nekoStore.profiles)
            ProfileCard(
                profile = profile,
                isActive = isActive,
                supportsShield = supportsShield,
                globalShield = nekoStore.coreSettings.shieldAllImportedWithAntiDpi,
                onSelect = { onSelectProfile(profile.id) },
                onPing = { onTestSingleProfile(profile.id, true) },
                onToggleShield = { onToggleProfileShield(profile.id) },
                onShare = { shareProfile = profile },
                onEdit = { editingProfile = profile },
                onDelete = { onDeleteProfile(profile.id) }
            )
        }
    }

    // Import Options Dialog
    if (showImportDialog) {
        AlertDialog(
            onDismissRequest = { showImportDialog = false },
            title = { Text(stringResource(R.string.dialog_import_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ImportOptionButton(Icons.Rounded.ContentPaste, stringResource(R.string.action_import_clipboard)) {
                        showImportDialog = false
                        onImportClipboard(clipboard.getText()?.text.orEmpty())
                    }
                    ImportOptionButton(Icons.Rounded.Link, stringResource(R.string.action_add_subscription_full)) {
                        showImportDialog = false
                        showSubDialog = true
                    }
                    ImportOptionButton(Icons.Rounded.QrCodeScanner, stringResource(R.string.action_scan_qr)) {
                        showImportDialog = false
                        onScanQrCode()
                    }
                    ImportOptionButton(Icons.Rounded.FileOpen, stringResource(R.string.action_import_file)) {
                        showImportDialog = false
                        onImportFile()
                    }
                    ImportOptionButton(Icons.Rounded.Add, stringResource(R.string.action_add_manual)) {
                        showImportDialog = false
                        editingProfile = ProxyProfile(
                            groupId = ProfileGroup.GROUP_ID_DEFAULT,
                            name = "New Server",
                            type = ProfileType.VLESS,
                            port = 443,
                            security = "reality",
                            fingerprint = "chrome"
                        )
                    }
                    ImportOptionButton(Icons.Rounded.Sync, stringResource(R.string.action_create_chain)) {
                        showImportDialog = false
                        showChainDialog = true
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showImportDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }

    // Add Subscription Dialog (Mavix VPN / NekoRay / Marzban / Clash)
    if (showSubDialog) {
        var subName by remember { mutableStateOf("Mavix VPN") }
        var subUrl by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSubDialog = false },
            title = { Text(stringResource(R.string.action_add_subscription_full)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.dialog_sub_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = subName,
                        onValueChange = { subName = it },
                        label = { Text(stringResource(R.string.field_group_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = subUrl,
                        onValueChange = { subUrl = it },
                        label = { Text(stringResource(R.string.field_sub_url)) },
                        placeholder = { Text("https://... or nekoray:// / sub://") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val unwrapped = NekoUriParser.unwrapDeepLink(subUrl)
                        showSubDialog = false
                        onAddSubscription(subName, unwrapped)
                    },
                    enabled = subUrl.isNotBlank()
                ) {
                    Text(stringResource(R.string.action_import))
                }
            },
            dismissButton = {
                TextButton(onClick = { showSubDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }

    // Proxy Chain Builder Dialog
    if (showChainDialog) {
        val eligible = nekoStore.profiles.filter {
            it.type != ProfileType.BUILTIN_ANTIDPI && it.type != ProfileType.CHAIN
        }
        var chainName by remember { mutableStateOf("My Proxy Chain") }
        val selectedHops = remember { mutableStateListOf<String>() }
        AlertDialog(
            onDismissRequest = { showChainDialog = false },
            title = { Text(stringResource(R.string.action_create_chain)) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = stringResource(R.string.dialog_chain_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = chainName,
                        onValueChange = { chainName = it },
                        label = { Text(stringResource(R.string.field_profile_name)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (eligible.size < 2) {
                        Text(
                            text = stringResource(R.string.dialog_chain_need_two),
                            color = cs.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    } else {
                        for (p in eligible) {
                            val idx = selectedHops.indexOf(p.id)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (idx >= 0) selectedHops.removeAt(idx) else selectedHops.add(p.id)
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = idx >= 0,
                                    onCheckedChange = { checked ->
                                        if (checked && idx < 0) selectedHops.add(p.id) else if (!checked && idx >= 0) selectedHops.removeAt(idx)
                                    }
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (idx >= 0) "#${idx + 1} · ${p.name}" else p.name,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${p.displayBadge} · ${p.endpointLabel}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = cs.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveProfile(
                            ProxyProfile(
                                groupId = ProfileGroup.GROUP_ID_DEFAULT,
                                name = chainName.ifBlank { "Proxy Chain" },
                                type = ProfileType.CHAIN,
                                chainIds = selectedHops.toList()
                            )
                        )
                        showChainDialog = false
                    },
                    enabled = selectedHops.size >= 2
                ) {
                    Text(stringResource(R.string.action_save))
                }
            },
            dismissButton = {
                TextButton(onClick = { showChainDialog = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }

    // Profile Share / QR Code Dialog
    shareProfile?.let { prof ->
        val uri = remember(prof) { NekoUriParser.toShareUri(prof) }
        val qrBitmap = remember(uri) { uri?.let { generateQrImageBitmap(it, 512) } }
        AlertDialog(
            onDismissRequest = { shareProfile = null },
            title = { Text(prof.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (qrBitmap != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White)
                                .padding(12.dp)
                        ) {
                            Image(
                                bitmap = qrBitmap,
                                contentDescription = "QR",
                                modifier = Modifier.size(210.dp)
                            )
                        }
                    }
                    Text(
                        text = uri ?: prof.rawJson.take(300),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                        color = cs.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val toCopy = uri ?: prof.rawJson
                    if (toCopy.isNotBlank()) {
                        clipboard.setText(AnnotatedString(toCopy))
                        onCopyToast("Copied share link to clipboard")
                    }
                    shareProfile = null
                }) {
                    Icon(Icons.Rounded.ContentCopy, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_copy))
                }
            },
            dismissButton = {
                TextButton(onClick = { shareProfile = null }) {
                    Text(stringResource(android.R.string.ok))
                }
            }
        )
    }

    // Add / Edit Profile Dialog
    editingProfile?.let { initial ->
        ProfileEditorDialog(
            initial = initial,
            onDismiss = { editingProfile = null },
            onSave = { updated ->
                onSaveProfile(updated)
                editingProfile = null
            }
        )
    }
}

@Composable
private fun SubscriptionBannerCard(
    group: ProfileGroup,
    onRefresh: () -> Unit,
    onAutoFastest: () -> Unit,
    onDelete: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val info = group.subscriptionInfo
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = cs.primaryContainer.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(group.name, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = group.subscriptionUrl,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row {
                    IconButton(onClick = onRefresh) {
                        Icon(Icons.Rounded.Refresh, contentDescription = stringResource(R.string.action_refresh), tint = cs.primary)
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.action_delete), tint = cs.error)
                    }
                }
            }
            FilledTonalButton(
                onClick = onAutoFastest,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Icon(Icons.Rounded.Bolt, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_auto_fastest_group), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            if (info != null && info.totalBytes > 0L) {
                LinearProgressIndicator(
                    progress = { info.usedFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${formatBytes(info.usedBytes)} / ${formatBytes(info.totalBytes)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (info.expireEpochSec > 0L) {
                        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                        Text(
                            text = "Exp: ${fmt.format(Date(info.expireEpochSec * 1000L))}",
                            style = MaterialTheme.typography.labelSmall,
                            color = cs.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileCard(
    profile: ProxyProfile,
    isActive: Boolean,
    supportsShield: Boolean,
    globalShield: Boolean,
    onSelect: () -> Unit,
    onPing: () -> Unit,
    onToggleShield: () -> Unit,
    onShare: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val isBuiltIn = profile.type == ProfileType.BUILTIN_ANTIDPI
    val shielded = supportsShield && (profile.shieldWithAntiDpi || globalShield)
    val borderColor = if (isActive) cs.primary else cs.outline.copy(alpha = 0.2f)

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isActive) cs.primary.copy(alpha = 0.08f) else cs.surface
        ),
        modifier = Modifier
            .fillMaxWidth()
            .border(if (isActive) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(18.dp))
            .clickable(onClick = onSelect)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        BadgePill(text = profile.displayBadge, highlight = isActive || isBuiltIn)
                        if (shielded) {
                            BadgePill(text = "+ANTI-DPI", highlight = false)
                        }
                        if (isActive) {
                            Icon(
                                Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = cs.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = profile.name,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = profile.endpointLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Latency pill
                LatencyBadge(pingMs = profile.lastPingMs, onClick = onPing)
            }

            if (!isBuiltIn) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (supportsShield) {
                        TextButton(
                            onClick = onToggleShield,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Security,
                                null,
                                tint = if (shielded) cs.primary else cs.onSurfaceVariant,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (shielded) "Shield ON" else "Shield",
                                fontSize = 11.sp,
                                color = if (shielded) cs.primary else cs.onSurfaceVariant
                            )
                        }
                    }
                    IconButton(onClick = onShare, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.QrCode2, contentDescription = "Share QR", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onEdit, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Edit, contentDescription = "Edit", modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = cs.error, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun LatencyBadge(pingMs: Int, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val (label, color) = when {
        pingMs == NekoLatencyTester.RESULT_FAILED -> "ERR" to cs.error
        pingMs < 0 -> "PING" to cs.onSurfaceVariant
        pingMs < 180 -> "${pingMs} ms" to Color(0xFF10B981)
        pingMs < 400 -> "${pingMs} ms" to Color(0xFFF59E0B)
        else -> "${pingMs} ms" to cs.error
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(color.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            color = color,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun ImportOptionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Icon(icon, null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun ProfileEditorDialog(
    initial: ProxyProfile,
    onDismiss: () -> Unit,
    onSave: (ProxyProfile) -> Unit
) {
    val editableTypes = listOf(
        ProfileType.VLESS, ProfileType.VMESS, ProfileType.TROJAN, ProfileType.SHADOWSOCKS,
        ProfileType.HYSTERIA2, ProfileType.TUIC, ProfileType.WIREGUARD, ProfileType.ANYTLS,
        ProfileType.SOCKS, ProfileType.HTTP, ProfileType.SSH, ProfileType.CUSTOM_OUTBOUND, ProfileType.CUSTOM_CONFIG
    )
    var type by remember { mutableStateOf(if (initial.type in editableTypes) initial.type else ProfileType.VLESS) }
    var name by remember { mutableStateOf(initial.name) }
    var server by remember { mutableStateOf(initial.server) }
    var port by remember { mutableStateOf(initial.port.toString()) }
    var uuid by remember { mutableStateOf(initial.uuid) }
    var password by remember { mutableStateOf(initial.password) }
    var method by remember { mutableStateOf(initial.method) }
    var security by remember { mutableStateOf(initial.security) }
    var sni by remember { mutableStateOf(initial.sni) }
    var publicKey by remember { mutableStateOf(initial.publicKey) }
    var shortId by remember { mutableStateOf(initial.shortId) }
    var transport by remember { mutableStateOf(initial.transport) }
    var path by remember { mutableStateOf(initial.path) }
    var host by remember { mutableStateOf(initial.host) }
    var wgPriv by remember { mutableStateOf(initial.wgPrivateKey) }
    var wgPub by remember { mutableStateOf(initial.wgPeerPublicKey) }
    var wgAddr by remember { mutableStateOf(initial.wgAddress) }
    var rawJson by remember { mutableStateOf(initial.rawJson) }
    var insecure by remember { mutableStateOf(initial.insecure) }
    var shield by remember { mutableStateOf(initial.shieldWithAntiDpi) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.dialog_edit_profile)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (t in editableTypes) {
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(t.badge, fontSize = 11.sp) }
                        )
                    }
                }
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(stringResource(R.string.field_profile_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())

                if (type == ProfileType.CUSTOM_OUTBOUND || type == ProfileType.CUSTOM_CONFIG) {
                    OutlinedTextField(
                        value = rawJson,
                        onValueChange = { rawJson = it },
                        label = { Text("sing-box JSON") },
                        minLines = 6,
                        maxLines = 12,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = server, onValueChange = { server = it }, label = { Text("Server") }, singleLine = true, modifier = Modifier.weight(2f))
                        OutlinedTextField(value = port, onValueChange = { port = it.filter { c -> c.isDigit() } }, label = { Text("Port") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    when (type) {
                        ProfileType.VLESS, ProfileType.VMESS -> {
                            OutlinedTextField(value = uuid, onValueChange = { uuid = it }, label = { Text("UUID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = security, onValueChange = { security = it }, label = { Text("Security (tls / reality / none)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = sni, onValueChange = { sni = it }, label = { Text("SNI") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            if (security.equals("reality", ignoreCase = true)) {
                                OutlinedTextField(value = publicKey, onValueChange = { publicKey = it }, label = { Text("REALITY Public Key (pbk)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = shortId, onValueChange = { shortId = it }, label = { Text("REALITY Short ID (sid)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            }
                            OutlinedTextField(value = transport, onValueChange = { transport = it }, label = { Text("Transport (tcp / ws / grpc / httpupgrade)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            if (!transport.equals("tcp", ignoreCase = true)) {
                                OutlinedTextField(value = path, onValueChange = { path = it }, label = { Text("Path / ServiceName") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Host") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            }
                        }
                        ProfileType.WIREGUARD -> {
                            OutlinedTextField(value = wgPriv, onValueChange = { wgPriv = it }, label = { Text("Private Key") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = wgPub, onValueChange = { wgPub = it }, label = { Text("Peer Public Key") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = wgAddr, onValueChange = { wgAddr = it }, label = { Text("Local Address (CIDR)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        }
                        ProfileType.SHADOWSOCKS -> {
                            OutlinedTextField(value = method, onValueChange = { method = it }, label = { Text("Method (e.g. aes-256-gcm)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Password") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        }
                        ProfileType.TUIC -> {
                            OutlinedTextField(value = uuid, onValueChange = { uuid = it }, label = { Text("UUID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Password") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = sni, onValueChange = { sni = it }, label = { Text("SNI") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        }
                        else -> {
                            OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("Password") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = sni, onValueChange = { sni = it }, label = { Text("SNI (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.field_allow_insecure), style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = insecure, onCheckedChange = { insecure = it })
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.field_shield_antidpi), style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = shield, onCheckedChange = { shield = it })
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    initial.copy(
                        type = type,
                        name = name.trim().ifBlank { server.ifBlank { type.badge } },
                        server = server.trim(),
                        port = port.toIntOrNull()?.coerceIn(1, 65535) ?: 443,
                        uuid = uuid.trim(),
                        password = password.trim(),
                        method = method.trim(),
                        security = security.trim(),
                        sni = sni.trim(),
                        publicKey = publicKey.trim(),
                        shortId = shortId.trim(),
                        transport = transport.trim().ifBlank { "tcp" },
                        path = path.trim(),
                        host = host.trim(),
                        wgPrivateKey = wgPriv.trim(),
                        wgPeerPublicKey = wgPub.trim(),
                        wgAddress = wgAddr.trim().ifBlank { "10.0.0.2/32" },
                        rawJson = rawJson.trim(),
                        insecure = insecure,
                        shieldWithAntiDpi = shield
                    )
                )
            }) {
                Text(stringResource(R.string.action_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(android.R.string.cancel))
            }
        }
    )
}

private fun generateQrImageBitmap(content: String, sizePx: Int): ImageBitmap? {
    return try {
        val matrix = MultiFormatWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx)
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        for (x in 0 until sizePx) {
            for (y in 0 until sizePx) {
                bmp.setPixel(x, y, if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
            }
        }
        bmp.asImageBitmap()
    } catch (_: Throwable) {
        null
    }
}
