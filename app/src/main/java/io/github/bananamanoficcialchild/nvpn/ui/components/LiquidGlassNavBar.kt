package io.github.bananamanoficcialchild.nvpn.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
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
 * Exact 1:1 port of NewTUBE's Floating Liquid Glass Bottom Navigation Capsule
 * (`NewTUBE/windows/src/renderer/styles/tokens.css` & `layout.css`):
 * - Exact 66dp capsule height, 5dp inner inset, full pill (`999px`) radius.
 * - Exact multi-stop `--glass-shell` gradient (0%/18%/52%/82%/100% dark, 0%/25%/72%/100% light),
 *   exact `--glass-border` and `inset 0 1.2px / inset 0 -1px` optical specular rims.
 * - Exact `.nav-indicator` 3D convex glass droplet (`--glass-lens` radial ellipse highlight at top
 *   center + `rgba(255,255,255,0.34)` rim + smooth `var(--dur) var(--ease-bounce)` glide +
 *   finger-tracking horizontal drag scrub!).
 * - Exact `.nav-item.active` styling (`--pill-active-text` `#FFFFFF` dark / `#141417` light +
 *   signature `18dp x 2.5dp` bottom indicator pill bar + `scale(0.92)` press feedback).
 * - Preserves NVPN's non-blocking accent progress fill during background Top-5 strategy scans.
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
    val density = LocalDensity.current

    // Exact NewTUBE --glass-shell stops scaled smoothly by glassiness
    val shellBrush = if (isDark) {
        Brush.verticalGradient(
            0.00f to Color.White.copy(alpha = 0.06f + 0.14f * glass),
            0.18f to Color(0xFF1C1C21).copy(alpha = 0.90f - 0.10f * glass),
            0.52f to Color(0xFF101014).copy(alpha = 0.94f - 0.08f * glass),
            0.82f to Color(0xFF1E1E24).copy(alpha = 0.90f - 0.08f * glass),
            1.00f to Color.White.copy(alpha = 0.04f + 0.12f * glass)
        )
    } else {
        Brush.verticalGradient(
            0.00f to Color.White.copy(alpha = 0.94f),
            0.25f to Color(0xFFF4F5F9).copy(alpha = 0.88f - 0.10f * glass),
            0.72f to Color(0xFFE8EAF0).copy(alpha = 0.88f - 0.08f * glass),
            1.00f to Color.White.copy(alpha = 0.90f)
        )
    }

    val borderStroke = if (isDark) {
        Color.White.copy(alpha = 0.12f + 0.14f * glass) // exact --glass-border 0.26 at full glass
    } else {
        Color(0xFF14141C).copy(alpha = 0.14f)
    }

    val activeTextColor = if (isDark) Color.White else Color(0xFF141417) // exact --pill-active-text
    val dimTextColor = if (isDark) Color(0xFFA6A6AE) else Color(0xFF5C5C66) // exact --text-dim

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

    val shape = CircleShape
    val selectedIndex = tabs.indexOfFirst { it.id == selectedTab }.coerceAtLeast(0)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .shadow(
                    elevation = if (isDark) 20.dp else 12.dp,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = if (isDark) 0.56f else 0.12f),
                    spotColor = Color.Black.copy(alpha = if (isDark) 0.56f else 0.12f)
                )
                .clip(shape)
                .background(shellBrush)
                .drawBehind {
                    // Exact --glass-shadow inset 0 1.2px top specular & inset 0 -1px bottom rim
                    drawLine(
                        color = Color.White.copy(alpha = if (isDark) 0.34f * glass else 0.95f),
                        start = Offset(26.dp.toPx(), 1.dp.toPx()),
                        end = Offset(size.width - 26.dp.toPx(), 1.dp.toPx()),
                        strokeWidth = 1.2.dp.toPx()
                    )
                    drawLine(
                        color = if (isDark) Color.White.copy(alpha = 0.16f * glass) else Color.Black.copy(alpha = 0.06f),
                        start = Offset(26.dp.toPx(), size.height - 1.dp.toPx()),
                        end = Offset(size.width - 26.dp.toPx(), size.height - 1.dp.toPx()),
                        strokeWidth = 1.dp.toPx()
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
                            cornerRadius = CornerRadius(33.dp.toPx(), 33.dp.toPx())
                        )
                    }
                }
                .border(1.dp, borderStroke, shape)
                .padding(5.dp) // exact --capsule-inset: 5px
        ) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val tabCount = tabs.size.coerceAtLeast(1)
                val tabWidth = maxWidth / tabCount
                val tabWidthPx = with(density) { tabWidth.toPx() }
                val maxOffsetPx = (tabWidthPx * (tabCount - 1)).coerceAtLeast(0f)

                var dragging by remember { mutableStateOf(false) }
                var dragOffsetPx by remember { mutableFloatStateOf(selectedIndex * tabWidthPx) }

                val animatedOffset by animateDpAsState(
                    targetValue = if (dragging) {
                        with(density) { dragOffsetPx.toDp() }
                    } else {
                        tabWidth * selectedIndex
                    },
                    animationSpec = if (dragging) {
                        tween(durationMillis = 16)
                    } else {
                        tween(
                            durationMillis = visuals.durationMs(1.0f),
                            easing = visuals.bounceEasing()
                        )
                    },
                    label = "newtube_nav_indicator_x"
                )

                val dragScale by animateFloatAsState(
                    targetValue = if (dragging) 1.05f else 1.0f,
                    animationSpec = tween(visuals.durationMs(0.55f), easing = visuals.bounceEasing()),
                    label = "nav_droplet_drag_scale"
                )

                // Exact NewTUBE .nav-indicator 3D Convex Glass Droplet (--glass-lens)
                Box(
                    modifier = Modifier
                        .offset(x = animatedOffset)
                        .width(tabWidth)
                        .fillMaxHeight()
                        .scale(dragScale)
                        .clip(CircleShape)
                        .drawBehind {
                            val lensBrush = if (isDark) {
                                Brush.radialGradient(
                                    0.00f to Color.White.copy(alpha = (0.20f + 0.24f * glass).coerceIn(0f, 0.48f)),
                                    0.38f to Color.White.copy(alpha = 0.08f + 0.10f * glass),
                                    0.72f to Color.White.copy(alpha = 0.04f + 0.04f * glass),
                                    1.00f to Color.White.copy(alpha = 0.12f + 0.16f * glass),
                                    center = Offset(size.width * 0.5f, 0f),
                                    radius = size.width * 0.85f
                                )
                            } else {
                                Brush.radialGradient(
                                    0.00f to Color.White.copy(alpha = 0.98f),
                                    0.48f to Color.White.copy(alpha = 0.72f),
                                    1.00f to Color(0xFFDCE0EA).copy(alpha = 0.65f),
                                    center = Offset(size.width * 0.5f, 0f),
                                    radius = size.width * 0.85f
                                )
                            }
                            drawRoundRect(
                                brush = lensBrush,
                                cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                            )
                            // Inset 0 1px 0 rgba(255,255,255,0.50) top specular highlight
                            drawLine(
                                color = Color.White.copy(alpha = if (isDark) 0.50f * glass else 0.95f),
                                start = Offset(14.dp.toPx(), 1.dp.toPx()),
                                end = Offset(size.width - 14.dp.toPx(), 1.dp.toPx()),
                                strokeWidth = 1.dp.toPx()
                            )
                        }
                        .border(
                            width = 1.dp,
                            color = if (isDark) {
                                Color.White.copy(alpha = 0.16f + 0.18f * glass) // exact 0.34 at full glass
                            } else {
                                Color.White.copy(alpha = 0.85f)
                            },
                            shape = CircleShape
                        )
                )

                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(tabs, tabWidthPx) {
                            detectHorizontalDragGestures(
                                onDragStart = { startOffset ->
                                    dragging = true
                                    dragOffsetPx = (startOffset.x - tabWidthPx / 2f).coerceIn(0f, maxOffsetPx)
                                },
                                onHorizontalDrag = { change, dragAmount ->
                                    change.consume()
                                    dragOffsetPx = (dragOffsetPx + dragAmount).coerceIn(0f, maxOffsetPx)
                                    val idx = ((dragOffsetPx + tabWidthPx / 2f) / tabWidthPx)
                                        .toInt()
                                        .coerceIn(0, tabs.lastIndex)
                                    val targetId = tabs[idx].id
                                    if (targetId != selectedTab) {
                                        onSelectTab(targetId)
                                    }
                                },
                                onDragEnd = { dragging = false },
                                onDragCancel = { dragging = false }
                            )
                        },
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (tab in tabs) {
                        val selected = tab.id == selectedTab
                        val interaction = remember { MutableInteractionSource() }
                        val pressed by interaction.collectIsPressedAsState()

                        val contentColor by animateColorAsState(
                            targetValue = if (selected) activeTextColor else dimTextColor,
                            animationSpec = tween(visuals.durationMs(0.55f), easing = visuals.easing()),
                            label = "nav_tab_color_${tab.id}"
                        )
                        val itemScale by animateFloatAsState(
                            targetValue = if (pressed) 0.92f else 1.0f, // exact .nav-item:active { scale(0.92) }
                            animationSpec = tween(visuals.durationMs(0.55f), easing = visuals.bounceEasing()),
                            label = "nav_tab_press_${tab.id}"
                        )
                        val barWidth by animateDpAsState(
                            targetValue = if (selected) 18.dp else 0.dp, // exact .nav-item.active::after 18px x 2.5px
                            animationSpec = tween(visuals.durationMs(0.75f), easing = visuals.bounceEasing()),
                            label = "nav_tab_bar_${tab.id}"
                        )

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .scale(itemScale)
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = interaction,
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
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = tab.label,
                                    color = contentColor,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            // Exact NewTUBE .nav-item.active::after 18dp x 2.5dp bottom indicator bar
                            if (barWidth > 0.dp) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .padding(bottom = 4.dp)
                                        .width(barWidth)
                                        .height(2.5.dp)
                                        .clip(CircleShape)
                                        .background(contentColor)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
