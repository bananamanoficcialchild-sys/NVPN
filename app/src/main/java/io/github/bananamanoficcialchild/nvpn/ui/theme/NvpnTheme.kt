package io.github.bananamanoficcialchild.nvpn.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import io.github.bananamanoficcialchild.nvpn.core.NvpnPrefs

data class AccentPalette(
    val preset: NvpnPrefs.AccentPreset,
    val primaryDark: Color,
    val primaryBright: Color,
    val primaryLight: Color,
    val secondaryDark: Color,
    val secondaryLight: Color
)

object NvpnPalettes {
    val ALL: List<AccentPalette> = listOf(
        AccentPalette(
            NvpnPrefs.AccentPreset.OCEAN,
            primaryDark = Color(0xFF38BDF8),
            primaryBright = Color(0xFF0EA5E9),
            primaryLight = Color(0xFF0284C7),
            secondaryDark = Color(0xFF7DD3FC),
            secondaryLight = Color(0xFF0369A1)
        ),
        AccentPalette(
            NvpnPrefs.AccentPreset.CRIMSON,
            primaryDark = Color(0xFFFF3B57),
            primaryBright = Color(0xFFE00024),
            primaryLight = Color(0xFFD50022),
            secondaryDark = Color(0xFFFF8A9B),
            secondaryLight = Color(0xFF9F1239)
        ),
        AccentPalette(
            NvpnPrefs.AccentPreset.EMERALD,
            primaryDark = Color(0xFF34D399),
            primaryBright = Color(0xFF10B981),
            primaryLight = Color(0xFF059669),
            secondaryDark = Color(0xFF6EE7B7),
            secondaryLight = Color(0xFF047857)
        ),
        AccentPalette(
            NvpnPrefs.AccentPreset.SUNSET,
            primaryDark = Color(0xFFFB923C),
            primaryBright = Color(0xFFF97316),
            primaryLight = Color(0xFFEA580C),
            secondaryDark = Color(0xFFFDBA74),
            secondaryLight = Color(0xFFC2410C)
        ),
        AccentPalette(
            NvpnPrefs.AccentPreset.PURPLE,
            primaryDark = Color(0xFFA78BFA),
            primaryBright = Color(0xFF8B5CF6),
            primaryLight = Color(0xFF7C3AED),
            secondaryDark = Color(0xFFC4B5FD),
            secondaryLight = Color(0xFF6D28D9)
        ),
        AccentPalette(
            NvpnPrefs.AccentPreset.ROSE,
            primaryDark = Color(0xFFFB7185),
            primaryBright = Color(0xFFF43F5E),
            primaryLight = Color(0xFFE11D48),
            secondaryDark = Color(0xFFFDA4AF),
            secondaryLight = Color(0xFFBE123C)
        ),
        AccentPalette(
            NvpnPrefs.AccentPreset.GOLD,
            primaryDark = Color(0xFFFBBF24),
            primaryBright = Color(0xFFF59E0B),
            primaryLight = Color(0xFFD97706),
            secondaryDark = Color(0xFFFDE68A),
            secondaryLight = Color(0xFFB45309)
        ),
        AccentPalette(
            NvpnPrefs.AccentPreset.WALLPAPER,
            primaryDark = Color(0xFF38BDF8),
            primaryBright = Color(0xFF0EA5E9),
            primaryLight = Color(0xFF0284C7),
            secondaryDark = Color(0xFF7DD3FC),
            secondaryLight = Color(0xFF0369A1)
        )
    )

    fun forPreset(preset: NvpnPrefs.AccentPreset): AccentPalette =
        ALL.firstOrNull { it.preset == preset } ?: ALL.first()
}

@Composable
fun NvpnTheme(
    accentPreset: NvpnPrefs.AccentPreset,
    darkModePref: NvpnPrefs.DarkModePref,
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
        darkColorScheme(
            primary = palette.primaryDark,
            onPrimary = Color(0xFF06131C),
            primaryContainer = palette.primaryBright.copy(alpha = 0.22f),
            onPrimaryContainer = palette.primaryDark,
            secondary = palette.secondaryDark,
            background = Color(0xFF0A0D12),
            onBackground = Color(0xFFF1F5F9),
            surface = Color(0xFF11161F),
            onSurface = Color(0xFFF1F5F9),
            surfaceVariant = Color(0xFF1A2230),
            onSurfaceVariant = Color(0xFF94A3B8),
            outline = Color(0xFF2B3548),
            error = Color(0xFFFF6B6B)
        )
    } else {
        lightColorScheme(
            primary = palette.primaryLight,
            onPrimary = Color.White,
            primaryContainer = palette.primaryLight.copy(alpha = 0.14f),
            onPrimaryContainer = palette.primaryLight,
            secondary = palette.secondaryLight,
            background = Color(0xFFF6F8FC),
            onBackground = Color(0xFF0F172A),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF0F172A),
            surfaceVariant = Color(0xFFEEF2F8),
            onSurfaceVariant = Color(0xFF475569),
            outline = Color(0xFFCBD5E1),
            error = Color(0xFFDC2626)
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
