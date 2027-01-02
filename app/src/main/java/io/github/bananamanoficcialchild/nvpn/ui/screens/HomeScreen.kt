package io.github.bananamanoficcialchild.nvpn.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bananamanoficcialchild.nvpn.R
import io.github.bananamanoficcialchild.nvpn.core.NvpnStrategies
import io.github.bananamanoficcialchild.nvpn.nekoray.NekoRepository
import io.github.bananamanoficcialchild.nvpn.nekoray.ProfileType
import io.github.bananamanoficcialchild.nvpn.ui.UiPrefsSnapshot
import io.github.bananamanoficcialchild.nvpn.ui.components.NvpnBrandMark
import io.github.bananamanoficcialchild.nvpn.ui.theme.LocalNvpnVisuals
import io.github.bananamanoficcialchild.nvpn.ui.theme.NvpnPalettes
import io.github.bananamanoficcialchild.nvpn.update.UpdateManifestParser
import io.github.bananamanoficcialchild.nvpn.vpn.NvpnState
import kotlin.math.pow

/**
 * Ultra-clean, zero-clutter Home screen:
 * - Minimal header (N logo + NVPN + status pill)
 * - Cinematic Power Orb with behind-the-button Turn-ON / Turn-OFF radial waves
 * - Single clean active tunnel selector pill
 * - Minimal traffic pill shown ONLY when connected
 */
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
    onOrbBoundsChanged: (center: Offset, radiusPx: Float) -> Unit,
    contentPadding: PaddingValues
) {
    val cs = MaterialTheme.colorScheme
    val visuals = LocalNvpnVisuals.current
    val isConnected = vpnState.connectionState == NvpnState.ConnectionState.CONNECTED
    val isDisconnecting = vpnState.connectionState == NvpnState.ConnectionState.DISCONNECTING
    val isConnecting = vpnState.connectionState == NvpnState.ConnectionState.CONNECTING ||
        vpnState.connectionState == NvpnState.ConnectionState.RELOADING
    val isBusy = isConnecting || isDisconnecting
    val activeProfile = nekoStore.activeProfile()
    val isBuiltIn = activeProfile.type == ProfileType.BUILTIN_ANTIDPI
    val activeStrategy = NvpnStrategies.byId(vpnState.activeStrategyId)
    val activeGroup = nekoStore.groups.firstOrNull { it.id == activeProfile.groupId }

    DisposableEffect(Unit) {
        onDispose {
            onOrbBoundsChanged(Offset.Unspecified, 0f)
        }
    }

    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()

    val orbKick = remember { Animatable(1f) }
    val ringBurst = remember { Animatable(0f) }
    var burstDir by remember { mutableIntStateOf(0) } // 1=turn-on outward, -1=turn-off inward
    var ringBurstSeq by remember { mutableIntStateOf(0) }
    var lastConn by remember { mutableStateOf(vpnState.connectionState) }

    LaunchedEffect(vpnState.connectionState) {
        val wasConnected = lastConn == NvpnState.ConnectionState.CONNECTED
        val nowConnected = vpnState.connectionState == NvpnState.ConnectionState.CONNECTED
        val nowOff = vpnState.connectionState == NvpnState.ConnectionState.DISCONNECTED
        val nowDisconnecting = vpnState.connectionState == NvpnState.ConnectionState.DISCONNECTING
        lastConn = vpnState.connectionState
        if (!wasConnected && nowConnected) {
            burstDir = 1
            ringBurstSeq++
        } else if (wasConnected && (nowDisconnecting || nowOff)) {
            burstDir = -1
            ringBurstSeq++
        } else if (nowOff && burstDir != -1) {
            burstDir = 0
        }
    }

    LaunchedEffect(ringBurstSeq) {
        if (ringBurstSeq == 0 || burstDir == 0) return@LaunchedEffect
        val mySeq = ringBurstSeq
        val isOn = burstDir == 1
        try {
            orbKick.snapTo(if (isOn) 0.90f else 0.94f)
            orbKick.animateTo(
                1f,
                tween(
                    visuals.durationMs(if (isOn) 1.25f else 1.1f),
                    easing = if (isOn) visuals.bounceEasing() else visuals.easing()
                )
            )
            ringBurst.snapTo(0f)
            ringBurst.animateTo(1f, tween(if (isOn) 980 else 760, easing = LinearEasing))
        } finally {
            if (mySeq == ringBurstSeq) {
                burstDir = 0
            }
        }
    }

    val pressScale by animateFloatAsState(
        targetValue = if (pressed && !isDisconnecting) 0.93f else 1.0f,
        animationSpec = tween(visuals.durationMs(0.45f), easing = visuals.bounceEasing()),
        label = "orb_press_scale"
    )
    val buttonColor by animateColorAsState(
        targetValue = when {
            isConnected -> cs.primary
            isConnecting -> cs.primary.copy(alpha = 0.72f)
            isDisconnecting -> Color(0xFF64748B).copy(alpha = 0.78f)
            else -> cs.surfaceVariant
        },
        animationSpec = tween(visuals.durationMs(1.0f), easing = visuals.easing()),
        label = "connect_btn_color"
    )

    val spinAngle = if (isBusy) {
        val inf = rememberInfiniteTransition(label = "orb_busy_anim")
        inf.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(if (isDisconnecting) 900 else 1400, easing = LinearEasing)),
            label = "orb_spin"
        ).value
    } else {
        0f
    }
    val haloBreath = if (isConnected) 1.12f else 1.04f

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                top = contentPadding.calculateTopPadding() + 14.dp,
                bottom = contentPadding.calculateBottomPadding() + 98.dp,
                start = 22.dp,
                end = 22.dp
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Ultra-clean minimal header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(if (visuals.isDark) Color(0xFF1F1F26) else Color.White)
                        .border(1.dp, cs.outline.copy(alpha = 0.25f), RoundedCornerShape(13.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    NvpnBrandMark(size = 28.dp)
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }

            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (isConnected) cs.primary.copy(alpha = 0.16f) else cs.surfaceVariant)
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text(
                    text = when (vpnState.connectionState) {
                        NvpnState.ConnectionState.CONNECTED -> stringResource(R.string.status_connected)
                        NvpnState.ConnectionState.CONNECTING -> stringResource(R.string.status_connecting)
                        NvpnState.ConnectionState.RELOADING -> stringResource(R.string.status_reloading)
                        NvpnState.ConnectionState.DISCONNECTING -> stringResource(R.string.status_disconnecting)
                        NvpnState.ConnectionState.ERROR -> stringResource(R.string.status_error)
                        NvpnState.ConnectionState.DISCONNECTED -> stringResource(R.string.status_disconnected)
                    },
                    color = if (isConnected) cs.primary else cs.onSurfaceVariant,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Update pill ONLY when available
        if (updateInfo != null) {
            Spacer(Modifier.height(14.dp))
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = cs.primaryContainer)
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Download, null, tint = cs.primary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.update_available_title, updateInfo.versionName),
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onPrimaryContainer
                            )
                        }
                        if (updateProgress == null) {
                            Button(onClick = onInstallUpdate, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)) {
                                Text(stringResource(R.string.action_update))
                            }
                        }
                    }
                    if (updateProgress != null) {
                        LinearProgressIndicator(progress = { updateProgress }, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }

        Spacer(Modifier.weight(1f))

        // Cinematic Hero Power Orb (all rings render strictly BEHIND the button rim)
        Box(
            modifier = Modifier.size(260.dp),
            contentAlignment = Alignment.Center
        ) {
            val haloColor = cs.primary
            val orbitColors = when {
                isDisconnecting -> listOf(Color.Transparent, Color(0xFFCBD5E1), Color(0xFF64748B), Color.Transparent)
                visuals.palette.isGoogleGradient -> NvpnPalettes.GOOGLE_COLORS + NvpnPalettes.GOOGLE_COLORS.first()
                else -> listOf(Color.Transparent, visuals.palette.bright, cs.primary, Color.Transparent)
            }

            // Drawn BEFORE the Power Orb button so every glow, arc, and wave stays directly behind it
            Canvas(modifier = Modifier.fillMaxSize()) {
                val rOrb = 82.dp.toPx() // Exact radius of the 164dp Power Orb button
                if (isConnected || isBusy) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(haloColor.copy(alpha = if (isConnected) 0.34f else 0.24f), Color.Transparent),
                            radius = rOrb * haloBreath * 1.38f
                        ),
                        radius = rOrb * haloBreath * 1.38f
                    )
                }
                if (isBusy) {
                    rotate(spinAngle) {
                        drawCircle(
                            brush = Brush.sweepGradient(orbitColors),
                            radius = rOrb + 10.dp.toPx(),
                            style = Stroke(width = 4.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }
                val bp = ringBurst.value
                if (burstDir == 1 && bp > 0.01f && bp < 0.99f) {
                    val ease1 = 1f - (1f - bp).pow(2.4f)
                    val alpha1 = (1f - bp) * 0.62f
                    drawCircle(
                        color = visuals.palette.bright.copy(alpha = alpha1),
                        radius = rOrb + ease1 * 56.dp.toPx(),
                        style = Stroke(width = (4.0f * (1f - bp)).dp.toPx().coerceAtLeast(1f))
                    )
                    if (bp > 0.16f) {
                        val p2 = ((bp - 0.16f) / 0.84f).coerceIn(0f, 1f)
                        val ease2 = 1f - (1f - p2).pow(2.0f)
                        drawCircle(
                            color = cs.primary.copy(alpha = (1f - p2) * 0.36f),
                            radius = rOrb + ease2 * 46.dp.toPx(),
                            style = Stroke(width = (2.8f * (1f - p2)).dp.toPx().coerceAtLeast(1f))
                        )
                    }
                } else if (burstDir == -1 && bp > 0.01f && bp < 0.99f) {
                    val ease = bp * bp * (3f - 2f * bp)
                    val alpha = (1f - bp) * 0.48f
                    drawCircle(
                        color = Color(0xFF94A3B8).copy(alpha = alpha),
                        radius = rOrb + (1f - ease) * 48.dp.toPx(),
                        style = Stroke(width = (3.2f * (1f - bp)).dp.toPx().coerceAtLeast(1f))
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(164.dp)
                    .onGloballyPositioned { coords ->
                        val pos = coords.positionInWindow()
                        val sz = coords.size
                        onOrbBoundsChanged(
                            Offset(pos.x + sz.width / 2f, pos.y + sz.height / 2f),
                            minOf(sz.width, sz.height) / 2f
                        )
                    }
                    .scale(pressScale * orbKick.value)
                    .clip(CircleShape)
                    .then(
                        if (isConnected) Modifier.background(visuals.accentGradientBrush(cs.primary))
                        else Modifier.background(buttonColor)
                    )
                    .border(
                        width = 1.8.dp,
                        color = if (isConnected) Color.White.copy(alpha = 0.34f) else cs.outline.copy(alpha = 0.35f),
                        shape = CircleShape
                    )
                    .clickable(
                        enabled = !isDisconnecting,
                        interactionSource = interaction,
                        indication = null,
                        onClick = onToggleVpn
                    ),
                contentAlignment = Alignment.Center
            ) {
                val orbLabel = when {
                    isDisconnecting -> stringResource(R.string.action_disconnecting)
                    isConnecting -> stringResource(R.string.action_connecting)
                    isConnected -> stringResource(R.string.action_disconnect)
                    else -> stringResource(R.string.action_connect)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Rounded.PowerSettingsNew,
                        contentDescription = orbLabel,
                        tint = if (isConnected || isBusy) Color.White else cs.onSurface,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = orbLabel,
                        color = if (isConnected || isBusy) Color.White else cs.onSurface,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }

        // Minimal live traffic pill ONLY when connected
        AnimatedVisibility(
            visible = isConnected,
            enter = fadeIn(tween(visuals.durationMs())) + expandVertically(),
            exit = fadeOut(tween(visuals.durationMs(0.7f))) + shrinkVertically()
        ) {
            Row(
                modifier = Modifier
                    .padding(top = 8.dp)
                    .clip(CircleShape)
                    .background(cs.surface)
                    .border(1.dp, cs.outline.copy(alpha = 0.22f), CircleShape)
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "↓ ${formatBytes(vpnState.stats.rxBytes)}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.primary
                )
                Text(
                    text = "↑ ${formatBytes(vpnState.stats.txBytes)}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = cs.onSurfaceVariant
                )
            }
        }

        // Error pill only if failed
        if (!vpnState.lastError.isNullOrBlank()) {
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(cs.error.copy(alpha = 0.14f))
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                Text(
                    text = vpnState.lastError,
                    color = cs.error,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        Spacer(Modifier.weight(1f))

        // Single clean Active Tunnel selector pill
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = cs.surface),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, cs.outline.copy(alpha = 0.22f), RoundedCornerShape(22.dp))
                .clickable(onClick = onOpenProfilesTab)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(cs.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isBuiltIn) Icons.Rounded.Shield else Icons.Rounded.Hub,
                            contentDescription = null,
                            tint = cs.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            BadgePill(text = activeProfile.displayBadge, highlight = true)
                            if (!isBuiltIn && activeProfile.lastPingMs >= 0) {
                                Text(
                                    text = "${activeProfile.lastPingMs} ms",
                                    fontSize = 11.sp,
                                    color = cs.onSurfaceVariant,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (isBuiltIn) activeStrategy.shortName else activeProfile.name,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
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

                val subInfo = activeGroup?.subscriptionInfo
                if (!isBuiltIn && subInfo != null && subInfo.totalBytes > 0L) {
                    LinearProgressIndicator(
                        progress = { subInfo.usedFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(CircleShape)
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

internal fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format("%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format("%.2f MB", mb)
    return String.format("%.2f GB", mb / 1024.0)
}
