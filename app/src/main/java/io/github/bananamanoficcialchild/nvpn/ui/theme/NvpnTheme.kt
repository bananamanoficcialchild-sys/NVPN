package io.github.bananamanoficcialchild.nvpn.ui.theme

import android.os.Build
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import io.github.bananamanoficcialchild.nvpn.core.NvpnPrefs
import kotlin.math.roundToInt

/**
 * Exact 9 NewTUBE palettes from `NewTUBE/windows/src/renderer/core/themes.js`
 * + exact Android dark/light surface tokens from `tokens.css`.
 */
data class AccentPalette(
    val preset: NvpnPrefs.AccentPreset,
    val primary: Color,
    val bright: Color,
    val deep: Color,
    val isGold: Boolean = false,
    val isGoogleGradient: Boolean = false
)

object NvpnPalettes {
    val GOOGLE_COLORS: List<Color> = listOf(
        Color(0xFF4285F4),
        Color(0xFFEA4335),
        Color(0xFFFBBC05),
        Color(0xFF34A853)
    )

    val ALL: List<AccentPalette> = listOf(
        AccentPalette(
            NvpnPrefs.AccentPreset.CRIMSON,
            primary = Color(0xFFE00024),
            bright = Color(0xFFFF3352),
            deep = Color(0xFF9C0018)
        ),
        AccentPalette(
            NvpnPrefs.AccentPreset.GOLD,
            primary = Color(0xFFC5962B),
            bright = Color(0xFFF0C869),
            deep = Color(0xFF8A6412),
            isGold = true
        ),
        AccentPalette(
            NvpnPrefs.AccentPreset.PURPLE,
            primary = Color(0xFF8B5CF6),
            bright = Color(0xFFB390FF),
            deep = Color(0xFF5B21B6)
        ),
        AccentPalette(
            NvpnPrefs.AccentPreset.OCEAN,
            primary = Color(0xFF0EA5E9),
            bright = Color(0xFF5CC8FF),
            deep = Color(0xFF0369A1)
        ),
        AccentPalette(
            NvpnPrefs.AccentPreset.EMERALD,
            primary = Color(0xFF10B981),
            bright = Color(0xFF4EE6B2),
            deep = Color(0xFF047857)
        ),
        AccentPalette(
            NvpnPrefs.AccentPreset.ROSE,
            primary = Color(0xFFF43F5E),
            bright = Color(0xFFFF7A92),
            deep = Color(0xFFBE123C)
        ),
        AccentPalette(
            NvpnPrefs.AccentPreset.SUNSET,
            primary = Color(0xFFF97316),
            bright = Color(0xFFFFA559),
            deep = Color(0xFFC2410C)
        ),
        AccentPalette(
            NvpnPrefs.AccentPreset.WALLPAPER,
            primary = Color(0xFF0078D4),
            bright = Color(0xFF47A9FF),
            deep = Color(0xFF005A9E)
        ),
        AccentPalette(
            NvpnPrefs.AccentPreset.GOOGLE,
            primary = Color(0xFF4285F4),
            bright = Color(0xFFEA4335),
            deep = Color(0xFF34A853),
            isGoogleGradient = true
        )
    )

    fun forPreset(preset: NvpnPrefs.AccentPreset): AccentPalette =
        ALL.firstOrNull { it.preset == preset } ?: ALL.first { it.preset == NvpnPrefs.AccentPreset.OCEAN }
}

data class NvpnVisualConfig(
    val palette: AccentPalette = NvpnPalettes.forPreset(NvpnPrefs.AccentPreset.OCEAN),
    val isDark: Boolean = true,
    val glassiness: Float = 0.78f,
    val calmFrostedLook: Boolean = false,
    val animationStyle: NvpnPrefs.AnimationStyle = NvpnPrefs.AnimationStyle.LIQUID,
    val animationStrength: Float = 1.0f,
    val ripplesEnabled: Boolean = true,
    val performanceTier: NvpnPrefs.PerformanceTier = NvpnPrefs.PerformanceTier.AUTO,
    val uiScale: Float = 1.0f
) {
    /** Effective optical refraction in [0..1] (0 when Calm Frosted Look or Lite tier is active). */
    val effectiveGlassiness: Float
        get() = when {
            calmFrostedLook -> 0.15f
            performanceTier == NvpnPrefs.PerformanceTier.LITE -> (glassiness * 0.45f).coerceIn(0f, 1f)
            else -> glassiness.coerceIn(0f, 1f)
        }

    /** Computes exact NewTUBE duration scaled by animationStyle & animationStrength. */
    fun durationMs(scaleFactor: Float = 1.0f): Int {
        if (animationStrength <= 0.01f) return 1
        val mult = animationStrength.coerceIn(0.35f, 1.5f)
        return (animationStyle.baseDurationMs * scaleFactor * mult).roundToInt().coerceAtLeast(16)
    }

    /** Exact NewTUBE easing curves from motion.js. */
    fun easing(): Easing = when (animationStyle) {
        NvpnPrefs.AnimationStyle.LIQUID -> CubicBezierEasing(0.16f, 1.0f, 0.30f, 1.0f)
        NvpnPrefs.AnimationStyle.SILKY -> CubicBezierEasing(0.22f, 0.85f, 0.24f, 1.0f)
        NvpnPrefs.AnimationStyle.SNAPPY -> CubicBezierEasing(0.20f, 0.0f, 0.0f, 1.0f)
        NvpnPrefs.AnimationStyle.PLAYFUL -> CubicBezierEasing(0.18f, 1.24f, 0.32f, 1.0f)
        NvpnPrefs.AnimationStyle.MINIMAL -> CubicBezierEasing(0.25f, 0.0f, 0.25f, 1.0f)
    }

    fun bounceEasing(): Easing = when (animationStyle) {
        NvpnPrefs.AnimationStyle.LIQUID -> CubicBezierEasing(0.18f, 1.18f, 0.28f, 1.0f)
        NvpnPrefs.AnimationStyle.SILKY -> CubicBezierEasing(0.22f, 0.92f, 0.28f, 1.0f)
        NvpnPrefs.AnimationStyle.SNAPPY -> CubicBezierEasing(0.20f, 1.04f, 0.30f, 1.0f)
        NvpnPrefs.AnimationStyle.PLAYFUL -> CubicBezierEasing(0.16f, 1.38f, 0.28f, 1.0f)
        NvpnPrefs.AnimationStyle.MINIMAL -> CubicBezierEasing(0.25f, 0.0f, 0.25f, 1.0f)
    }

    fun accentGradientBrush(fallbackPrimary: Color = palette.primary): Brush = when {
        palette.isGoogleGradient -> Brush.linearGradient(NvpnPalettes.GOOGLE_COLORS)
        palette.isGold -> Brush.linearGradient(listOf(Color(0xFFF0C869), Color(0xFFC5962B), Color(0xFF9C741A)))
        palette.preset == NvpnPrefs.AccentPreset.WALLPAPER -> Brush.linearGradient(listOf(fallbackPrimary, fallbackPrimary))
        else -> Brush.linearGradient(listOf(palette.bright, palette.primary))
    }
}

val LocalNvpnVisuals = staticCompositionLocalOf { NvpnVisualConfig() }

@Composable
fun NvpnTheme(
    accentPreset: NvpnPrefs.AccentPreset,
    darkModePref: NvpnPrefs.DarkModePref,
    glassiness: Float = 0.78f,
    calmFrostedLook: Boolean = false,
    animationStyle: NvpnPrefs.AnimationStyle = NvpnPrefs.AnimationStyle.LIQUID,
    animationStrength: Float = 1.0f,
    ripplesEnabled: Boolean = true,
    performanceTier: NvpnPrefs.PerformanceTier = NvpnPrefs.PerformanceTier.AUTO,
    uiScale: Float = 1.0f,
    content: @Composable () -> Unit
) {
    val isDark = when (darkModePref) {
        NvpnPrefs.DarkModePref.DARK -> true
        NvpnPrefs.DarkModePref.LIGHT -> false
        NvpnPrefs.DarkModePref.SYSTEM -> isSystemInDarkTheme()
    }

    val context = LocalContext.current
    val palette = NvpnPalettes.forPreset(accentPreset)

    val colorScheme: ColorScheme = if (
        accentPreset == NvpnPrefs.AccentPreset.WALLPAPER &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    ) {
        if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else if (isDark) {
        // Exact NewTUBE Dark tokens (#141417 bg, #1B1B20 card, #26262C surface-2)
        darkColorScheme(
            primary = palette.bright,
            onPrimary = if (palette.isGold) Color(0xFF1C1506) else Color.White,
            primaryContainer = palette.primary.copy(alpha = 0.24f),
            onPrimaryContainer = palette.bright,
            secondary = palette.primary,
            background = Color(0xFF141417),
            onBackground = Color(0xFFF4F4F6),
            surface = Color(0xFF1B1B20),
            onSurface = Color(0xFFF4F4F6),
            surfaceVariant = Color(0xFF26262C),
            onSurfaceVariant = Color(0xFFA6A6AE),
            outline = Color(0xFF34343E),
            error = Color(0xFFFF5C72)
        )
    } else {
        // Exact NewTUBE Light tokens (#EFEFF3 bg, #FFFFFF card, #E4E4EA surface-2)
        lightColorScheme(
            primary = palette.primary,
            onPrimary = Color.White,
            primaryContainer = palette.primary.copy(alpha = 0.14f),
            onPrimaryContainer = palette.deep,
            secondary = palette.deep,
            background = Color(0xFFEFEFF3),
            onBackground = Color(0xFF141417),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF141417),
            surfaceVariant = Color(0xFFE4E4EA),
            onSurfaceVariant = Color(0xFF5C5C66),
            outline = Color(0xFFC8C8D4),
            error = Color(0xFFD91E3A)
        )
    }

    val visuals = NvpnVisualConfig(
        palette = palette,
        isDark = isDark,
        glassiness = glassiness,
        calmFrostedLook = calmFrostedLook,
        animationStyle = animationStyle,
        animationStrength = animationStrength,
        ripplesEnabled = ripplesEnabled,
        performanceTier = performanceTier,
        uiScale = uiScale
    )

    val baseDensity = LocalDensity.current
    val scaledDensity = Density(
        density = baseDensity.density * uiScale.coerceIn(0.85f, 1.15f),
        fontScale = baseDensity.fontScale
    )

    CompositionLocalProvider(
        LocalNvpnVisuals provides visuals,
        LocalDensity provides scaledDensity
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
