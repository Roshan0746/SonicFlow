package com.minimalpulse.music.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.minimalpulse.music.ui.theme.LocalAmbientColors
import com.minimalpulse.music.ui.theme.LocalIsDarkTheme

/**
 * Shared bottom list padding constants so scrollable lists clear both the
 * floating EchooFloatingDock and floating translucent MiniPlayerBar cleanly.
 */
object EchooInsets {
    const val LIST_BOTTOM_WITH_MINI_DP = 176
    const val LIST_BOTTOM_DOCK_ONLY_DP = 108
}

/**
 * Zero-blur 120Hz ambient backdrop rendered strictly in drawBehind using
 * cached radial + vertical gradients from LocalAmbientColors. Safe on Android < 12.
 */
@Composable
fun EchooAmbientBackdrop(
    modifier: Modifier = Modifier,
    strongGlow: Boolean = false,
    bottomContrastScrim: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val baseBg = MaterialTheme.colorScheme.background
    val ambient = LocalAmbientColors.current
    val isDark = LocalIsDarkTheme.current

    Box(
        modifier = modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(color = baseBg)

                val topAlphaBoost = if (strongGlow) 1.0f else 0.72f
                val radiusTop = size.width * (if (strongGlow) 1.25f else 1.05f)
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            ambient.glowTop.copy(alpha = (ambient.glowTop.alpha * topAlphaBoost).coerceIn(0f, 0.92f)),
                            ambient.glowMid.copy(alpha = (ambient.glowMid.alpha * topAlphaBoost).coerceIn(0f, 0.65f)),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.5f, size.height * (if (strongGlow) 0.24f else 0.08f)),
                        radius = radiusTop
                    )
                )

                if (ambient.glowBottom.alpha > 0.01f && strongGlow) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(ambient.glowBottom, Color.Transparent),
                            center = Offset(size.width * 0.85f, size.height * 0.72f),
                            radius = size.width * 0.95f
                        )
                    )
                }

                if (bottomContrastScrim) {
                    val scrimColor = if (isDark) Color.Black.copy(alpha = 0.58f) else Color.White.copy(alpha = 0.65f)
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.48f to Color.Transparent,
                            1.0f to scrimColor
                        )
                    )
                }
            },
        content = content
    )
}
