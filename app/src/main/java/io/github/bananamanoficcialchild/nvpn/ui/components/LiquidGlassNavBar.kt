package io.github.bananamanoficcialchild.nvpn.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.bananamanoficcialchild.nvpn.vpn.NvpnState

data class NavTabItem(
    val id: Int,
    val label: String,
    val icon: ImageVector
)

/**
 * TUBR-signature floating Liquid Glass bottom navigation capsule.
 *
 * When a background strategy scan is active (`scan.active == true`), renders a smooth,
 * non-blocking accent gradient progress fill behind the active tab pill and labels — matching
 * TUBR's `AntiBlockStatusBanner` design with zero layout shift or capsule inflation.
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
    val isDark = cs.background.luminance() < 0.5f
    val capsuleBg = if (isDark) Color(0xE6141A24) else Color(0xECFFFFFF)
    val borderStroke = if (isDark) Color.White.copy(alpha = 0.14f) else Color.Black.copy(alpha = 0.08f)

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

    val shape = RoundedCornerShape(32.dp)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(64.dp)
                .clip(shape)
                .background(capsuleBg)
                .drawBehind {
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
                            cornerRadius = CornerRadius(32.dp.toPx(), 32.dp.toPx())
                        )
                    }
                }
                .border(1.dp, borderStroke, shape)
                .padding(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (tab in tabs) {
                    val selected = tab.id == selectedTab
                    val pillColor = if (selected) cs.primary.copy(alpha = if (isDark) 0.24f else 0.14f) else Color.Transparent
                    val contentColor = if (selected) cs.primary else cs.onSurfaceVariant

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(28.dp))
                            .background(pillColor)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Tab
                            ) { onSelectTab(tab.id) },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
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
