package com.minimalpulse.music.ui.theme

import android.app.Activity
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.minimalpulse.music.R

val LocalIsDarkTheme = staticCompositionLocalOf { true }
val LocalAmbientColors = staticCompositionLocalOf {
    buildAmbientPalette(
        dominantHue = null,
        adaptiveEnabled = false,
        isDark = true,
        oledPureBlack = false
    )
}
val ExpressiveEase = CubicBezierEasing(0.2f, 0f, 0f, 1f)

val GeistFontFamily = FontFamily(
    Font(R.font.geist_regular, FontWeight.Normal),
    Font(R.font.geist_medium, FontWeight.Medium),
    Font(R.font.geist_semibold, FontWeight.SemiBold),
    Font(R.font.geist_bold, FontWeight.Bold),
    Font(R.font.geist_bold, FontWeight.ExtraBold)
)

private val BaseTypography = Typography()

private val PixelTypography = Typography(
    displayLarge = BaseTypography.displayLarge.copy(fontFamily = GeistFontFamily),
    displayMedium = BaseTypography.displayMedium.copy(fontFamily = GeistFontFamily),
    displaySmall = BaseTypography.displaySmall.copy(fontFamily = GeistFontFamily),
    headlineLarge = BaseTypography.headlineLarge.copy(fontFamily = GeistFontFamily),
    headlineMedium = TextStyle(
        fontFamily = GeistFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.6).sp
    ),
    headlineSmall = BaseTypography.headlineSmall.copy(fontFamily = GeistFontFamily),
    titleLarge = TextStyle(
        fontFamily = GeistFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.35).sp
    ),
    titleMedium = TextStyle(
        fontFamily = GeistFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.15).sp
    ),
    titleSmall = BaseTypography.titleSmall.copy(fontFamily = GeistFontFamily),
    bodyLarge = BaseTypography.bodyLarge.copy(fontFamily = GeistFontFamily),
    bodyMedium = TextStyle(
        fontFamily = GeistFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    bodySmall = BaseTypography.bodySmall.copy(fontFamily = GeistFontFamily),
    labelLarge = BaseTypography.labelLarge.copy(fontFamily = GeistFontFamily, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(
        fontFamily = GeistFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 11.sp,
        letterSpacing = 0.15.sp
    ),
    labelSmall = BaseTypography.labelSmall.copy(fontFamily = GeistFontFamily)
)

@Composable
private fun animateSchemeColor(target: Color, durationMillis: Int, label: String): Color {
    val color by animateColorAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = durationMillis, easing = ExpressiveEase),
        label = label
    )
    return color
}

@Composable
private fun animateAmbientPalette(target: AmbientPalette, durationMillis: Int): AmbientPalette {
    return AmbientPalette(
        accent = animateSchemeColor(target.accent, durationMillis, "ambAccent"),
        onAccent = animateSchemeColor(target.onAccent, durationMillis, "ambOnAccent"),
        glowTop = animateSchemeColor(target.glowTop, durationMillis, "ambGlowTop"),
        glowMid = animateSchemeColor(target.glowMid, durationMillis, "ambGlowMid"),
        glowBottom = animateSchemeColor(target.glowBottom, durationMillis, "ambGlowBottom"),
        glassSurface = animateSchemeColor(target.glassSurface, durationMillis, "ambGlassSurface"),
        glassBorder = animateSchemeColor(target.glassBorder, durationMillis, "ambGlassBorder"),
        dockBg = animateSchemeColor(target.dockBg, durationMillis, "ambDockBg")
    )
}

@Composable
private fun animateColorScheme(target: ColorScheme, durationMillis: Int): ColorScheme {
    return target.copy(
        primary = animateSchemeColor(target.primary, durationMillis, "primary"),
        onPrimary = animateSchemeColor(target.onPrimary, durationMillis, "onPrimary"),
        primaryContainer = animateSchemeColor(target.primaryContainer, durationMillis, "primaryContainer"),
        onPrimaryContainer = animateSchemeColor(target.onPrimaryContainer, durationMillis, "onPrimaryContainer"),
        secondaryContainer = animateSchemeColor(target.secondaryContainer, durationMillis, "secondaryContainer"),
        onSecondaryContainer = animateSchemeColor(target.onSecondaryContainer, durationMillis, "onSecondaryContainer"),
        tertiary = animateSchemeColor(target.tertiary, durationMillis, "tertiary"),
        onTertiary = animateSchemeColor(target.onTertiary, durationMillis, "onTertiary"),
        tertiaryContainer = animateSchemeColor(target.tertiaryContainer, durationMillis, "tertiaryContainer"),
        onTertiaryContainer = animateSchemeColor(target.onTertiaryContainer, durationMillis, "onTertiaryContainer"),
        background = animateSchemeColor(target.background, durationMillis, "background"),
        onBackground = animateSchemeColor(target.onBackground, durationMillis, "onBackground"),
        surface = animateSchemeColor(target.surface, durationMillis, "surface"),
        onSurface = animateSchemeColor(target.onSurface, durationMillis, "onSurface"),
        surfaceVariant = animateSchemeColor(target.surfaceVariant, durationMillis, "surfaceVariant"),
        onSurfaceVariant = animateSchemeColor(target.onSurfaceVariant, durationMillis, "onSurfaceVariant"),
        surfaceContainerLowest = animateSchemeColor(target.surfaceContainerLowest, durationMillis, "surfaceContainerLowest"),
        surfaceContainerLow = animateSchemeColor(target.surfaceContainerLow, durationMillis, "surfaceContainerLow"),
        surfaceContainer = animateSchemeColor(target.surfaceContainer, durationMillis, "surfaceContainer"),
        surfaceContainerHigh = animateSchemeColor(target.surfaceContainerHigh, durationMillis, "surfaceContainerHigh"),
        surfaceContainerHighest = animateSchemeColor(target.surfaceContainerHighest, durationMillis, "surfaceContainerHighest"),
        outline = animateSchemeColor(target.outline, durationMillis, "outline"),
        outlineVariant = animateSchemeColor(target.outlineVariant, durationMillis, "outlineVariant"),
        error = animateSchemeColor(target.error, durationMillis, "error")
    )
}

@Composable
fun MinimalPulseTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    palette: PixelPalette = PixelPalette.GRAPHITE,
    adaptiveColorEnabled: Boolean = true,
    dominantHue: Float? = null,
    oledPureBlack: Boolean = false,
    colorTransitionMs: Int = 360,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val targetAmbient = buildAmbientPalette(
        dominantHue = dominantHue,
        adaptiveEnabled = adaptiveColorEnabled,
        isDark = isDark,
        oledPureBlack = oledPureBlack && isDark
    )
    val smoothAmbient = animateAmbientPalette(targetAmbient, colorTransitionMs)
    val targetScheme = buildEchooColorScheme(
        ambient = targetAmbient,
        isDark = isDark,
        oledPureBlack = oledPureBlack && isDark
    )
    val smoothScheme = animateColorScheme(targetScheme, colorTransitionMs)

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !isDark
            controller.isAppearanceLightNavigationBars = !isDark
        }
    }

    CompositionLocalProvider(
        LocalIsDarkTheme provides isDark,
        LocalAmbientColors provides smoothAmbient
    ) {
        MaterialTheme(
            colorScheme = smoothScheme,
            typography = PixelTypography,
            content = content
        )
    }
}
