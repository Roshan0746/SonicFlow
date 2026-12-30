package com.minimalpulse.music.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object PixelSplashSession {
    @Volatile
    var hasPlayed: Boolean = false
}

@Composable
fun PixelSplashOverlay(
    onFinished: () -> Unit
) {
    val bg = MaterialTheme.colorScheme.background
    val primary = MaterialTheme.colorScheme.primary
    val onBg = MaterialTheme.colorScheme.onBackground
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    val logoScale = remember { Animatable(0.68f) }
    val logoAlpha = remember { Animatable(0f) }
    val textOffsetY = remember { Animatable(18f) }
    val textAlpha = remember { Animatable(0f) }
    val exitAlpha = remember { Animatable(1f) }
    val exitScale = remember { Animatable(1f) }

    val waveTransition = rememberInfiniteTransition(label = "splashWave")
    val bar1 by waveTransition.animateFloat(
        initialValue = 0.38f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(360, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bar1"
    )
    val bar2 by waveTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.42f,
        animationSpec = infiniteRepeatable(
            animation = tween(420, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bar2"
    )
    val bar3 by waveTransition.animateFloat(
        initialValue = 0.55f,
        targetValue = 0.96f,
        animationSpec = infiniteRepeatable(
            animation = tween(320, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "bar3"
    )

    val ringScale by waveTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.18f,
        animationSpec = infiniteRepeatable(
            animation = tween(780, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ringScale"
    )

    LaunchedEffect(Unit) {
        launch {
            logoAlpha.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
        }
        launch {
            logoScale.animateTo(
                1f,
                spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow)
            )
        }
        delay(120)
        launch {
            textAlpha.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
        }
        launch {
            textOffsetY.animateTo(0f, tween(360, easing = FastOutSlowInEasing))
        }
        delay(560)
        launch {
            exitScale.animateTo(1.05f, tween(240, easing = FastOutSlowInEasing))
        }
        exitAlpha.animateTo(0f, tween(240, easing = FastOutSlowInEasing))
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
        // Subtle ambient radial halo behind emblem
        Box(
            modifier = Modifier
                .size(260.dp)
                .scale(ringScale)
                .alpha(logoAlpha.value * 0.45f)
                .background(
                    Brush.radialGradient(
                        listOf(
                            primary.copy(alpha = 0.28f),
                            primary.copy(alpha = 0.08f),
                            Color.Transparent
                        )
                    ),
                    shape = CircleShape
                )
        )

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            // Emblem with live animated equalizer bars
            Box(
                modifier = Modifier
                    .size(88.dp)
                    .scale(logoScale.value)
                    .alpha(logoAlpha.value)
                    .clip(RoundedCornerShape(28.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                primary.copy(alpha = 0.96f),
                                primary.copy(alpha = 0.72f)
                            )
                        )
                    )
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.35f),
                        shape = RoundedCornerShape(28.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val barColor = MaterialTheme.colorScheme.onPrimary
                    Box(
                        modifier = Modifier
                            .width(6.dp)
                            .height((34f * bar1).dp)
                            .clip(CircleShape)
                            .background(barColor)
                    )
                    Box(
                        modifier = Modifier
                            .width(6.dp)
                            .height((42f * bar2).dp)
                            .clip(CircleShape)
                            .background(barColor)
                    )
                    Box(
                        modifier = Modifier
                            .width(6.dp)
                            .height((32f * bar3).dp)
                            .clip(CircleShape)
                            .background(barColor)
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "Pixel Player",
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.5).sp
                ),
                color = onBg,
                modifier = Modifier
                    .offset(y = textOffsetY.value.dp)
                    .alpha(textAlpha.value)
                    .scale(0.96f + 0.04f * textAlpha.value)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Pure sound, smoothly tuned",
                style = MaterialTheme.typography.bodySmall.copy(
                    letterSpacing = 0.2.sp
                ),
                color = muted,
                modifier = Modifier.offset(y = textOffsetY.value.dp)
                    .alpha(textAlpha.value * 0.85f)
            )
        }
    }
}
