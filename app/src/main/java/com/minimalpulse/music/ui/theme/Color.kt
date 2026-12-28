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

enum class PixelPalette(
    val label: String,
    val swatchPrimary: Color,
    val swatchContainer: Color
) {
    SAGE("Sage", Color(0xFF9AD6B5), Color(0xFF195138)),
    LAVENDER("Lavender", Color(0xFFD0BCFF), Color(0xFF4F378B)),
    OCEAN("Ocean", Color(0xFF96CCF8), Color(0xFF004B75)),
    SUNSET("Sunset", Color(0xFFFFB59A), Color(0xFF763419)),
    GRAPHITE("Graphite", Color(0xFFD1E4FF), Color(0xFF324457))
}

fun buildPixelColorScheme(
    palette: PixelPalette,
    isDark: Boolean,
    oledPureBlack: Boolean
): ColorScheme {
    return if (isDark) {
        val base = when (palette) {
            PixelPalette.SAGE -> darkColorScheme(
                primary = Color(0xFF9AD6B5),
                onPrimary = Color(0xFF003822),
                primaryContainer = Color(0xFF195138),
                onPrimaryContainer = Color(0xFFB6F2D0),
                secondaryContainer = Color(0xFF324A3E),
                onSecondaryContainer = Color(0xFFCDE8D7),
                tertiary = Color(0xFFA7CBE0),
                onTertiary = Color(0xFF0A3447),
                tertiaryContainer = Color(0xFF264B5E),
                onTertiaryContainer = Color(0xFFC3E7FD),
                background = Color(0xFF0F1512),
                onBackground = Color(0xFFE0E4E0),
                surface = Color(0xFF171D19),
                onSurface = Color(0xFFE0E4E0),
                surfaceVariant = Color(0xFF252D28),
                onSurfaceVariant = Color(0xFFB6C2B9),
                surfaceContainerLowest = Color(0xFF0A0F0D),
                surfaceContainerLow = Color(0xFF141A16),
                surfaceContainer = Color(0xFF19201C),
                surfaceContainerHigh = Color(0xFF202823),
                surfaceContainerHighest = Color(0xFF2A332D),
                outline = Color(0x289AD6B5),
                outlineVariant = Color(0xFF323C36),
                error = Color(0xFFFFB4AB)
            )
            PixelPalette.LAVENDER -> darkColorScheme(
                primary = Color(0xFFD0BCFF),
                onPrimary = Color(0xFF381E72),
                primaryContainer = Color(0xFF4F378B),
                onPrimaryContainer = Color(0xFFEADDFF),
                secondaryContainer = Color(0xFF4A4458),
                onSecondaryContainer = Color(0xFFE8DEF8),
                tertiary = Color(0xFFEFB8C8),
                onTertiary = Color(0xFF492532),
                tertiaryContainer = Color(0xFF633B48),
                onTertiaryContainer = Color(0xFFFFD8E4),
                background = Color(0xFF131118),
                onBackground = Color(0xFFE6E1EB),
                surface = Color(0xFF1B1922),
                onSurface = Color(0xFFE6E1EB),
                surfaceVariant = Color(0xFF2B2733),
                onSurfaceVariant = Color(0xFFC8C1D4),
                surfaceContainerLowest = Color(0xFF0D0B12),
                surfaceContainerLow = Color(0xFF18151F),
                surfaceContainer = Color(0xFF1E1B26),
                surfaceContainerHigh = Color(0xFF262230),
                surfaceContainerHighest = Color(0xFF312C3C),
                outline = Color(0x2DD0BCFF),
                outlineVariant = Color(0xFF3A3447),
                error = Color(0xFFFFB4AB)
            )
            PixelPalette.OCEAN -> darkColorScheme(
                primary = Color(0xFF96CCF8),
                onPrimary = Color(0xFF003353),
                primaryContainer = Color(0xFF004B75),
                onPrimaryContainer = Color(0xFFCCE5FF),
                secondaryContainer = Color(0xFF35495A),
                onSecondaryContainer = Color(0xFFD1E4F5),
                tertiary = Color(0xFFD2BFE6),
                onTertiary = Color(0xFF382A49),
                tertiaryContainer = Color(0xFF4F4061),
                onTertiaryContainer = Color(0xFFECDCFF),
                background = Color(0xFF0E1419),
                onBackground = Color(0xFFDFE3E8),
                surface = Color(0xFF161C22),
                onSurface = Color(0xFFDFE3E8),
                surfaceVariant = Color(0xFF252D35),
                onSurfaceVariant = Color(0xFFB6C4D1),
                surfaceContainerLowest = Color(0xFF090E13),
                surfaceContainerLow = Color(0xFF13191F),
                surfaceContainer = Color(0xFF192027),
                surfaceContainerHigh = Color(0xFF212931),
                surfaceContainerHighest = Color(0xFF2B343E),
                outline = Color(0x2D96CCF8),
                outlineVariant = Color(0xFF333F4B),
                error = Color(0xFFFFB4AB)
            )
            PixelPalette.SUNSET -> darkColorScheme(
                primary = Color(0xFFFFB59A),
                onPrimary = Color(0xFF571F06),
                primaryContainer = Color(0xFF763419),
                onPrimaryContainer = Color(0xFFFFDBCF),
                secondaryContainer = Color(0xFF583F35),
                onSecondaryContainer = Color(0xFFFFDBCF),
                tertiary = Color(0xFFE0C48C),
                onTertiary = Color(0xFF3E2E04),
                tertiaryContainer = Color(0xFF574419),
                onTertiaryContainer = Color(0xFFFDE0A6),
                background = Color(0xFF181210),
                onBackground = Color(0xFFEEE0DB),
                surface = Color(0xFF211917),
                onSurface = Color(0xFFEEE0DB),
                surfaceVariant = Color(0xFF322723),
                onSurfaceVariant = Color(0xFFD4BFB8),
                surfaceContainerLowest = Color(0xFF120C0B),
                surfaceContainerLow = Color(0xFF1D1614),
                surfaceContainer = Color(0xFF241C1A),
                surfaceContainerHigh = Color(0xFF2D2320),
                surfaceContainerHighest = Color(0xFF382C28),
                outline = Color(0x2DFFB59A),
                outlineVariant = Color(0xFF433530),
                error = Color(0xFFFFB4AB)
            )
            PixelPalette.GRAPHITE -> darkColorScheme(
                primary = Color(0xFFD1E4FF),
                onPrimary = Color(0xFF1A2C40),
                primaryContainer = Color(0xFF324457),
                onPrimaryContainer = Color(0xFFE3F0FF),
                secondaryContainer = Color(0xFF3C4248),
                onSecondaryContainer = Color(0xFFDFE4EA),
                tertiary = Color(0xFFC5D0DE),
                onTertiary = Color(0xFF2B3540),
                tertiaryContainer = Color(0xFF414C58),
                onTertiaryContainer = Color(0xFFE1ECFA),
                background = Color(0xFF111315),
                onBackground = Color(0xFFE3E5E8),
                surface = Color(0xFF181B1E),
                onSurface = Color(0xFFE3E5E8),
                surfaceVariant = Color(0xFF272B30),
                onSurfaceVariant = Color(0xFFB7BEC7),
                surfaceContainerLowest = Color(0xFF0C0E10),
                surfaceContainerLow = Color(0xFF15181B),
                surfaceContainer = Color(0xFF1B1F23),
                surfaceContainerHigh = Color(0xFF23272C),
                surfaceContainerHighest = Color(0xFF2D3238),
                outline = Color(0x26D1E4FF),
                outlineVariant = Color(0xFF353B42),
                error = Color(0xFFFFB4AB)
            )
        }
        if (oledPureBlack) {
            base.copy(
                background = Color.Black,
                surface = Color(0xFF0A0A0A),
                surfaceVariant = Color(0xFF141414),
                surfaceContainerLowest = Color.Black,
                surfaceContainerLow = Color(0xFF080808),
                surfaceContainer = Color(0xFF0F0F0F),
                surfaceContainerHigh = Color(0xFF161616),
                surfaceContainerHighest = Color(0xFF1F1F1F),
                outlineVariant = Color(0xFF262626)
            )
        } else {
            base
        }
    } else {
        // High-contrast crisp dark ink Light Mode schemes
        when (palette) {
            PixelPalette.SAGE -> lightColorScheme(
                primary = Color(0xFF256A4C),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFB6F0D1),
                onPrimaryContainer = Color(0xFF002113),
                secondaryContainer = Color(0xFFCDE8D7),
                onSecondaryContainer = Color(0xFF0E2418),
                tertiary = Color(0xFF3A6476),
                onTertiary = Color.White,
                tertiaryContainer = Color(0xFFBFE9FF),
                onTertiaryContainer = Color(0xFF001F2B),
                background = Color(0xFFF4F8F5),
                onBackground = Color(0xFF141A16),
                surface = Color(0xFFE6EEE8),
                onSurface = Color(0xFF141A16),
                surfaceVariant = Color(0xFFDDE6DF),
                onSurfaceVariant = Color(0xFF3B463E),
                surfaceContainerLowest = Color.White,
                surfaceContainerLow = Color(0xFFECF3EE),
                surfaceContainer = Color(0xFFE5EDE7),
                surfaceContainerHigh = Color(0xFFDEE7E0),
                surfaceContainerHighest = Color(0xFFD5E0D8),
                outline = Color(0x1F141A16),
                outlineVariant = Color(0xFFC4CFC7),
                error = Color(0xFFBA1A1A)
            )
            PixelPalette.LAVENDER -> lightColorScheme(
                primary = Color(0xFF6750A4),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFE5DCFF),
                onPrimaryContainer = Color(0xFF21005D),
                secondaryContainer = Color(0xFFE0D6F2),
                onSecondaryContainer = Color(0xFF1D192B),
                tertiary = Color(0xFF7D5260),
                onTertiary = Color.White,
                tertiaryContainer = Color(0xFFFFD8E4),
                onTertiaryContainer = Color(0xFF31111D),
                background = Color(0xFFF7F4FB),
                onBackground = Color(0xFF1B1721),
                surface = Color(0xFFEAE4F2),
                onSurface = Color(0xFF1B1721),
                surfaceVariant = Color(0xFFE1DAEC),
                onSurfaceVariant = Color(0xFF453F4E),
                surfaceContainerLowest = Color.White,
                surfaceContainerLow = Color(0xFFF1ECF7),
                surfaceContainer = Color(0xFFEAE4F1),
                surfaceContainerHigh = Color(0xFFE3DCEB),
                surfaceContainerHighest = Color(0xFFDBD3E5),
                outline = Color(0x1F1B1721),
                outlineVariant = Color(0xFFCCC4D7),
                error = Color(0xFFBA1A1A)
            )
            PixelPalette.OCEAN -> lightColorScheme(
                primary = Color(0xFF006495),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFC9E6FF),
                onPrimaryContainer = Color(0xFF001E30),
                secondaryContainer = Color(0xFFCFE4F5),
                onSecondaryContainer = Color(0xFF0B1E2E),
                tertiary = Color(0xFF64597B),
                onTertiary = Color.White,
                tertiaryContainer = Color(0xFFEADCFF),
                onTertiaryContainer = Color(0xFF201635),
                background = Color(0xFFF2F7FC),
                onBackground = Color(0xFF131A21),
                surface = Color(0xFFE1ECF6),
                onSurface = Color(0xFF131A21),
                surfaceVariant = Color(0xFFD7E4F0),
                onSurfaceVariant = Color(0xFF394654),
                surfaceContainerLowest = Color.White,
                surfaceContainerLow = Color(0xFFEAF1F8),
                surfaceContainer = Color(0xFFE2EBF4),
                surfaceContainerHigh = Color(0xFFD9E4EF),
                surfaceContainerHighest = Color(0xFFD0DCE9),
                outline = Color(0x1F131A21),
                outlineVariant = Color(0xFFC0CCD8),
                error = Color(0xFFBA1A1A)
            )
            PixelPalette.SUNSET -> lightColorScheme(
                primary = Color(0xFF9C4422),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFFFDBCF),
                onPrimaryContainer = Color(0xFF360F00),
                secondaryContainer = Color(0xFFF5D6CA),
                onSecondaryContainer = Color(0xFF2B150C),
                tertiary = Color(0xFF6E5C2E),
                onTertiary = Color.White,
                tertiaryContainer = Color(0xFFF9E0A6),
                onTertiaryContainer = Color(0xFF251A00),
                background = Color(0xFFFCF5F2),
                onBackground = Color(0xFF211713),
                surface = Color(0xFFF0E3DD),
                onSurface = Color(0xFF211713),
                surfaceVariant = Color(0xFFE8D8D1),
                onSurfaceVariant = Color(0xFF4F3F38),
                surfaceContainerLowest = Color.White,
                surfaceContainerLow = Color(0xFFF6ECE7),
                surfaceContainer = Color(0xFFEFE4DE),
                surfaceContainerHigh = Color(0xFFE8DAD3),
                surfaceContainerHighest = Color(0xFFDFD0C8),
                outline = Color(0x1F211713),
                outlineVariant = Color(0xFFD1C1B9),
                error = Color(0xFFBA1A1A)
            )
            PixelPalette.GRAPHITE -> lightColorScheme(
                primary = Color(0xFF3B526B),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFD1E4FF),
                onPrimaryContainer = Color(0xFF0C1F33),
                secondaryContainer = Color(0xFFD5E0EC),
                onSecondaryContainer = Color(0xFF15212E),
                tertiary = Color(0xFF4D5E70),
                onTertiary = Color.White,
                tertiaryContainer = Color(0xFFD5E4F4),
                onTertiaryContainer = Color(0xFF0E1D2B),
                background = Color(0xFFF5F7FA),
                onBackground = Color(0xFF161A1E),
                surface = Color(0xFFE6EAEF),
                onSurface = Color(0xFF161A1E),
                surfaceVariant = Color(0xFFDCE2E8),
                onSurfaceVariant = Color(0xFF3E4752),
                surfaceContainerLowest = Color.White,
                surfaceContainerLow = Color(0xFFEDF0F4),
                surfaceContainer = Color(0xFFE5E9EE),
                surfaceContainerHigh = Color(0xFFDDE2E8),
                surfaceContainerHighest = Color(0xFFD4DAE1),
                outline = Color(0x1F161A1E),
                outlineVariant = Color(0xFFC2C9D2),
                error = Color(0xFFBA1A1A)
            )
        }
    }
}

// Legacy static aliases kept only for safe fallback
val PulseError = Color(0xFFFF6B6B)

/**
 * Generates a rich, readable Material 3 Expressive ColorScheme directly from an album-art
 * ARGB seed color (preserves exact hue — red stays crimson-red, teal stays teal, gold stays gold).
 */
fun buildDynamicSeedColorScheme(
    seedArgb: Int,
    isDark: Boolean,
    oledPureBlack: Boolean
): ColorScheme {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(seedArgb, hsv)
    val hue = hsv[0]
    val baseSat = hsv[1].coerceIn(0.28f, 0.88f)
    val tertHue = (hue + 28f) % 360f

    fun tone(h: Float, s: Float, v: Float): Color {
        return Color(android.graphics.Color.HSVToColor(floatArrayOf(h, s.coerceIn(0f, 1f), v.coerceIn(0f, 1f))))
    }

    return if (isDark) {
        val bg = if (oledPureBlack) Color(0xFF000000) else tone(hue, baseSat * 0.30f, 0.055f)
        val scLowest = if (oledPureBlack) Color(0xFF050404) else tone(hue, baseSat * 0.32f, 0.045f)
        val scLow = tone(hue, baseSat * 0.32f, 0.085f)
        val sc = tone(hue, baseSat * 0.30f, 0.115f)
        val scHigh = tone(hue, baseSat * 0.30f, 0.15f)
        val scHighest = tone(hue, baseSat * 0.28f, 0.19f)

        darkColorScheme(
            primary = tone(hue, (baseSat * 0.62f).coerceIn(0.36f, 0.62f), 0.96f),
            onPrimary = tone(hue, (baseSat * 0.85f).coerceAtMost(0.88f), 0.22f),
            primaryContainer = tone(hue, (baseSat * 0.72f).coerceIn(0.38f, 0.74f), 0.44f),
            onPrimaryContainer = tone(hue, baseSat * 0.22f, 0.98f),
            secondaryContainer = tone(hue, baseSat * 0.34f, 0.25f),
            onSecondaryContainer = tone(hue, baseSat * 0.16f, 0.95f),
            tertiary = tone(tertHue, (baseSat * 0.48f).coerceIn(0.30f, 0.56f), 0.92f),
            onTertiary = tone(tertHue, 0.75f, 0.20f),
            tertiaryContainer = tone(tertHue, baseSat * 0.58f, 0.34f),
            onTertiaryContainer = tone(tertHue, 0.18f, 0.96f),
            background = bg,
            onBackground = Color(0xFFF6F1F0),
            surface = sc,
            onSurface = Color(0xFFF6F1F0),
            surfaceVariant = scHigh,
            onSurfaceVariant = tone(hue, baseSat * 0.14f, 0.78f),
            surfaceContainerLowest = scLowest,
            surfaceContainerLow = scLow,
            surfaceContainer = sc,
            surfaceContainerHigh = scHigh,
            surfaceContainerHighest = scHighest,
            outline = Color.White.copy(alpha = 0.16f),
            outlineVariant = tone(hue, baseSat * 0.24f, 0.26f),
            error = Color(0xFFFFB4AB)
        )
    } else {
        lightColorScheme(
            primary = tone(hue, (baseSat * 0.84f).coerceIn(0.50f, 0.84f), 0.48f),
            onPrimary = Color.White,
            primaryContainer = tone(hue, (baseSat * 0.26f).coerceIn(0.18f, 0.30f), 0.93f),
            onPrimaryContainer = tone(hue, (baseSat * 0.85f).coerceAtMost(0.85f), 0.18f),
            secondaryContainer = tone(hue, baseSat * 0.18f, 0.91f),
            onSecondaryContainer = tone(hue, baseSat * 0.55f, 0.20f),
            tertiary = tone(tertHue, (baseSat * 0.68f).coerceIn(0.42f, 0.72f), 0.44f),
            onTertiary = Color.White,
            tertiaryContainer = tone(tertHue, 0.22f, 0.92f),
            onTertiaryContainer = tone(tertHue, 0.72f, 0.18f),
            background = tone(hue, baseSat * 0.08f, 0.985f),
            onBackground = Color(0xFF1C1717),
            surface = tone(hue, baseSat * 0.10f, 0.955f),
            onSurface = Color(0xFF1C1717),
            surfaceVariant = tone(hue, baseSat * 0.14f, 0.90f),
            onSurfaceVariant = tone(hue, baseSat * 0.22f, 0.34f),
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = tone(hue, baseSat * 0.09f, 0.96f),
            surfaceContainer = tone(hue, baseSat * 0.12f, 0.935f),
            surfaceContainerHigh = tone(hue, baseSat * 0.14f, 0.905f),
            surfaceContainerHighest = tone(hue, baseSat * 0.16f, 0.875f),
            outline = Color(0x1F1C1717),
            outlineVariant = tone(hue, baseSat * 0.18f, 0.80f),
            error = Color(0xFFBA1A1A)
        )
    }
}
