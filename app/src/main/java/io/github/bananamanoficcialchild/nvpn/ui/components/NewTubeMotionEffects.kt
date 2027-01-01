package io.github.bananamanoficcialchild.nvpn.ui.components

import android.graphics.RuntimeShader
import android.os.Build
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.bananamanoficcialchild.nvpn.core.NvpnPrefs
import io.github.bananamanoficcialchild.nvpn.ui.theme.LocalNvpnVisuals
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Exact 1:1 port of NewTUBE's `wakeTrail.js` continuous Huygens V-wake water-ripple solver
 * (`NewTUBE/windows/src/renderer/gl/wakeTrail.js`, mirroring Android `LiquidWakeTrail.java`).
 */
class NewTubeWakeTrail {
    companion object {
        const val MAX_NODES = 24
        const val MAX_DROPS = 6
    }

    data class WakeNode(
        var x: Float,
        var y: Float,
        val bornSec: Float,
        var vx: Float,
        var vy: Float,
        val width: Float,
        var head: Boolean
    )

    data class Drop(
        var x: Float,
        var y: Float,
        val bornSec: Float,
        val strength: Float,
        var vx: Float,
        var vy: Float
    )

    val nodes: MutableList<WakeNode> = ArrayList(MAX_NODES + 2)
    val drops: MutableList<Drop> = ArrayList(MAX_DROPS + 2)
    var dragging: Boolean = false
        private set
    private var lastX: Float = 0f
    private var lastY: Float = 0f
    private var velX: Float = 0f
    private var velY: Float = 0f

    fun pointerDown(x: Float, y: Float, nowSec: Float) {
        dragging = true
        lastX = x
        lastY = y
        velX = 0f
        velY = 0f
        drops.add(Drop(x = x, y = y, bornSec = nowSec, strength = 1.0f, vx = 0f, vy = 0f))
        if (drops.size > MAX_DROPS) drops.removeAt(0)
        nodes.add(WakeNode(x = x, y = y, bornSec = nowSec, vx = 0f, vy = 0f, width = 1.0f, head = true))
        if (nodes.size > MAX_NODES) nodes.removeAt(0)
    }

    fun pointerMove(x: Float, y: Float, nowSec: Float, densityScale: Float) {
        if (!dragging) return
        val dx = x - lastX
        val dy = y - lastY
        val dist = hypot(dx, dy)
        if (dist < 10f * densityScale) return

        val dt = 0.016f
        velX = velX * 0.65f + (dx / dt) * 0.35f
        velY = velY * 0.65f + (dy / dt) * 0.35f

        for (n in nodes) n.head = false
        nodes.add(
            WakeNode(
                x = x,
                y = y,
                bornSec = nowSec,
                vx = velX * 0.06f,
                vy = velY * 0.06f,
                width = min(1.6f, 0.8f + dist / (48f * densityScale)),
                head = true
            )
        )
        if (nodes.size > MAX_NODES) nodes.removeAt(0)
        lastX = x
        lastY = y
    }

    fun pointerUp() {
        dragging = false
        for (n in nodes) n.head = false
    }

    fun step(dtSec: Float, nowSec: Float) {
        val dt = dtSec.coerceIn(0.001f, 0.05f)
        val nodeDamp = 0.28f.pow(dt)
        val dropDamp = 0.20f.pow(dt)

        for (i in nodes.lastIndex downTo 0) {
            val n = nodes[i]
            n.x += n.vx * dt
            n.y += n.vy * dt
            n.vx *= nodeDamp
            n.vy *= nodeDamp
            if ((nowSec - n.bornSec) > 1.65f) {
                nodes.removeAt(i)
            }
        }
        for (i in drops.lastIndex downTo 0) {
            val d = drops[i]
            d.x += d.vx * dt
            d.y += d.vy * dt
            d.vx *= dropDamp
            d.vy *= dropDamp
            if ((nowSec - d.bornSec) > 1.80f) {
                drops.removeAt(i)
            }
        }
    }

    fun clear() {
        nodes.clear()
        drops.clear()
        dragging = false
    }

    fun isIdle(): Boolean = nodes.isEmpty() && drops.isEmpty()
}

/**
 * Exact 1:1 AGSL port of NewTUBE's `glassShader.js` GPU fragment shader
 * (`NewTUBE/windows/src/renderer/gl/glassShader.js`).
 *
 * Uses identical wave constants:
 * - Tap drops: radius = age * 290 * (0.7 + 0.3 * strength), env = exp(-age*2.2) * exp(-((d-r)/42)^2), sin((d-r)*0.145)
 * - Huygens V-wake: spread = 14 + age * 110, env = exp(-age*2.6) * width * exp(-((d-s)/28)^2), sin((d-s)*0.18) * 0.55
 * - Optical specular: lightDir = normalize(-0.55, -0.82), pow(..., 3.0), baseTint mix(0.08/0.09/0.12, 1.0, dark)
 * - Chromatic rim split: col.r += rim * 0.08; col.b += rim * 0.12
 */
private const val NEWTUBE_RIPPLE_AGSL = """
uniform float2 uRes;
uniform float uDensity;
uniform float uGlassiness;
uniform float uStrength;
uniform float3 uAccent;
uniform float uDark;
uniform float uDropCount;
uniform float4 uDrops[6];
uniform float uWakeCount;
uniform float4 uWake[24];

half4 main(float2 fragCoord) {
    float2 px = fragCoord / max(uDensity, 1.0);
    float totalWave = 0.0;
    float2 grad = float2(0.0);

    // Tap droplet expanding harmonic waves (exact glassShader.js)
    for (int i = 0; i < 6; i++) {
        if (float(i) >= uDropCount) break;
        float4 d = uDrops[i];
        float2 diff = px - d.xy;
        float dist = length(diff) + 0.001;
        float age = d.z;
        float radius = age * 290.0 * (0.7 + 0.3 * uStrength);
        float dr = dist - radius;
        float env = exp(-age * 2.2) * d.w * exp(-((dr / 42.0) * (dr / 42.0)));
        float osc = sin(dr * 0.145);
        totalWave += osc * env;
        grad += (diff / dist) * cos(dr * 0.145) * env;
    }

    // Continuous Huygens V-wake ribbon along drag path (exact glassShader.js)
    for (int i = 1; i < 24; i++) {
        if (float(i) >= uWakeCount) break;
        float4 a = uWake[i - 1];
        float4 b = uWake[i];
        float2 ab = b.xy - a.xy;
        float len2 = max(dot(ab, ab), 0.001);
        float t = clamp(dot(px - a.xy, ab) / len2, 0.0, 1.0);
        float2 closest = a.xy + ab * t;
        float2 diff = px - closest;
        float dist = length(diff) + 0.001;
        float age = mix(a.z, b.z, t);
        float spread = 14.0 + age * 110.0;
        float ds = dist - spread;
        float env = exp(-age * 2.6) * mix(a.w, b.w, t) * exp(-((ds / 28.0) * (ds / 28.0)));
        float osc = sin(ds * 0.18);
        totalWave += osc * env * 0.55;
        grad += (diff / dist) * cos(ds * 0.18) * env * 0.55;
    }

    float gScale = uGlassiness * uStrength;
    float alpha = clamp(abs(totalWave) * 0.42 * gScale, 0.0, 0.38);
    if (alpha < 0.004) {
        return half4(0.0);
    }

    // Optical specular & subtle chromatic rim highlight (exact glassShader.js)
    float2 lightDir = normalize(float2(-0.55, -0.82));
    float spec = pow(max(dot(normalize(grad + float2(0.0001)), lightDir), 0.0), 3.0);
    float3 baseTint = mix(float3(0.08, 0.09, 0.12), float3(1.0), uDark);
    float3 col = mix(baseTint, uAccent, 0.32) * (0.65 + 0.85 * spec);

    float rim = clamp(length(grad) * 0.85 * gScale, 0.0, 0.45);
    col.r += rim * 0.08;
    col.b += rim * 0.12;
    col = clamp(col, 0.0, 1.0);

    return half4(col * alpha, alpha);
}
"""

/**
 * Exact NewTUBE GPU Ripple & Huygens V-Wake Overlay.
 * - On Android 13+ (API 33+): executes the exact `glassShader.js` fragment shader on the GPU via
 *   `android.graphics.RuntimeShader` + `ShaderBrush` at native display refresh rate.
 * - On Android 8–12 (API 26–32): renders harmonic wave bands & continuous wake ribbons driven by
 *   the identical `NewTubeWakeTrail` physics solver.
 * Observes touches on `PointerEventPass.Initial` without intercepting clicks or scrolling.
 */
@Composable
fun HuygensRippleOverlay(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val visuals = LocalNvpnVisuals.current
    val cs = MaterialTheme.colorScheme
    val density = LocalDensity.current.density

    val enabled = visuals.ripplesEnabled &&
        !visuals.calmFrostedLook &&
        visuals.performanceTier != NvpnPrefs.PerformanceTier.LITE &&
        visuals.glassiness > 0.02f &&
        visuals.animationStrength > 0.01f

    val wake = remember { NewTubeWakeTrail() }
    val dropBuf = remember { FloatArray(NewTubeWakeTrail.MAX_DROPS * 4) }
    val wakeBuf = remember { FloatArray(NewTubeWakeTrail.MAX_NODES * 4) }
    var activeTick by remember { mutableLongStateOf(0L) }
    var nowSecState by remember { mutableFloatStateOf(0f) }

    val runtimeShader = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                RuntimeShader(NEWTUBE_RIPPLE_AGSL)
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }
    }

    LaunchedEffect(enabled, activeTick) {
        if (!enabled) {
            wake.clear()
            return@LaunchedEffect
        }
        if (wake.isIdle()) return@LaunchedEffect
        var lastNs = 0L
        while (!wake.isIdle()) {
            withFrameNanos { frameNs ->
                val nowSec = frameNs / 1_000_000_000f
                val dt = if (lastNs == 0L) 0.016f else (frameNs - lastNs) / 1_000_000_000f
                lastNs = frameNs
                wake.step(dt, nowSec)
                nowSecState = nowSec
            }
        }
        nowSecState = 0f
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(enabled, density) {
                if (!enabled) return@pointerInput
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val nowSec = System.nanoTime() / 1_000_000_000f
                        for (change in event.changes) {
                            val px = change.position.x / density
                            val py = change.position.y / density
                            if (change.pressed && !change.previousPressed) {
                                wake.pointerDown(px, py, nowSec)
                                nowSecState = nowSec
                                activeTick++
                            } else if (change.pressed && change.position != change.previousPosition) {
                                wake.pointerMove(px, py, nowSec, densityScale = 1f)
                                nowSecState = nowSec
                                activeTick++
                            } else if (!change.pressed && change.previousPressed) {
                                wake.pointerUp()
                            }
                        }
                    }
                }
            }
    ) {
        content()

        val frameNow = nowSecState
        if (enabled && frameNow > 0f && !wake.isIdle()) {
            val accentColor = if (visuals.palette.preset == NvpnPrefs.AccentPreset.WALLPAPER) {
                cs.primary
            } else {
                visuals.palette.primary
            }

            Canvas(modifier = Modifier.fillMaxSize()) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && runtimeShader != null) {
                    val dc = wake.drops.size.coerceAtMost(NewTubeWakeTrail.MAX_DROPS)
                    dropBuf.fill(0f)
                    for (i in 0 until dc) {
                        val d = wake.drops[i]
                        dropBuf[i * 4] = d.x
                        dropBuf[i * 4 + 1] = d.y
                        dropBuf[i * 4 + 2] = (frameNow - d.bornSec).coerceAtLeast(0f)
                        dropBuf[i * 4 + 3] = d.strength
                    }

                    val wc = wake.nodes.size.coerceAtMost(NewTubeWakeTrail.MAX_NODES)
                    wakeBuf.fill(0f)
                    for (i in 0 until wc) {
                        val n = wake.nodes[i]
                        wakeBuf[i * 4] = n.x
                        wakeBuf[i * 4 + 1] = n.y
                        wakeBuf[i * 4 + 2] = (frameNow - n.bornSec).coerceAtLeast(0f)
                        wakeBuf[i * 4 + 3] = n.width
                    }

                    runtimeShader.setFloatUniform("uRes", size.width, size.height)
                    runtimeShader.setFloatUniform("uDensity", density)
                    runtimeShader.setFloatUniform("uGlassiness", visuals.glassiness)
                    runtimeShader.setFloatUniform("uStrength", visuals.animationStrength)
                    runtimeShader.setFloatUniform("uAccent", accentColor.red, accentColor.green, accentColor.blue)
                    runtimeShader.setFloatUniform("uDark", if (visuals.isDark) 1.0f else 0.0f)
                    runtimeShader.setFloatUniform("uDropCount", dc.toFloat())
                    runtimeShader.setFloatUniform("uDrops", dropBuf)
                    runtimeShader.setFloatUniform("uWakeCount", wc.toFloat())
                    runtimeShader.setFloatUniform("uWake", wakeBuf)

                    drawRect(brush = ShaderBrush(runtimeShader), size = size)
                } else {
                    // API 26-32 fallback using identical NewTubeWakeTrail harmonic wave envelope
                    val gScale = visuals.glassiness * visuals.animationStrength
                    val baseTint = if (visuals.isDark) Color.White else Color(0xFF14161F)
                    val waveCol = Color(
                        red = baseTint.red * 0.68f + accentColor.red * 0.32f,
                        green = baseTint.green * 0.68f + accentColor.green * 0.32f,
                        blue = baseTint.blue * 0.68f + accentColor.blue * 0.32f
                    )
                    for (d in wake.drops) {
                        val age = (frameNow - d.bornSec).coerceAtLeast(0f)
                        val radius = age * 290f * density * (0.7f + 0.3f * visuals.animationStrength)
                        val alpha = (exp(-age * 2.2f) * d.strength * 0.34f * gScale).coerceIn(0f, 0.36f)
                        if (alpha > 0.008f) {
                            drawCircle(
                                color = waveCol.copy(alpha = alpha),
                                radius = radius,
                                center = Offset(d.x * density, d.y * density),
                                style = Stroke(width = 16f * density)
                            )
                        }
                    }
                    for (i in 1 until wake.nodes.size) {
                        val a = wake.nodes[i - 1]
                        val b = wake.nodes[i]
                        val age = ((frameNow - a.bornSec) + (frameNow - b.bornSec)) * 0.5f
                        val alpha = (exp(-age * 2.6f) * b.width * 0.22f * gScale).coerceIn(0f, 0.28f)
                        if (alpha > 0.008f) {
                            drawLine(
                                color = waveCol.copy(alpha = alpha),
                                start = Offset(a.x * density, a.y * density),
                                end = Offset(b.x * density, b.y * density),
                                strokeWidth = (14f + age * 40f) * density,
                                cap = StrokeCap.Round
                            )
                        }
                    }
                }
            }
        }
    }
}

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
 * Exact port of NewTUBE / TUBR's Launch Intro (`TubrLaunchLogoHelper.java` dyadic outward rays +
 * `IntroOverlay.js` flat single-color aesthetic) adapted with NVPN's bold rounded 'N' mark.
 */
@Composable
fun NewTubeLaunchIntroOverlay(
    onFinished: () -> Unit
) {
    val visuals = LocalNvpnVisuals.current
    val isDark = visuals.isDark
    val isGold = visuals.palette.isGold
    val isGoogle = visuals.palette.isGoogleGradient
    val cs = MaterialTheme.colorScheme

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
    val heroBrush = if (isGoogle) visuals.accentGradientBrush(cs.primary) else null

    val progress = remember { Animatable(0f) }
    val rayScale = when (visuals.performanceTier) {
        NvpnPrefs.PerformanceTier.LITE -> 0.75f
        else -> 1.0f
    }

    LaunchedEffect(Unit) {
        val totalMs = if (visuals.animationStrength <= 0.01f) 240 else (1350f * visuals.animationStrength.coerceIn(0.6f, 1.3f)).toInt()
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
            val maxR = hypot(cx, cy) * 1.06f

            fun easeOutCubic(t: Float): Float = 1f - (1f - t.coerceIn(0f, 1f)).pow(3)
            fun smoothstep(t: Float): Float {
                val c = t.coerceIn(0f, 1f)
                return c * c * (3f - 2f * c)
            }

            // Exact dyadic outward-ray wave math from TubrLaunchLogoHelper.drawTinyTWave
            if (p > 0.18f) {
                val waveP = ((p - 0.18f) / 0.66f).coerceIn(0f, 1f)
                val waveRadius = easeOutCubic(waveP) * maxR
                val spacingScale = if (rayScale < 0.85f) 1.22f else 1.0f
                val radialStep = 28.dp.toPx() * spacingScale
                val targetArcStep = 27.dp.toPx() * spacingScale
                val miniBaseSize = 15.5.dp.toPx()
                val exclR = 88.dp.toPx()
                val crestBand = 78.dp.toPx()
                val invTwoCrest2 = 1f / (2f * crestBand * crestBand)
                val maxDrawDist = min(maxR + miniBaseSize, waveRadius + 2.4f * crestBand)
                val wakePeak = if (isDark) 0.34f else 0.26f
                val crestPeak = if (isDark) 0.94f else 0.88f
                val masterAlpha = 1f - waveP * 0.25f

                var ringR = exclR
                while (ringR <= maxDrawDist) {
                    val delta = ringR - waveRadius
                    val crest = exp(-(delta * delta) * invTwoCrest2)
                    val passed = smoothstep((-delta + crestBand * 0.35f) / (1.15f * crestBand))
                    val wakeVal = passed * wakePeak
                    val intensity = (maxOf(wakeVal, crest * crestPeak + 0.35f * wakeVal).coerceIn(0f, 1f)) * masterAlpha
                    if (intensity > 0.015f) {
                        val cellScale = (0.82f + 0.18f * passed) + 0.18f * crest
                        val miniSize = miniBaseSize * cellScale
                        // Dyadic ray count (16 -> 32 -> 64 -> 128)
                        var count = 16
                        val circ = ringR * 2.0 * PI
                        while (circ / count > targetArcStep * 2.0 && count < 128) {
                            count = count shl 1
                        }
                        val step = (2.0 * PI) / count
                        for (k in 0 until count) {
                            val ang = -PI / 2.0 + k * step
                            val gx = cx + cos(ang).toFloat() * ringR
                            val gy = cy + sin(ang).toFloat() * ringR
                            if (gx >= -miniSize && gx <= size.width + miniSize && gy >= -miniSize && gy <= size.height + miniSize) {
                                val deg = ((Math.toDegrees(ang).toFloat() + 90f) % 360f + 360f) % 360f
                                drawNvpnLetterN(
                                    center = Offset(gx, gy),
                                    sizePx = miniSize,
                                    color = fg,
                                    rotationDeg = deg,
                                    alpha = intensity
                                )
                            }
                        }
                    }
                    ringR += radialStep
                }
            }

            // Hero 'N' landing cleanly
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
                color = if (heroBrush == null) fg else null,
                brush = heroBrush,
                alpha = heroAlpha
            )
        }
    }
}
