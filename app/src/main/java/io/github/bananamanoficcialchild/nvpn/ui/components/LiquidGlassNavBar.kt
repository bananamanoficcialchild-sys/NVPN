package io.github.bananamanoficcialchild.nvpn.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bananamanoficcialchild.nvpn.ui.theme.LocalNvpnVisuals
import io.github.bananamanoficcialchild.nvpn.vpn.NvpnState

data class NavTabItem(
    val id: Int,
    val label: String,
    val icon: ImageVector
)

/**
 * Authentic NewTUBE Floating Optical Liquid Glass Bottom Navigation Capsule:
 * - Multi-stop vertical `--glass-shell` gradient + specular top/bottom inner rims controlled
 *   live by the Liquid Glassiness slider & Calm Frosted Look toggle.
 * - Single 3D Convex Glass Droplet active indicator (`.nav-indicator`) that glides smoothly
 *   across tabs using the active NewTUBE `AnimationStyle` curve & `AnimationStrength`.
 * - Preserves NVPN's non-blocking accent progress fill behind tabs during background Top-5 scans.
 */
@Composable
fun LiquidGlassNavBar(
    tabs: List<NavTabItem>,
    selectedTab: Int,
    scanProgress: NvpnState.ScanProgress,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val cs = MaterialTheme.colorScheme
    val visuals = LocalNvpnVisuals.current
    val isDark = visuals.isDark
    val glass = visuals.effectiveGlassiness

    val shellBrush = if (isDark) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.08f + 0.14f * glass),
                Color(0xFF1C1C21).copy(alpha = 0.88f - 0.12f * glass),
                Color(0xFF101014).copy(alpha = 0.92f - 0.10f * glass),
                Color(0xFF1E1E24).copy(alpha = 0.88f - 0.10f * glass),
                Color.White.copy(alpha = 0.05f + 0.11f * glass)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.94f),
                Color(0xFFF4F5F9).copy(alpha = 0.88f - 0.10f * glass),
                Color(0xFFE8EAF0).copy(alpha = 0.86f - 0.08f * glass),
                Color.White.copy(alpha = 0.92f)
            )
        )
    }

    val borderStroke = if (isDark) {
        Color.White.copy(alpha = 0.14f + 0.14f * glass)
    } else {
        Color(0xFF14141C).copy(alpha = 0.12f)
    }

    val lensBrush = if (isDark) {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.18f + 0.24f * glass),
                cs.primary.copy(alpha = 0.20f + 0.10f * glass),
                Color.White.copy(alpha = 0.07f + 0.08f * glass),
                Color.White.copy(alpha = 0.14f + 0.14f * glass)
            )
        )
    } else {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.96f),
                cs.primary.copy(alpha = 0.14f + 0.06f * glass),
                Color(0xFFDCE0EA).copy(alpha = 0.65f)
            )
        )
    }

    val animatedFraction by animateFloatAsState(
        targetValue = if (scanProgress.active) scanProgress.fraction.coerceIn(0.05f, 1f) else 0f,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "liquid_glass_scan_fill"
    )
    val fillAlpha by animateFloatAsState(
        targetValue = if (scanProgress.active) 0.36f else 0f,
        animationSpec = tween(durationMillis = 280),
        label = "liquid_glass_scan_alpha"
    )

    val shape = RoundedCornerShape(34.dp)
    val selectedIndex = tabs.indexOfFirst { it.id == selectedTab }.coerceAtLeast(0)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .shadow(
                    elevation = if (isDark) 18.dp else 12.dp,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = if (isDark) 0.6f else 0.18f),
                    spotColor = cs.primary.copy(alpha = 0.22f * glass)
                )
                .clip(shape)
                .background(shellBrush)
                .drawBehind {
                    // Subtle optical specular top highlight rim (NewTUBE --glass-shadow inset)
                    drawLine(
                        color = Color.White.copy(alpha = if (isDark) 0.28f * glass else 0.90f),
                        start = Offset(28.dp.toPx(), 1.dp.toPx()),
                        end = Offset(size.width - 28.dp.toPx(), 1.dp.toPx()),
                        strokeWidth = 1.2.dp.toPx()
                    )
                    if (animatedFraction > 0.01f && fillAlpha > 0.01f) {
                        val fillWidth = size.width * animatedFraction
                        val brush = Brush.horizontalGradient(
                            colors = listOf(
                                cs.primary.copy(alpha = fillAlpha * 0.75f),
                                cs.primary.copy(alpha = fillAlpha)
                            ),
                            startX = 0f,
                            endX = fillWidth.coerceAtLeast(1f)
                        )
                        drawRoundRect(
                            brush = brush,
                            size = Size(fillWidth, size.height),
                            cornerRadius = CornerRadius(34.dp.toPx(), 34.dp.toPx())
                        )
                    }
                }
                .border(1.dp, borderStroke, shape)
                .padding(5.dp)
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val tabWidth = if (tabs.isNotEmpty()) maxWidth / tabs.size else maxWidth
                val indicatorOffset by animateDpAsState(
                    targetValue = tabWidth * selectedIndex,
                    animationSpec = tween(
                        durationMillis = visuals.durationMs(1.0f),
                        easing = visuals.bounceEasing()
                    ),
                    label = "nav_droplet_offset"
                )

                // Single sliding 3D Convex Glass Droplet Pill (.nav-indicator)
                Box(
                    modifier = Modifier
                        .offset(x = indicatorOffset)
                        .width(tabWidth)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(28.dp))
                        .background(lensBrush)
                        .border(
                            width = 1.dp,
                            color = if (isDark) {
                                Color.White.copy(alpha = 0.20f + 0.16f * glass)
                            } else {
                                cs.primary.copy(alpha = 0.26f)
                            },
                            shape = RoundedCornerShape(28.dp)
                        )
                )

                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (tab in tabs) {
                        val selected = tab.id == selectedTab
                        val contentColor by animateColorAsState(
                            targetValue = if (selected) cs.primary else cs.onSurfaceVariant,
                            animationSpec = tween(visuals.durationMs(0.75f), easing = visuals.easing()),
                            label = "nav_tab_color_${tab.id}"
                        )
                        val iconScale by animateFloatAsState(
                            targetValue = if (selected) 1.08f else 0.96f,
                            animationSpec = tween(visuals.durationMs(0.85f), easing = visuals.bounceEasing()),
                            label = "nav_tab_scale_${tab.id}"
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(28.dp))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    role = Role.Tab
                                ) { onSelectTab(tab.id) },
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.scale(iconScale)
                            ) {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.label,
                                    tint = contentColor,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = tab.label,
                                    color = contentColor,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
