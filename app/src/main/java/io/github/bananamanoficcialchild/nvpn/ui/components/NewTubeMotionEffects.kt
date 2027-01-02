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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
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
 * Full-screen GPU AGSL Edge-Lighting & Button-Origin Shockwave Shader for VPN Turn-On & Turn-Off.
 *
 * Key polish:
 * - Every radial shockwave & halo originates from the exact measured Power Orb button center
 *   (`uOrbCenter`) starting AT its outer perimeter (`uOrbRadius`), and is cleanly masked outside
 *   the button circle (`outsideOrb`) so NOT A SINGLE PIXEL ever draws over the button face.
 * - uMode:
 *     1.0 = Connecting: dual luminous beams racing around the rounded screen bezel + rim aura
 *     2.0 = Turn-ON: dual shockwaves erupting from behind the button rim + bottom->top bezel surge
 *     3.0 = Connected: subtle calm static edge glow (zero idle GPU frame overhead)
 *     4.0 = Turn-OFF: top->bottom cool silver drain + inward wave collapsing cleanly behind the button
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
uniform float2 uOrbCenter;
uniform float uOrbRadius;
uniform float uHasOrb;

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

    float2 origin = (uHasOrb > 0.5) ? uOrbCenter : halfRes;
    float orbR = (uHasOrb > 0.5) ? uOrbRadius : 0.0;
    float rDist = length(fragCoord - origin);

    // Hard smooth cutout: strictly BEHIND the Power Orb button (0 inside orb, 1 outside rim)
    float outsideOrb = (uHasOrb > 0.5)
        ? smoothstep(orbR - 1.5, orbR + 3.0, rDist)
        : 1.0;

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
        // TURN-ON SURGE: emanates from behind Power Orb rim + dual bottom->top bezel sweep
        float pVal = clamp(uProgress, 0.0, 1.0);
        float front = pVal * 1.38;
        float trail = smoothstep(front - 0.55, front, yNorm) * (1.0 - smoothstep(front, front + 0.08, yNorm));
        float fill = smoothstep(0.0, 0.35, pVal) * (1.0 - smoothstep(0.58, 1.0, pVal));
        float width = (32.0 + 20.0 * trail) * uDensity;
        float rim = exp(-max(d, 0.0) / width);
        float core = exp(-max(d, 0.0) / (5.5 * uDensity));
        float fadeOut = 1.0 - smoothstep(0.62, 1.0, pVal);
        edgeAlpha = (rim * (0.48 * fill + 0.72 * trail) + core * (0.75 * fill + 0.95 * trail)) * fadeOut;

        // Primary + harmonic shockwaves starting strictly AT the button rim (r = orbR)
        float maxSpan = max(length(halfRes) * 1.25 - orbR, 120.0 * uDensity);
        float waveR1 = orbR + (1.0 - pow(1.0 - pVal, 2.6)) * maxSpan;
        float dr1 = rDist - waveR1;
        float ring1 = exp(-((dr1 / (38.0 * uDensity)) * (dr1 / (38.0 * uDensity)))) * (1.0 - pVal) * 0.46;

        float p2 = clamp((pVal - 0.12) / 0.88, 0.0, 1.0);
        float waveR2 = orbR + (1.0 - pow(1.0 - p2, 2.2)) * maxSpan * 0.88;
        float dr2 = rDist - waveR2;
        float ring2 = (pVal > 0.12)
            ? exp(-((dr2 / (28.0 * uDensity)) * (dr2 / (28.0 * uDensity)))) * (1.0 - p2) * 0.24
            : 0.0;

        // Soft behind-the-button back-glow bloom right outside the rim
        float rimDist = max(rDist - orbR, 0.0);
        float backGlow = (uHasOrb > 0.5)
            ? exp(-rimDist / (42.0 * uDensity)) * sin(pVal * 3.14159265) * 0.34
            : 0.0;

        waveAlpha = (ring1 + ring2 + backGlow) * outsideOrb;
        col = mix(col, float3(1.0), (core * 0.45 * trail) + (ring1 * 0.40));
    } else if (uMode < 3.5) {
        // CONNECTED AMBIENT: subtle calm static edge glow
        if (d > 80.0 * uDensity) return half4(0.0);
        float rim = exp(-max(d, 0.0) / (15.0 * uDensity));
        float core = exp(-max(d, 0.0) / (2.2 * uDensity));
        edgeAlpha = rim * 0.11 + core * 0.24;
    } else {
        // TURN-OFF DRAIN: top->bottom cool silver drain + inward wave collapsing cleanly into button rim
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

        // Smooth inward contraction wave collapsing cleanly INTO uOrbRadius (never over button)
        float maxSpan = max(length(halfRes) * 0.95 - orbR, 100.0 * uDensity);
        float ease = pVal * pVal * (3.0 - 2.0 * pVal);
        float waveR = orbR + (1.0 - ease) * maxSpan;
        float dr = rDist - waveR;
        float ringEnv = exp(-((dr / (32.0 * uDensity)) * (dr / (32.0 * uDensity))));
        waveAlpha = ringEnv * sin(pVal * 3.14159265) * 0.30 * outsideOrb;
    }

    float a = clamp((edgeAlpha * outsideOrb + waveAlpha) * clamp(uStrength, 0.35, 1.35), 0.0, 0.84);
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
 * Full-screen Edge-Lighting + Button-Origin Shockwave overlay reacting live to VPN Connecting,
 * Turn-ON surge (directly from behind the Power Orb), Connected calm edge glow, and Turn-OFF drain.
 */
@Composable
fun VpnEdgeLightingOverlay(
    connectionState: NvpnState.ConnectionState,
    orbCenterPx: Offset = Offset.Unspecified,
    orbRadiusPx: Float = 0f,
    modifier: Modifier = Modifier
) {
    val visuals = LocalNvpnVisuals.current
    val cs = MaterialTheme.colorScheme
    val density = LocalDensity.current.density

    val enabled = visuals.animationStrength > 0.02f && visuals.performanceTier != NvpnPrefs.PerformanceTier.LITE

    var prevState by remember { mutableStateOf(connectionState) }
    var burstMode by remember { mutableIntStateOf(0) } // 0=none, 2=turn-on surge, 4=turn-off drain
    var burstSeq by remember { mutableIntStateOf(0) }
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
        val isNowDisconnecting = connectionState == NvpnState.ConnectionState.DISCONNECTING
        val isNowDisconnected = connectionState == NvpnState.ConnectionState.DISCONNECTED
        prevState = connectionState

        if (!wasConnected && isNowConnected) {
            burstMode = 2
            burstSeq++
        } else if (wasConnected && (isNowDisconnecting || isNowDisconnected)) {
            burstMode = 4
            burstSeq++
        } else if (isNowDisconnected && burstMode != 4) {
            burstMode = 0
        }
    }

    LaunchedEffect(burstSeq, enabled) {
        if (!enabled || burstSeq == 0 || burstMode == 0) return@LaunchedEffect
        val mySeq = burstSeq
        val isTurnOn = burstMode == 2
        val durationMs = ((if (isTurnOn) 1400f else 900f) * visuals.animationStrength.coerceIn(0.6f, 1.3f)).toInt()
        try {
            burstProgress.snapTo(0f)
            burstProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = durationMs, easing = LinearEasing)
            )
        } finally {
            if (mySeq == burstSeq) {
                burstMode = 0
            }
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
    // so steady Connected state consumes zero idle GPU/CPU frames.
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
    val hasOrb = orbCenterPx != Offset.Unspecified && orbRadiusPx > 1f

    Canvas(modifier = modifier.fillMaxSize()) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && edgeShader != null) {
            val ox = if (hasOrb) orbCenterPx.x else size.width * 0.5f
            val oy = if (hasOrb) orbCenterPx.y else size.height * 0.5f
            edgeShader.setFloatUniform("uRes", size.width, size.height)
            edgeShader.setFloatUniform("uDensity", density)
            edgeShader.setFloatUniform("uTime", tNow)
            edgeShader.setFloatUniform("uProgress", prog)
            edgeShader.setFloatUniform("uMode", activeMode)
            edgeShader.setFloatUniform("uStrength", visuals.animationStrength)
            edgeShader.setFloatUniform("uAccent", accent.red, accent.green, accent.blue)
            edgeShader.setFloatUniform("uBright", bright.red, bright.green, bright.blue)
            edgeShader.setFloatUniform("uIsGoogle", if (visuals.palette.isGoogleGradient) 1f else 0f)
            edgeShader.setFloatUniform("uOrbCenter", ox, oy)
            edgeShader.setFloatUniform("uOrbRadius", if (hasOrb) orbRadiusPx else 0f)
            edgeShader.setFloatUniform("uHasOrb", if (hasOrb) 1f else 0f)
            drawRect(brush = ShaderBrush(edgeShader), size = size)
        } else {
            // Multi-layer luminous edge-lighting + button-origin shockwave fallback (API 26-32 & software GPUs)
            val corner = CornerRadius(32.dp.toPx(), 32.dp.toPx())
            val origin = if (hasOrb) orbCenterPx else Offset(size.width / 2f, size.height / 2f)
            val baseR = if (hasOrb) orbRadiusPx else 0f
            val maxSpan = (hypot(size.width / 2f, size.height / 2f) * 1.2f - baseR).coerceAtLeast(100f)

            val drawBody: DrawScope.() -> Unit = {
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
                        val r1 = baseR + (1f - (1f - prog).pow(2.6f)) * maxSpan
                        drawCircle(
                            color = bright.copy(alpha = fade * 0.44f),
                            radius = r1,
                            center = origin,
                            style = Stroke(width = 12.dp.toPx() * fade.coerceAtLeast(0.15f))
                        )
                        if (prog > 0.12f) {
                            val p2 = ((prog - 0.12f) / 0.88f).coerceIn(0f, 1f)
                            val r2 = baseR + (1f - (1f - p2).pow(2.2f)) * maxSpan * 0.88f
                            drawCircle(
                                color = accent.copy(alpha = (1f - p2) * 0.28f),
                                radius = r2,
                                center = origin,
                                style = Stroke(width = 8.dp.toPx() * (1f - p2).coerceAtLeast(0.15f))
                            )
                        }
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
                        val ease = prog * prog * (3f - 2f * prog)
                        val rIn = baseR + (1f - ease) * maxSpan * 0.9f
                        drawCircle(
                            color = coolSilver.copy(alpha = sin(prog * PI).toFloat() * 0.30f),
                            radius = rIn,
                            center = origin,
                            style = Stroke(width = 10.dp.toPx())
                        )
                    }
                }
            }

            if (hasOrb) {
                val orbCutout = Path().apply {
                    addOval(Rect(center = origin, radius = baseR))
                }
                clipPath(orbCutout, clipOp = ClipOp.Difference) {
                    drawBody()
                }
            } else {
                drawBody()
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
 * minimalistic 'N' replacing TUBR's 'T'.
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
