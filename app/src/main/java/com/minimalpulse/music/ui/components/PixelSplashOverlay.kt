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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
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
 * Seamless Icon Wave Grow splash screen built directly from Pixel Player's
 * launcher icon (4 rounded terracotta/peach bars on warm espresso/cream).
 * Automatically matches the resolved app theme (System or manual Light/Dark).
 */
@Composable
fun PixelSplashOverlay(
    onFinished: () -> Unit
) {
    // Follows the app's resolved MaterialTheme (respects System AND manual Light/Dark override)
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    val bg = if (isDark) Color(0xFF1B1412) else Color(0xFFFBF6F3)
    val textColor = if (isDark) Color(0xFFFFF1E9) else Color(0xFF241916)
    val glowPrimary = if (isDark) Color(0xFFE6946B).copy(alpha = 0.22f) else Color(0xFFE6946B).copy(alpha = 0.20f)
    val glowSecondary = if (isDark) Color(0xFFB5613A).copy(alpha = 0.07f) else Color(0xFFF4BFA3).copy(alpha = 0.14f)

    // Exact colors from ic_launcher_foreground.xml in Dark, tuned for crisp contrast in Light
    val barColors = if (isDark) {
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
    // Exact launcher bar proportions (22, 46, 34, 14 scaled cleanly to splash size)
    val barHeights = listOf(42.dp, 86.dp, 64.dp, 26.dp)

    val barScales = remember { List(4) { Animatable(0.16f) } }
    val barAlphas = remember { List(4) { Animatable(0.22f) } }
    val glowScale = remember { Animatable(0.70f) }
    val glowAlpha = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }
    val textOffsetY = remember { Animatable(14f) }
    val exitAlpha = remember { Animatable(1f) }
    val exitScale = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        // Phase 1: Soft warm glow bloom
        launch {
            glowAlpha.animateTo(1f, tween(650, easing = FastOutSlowInEasing))
        }
        launch {
            glowScale.animateTo(1.06f, tween(800, easing = FastOutSlowInEasing))
        }

        // Phase 2: Staggered spring-grow wave across the 4 exact icon bars
        barScales.forEachIndexed { idx, scaleAnim ->
            launch {
                delay(40L + idx * 75L)
                launch {
                    barAlphas[idx].animateTo(1f, tween(260, easing = FastOutSlowInEasing))
                }
                scaleAnim.animateTo(
                    1f,
                    spring(dampingRatio = 0.56f, stiffness = Spring.StiffnessMediumLow)
                )
            }
        }

        // Phase 3: Clean wordmark slide-up + fade-in
        launch {
            delay(260L)
            launch { textAlpha.animateTo(1f, tween(380, easing = FastOutSlowInEasing)) }
            textOffsetY.animateTo(0f, tween(420, easing = FastOutSlowInEasing))
        }

        // Phase 4: One subtle heartbeat ripple while holding deliberately (~1.45s total)
        delay(640L)
        barScales.forEachIndexed { idx, scaleAnim ->
            launch {
                delay(idx * 65L)
                scaleAnim.animateTo(1.16f, tween(170, easing = FastOutSlowInEasing))
                scaleAnim.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
            }
        }

        delay(440L)

        // Phase 5: Smooth reveal straight into Home
        launch {
            exitScale.animateTo(1.05f, tween(320, easing = FastOutSlowInEasing))
        }
        exitAlpha.animateTo(0f, tween(320, easing = FastOutSlowInEasing))
        PixelSplashSession.hasPlayed = true
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .scale(exitScale.value)
            .alpha(exitAlpha.value)
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        // Warm ambient radial halo
        Box(
            modifier = Modifier
                .size(260.dp)
                .scale(glowScale.value)
                .alpha(glowAlpha.value)
                .background(
                    Brush.radialGradient(
                        listOf(glowPrimary, glowSecondary, Color.Transparent)
                    ),
                    shape = CircleShape
                )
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
                            .scale(scaleX = 1f, scaleY = barScales[idx].value)
                            .alpha(barAlphas[idx].value)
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
                modifier = Modifier
                    .offset(y = textOffsetY.value.dp)
                    .alpha(textAlpha.value)
            )
        }
    }
}
