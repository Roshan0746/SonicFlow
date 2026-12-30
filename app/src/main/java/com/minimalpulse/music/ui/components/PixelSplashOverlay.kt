package com.minimalpulse.music.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object PixelSplashSession {
    @Volatile
    var hasPlayed: Boolean = false
}

/**
 * 120Hz GPU-accelerated Seamless Icon Wave Grow splash screen built directly
 * from Pixel Player's launcher icon (4 rounded terracotta/peach bars).
 * Uses graphicsLayer lambdas exclusively so every frame runs on RenderThread
 * with zero Compose recompositions or layout passes.
 */
@Composable
fun PixelSplashOverlay(
    onFinished: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val density = LocalDensity.current
    val slidePx = remember(density) { with(density) { 14.dp.toPx() } }

    val bg = if (isDark) Color(0xFF1B1412) else Color(0xFFFBF6F3)
    val textColor = if (isDark) Color(0xFFFFF1E9) else Color(0xFF241916)
    val glowPrimary = Color(0xFFE6946B).copy(alpha = if (isDark) 0.22f else 0.20f)
    val glowSecondary = if (isDark) Color(0xFFB5613A).copy(alpha = 0.07f) else Color(0xFFF4BFA3).copy(alpha = 0.14f)

    val barColors = remember(isDark) {
        if (isDark) {
            listOf(
                Color(0xFFF4BFA3),
                Color(0xFFFFDBCA),
                Color(0xFFE6946B),
                Color(0xFFB5613A)
            )
        } else {
            listOf(
                Color(0xFFD98A65),
                Color(0xFFB5613A),
                Color(0xFFC9734B),
                Color(0xFF8F4A2A)
            )
        }
    }
    val barHeights = remember { listOf(42.dp, 86.dp, 64.dp, 26.dp) }
    val glowBrush = remember(glowPrimary, glowSecondary) {
        Brush.radialGradient(listOf(glowPrimary, glowSecondary, Color.Transparent))
    }

    val barScales = remember { List(4) { Animatable(0.16f) } }
    val barAlphas = remember { List(4) { Animatable(0.22f) } }
    val glowScale = remember { Animatable(0.70f) }
    val glowAlpha = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }
    val textTranslationY = remember { Animatable(slidePx) }
    val exitAlpha = remember { Animatable(1f) }
    val exitScale = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        // Mark played immediately so mid-splash rotation never replays it
        PixelSplashSession.hasPlayed = true
        // Phase 1: Soft warm glow bloom
        launch { glowAlpha.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
        launch { glowScale.animateTo(1.06f, tween(800, easing = FastOutSlowInEasing)) }

        // Phase 2: Staggered spring-grow wave across the 4 exact icon bars
        barScales.forEachIndexed { idx, scaleAnim ->
            launch {
                delay(40L + idx * 75L)
                launch { barAlphas[idx].animateTo(1f, tween(260, easing = FastOutSlowInEasing)) }
                scaleAnim.animateTo(
                    1f,
                    spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMediumLow)
                )
            }
        }

        // Phase 3: Clean wordmark slide-up + fade-in
        launch {
            delay(260L)
            launch { textAlpha.animateTo(1f, tween(380, easing = FastOutSlowInEasing)) }
            textTranslationY.animateTo(0f, tween(420, easing = FastOutSlowInEasing))
        }

        // Phase 4: One subtle heartbeat ripple (~1.45s deliberate pacing)
        delay(640L)
        barScales.forEachIndexed { idx, scaleAnim ->
            launch {
                delay(idx * 65L)
                scaleAnim.animateTo(1.16f, tween(170, easing = FastOutSlowInEasing))
                scaleAnim.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
            }
        }

        delay(440L)

        // Phase 5: Smooth GPU-accelerated exit reveal straight into Home
        launch { exitScale.animateTo(1.05f, tween(320, easing = FastOutSlowInEasing)) }
        exitAlpha.animateTo(0f, tween(320, easing = FastOutSlowInEasing))
        PixelSplashSession.hasPlayed = true
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                scaleX = exitScale.value
                scaleY = exitScale.value
                alpha = exitAlpha.value
            }
            .background(bg)
            .pointerInput(Unit) { /* Consume touches during splash */ },
        contentAlignment = Alignment.Center
    ) {
        // Warm ambient radial halo (GPU draw-only)
        Box(
            modifier = Modifier
                .size(260.dp)
                .graphicsLayer {
                    scaleX = glowScale.value
                    scaleY = glowScale.value
                    alpha = glowAlpha.value
                }
                .background(glowBrush, shape = CircleShape)
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.height(100.dp)
            ) {
                barHeights.forEachIndexed { idx, targetHeight ->
                    Box(
                        modifier = Modifier
                            .width(16.dp)
                            .height(targetHeight)
                            .graphicsLayer {
                                scaleY = barScales[idx].value
                                alpha = barAlphas[idx].value
                            }
                            .clip(CircleShape)
                            .background(barColors[idx])
                    )
                }
            }

            Spacer(modifier = Modifier.height(26.dp))

            Text(
                text = "Pixel Player",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp
                ),
                color = textColor,
                modifier = Modifier.graphicsLayer {
                    translationY = textTranslationY.value
                    alpha = textAlpha.value
                }
            )
        }
    }
}
