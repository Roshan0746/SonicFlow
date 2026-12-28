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
                background = Color(0xFF0F1512),
                onBackground = Color(0xFFE0E4E0),
                surface = Color(0xFF171D19),
                onSurface = Color(0xFFE0E4E0),
                surfaceVariant = Color(0xFF252D28),
                onSurfaceVariant = Color(0xFFB6C2B9),
                outline = Color(0x289AD6B5),
                error = Color(0xFFFFB4AB)
            )
            PixelPalette.LAVENDER -> darkColorScheme(
                primary = Color(0xFFD0BCFF),
                onPrimary = Color(0xFF381E72),
                primaryContainer = Color(0xFF4F378B),
                onPrimaryContainer = Color(0xFFEADDFF),
                secondaryContainer = Color(0xFF4A4458),
                onSecondaryContainer = Color(0xFFE8DEF8),
                background = Color(0xFF131118),
                onBackground = Color(0xFFE6E1EB),
                surface = Color(0xFF1B1922),
                onSurface = Color(0xFFE6E1EB),
                surfaceVariant = Color(0xFF2B2733),
                onSurfaceVariant = Color(0xFFC8C1D4),
                outline = Color(0x2DD0BCFF),
                error = Color(0xFFFFB4AB)
            )
            PixelPalette.OCEAN -> darkColorScheme(
                primary = Color(0xFF96CCF8),
                onPrimary = Color(0xFF003353),
                primaryContainer = Color(0xFF004B75),
                onPrimaryContainer = Color(0xFFCCE5FF),
                secondaryContainer = Color(0xFF35495A),
                onSecondaryContainer = Color(0xFFD1E4F5),
                background = Color(0xFF0E1419),
                onBackground = Color(0xFFDFE3E8),
                surface = Color(0xFF161C22),
                onSurface = Color(0xFFDFE3E8),
                surfaceVariant = Color(0xFF252D35),
                onSurfaceVariant = Color(0xFFB6C4D1),
                outline = Color(0x2D96CCF8),
                error = Color(0xFFFFB4AB)
            )
            PixelPalette.SUNSET -> darkColorScheme(
                primary = Color(0xFFFFB59A),
                onPrimary = Color(0xFF571F06),
                primaryContainer = Color(0xFF763419),
                onPrimaryContainer = Color(0xFFFFDBCF),
                secondaryContainer = Color(0xFF583F35),
                onSecondaryContainer = Color(0xFFFFDBCF),
                background = Color(0xFF181210),
                onBackground = Color(0xFFEEE0DB),
                surface = Color(0xFF211917),
                onSurface = Color(0xFFEEE0DB),
                surfaceVariant = Color(0xFF322723),
                onSurfaceVariant = Color(0xFFD4BFB8),
                outline = Color(0x2DFFB59A),
                error = Color(0xFFFFB4AB)
            )
            PixelPalette.GRAPHITE -> darkColorScheme(
                primary = Color(0xFFD1E4FF),
                onPrimary = Color(0xFF1A2C40),
                primaryContainer = Color(0xFF324457),
                onPrimaryContainer = Color(0xFFE3F0FF),
                secondaryContainer = Color(0xFF3C4248),
                onSecondaryContainer = Color(0xFFDFE4EA),
                background = Color(0xFF111315),
                onBackground = Color(0xFFE3E5E8),
                surface = Color(0xFF181B1E),
                onSurface = Color(0xFFE3E5E8),
                surfaceVariant = Color(0xFF272B30),
                onSurfaceVariant = Color(0xFFB7BEC7),
                outline = Color(0x26D1E4FF),
                error = Color(0xFFFFB4AB)
            )
        }
        if (oledPureBlack) {
            base.copy(
                background = Color.Black,
                surface = Color(0xFF0A0A0A),
                surfaceVariant = Color(0xFF141414)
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
                background = Color(0xFFF4F8F5),
                onBackground = Color(0xFF141A16),
                surface = Color(0xFFE6EEE8),
                onSurface = Color(0xFF141A16),
                surfaceVariant = Color(0xFFDDE6DF),
                onSurfaceVariant = Color(0xFF3B463E),
                outline = Color(0x1F141A16),
                error = Color(0xFFBA1A1A)
            )
            PixelPalette.LAVENDER -> lightColorScheme(
                primary = Color(0xFF6750A4),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFE5DCFF),
                onPrimaryContainer = Color(0xFF21005D),
                secondaryContainer = Color(0xFFE0D6F2),
                onSecondaryContainer = Color(0xFF1D192B),
                background = Color(0xFFF7F4FB),
                onBackground = Color(0xFF1B1721),
                surface = Color(0xFFEAE4F2),
                onSurface = Color(0xFF1B1721),
                surfaceVariant = Color(0xFFE1DAEC),
                onSurfaceVariant = Color(0xFF453F4E),
                outline = Color(0x1F1B1721),
                error = Color(0xFFBA1A1A)
            )
            PixelPalette.OCEAN -> lightColorScheme(
                primary = Color(0xFF006495),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFC9E6FF),
                onPrimaryContainer = Color(0xFF001E30),
                secondaryContainer = Color(0xFFCFE4F5),
                onSecondaryContainer = Color(0xFF0B1E2E),
                background = Color(0xFFF2F7FC),
                onBackground = Color(0xFF131A21),
                surface = Color(0xFFE1ECF6),
                onSurface = Color(0xFF131A21),
                surfaceVariant = Color(0xFFD7E4F0),
                onSurfaceVariant = Color(0xFF394654),
                outline = Color(0x1F131A21),
                error = Color(0xFFBA1A1A)
            )
            PixelPalette.SUNSET -> lightColorScheme(
                primary = Color(0xFF9C4422),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFFFDBCF),
                onPrimaryContainer = Color(0xFF360F00),
                secondaryContainer = Color(0xFFF5D6CA),
                onSecondaryContainer = Color(0xFF2B150C),
                background = Color(0xFFFCF5F2),
                onBackground = Color(0xFF211713),
                surface = Color(0xFFF0E3DD),
                onSurface = Color(0xFF211713),
                surfaceVariant = Color(0xFFE8D8D1),
                onSurfaceVariant = Color(0xFF4F3F38),
                outline = Color(0x1F211713),
                error = Color(0xFFBA1A1A)
            )
            PixelPalette.GRAPHITE -> lightColorScheme(
                primary = Color(0xFF3B526B),
                onPrimary = Color.White,
                primaryContainer = Color(0xFFD1E4FF),
                onPrimaryContainer = Color(0xFF0C1F33),
                secondaryContainer = Color(0xFFD5E0EC),
                onSecondaryContainer = Color(0xFF15212E),
                background = Color(0xFFF5F7FA),
                onBackground = Color(0xFF161A1E),
                surface = Color(0xFFE6EAEF),
                onSurface = Color(0xFF161A1E),
                surfaceVariant = Color(0xFFDCE2E8),
                onSurfaceVariant = Color(0xFF3E4752),
                outline = Color(0x1F161A1E),
                error = Color(0xFFBA1A1A)
            )
        }
    }
}

// Legacy static aliases kept only for safe fallback
val PulseError = Color(0xFFFF6B6B)
