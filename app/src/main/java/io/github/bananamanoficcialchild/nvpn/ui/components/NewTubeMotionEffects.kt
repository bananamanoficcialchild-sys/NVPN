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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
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
import io.github.bananamanoficcialchild.nvpn.vpn.NvpnState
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
        var ageSec: Float,
        var vx: Float,
        var vy: Float,
        val width: Float,
        var head: Boolean
    )

    data class Drop(
        var x: Float,
        var y: Float,
        var ageSec: Float,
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

    fun pointerDown(x: Float, y: Float) {
        dragging = true
        lastX = x
        lastY = y
        velX = 0f
        velY = 0f
        drops.add(Drop(x = x, y = y, ageSec = 0f, strength = 1.0f, vx = 0f, vy = 0f))
        if (drops.size > MAX_DROPS) drops.removeAt(0)
        nodes.add(WakeNode(x = x, y = y, ageSec = 0f, vx = 0f, vy = 0f, width = 1.0f, head = true))
        if (nodes.size > MAX_NODES) nodes.removeAt(0)
    }

    fun pointerMove(x: Float, y: Float, densityScale: Float) {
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
                ageSec = 0f,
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

    fun step(dtSec: Float) {
        val dt = dtSec.coerceIn(0.008f, 0.05f)
        val nodeDamp = 0.28f.pow(dt)
        val dropDamp = 0.20f.pow(dt)

        for (i in nodes.lastIndex downTo 0) {
            val n = nodes[i]
            n.ageSec += dt
            n.x += n.vx * dt
            n.y += n.vy * dt
            n.vx *= nodeDamp
            n.vy *= nodeDamp
            if (n.ageSec > 1.65f) {
                nodes.removeAt(i)
            }
        }
        for (i in drops.lastIndex downTo 0) {
            val d = drops[i]
            d.ageSec += dt
            d.x += d.vx * dt
            d.y += d.vy * dt
            d.vx *= dropDamp
            d.vy *= dropDamp
            if (d.ageSec > 1.80f) {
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
 * Exact 1:1 AGSL port of NewTUBE's `glassShader.js` GPU fragment shader.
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

    for (int i = 0; i < 6; i++) {
        if (float(i) >= uDropCount) break;
        float4 d = uDrops[i];
        float2 diff = px - d.xy;
        float dist = length(diff) + 0.001;
        float age = d.z;
        float radius = age * 290.0 * (0.7 + 0.3 * uStrength);
        float dr = dist - radius;
        if (abs(dr) > 135.0) continue;
        float env = exp(-age * 2.2) * d.w * exp(-((dr / 42.0) * (dr / 42.0)));
        float osc = sin(dr * 0.145);
        totalWave += osc * env;
        grad += (diff / dist) * cos(dr * 0.145) * env;
    }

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
        if (abs(ds) > 95.0) continue;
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
 * Cinematic GPU AGSL Edge-Lighting & Shockwave Shader for VPN Turn-On & Turn-Off!
 * uMode: 1.0 = Connecting chase, 2.0 = Turn-ON bottom->top dual sweep + radial shockwave,
 *        3.0 = Connected calm ambient edge glow, 4.0 = Turn-OFF top->bottom cool drain + inward ring.
 */
private const val VPN_EDGE_LIGHTING_AGSL = """
uniform float2 uRes;
uniform float uDensity;
uniform float uTime;
uniform float uProgress;
uniform float uMode;
uniform float uStrength;
uniform float3 uAccent;
uniform float3 uBright;
uniform float uIsGoogle;

float sdRoundRect(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return min(max(q.x, q.y), 0.0) + length(max(q, 0.0)) - r;
}

float3 googleSpectrum(float t) {
    float s = fract(t) * 4.0;
    float3 c0 = float3(0.259, 0.522, 0.957); // #4285F4
    float3 c1 = float3(0.918, 0.263, 0.208); // #EA4335
    float3 c2 = float3(0.984, 0.737, 0.020); // #FBBC05
    float3 c3 = float3(0.204, 0.659, 0.325); // #34A853
    if (s < 1.0) return mix(c0, c1, s);
    if (s < 2.0) return mix(c1, c2, s - 1.0);
    if (s < 3.0) return mix(c2, c3, s - 2.0);
    return mix(c3, c0, s - 3.0);
}

half4 main(float2 fragCoord) {
    float2 halfRes = uRes * 0.5;
    float2 p = fragCoord - halfRes;
    float cornerR = 34.0 * uDensity;
    float d = -sdRoundRect(p, halfRes, cornerR); // 0 at outer rounded edge, positive inward

    float yNorm = 1.0 - clamp(fragCoord.y / max(uRes.y, 1.0), 0.0, 1.0); // 0=bottom, 1=top
    float angle = atan(p.y, p.x); // -pi..pi
    float angNorm = (angle + 3.14159265) / 6.2831853;

    float3 col = mix(uAccent, uBright, 0.5 + 0.5 * sin(angNorm * 6.2831853 + uTime * 2.4));
    if (uIsGoogle > 0.5) {
        col = googleSpectrum(angNorm + uTime * 0.22);
    }

    float edgeAlpha = 0.0;
    float waveAlpha = 0.0;

    if (uMode < 1.5) {
        // CONNECTING: dual luminous beams racing smoothly around the screen perimeter
        if (d > 140.0 * uDensity) return half4(0.0);
        float width = 26.0 * uDensity;
        float rim = exp(-max(d, 0.0) / width);
        float core = exp(-max(d, 0.0) / (4.5 * uDensity));
        float beam1 = pow(0.5 + 0.5 * cos((angNorm - uTime * 0.65) * 6.2831853), 3.0);
        float beam2 = pow(0.5 + 0.5 * cos((angNorm - uTime * 0.65 + 0.5) * 6.2831853), 3.0);
        float sweep = 0.28 + 0.72 * max(beam1, beam2);
        edgeAlpha = (rim * 0.42 + core * 0.65) * sweep;
    } else if (uMode < 2.5) {
        // TURN-ON SURGE: symmetrical dual sweep bottom -> top + top bloom + center shockwave
        float pVal = clamp(uProgress, 0.0, 1.0);
        float front = pVal * 1.38;
        float trail = smoothstep(front - 0.55, front, yNorm) * (1.0 - smoothstep(front, front + 0.08, yNorm));
        float fill = smoothstep(0.0, 0.35, pVal) * (1.0 - smoothstep(0.58, 1.0, pVal));
        float width = (32.0 + 20.0 * trail) * uDensity;
        float rim = exp(-max(d, 0.0) / width);
        float core = exp(-max(d, 0.0) / (5.5 * uDensity));
        float fadeOut = 1.0 - smoothstep(0.62, 1.0, pVal);
        edgeAlpha = (rim * (0.48 * fill + 0.72 * trail) + core * (0.75 * fill + 0.95 * trail)) * fadeOut;

        // Luminous shockwave expanding from center orb
        float maxR = length(halfRes) * 1.15;
        float rDist = length(p);
        float waveR = (1.0 - pow(1.0 - pVal, 2.4)) * maxR;
        float dr = rDist - waveR;
        float ringEnv = exp(-((dr / (46.0 * uDensity)) * (dr / (46.0 * uDensity))));
        waveAlpha = ringEnv * (1.0 - pVal) * 0.42;
        col = mix(col, float3(1.0), core * 0.45 * trail);
    } else if (uMode < 3.5) {
        // CONNECTED AMBIENT: subtle calm edge aura
        if (d > 80.0 * uDensity) return half4(0.0);
        float rim = exp(-max(d, 0.0) / (15.0 * uDensity));
        float core = exp(-max(d, 0.0) / (2.2 * uDensity));
        edgeAlpha = rim * 0.11 + core * 0.24;
    } else {
        // TURN-OFF DRAIN: reverse sweep top -> bottom shifting to cool frosted silver + inward contraction
        float pVal = clamp(uProgress, 0.0, 1.0);
        float invY = 1.0 - yNorm; // 0=top, 1=bottom
        float front = pVal * 1.35;
        float trail = smoothstep(front - 0.48, front, invY) * (1.0 - smoothstep(front, front + 0.08, invY));
        float fade = 1.0 - smoothstep(0.55, 1.0, pVal);
        float rim = exp(-max(d, 0.0) / (26.0 * uDensity));
        float core = exp(-max(d, 0.0) / (4.0 * uDensity));
        edgeAlpha = (rim * 0.42 + core * 0.65) * (0.35 + 0.65 * trail) * fade;

        float3 coolSilver = float3(0.62, 0.72, 0.84);
        col = mix(col, coolSilver, smoothstep(0.10, 0.75, pVal));

        // Gentle inward contraction ring back into the power orb
        float maxR = length(halfRes) * 0.92;
        float rDist = length(p);
        float waveR = (1.0 - pVal) * maxR;
        float dr = rDist - waveR;
        float ringEnv = exp(-((dr / (38.0 * uDensity)) * (dr / (38.0 * uDensity))));
        waveAlpha = ringEnv * sin(pVal * 3.14159265) * 0.28;
    }

    float a = clamp((edgeAlpha + waveAlpha) * clamp(uStrength, 0.35, 1.35), 0.0, 0.82);
    if (a < 0.004) return half4(0.0);
    return half4(col * a, a);
}
"""

private fun isHardwareAgslSafe(): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return false
    val hw = (Build.HARDWARE ?: "").lowercase()
    val fp = (Build.FINGERPRINT ?: "").lowercase()
    val model = (Build.MODEL ?: "").lowercase()
    val product = (Build.PRODUCT ?: "").lowercase()
    val isEmulator = hw.contains("ranchu") ||
        hw.contains("goldfish") ||
        fp.startsWith("generic") ||
        fp.startsWith("unknown") ||
        model.contains("emulator") ||
        model.contains("android sdk built for") ||
        product.contains("sdk_gphone") ||
        product.contains("emulator")
    return !isEmulator
}

/**
 * Full-screen Edge-Lighting overlay reacting live to VPN Connecting, Turn-ON lock-in surge,
 * Connected calm ambient edge glow, and Turn-OFF reverse cool-down drain.
 */
@Composable
fun VpnEdgeLightingOverlay(
    connectionState: NvpnState.ConnectionState,
    modifier: Modifier = Modifier
) {
    val visuals = LocalNvpnVisuals.current
    val cs = MaterialTheme.colorScheme
    val density = LocalDensity.current.density

    val enabled = visuals.animationStrength > 0.02f && visuals.performanceTier != NvpnPrefs.PerformanceTier.LITE

    var prevState by remember { mutableStateOf(connectionState) }
    var burstMode by remember { mutableIntStateOf(0) } // 0=none, 2=turn-on surge, 4=turn-off drain
    val burstProgress = remember { Animatable(0f) }
    var continuousTime by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(connectionState, enabled) {
        if (!enabled) {
            prevState = connectionState
            burstMode = 0
            return@LaunchedEffect
        }
        val wasConnected = prevState == NvpnState.ConnectionState.CONNECTED
        val isNowConnected = connectionState == NvpnState.ConnectionState.CONNECTED
        val isNowDisconnected = connectionState == NvpnState.ConnectionState.DISCONNECTED
        prevState = connectionState

        if (!wasConnected && isNowConnected) {
            burstMode = 2
            burstProgress.snapTo(0f)
            burstProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = (1350f * visuals.animationStrength.coerceIn(0.6f, 1.3f)).toInt(),
                    easing = LinearEasing
                )
            )
            burstMode = 0
        } else if (wasConnected && isNowDisconnected) {
            burstMode = 4
            burstProgress.snapTo(0f)
            burstProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = (1050f * visuals.animationStrength.coerceIn(0.6f, 1.3f)).toInt(),
                    easing = LinearEasing
                )
            )
            burstMode = 0
        }
    }

    val isConnecting = connectionState == NvpnState.ConnectionState.CONNECTING ||
        connectionState == NvpnState.ConnectionState.RELOADING
    val isConnected = connectionState == NvpnState.ConnectionState.CONNECTED

    val activeMode: Float = when {
        !enabled -> 0f
        burstMode == 2 -> 2f
        burstMode == 4 -> 4f
        isConnecting -> 1f
        isConnected -> 3f
        else -> 0f
    }

    // Animate clock ONLY during active transitions (Connecting, Turn-ON burst, Turn-OFF burst)
    // so steady Connected state consumes zero idle GPU/CPU frames!
    val needsLiveClock = activeMode == 1f || activeMode == 2f || activeMode == 4f
    LaunchedEffect(needsLiveClock) {
        if (!needsLiveClock) return@LaunchedEffect
        var lastNs = 0L
        while (true) {
            withFrameNanos { ns ->
                val dt = if (lastNs == 0L) 0.016f else ((ns - lastNs) / 1_000_000_000.0).toFloat().coerceIn(0.008f, 0.05f)
                lastNs = ns
                continuousTime = (continuousTime + dt) % 1000f
            }
        }
    }

    if (activeMode <= 0f) return

    val edgeShader = remember {
        if (isHardwareAgslSafe()) {
            try {
                RuntimeShader(VPN_EDGE_LIGHTING_AGSL)
            } catch (_: Throwable) {
                null
            }
        } else {
            null
        }
    }

    val accent = if (visuals.palette.preset == NvpnPrefs.AccentPreset.WALLPAPER) cs.primary else visuals.palette.primary
    val bright = if (visuals.palette.preset == NvpnPrefs.AccentPreset.WALLPAPER) cs.secondary else visuals.palette.bright
    val tNow = continuousTime
    val prog = burstProgress.value

    Canvas(modifier = modifier.fillMaxSize()) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && edgeShader != null) {
            edgeShader.setFloatUniform("uRes", size.width, size.height)
            edgeShader.setFloatUniform("uDensity", density)
            edgeShader.setFloatUniform("uTime", tNow)
            edgeShader.setFloatUniform("uProgress", prog)
            edgeShader.setFloatUniform("uMode", activeMode)
            edgeShader.setFloatUniform("uStrength", visuals.animationStrength)
            edgeShader.setFloatUniform("uAccent", accent.red, accent.green, accent.blue)
            edgeShader.setFloatUniform("uBright", bright.red, bright.green, bright.blue)
            edgeShader.setFloatUniform("uIsGoogle", if (visuals.palette.isGoogleGradient) 1f else 0f)
            drawRect(brush = ShaderBrush(edgeShader), size = size)
        } else {
            // Multi-layer luminous edge-lighting + shockwave fallback (API 26-32 & software GPUs)
            val corner = CornerRadius(32.dp.toPx(), 32.dp.toPx())
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = hypot(center.x, center.y)
            when (activeMode.toInt()) {
                1 -> {
                    val pulse = 0.40f + 0.25f * sin(tNow * 4f)
                    drawRoundRect(
                        color = accent.copy(alpha = pulse * 0.45f),
                        topLeft = Offset.Zero,
                        size = size,
                        cornerRadius = corner,
                        style = Stroke(width = 18.dp.toPx())
                    )
                    drawRoundRect(
                        color = bright.copy(alpha = pulse * 0.85f),
                        topLeft = Offset.Zero,
                        size = size,
                        cornerRadius = corner,
                        style = Stroke(width = 5.dp.toPx())
                    )
                }
                2 -> {
                    val fade = (1f - prog).coerceIn(0f, 1f)
                    drawRoundRect(
                        color = accent.copy(alpha = fade * 0.45f),
                        topLeft = Offset.Zero,
                        size = size,
                        cornerRadius = corner,
                        style = Stroke(width = 24.dp.toPx() * (0.5f + 0.5f * fade))
                    )
                    drawRoundRect(
                        color = bright.copy(alpha = fade * 0.85f),
                        topLeft = Offset.Zero,
                        size = size,
                        cornerRadius = corner,
                        style = Stroke(width = 6.dp.toPx())
                    )
                    drawCircle(
                        color = bright.copy(alpha = fade * 0.42f),
                        radius = (1f - (1f - prog).pow(2.4f)) * maxR * 1.1f,
                        center = center,
                        style = Stroke(width = 14.dp.toPx() * fade.coerceAtLeast(0.15f))
                    )
                }
                3 -> {
                    drawRoundRect(
                        color = accent.copy(alpha = 0.14f),
                        topLeft = Offset.Zero,
                        size = size,
                        cornerRadius = corner,
                        style = Stroke(width = 10.dp.toPx())
                    )
                    drawRoundRect(
                        color = bright.copy(alpha = 0.22f),
                        topLeft = Offset.Zero,
                        size = size,
                        cornerRadius = corner,
                        style = Stroke(width = 2.5.dp.toPx())
                    )
                }
                4 -> {
                    val fade = (1f - prog).coerceIn(0f, 1f)
                    val coolSilver = Color(0xFF94A3B8)
                    drawRoundRect(
                        color = coolSilver.copy(alpha = fade * 0.55f),
                        topLeft = Offset.Zero,
                        size = size,
                        cornerRadius = corner,
                        style = Stroke(width = 16.dp.toPx() * fade.coerceAtLeast(0.2f))
                    )
                    drawCircle(
                        color = coolSilver.copy(alpha = sin(prog * PI).toFloat() * 0.30f),
                        radius = (1f - prog) * maxR * 0.9f,
                        center = center,
                        style = Stroke(width = 10.dp.toPx())
                    )
                }
            }
        }
    }
}

/**
 * Exact NewTUBE GPU Ripple & Huygens V-Wake Overlay.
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
    var frameSeq by remember { mutableLongStateOf(0L) }

    val runtimeShader = remember {
        if (isHardwareAgslSafe()) {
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
                val dt = if (lastNs == 0L) 0.016f else ((frameNs - lastNs) / 1_000_000_000.0).toFloat()
                lastNs = frameNs
                wake.step(dt)
                frameSeq++
            }
        }
        frameSeq = 0L
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(enabled, density) {
                if (!enabled) return@pointerInput
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        for (change in event.changes) {
                            val px = change.position.x / density
                            val py = change.position.y / density
                            if (change.pressed && !change.previousPressed) {
                                wake.pointerDown(px, py)
                                activeTick++
                            } else if (change.pressed && change.position != change.previousPosition) {
                                wake.pointerMove(px, py, densityScale = 1f)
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

        val seq = frameSeq
        if (enabled && seq > 0L && !wake.isIdle()) {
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
                        dropBuf[i * 4 + 2] = d.ageSec
                        dropBuf[i * 4 + 3] = d.strength
                    }

                    val wc = wake.nodes.size.coerceAtMost(NewTubeWakeTrail.MAX_NODES)
                    wakeBuf.fill(0f)
                    for (i in 0 until wc) {
                        val n = wake.nodes[i]
                        wakeBuf[i * 4] = n.x
                        wakeBuf[i * 4 + 1] = n.y
                        wakeBuf[i * 4 + 2] = n.ageSec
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
                    val gScale = visuals.glassiness * visuals.animationStrength
                    val baseTint = if (visuals.isDark) Color.White else Color(0xFF14161F)
                    val waveCol = Color(
                        red = baseTint.red * 0.68f + accentColor.red * 0.32f,
                        green = baseTint.green * 0.68f + accentColor.green * 0.32f,
                        blue = baseTint.blue * 0.68f + accentColor.blue * 0.32f
                    )
                    for (d in wake.drops) {
                        val age = d.ageSec
                        val radius = age * 290f * density * (0.7f + 0.3f * visuals.animationStrength)
                        val alpha = (exp(-age * 2.2f) * d.strength * 0.34f * gScale).coerceIn(0f, 0.36f)
                        if (alpha > 0.008f) {
                            drawCircle(
                                color = waveCol.copy(alpha = alpha),
                                radius = radius,
                                center = Offset(d.x * density, d.y * density),
                                style = Stroke(width = 16f * density)
                            )
                            if (radius > 28f * density) {
                                drawCircle(
                                    color = waveCol.copy(alpha = alpha * 0.45f),
                                    radius = radius - 22f * density,
                                    center = Offset(d.x * density, d.y * density),
                                    style = Stroke(width = 7f * density)
                                )
                            }
                        }
                    }
                    for (i in 1 until wake.nodes.size) {
                        val a = wake.nodes[i - 1]
                        val b = wake.nodes[i]
                        val age = (a.ageSec + b.ageSec) * 0.5f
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
 * Exact 1:1 port of TUBR's `TubrLaunchLogoHelper.java` (`drawHeroT` + `drawTinyTWave` +
 * `resolveAccentColor` + dyadic `computeRayCount` + `outwardRotationDeg`), with NVPN's
 * minimalistic 'N' replacing TUBR's 'T'!
 */
@Composable
fun NewTubeLaunchIntroOverlay(
    onFinished: () -> Unit
) {
    val visuals = LocalNvpnVisuals.current
    val isLight = !visuals.isDark
    val preset = visuals.palette.preset
    val isGold = preset == NvpnPrefs.AccentPreset.GOLD
    val isGoogle = preset == NvpnPrefs.AccentPreset.GOOGLE
    val isCrimson = preset == NvpnPrefs.AccentPreset.CRIMSON
    val cs = MaterialTheme.colorScheme

    val bg = when {
        isGold && !isLight -> Color(0xFF1C1506)
        isGold -> Color(0xFFFDF5E0)
        isLight -> Color.White
        else -> Color.Black
    }

    val accentSrc = if (preset == NvpnPrefs.AccentPreset.WALLPAPER) cs.primary else visuals.palette.primary
    val resolvedAccent = resolveTubrAccent(preset, accentSrc, isLight)
    val heroBrush = if (isGoogle) visuals.accentGradientBrush(cs.primary) else null
    val miniColor = when {
        isGold -> Color(0xFFC5961B)
        isCrimson || isGoogle -> if (isLight) Color.Black else Color.White
        else -> resolvedAccent
    }

    val progress = remember { Animatable(0f) }
    val rayScale = if (visuals.performanceTier == NvpnPrefs.PerformanceTier.LITE) 0.75f else 1.0f

    LaunchedEffect(Unit) {
        val totalMs = if (visuals.animationStrength <= 0.01f) 240 else (1550f * visuals.animationStrength.coerceIn(0.65f, 1.3f)).toInt()
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = totalMs, easing = LinearEasing)
        )
        onFinished()
    }

    val p = progress.value
    val overallAlpha = if (p > 0.85f) (1f - (p - 0.85f) / 0.15f).coerceIn(0f, 1f) else 1f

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
            val maxScreenRadius = hypot(cx, cy)

            fun easeOutCubic(t: Float): Float = 1f - (1f - t.coerceIn(0f, 1f)).pow(3)
            fun smoothstep(t: Float): Float {
                val c = t.coerceIn(0f, 1f)
                return c * c * (3f - 2f * c)
            }

            val heroBaseSize = 116.dp.toPx()

            // Exact TubrLaunchLogoHelper.drawTinyTWave (with N's replacing T's)
            if (p > 0.16f) {
                val waveP = ((p - 0.16f) / 0.70f).coerceIn(0f, 1f)
                val waveRadius = easeOutCubic(waveP) * (maxScreenRadius + 48.dp.toPx())
                val waveMasterAlpha = (1f - smoothstep((waveP - 0.72f) / 0.28f)).coerceIn(0f, 1f)
                val spacingScale = if (rayScale < 0.85f) 1.22f else 1.0f
                val radialStep = 28.dp.toPx() * spacingScale
                val targetArcStep = 27.dp.toPx() * spacingScale
                val miniBaseSize = 15.5.dp.toPx()
                val exclR = heroBaseSize * 0.78f
                val crestBand = 78.dp.toPx()
                val invTwoCrest2 = 1f / (2f * crestBand * crestBand)
                val maxDrawDist = min(maxScreenRadius + miniBaseSize, waveRadius + 2.4f * crestBand)
                val wakePeak = if (isLight) 0.26f else 0.34f
                val crestPeak = if (isLight) 0.88f else 0.94f

                var ringR = exclR
                while (ringR <= maxDrawDist) {
                    val delta = ringR - waveRadius
                    val crest = exp(-(delta * delta) * invTwoCrest2)
                    val passed = smoothstep((-delta + crestBand * 0.35f) / (1.15f * crestBand))
                    val wakeVal = passed * wakePeak
                    val intensity = (maxOf(wakeVal, crest * crestPeak + 0.35f * wakeVal).coerceIn(0f, 1f)) * waveMasterAlpha
                    if (intensity > 0.015f) {
                        val cellScale = (0.82f + 0.18f * passed) + 0.18f * crest
                        val miniSize = miniBaseSize * cellScale
                        var count = 16
                        val circ = ringR * 6.283185307179586
                        while (circ / count > targetArcStep * 2.0 && count < 256) {
                            count = count shl 1
                        }
                        val angleStep = 6.283185307179586 / count
                        for (k in 0 until count) {
                            val angleRad = -1.5707963267948966 + k * angleStep
                            val gx = cx + cos(angleRad).toFloat() * ringR
                            val gy = cy + sin(angleRad).toFloat() * ringR
                            if (gx >= -miniSize && gx <= size.width + miniSize && gy >= -miniSize && gy <= size.height + miniSize) {
                                val deg = ((Math.toDegrees(angleRad).toFloat() + 90f) % 360f + 360f) % 360f
                                drawNvpnLetterN(
                                    center = Offset(gx, gy),
                                    sizePx = miniSize,
                                    color = miniColor,
                                    rotationDeg = deg,
                                    alpha = intensity
                                )
                            }
                        }
                    }
                    ringR += radialStep
                }
            }

            // Exact TubrLaunchLogoHelper.drawHeroT landing & bloom (with N replacing T)
            val landP = easeOutCubic((p / 0.32f).coerceIn(0f, 1f))
            val exitScale = if (p > 0.78f) 1f + ((p - 0.78f) / 0.22f) * 0.14f else 1f
            val heroScale = (1.65f - 0.65f * landP) * exitScale
            val dropY = (1f - landP) * (-32.dp.toPx())
            val heroAlpha = if (p > 0.82f) {
                (1f - (p - 0.82f) / 0.18f).coerceIn(0f, 1f)
            } else {
                (p / 0.14f).coerceIn(0f, 1f)
            }
            drawNvpnLetterN(
                center = Offset(cx, cy + dropY),
                sizePx = heroBaseSize * 0.85f * heroScale,
                color = if (heroBrush == null) resolvedAccent else null,
                brush = heroBrush,
                alpha = heroAlpha
            )
        }
    }
}

private fun resolveTubrAccent(preset: NvpnPrefs.AccentPreset, src: Color, isLight: Boolean): Color {
    if (preset == NvpnPrefs.AccentPreset.CRIMSON) return Color(0xFFFF0000)
    if (preset == NvpnPrefs.AccentPreset.GOLD) return Color(0xFFC5961B)
    fun lin(c: Float): Float = if (c <= 0.04045f) c / 12.92f else ((0.055f + c) / 1.055f).pow(2.4f)
    val lum = lin(src.red) * 0.2126f + lin(src.green) * 0.7152f + lin(src.blue) * 0.0722f
    if (!isLight && lum < 0.24f) {
        val t = min(0.65f, ((0.28f - lum) / 0.28f) * 0.65f + 0.12f)
        return Color(
            red = src.red * (1f - t) + t,
            green = src.green * (1f - t) + t,
            blue = src.blue * (1f - t) + t,
            alpha = 1f
        )
    }
    if (isLight && lum > 0.58f) {
        val t = min(0.65f, ((lum - 0.5f) / 0.5f) * 0.65f + 0.14f)
        return Color(
            red = src.red * (1f - t) + 0.063f * t,
            green = src.green * (1f - t) + 0.075f * t,
            blue = src.blue * (1f - t) + 0.094f * t,
            alpha = 1f
        )
    }
    return src.copy(alpha = 1f)
}
