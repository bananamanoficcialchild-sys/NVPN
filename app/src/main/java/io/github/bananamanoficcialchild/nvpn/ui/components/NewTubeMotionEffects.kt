package io.github.bananamanoficcialchild.nvpn.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.bananamanoficcialchild.nvpn.core.NvpnPrefs
import io.github.bananamanoficcialchild.nvpn.ui.theme.LocalNvpnVisuals
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/**
 * Draws NVPN's minimalistic TUBR-style geometric rounded 'N' letterform inside any Canvas.
 */
fun DrawScope.drawNvpnLetterN(
    center: Offset,
    sizePx: Float,
    color: Color? = null,
    brush: Brush? = null,
    rotationDeg: Float = 0f,
    alpha: Float = 1f
) {
    val half = sizePx * 0.34f
    val strokeW = sizePx * 0.165f
    val path = Path().apply {
        moveTo(-half, half)
        lineTo(-half, -half)
        lineTo(half, half)
        lineTo(half, -half)
    }
    val stroke = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
    withTransform({
        translate(center.x, center.y)
        if (rotationDeg != 0f) rotate(rotationDeg, pivot = Offset.Zero)
    }) {
        if (brush != null) {
            drawPath(path = path, brush = brush, alpha = alpha, style = stroke)
        } else {
            drawPath(path = path, color = color ?: Color.White, alpha = alpha, style = stroke)
        }
    }
}

/**
 * Interactive NVPN minimalistic 'N' top-bar logo with NewTUBE's `logoMorph3D`
 * 3D Y-axis spin + pop animation on tap and live theme accent / Google 4-color gradient.
 */
@Composable
fun NvpnBrandMark(
    size: Dp = 36.dp,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val visuals = LocalNvpnVisuals.current
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val morph = remember { Animatable(0f) }

    val rotY = morph.value * 360f
    val popScale = 1f + sin(morph.value * PI).toFloat() * 0.22f
    val brush = visuals.accentGradientBrush(cs.primary)

    Canvas(
        modifier = modifier
            .size(size)
            .graphicsLayer {
                rotationY = rotY
                scaleX = popScale
                scaleY = popScale
                cameraDistance = 12f * density
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                scope.launch {
                    morph.snapTo(0f)
                    morph.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(
                            durationMillis = visuals.durationMs(1.5f).coerceIn(180, 720),
                            easing = visuals.bounceEasing()
                        )
                    )
                }
                onClick?.invoke()
            }
    ) {
        drawNvpnLetterN(
            center = Offset(this.size.width / 2f, this.size.height / 2f),
            sizePx = this.size.minDimension * 0.92f,
            brush = brush
        )
    }
}

/**
 * Exact port of NewTUBE's flat single-color Launch Intro (`IntroOverlay.js`) adapted with
 * NVPN's minimalistic rounded 'N' mark:
 * - Dark mode: pure #FFFFFF on #000000
 * - Light mode: pure #000000 on #FFFFFF
 * - Gold theme: pure #C5962B on #1C1506 (dark) / #FDF5E0 (light)
 * - Concentric outward rings of mini 'N' marks radiating away from center + clean hero landing.
 * Skippable immediately on tap.
 */
@Composable
fun NewTubeLaunchIntroOverlay(
    onFinished: () -> Unit
) {
    val visuals = LocalNvpnVisuals.current
    val isDark = visuals.isDark
    val isGold = visuals.palette.isGold

    val bg = when {
        isGold && isDark -> Color(0xFF1C1506)
        isGold -> Color(0xFFFDF5E0)
        isDark -> Color.Black
        else -> Color.White
    }
    val fg = when {
        isGold -> Color(0xFFC5962B)
        isDark -> Color.White
        else -> Color.Black
    }

    val progress = remember { Animatable(0f) }
    val ringDensity = when (visuals.performanceTier) {
        NvpnPrefs.PerformanceTier.LITE -> 1.35f
        NvpnPrefs.PerformanceTier.ULTRA -> 0.85f
        else -> 1.0f
    }

    LaunchedEffect(Unit) {
        val totalMs = if (visuals.animationStrength <= 0.01f) 260 else (1350f * visuals.animationStrength.coerceIn(0.6f, 1.3f)).toInt()
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = totalMs, easing = LinearEasing)
        )
        onFinished()
    }

    val p = progress.value
    val overallAlpha = if (p > 0.84f) (1f - (p - 0.84f) / 0.16f).coerceIn(0f, 1f) else 1f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = overallAlpha }
            .background(bg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFinished
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val maxR = hypot(cx, cy) * 1.05f

            fun easeOutCubic(t: Float): Float = 1f - (1f - t.coerceIn(0f, 1f)).pow(3)

            // Concentric outward rings of mini 'N' marks facing away from center
            if (p > 0.20f) {
                val waveP = ((p - 0.20f) / 0.64f).coerceIn(0f, 1f)
                val waveR = easeOutCubic(waveP) * maxR
                val ringStep = 76.dp.toPx() * ringDensity
                val bandW = 180.dp.toPx()
                val rings = (maxR / ringStep).toInt().coerceAtMost(14)

                for (ri in 1..rings) {
                    val rad = ri * ringStep
                    val dist = abs(rad - waveR)
                    if (dist > bandW) continue
                    val alpha = (1f - dist / bandW) * (1f - waveP * 0.35f) * 0.82f
                    if (alpha <= 0.02f) continue
                    val count = ((2.0 * PI * rad) / (86.dp.toPx() * ringDensity)).toInt().coerceAtLeast(8)
                    val offset = (ri % 2) * (PI / count)
                    for (j in 0 until count) {
                        val ang = (j.toDouble() / count) * 2.0 * PI + offset
                        val mx = cx + cos(ang).toFloat() * rad
                        val my = cy + sin(ang).toFloat() * rad
                        val miniScale = 0.70f + 0.38f * (1f - dist / bandW)
                        drawNvpnLetterN(
                            center = Offset(mx, my),
                            sizePx = 26.dp.toPx() * miniScale,
                            color = fg,
                            rotationDeg = Math.toDegrees(ang).toFloat() + 90f,
                            alpha = alpha
                        )
                    }
                }
            }

            // Clean hero 'N' landing
            val landP = easeOutCubic((p / 0.34f).coerceIn(0f, 1f))
            val exitScale = if (p > 0.78f) 1f + ((p - 0.78f) / 0.22f) * 0.14f else 1f
            val heroScale = (1.65f - 0.65f * landP) * exitScale
            val dropY = (1f - landP) * (-34.dp.toPx())
            val heroAlpha = if (p > 0.82f) {
                (1f - (p - 0.82f) / 0.18f).coerceIn(0f, 1f)
            } else {
                (p / 0.14f).coerceIn(0f, 1f)
            }
            drawNvpnLetterN(
                center = Offset(cx, cy + dropY),
                sizePx = 112.dp.toPx() * heroScale,
                color = fg,
                alpha = heroAlpha
            )
        }
    }
}

private data class HuygensDroplet(
    val x: Float,
    val y: Float,
    val createdMs: Long,
    val isDragTrail: Boolean
)

/**
 * Non-intercepting Huygens V-wake drag trail & tap droplet overlay ported from NewTUBE's
 * Motion & Effects system. Observes touches on PointerEventPass.Initial without consuming them.
 */
@Composable
fun HuygensRippleOverlay(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val visuals = LocalNvpnVisuals.current
    val cs = MaterialTheme.colorScheme
    val droplets = remember { mutableStateListOf<HuygensDroplet>() }
    var frameTick by remember { mutableLongStateOf(0L) }
    val enabled = visuals.ripplesEnabled &&
        visuals.animationStrength > 0.02f &&
        visuals.performanceTier != NvpnPrefs.PerformanceTier.LITE

    val maxDroplets = when (visuals.performanceTier) {
        NvpnPrefs.PerformanceTier.ULTRA -> 42
        NvpnPrefs.PerformanceTier.HIGH -> 32
        else -> 22
    }

    LaunchedEffect(enabled, droplets.size) {
        if (!enabled) {
            droplets.clear()
            return@LaunchedEffect
        }
        while (droplets.isNotEmpty()) {
            val now = System.currentTimeMillis()
            droplets.removeAll { now - it.createdMs > 560L }
            frameTick = now
            delay(16L)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(enabled, maxDroplets) {
                if (!enabled) return@pointerInput
                var lastDragMs = 0L
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val now = System.currentTimeMillis()
                        for (change in event.changes) {
                            if (change.pressed && !change.previousPressed) {
                                if (droplets.size >= maxDroplets) droplets.removeAt(0)
                                droplets.add(HuygensDroplet(change.position.x, change.position.y, now, isDragTrail = false))
                                frameTick = now
                            } else if (change.pressed && change.position != change.previousPosition && now - lastDragMs >= 32L) {
                                lastDragMs = now
                                if (droplets.size >= maxDroplets) droplets.removeAt(0)
                                droplets.add(HuygensDroplet(change.position.x, change.position.y, now, isDragTrail = true))
                                frameTick = now
                            }
                        }
                    }
                }
            }
    ) {
        content()

        if (enabled && droplets.isNotEmpty()) {
            val strength = visuals.animationStrength.coerceIn(0.3f, 1.5f)
            val tint = cs.primary
            Canvas(modifier = Modifier.fillMaxSize()) {
                val now = frameTick.takeIf { it > 0L } ?: System.currentTimeMillis()
                for (drop in droplets) {
                    val age = (now - drop.createdMs).coerceAtLeast(0L)
                    val lifeMs = if (drop.isDragTrail) 360f else 540f
                    val t = (age / lifeMs).coerceIn(0f, 1f)
                    if (t >= 1f) continue
                    val eased = 1f - (1f - t).pow(2)
                    val maxRadius = (if (drop.isDragTrail) 34.dp else 64.dp).toPx() * strength
                    val radius = (8.dp.toPx() + eased * maxRadius)
                    val alpha = (1f - t) * (if (drop.isDragTrail) 0.22f else 0.34f) * (0.6f + 0.4f * visuals.effectiveGlassiness)
                    drawCircle(
                        color = tint.copy(alpha = alpha.coerceIn(0f, 0.45f)),
                        radius = radius,
                        center = Offset(drop.x, drop.y),
                        style = Stroke(width = (1.6.dp.toPx() * (1f - t * 0.6f)).coerceAtLeast(0.6f))
                    )
                }
            }
        }
    }
}
