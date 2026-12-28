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
import com.minimalpulse.music.R
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

val LocalIsDarkTheme = staticCompositionLocalOf { true }
private val ExpressiveEase = CubicBezierEasing(0.2f, 0f, 0f, 1f)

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
private fun animateSchemeColor(target: Color, label: String): Color {
    val color by animateColorAsState(
        targetValue = target,
        animationSpec = tween(durationMillis = 420, easing = ExpressiveEase),
        label = label
    )
    return color
}

@Composable
private fun animateColorScheme(target: ColorScheme): ColorScheme {
    return target.copy(
        primary = animateSchemeColor(target.primary, "primary"),
        onPrimary = animateSchemeColor(target.onPrimary, "onPrimary"),
        primaryContainer = animateSchemeColor(target.primaryContainer, "primaryContainer"),
        onPrimaryContainer = animateSchemeColor(target.onPrimaryContainer, "onPrimaryContainer"),
        secondaryContainer = animateSchemeColor(target.secondaryContainer, "secondaryContainer"),
        onSecondaryContainer = animateSchemeColor(target.onSecondaryContainer, "onSecondaryContainer"),
        background = animateSchemeColor(target.background, "background"),
        onBackground = animateSchemeColor(target.onBackground, "onBackground"),
        surface = animateSchemeColor(target.surface, "surface"),
        onSurface = animateSchemeColor(target.onSurface, "onSurface"),
        surfaceVariant = animateSchemeColor(target.surfaceVariant, "surfaceVariant"),
        onSurfaceVariant = animateSchemeColor(target.onSurfaceVariant, "onSurfaceVariant"),
        outline = animateSchemeColor(target.outline, "outline"),
        error = animateSchemeColor(target.error, "error")
    )
}

@Composable
fun MinimalPulseTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    palette: PixelPalette = PixelPalette.SAGE,
    oledPureBlack: Boolean = false,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    val targetScheme = buildPixelColorScheme(
        palette = palette,
        isDark = isDark,
        oledPureBlack = oledPureBlack && isDark
    )
    val smoothScheme = animateColorScheme(targetScheme)

    // Ensure status bar & navigation bar icons flip to crisp DARK ink in Light Mode
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !isDark
            controller.isAppearanceLightNavigationBars = !isDark
        }
    }

    CompositionLocalProvider(LocalIsDarkTheme provides isDark) {
        MaterialTheme(
            colorScheme = smoothScheme,
            typography = PixelTypography,
            content = content
        )
    }
}
