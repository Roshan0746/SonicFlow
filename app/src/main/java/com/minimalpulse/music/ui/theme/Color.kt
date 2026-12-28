package com.minimalpulse.music.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

/**
 * Legacy enum preserved for backwards compatibility with older prefs / signatures.
 * ECHOO UI uses dynamic AmbientPalette + static neutral Graphite/Light instead of manual swatches.
 */
enum class PixelPalette(
    val label: String,
    val swatchPrimary: Color,
    val swatchContainer: Color
) {
    SAGE("Sage", Color(0xFF9AD6B5), Color(0xFF195138)),
    LAVENDER("Lavender", Color(0xFFD0BCFF), Color(0xFF4F378B)),
    OCEAN("Ocean", Color(0xFF96CCF8), Color(0xFF004B75)),
    SUNSET("Sunset", Color(0xFFFFB59A), Color(0xFF763419)),
    GRAPHITE("Graphite", Color(0xFFD8DEE9), Color(0xFF232730))
}

data class AmbientPalette(
    val accent: Color,
    val onAccent: Color,
    val glowTop: Color,
    val glowMid: Color,
    val glowBottom: Color,
    val glassSurface: Color,
    val glassBorder: Color,
    val dockBg: Color
)

fun hsvColor(hue: Float, sat: Float, value: Float, alpha: Float = 1f): Color {
    val wrapped = ((hue % 360f) + 360f) % 360f
    val argb = android.graphics.Color.HSVToColor(
        (alpha.coerceIn(0f, 1f) * 255f).toInt(),
        floatArrayOf(wrapped, sat.coerceIn(0f, 1f), value.coerceIn(0f, 1f))
    )
    return Color(argb)
}

fun buildAmbientPalette(
    dominantHue: Float?,
    adaptiveEnabled: Boolean,
    isDark: Boolean,
    oledPureBlack: Boolean
): AmbientPalette {
    val glassSurface = when {
        !isDark -> Color(0xC7FFFFFF)
        oledPureBlack -> Color(0x0FFFFFFF)
        else -> Color(0x14FFFFFF)
    }
    val glassBorder = when {
        !isDark -> Color(0x140F1419)
        oledPureBlack -> Color(0x1AFFFFFF)
        else -> Color(0x1FFFFFFF)
    }
    val dockBg = when {
        !isDark -> Color(0xE0FFFFFF)
        oledPureBlack -> Color(0xE00A0A0C)
        else -> Color(0xD4121216)
    }

    if (!adaptiveEnabled || dominantHue == null) {
        return if (isDark) {
            AmbientPalette(
                accent = Color(0xFFD8DEE9),
                onAccent = Color(0xFF0E1014),
                glowTop = if (oledPureBlack) Color(0x401A1D24) else Color(0x731C2029),
                glowMid = if (oledPureBlack) Color.Transparent else Color(0x4013161C),
                glowBottom = Color.Transparent,
                glassSurface = glassSurface,
                glassBorder = glassBorder,
                dockBg = dockBg
            )
        } else {
            AmbientPalette(
                accent = Color(0xFF1F2937),
                onAccent = Color.White,
                glowTop = Color(0x73E9ECF2),
                glowMid = Color(0x40F1F3F6),
                glowBottom = Color.Transparent,
                glassSurface = glassSurface,
                glassBorder = glassBorder,
                dockBg = dockBg
            )
        }
    }

    return if (isDark) {
        val accent = hsvColor(dominantHue, 0.58f, if (oledPureBlack) 0.95f else 0.92f)
        val lum = 0.299f * accent.red + 0.587f * accent.green + 0.114f * accent.blue
        val onAccent = if (lum > 0.56f) Color(0xFF0A0A0D) else Color.White
        AmbientPalette(
            accent = accent,
            onAccent = onAccent,
            glowTop = hsvColor(dominantHue, 0.55f, if (oledPureBlack) 0.16f else 0.26f, if (oledPureBlack) 0.55f else 0.72f),
            glowMid = if (oledPureBlack) Color.Transparent else hsvColor(dominantHue, 0.45f, 0.16f, 0.42f),
            glowBottom = if (oledPureBlack) Color.Transparent else hsvColor(dominantHue, 0.35f, 0.10f, 0.28f),
            glassSurface = glassSurface,
            glassBorder = glassBorder,
            dockBg = dockBg
        )
    } else {
        AmbientPalette(
            accent = hsvColor(dominantHue, 0.68f, 0.50f),
            onAccent = Color.White,
            glowTop = hsvColor(dominantHue, 0.18f, 0.96f, 0.58f),
            glowMid = hsvColor(dominantHue, 0.12f, 0.97f, 0.32f),
            glowBottom = Color.Transparent,
            glassSurface = glassSurface,
            glassBorder = glassBorder,
            dockBg = dockBg
        )
    }
}

fun buildEchooColorScheme(
    ambient: AmbientPalette,
    isDark: Boolean,
    oledPureBlack: Boolean
): ColorScheme {
    return if (isDark) {
        if (oledPureBlack) {
            darkColorScheme(
                primary = ambient.accent,
                onPrimary = ambient.onAccent,
                primaryContainer = ambient.accent.copy(alpha = 0.20f),
                onPrimaryContainer = Color.White,
                secondary = Color(0xFFC7CBD4),
                onSecondary = Color(0xFF0E1014),
                secondaryContainer = Color(0x18FFFFFF),
                onSecondaryContainer = Color(0xFFF5F6F8),
                tertiary = ambient.accent,
                onTertiary = ambient.onAccent,
                tertiaryContainer = Color(0xFF141418),
                onTertiaryContainer = Color(0xFFF5F6F8),
                background = Color(0xFF000000),
                onBackground = Color(0xFFF7F8FA),
                surface = Color(0xFF08080A),
                onSurface = Color(0xFFF7F8FA),
                surfaceVariant = Color(0xFF141418),
                onSurfaceVariant = Color(0xFF9CA1AE),
                surfaceContainerLowest = Color(0xFF000000),
                surfaceContainerLow = Color(0xFF060608),
                surfaceContainer = Color(0xFF0C0C0F),
                surfaceContainerHigh = Color(0xFF141418),
                surfaceContainerHighest = Color(0xFF1C1C22),
                outline = Color(0x1FFFFFFF),
                outlineVariant = Color(0x12FFFFFF),
                error = Color(0xFFFF8A80)
            )
        } else {
            darkColorScheme(
                primary = ambient.accent,
                onPrimary = ambient.onAccent,
                primaryContainer = ambient.accent.copy(alpha = 0.22f),
                onPrimaryContainer = Color(0xFFF4F5F7),
                secondary = Color(0xFFC7CBD4),
                onSecondary = Color(0xFF0E1014),
                secondaryContainer = Color(0x1AFFFFFF),
                onSecondaryContainer = Color(0xFFF2F3F5),
                tertiary = ambient.accent,
                onTertiary = ambient.onAccent,
                tertiaryContainer = Color(0xFF1E1E26),
                onTertiaryContainer = Color(0xFFF4F5F7),
                background = Color(0xFF0B0B0F),
                onBackground = Color(0xFFF5F6F8),
                surface = Color(0xFF121217),
                onSurface = Color(0xFFF5F6F8),
                surfaceVariant = Color(0xFF1D1D24),
                onSurfaceVariant = Color(0xFFA1A6B3),
                surfaceContainerLowest = Color(0xFF08080B),
                surfaceContainerLow = Color(0xFF101014),
                surfaceContainer = Color(0xFF15151B),
                surfaceContainerHigh = Color(0xFF1D1D25),
                surfaceContainerHighest = Color(0xFF262630),
                outline = Color(0x21FFFFFF),
                outlineVariant = Color(0x14FFFFFF),
                error = Color(0xFFFF8A80)
            )
        }
    } else {
        lightColorScheme(
            primary = ambient.accent,
            onPrimary = ambient.onAccent,
            primaryContainer = ambient.accent.copy(alpha = 0.14f),
            onPrimaryContainer = Color(0xFF111318),
            secondary = Color(0xFF4B5563),
            onSecondary = Color.White,
            secondaryContainer = Color(0x12111318),
            onSecondaryContainer = Color(0xFF14171D),
            tertiary = ambient.accent,
            onTertiary = Color.White,
            tertiaryContainer = Color(0xFFECEFF3),
            onTertiaryContainer = Color(0xFF111318),
            background = Color(0xFFF6F7F9),
            onBackground = Color(0xFF111318),
            surface = Color(0xFFFFFFFF),
            onSurface = Color(0xFF111318),
            surfaceVariant = Color(0xFFECEEF2),
            onSurfaceVariant = Color(0xFF555B66),
            surfaceContainerLowest = Color(0xFFFFFFFF),
            surfaceContainerLow = Color(0xFFF2F4F7),
            surfaceContainer = Color(0xFFFFFFFF),
            surfaceContainerHigh = Color(0xFFECEFF3),
            surfaceContainerHighest = Color(0xFFE3E6EC),
            outline = Color(0x1A111318),
            outlineVariant = Color(0x10111318),
            error = Color(0xFFDC2626)
        )
    }
}

fun buildPixelColorScheme(
    palette: PixelPalette,
    isDark: Boolean,
    oledPureBlack: Boolean
): ColorScheme {
    val hue = when (palette) {
        PixelPalette.SAGE -> 148f
        PixelPalette.LAVENDER -> 266f
        PixelPalette.OCEAN -> 206f
        PixelPalette.SUNSET -> 18f
        PixelPalette.GRAPHITE -> null
    }
    return buildEchooColorScheme(
        ambient = buildAmbientPalette(
            dominantHue = hue,
            adaptiveEnabled = hue != null,
            isDark = isDark,
            oledPureBlack = oledPureBlack
        ),
        isDark = isDark,
        oledPureBlack = oledPureBlack
    )
}
