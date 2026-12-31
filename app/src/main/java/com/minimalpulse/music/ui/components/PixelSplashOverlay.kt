package com.minimalpulse.music.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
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
 * Minimal Adaptive Splash v2:
 * Mathematically locked 200x200dp hero stage with 3 expanding concentric ripples,
 * rotating dual-arc orbit, centered 88dp squircle EQ orb, and clean wordmark only.
 * Uses MaterialTheme.colorScheme directly (zero hardcoded colors, zero tagline noise).
 */
@Composable
fun PixelSplashOverlay(
    onFinished: () -> Unit
) {
    val scheme = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val slidePx = remember(density) { with(density) { 12.dp.toPx() } }

    val bg = scheme.background
    val textColor = scheme.onBackground
    val primary = scheme.primary
    val tertiary = scheme.tertiary
    val secondary = scheme.secondary

    val barColors = remember(primary, secondary, tertiary) {
        listOf(
            primary.copy(alpha = 0.78f),
            primary,
            tertiary,
            secondary.copy(alpha = 0.85f)
        )
    }
    val barHeights = remember { listOf(22.dp, 42.dp, 32.dp, 16.dp) }
    val glowBrush = remember(primary, secondary) {
        Brush.radialGradient(
            listOf(
                primary.copy(alpha = 0.22f),
                secondary.copy(alpha = 0.08f),
                Color.Transparent
            )
        )
    }

    val rippleProgress = remember { List(3) { Animatable(0f) } }
    val orbitRotation = remember { Animatable(0f) }
    val orbitAlpha = remember { Animatable(0f) }
    val orbScale = remember { Animatable(0.58f) }
    val orbAlpha = remember { Animatable(0f) }
    val barScales = remember { List(4) { Animatable(0.2f) } }
    val textAlpha = remember { Animatable(0f) }
    val textTranslationY = remember { Animatable(slidePx) }
    val exitAlpha = remember { Animatable(1f) }
    val exitScale = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        PixelSplashSession.hasPlayed = true

        // 1. Expanding concentric ripples from locked stage center
        rippleProgress.forEachIndexed { idx, anim ->
            launch {
                delay(idx * 170L)
                anim.animateTo(1f, tween(1150, easing = FastOutSlowInEasing))
            }
        }

        // 2. Dual-arc rotating orbit ring
        launch {
            orbitAlpha.animateTo(1f, tween(340, easing = FastOutSlowInEasing))
        }
        launch {
            orbitRotation.animateTo(360f, tween(1650, easing = LinearEasing))
        }

        // 3. Squircle EQ orb spring bloom
        launch { orbAlpha.animateTo(1f, tween(220, easing = FastOutSlowInEasing)) }
        launch {
            orbScale.animateTo(
                1f,
                spring(dampingRatio = 0.56f, stiffness = Spring.StiffnessMediumLow)
            )
        }

        // 4. Staggered wave across the 4 launcher EQ bars
        barScales.forEachIndexed { idx, anim ->
            launch {
                delay(70L + idx * 65L)
                anim.animateTo(
                    1f,
                    spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMedium)
                )
            }
        }

        // 5. Minimal wordmark reveal
        launch {
            delay(280L)
            launch { textAlpha.animateTo(1f, tween(360, easing = FastOutSlowInEasing)) }
            textTranslationY.animateTo(0f, tween(380, easing = FastOutSlowInEasing))
        }

        // 6. Subtle pulse beat before reveal
        delay(820L)
        barScales.forEachIndexed { idx, anim ->
            launch {
                delay(idx * 55L)
                anim.animateTo(1.18f, tween(150, easing = FastOutSlowInEasing))
                anim.animateTo(1f, tween(200, easing = FastOutSlowInEasing))
            }
        }

        delay(420L)

        // 7. Smooth exit straight into app
        launch { exitScale.animateTo(1.04f, tween(300, easing = FastOutSlowInEasing)) }
        exitAlpha.animateTo(0f, tween(300, easing = FastOutSlowInEasing))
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
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Locked 200x200dp hero stage — ripples, orbit & orb share exact center
            Box(
                modifier = Modifier.size(200.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(196.dp)
                        .background(glowBrush, shape = CircleShape)
                )

                // 3 concentric adaptive ripples
                rippleProgress.forEach { anim ->
                    val p = anim.value
                    val rippleScale = 0.44f + p * 0.56f
                    val rippleAlpha = ((1f - p) * 0.42f).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .size(192.dp)
                            .graphicsLayer {
                                scaleX = rippleScale
                                scaleY = rippleScale
                                alpha = rippleAlpha
                            }
                            .border(1.4.dp, primary, CircleShape)
                    )
                }

                // Rotating dual-arc orbit ring
                Canvas(
                    modifier = Modifier
                        .size(126.dp)
                        .graphicsLayer {
                            rotationZ = orbitRotation.value
                            alpha = orbitAlpha.value * 0.85f
                        }
                ) {
                    val strokePx = 2.dp.toPx()
                    val inset = strokePx / 2f
                    val arcSize = Size(size.width - strokePx, size.height - strokePx)
                    drawArc(
                        color = primary.copy(alpha = 0.78f),
                        startAngle = 0f,
                        sweepAngle = 78f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                    drawArc(
                        color = tertiary.copy(alpha = 0.65f),
                        startAngle = 180f,
                        sweepAngle = 78f,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }

                // Centered 88dp squircle EQ orb
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .graphicsLayer {
                            scaleX = orbScale.value
                            scaleY = orbScale.value
                            alpha = orbAlpha.value
                        }
                        .shadow(18.dp, RoundedCornerShape(28.dp), clip = false)
                        .clip(RoundedCornerShape(28.dp))
                        .background(scheme.surfaceContainerHigh)
                        .border(1.dp, primary.copy(alpha = 0.28f), RoundedCornerShape(28.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.height(48.dp)
                    ) {
                        barHeights.forEachIndexed { idx, targetHeight ->
                            Box(
                                modifier = Modifier
                                    .width(7.dp)
                                    .height(targetHeight)
                                    .graphicsLayer { scaleY = barScales[idx].value }
                                    .clip(CircleShape)
                                    .background(barColors[idx])
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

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
