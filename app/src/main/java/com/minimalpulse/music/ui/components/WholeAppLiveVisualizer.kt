package com.minimalpulse.music.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * V74: Whisper-subtle, GPU-only whole-app ambient live layer.
 * - Horizon Breath: 2 soft drifting radial blobs behind Home, Search, Library, and Settings.
 * - Top Header Mist: Gentle feathered horizontal wash behind screen headers.
 * - Exhale & Wake Physics: Smooth 450ms wake on play, 600ms calm settle on pause (zero idle frames when paused).
 */
@Composable
fun WholeAppAmbientBackdrop(
    isPlaying: Boolean,
    hasTrack: Boolean,
    modifier: Modifier = Modifier
) {
    val active = isPlaying && hasTrack
    val wakeAlpha by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(durationMillis = if (active) 450 else 600),
        label = "ambientWakeAlpha"
    )

    if (wakeAlpha <= 0.005f) return

    val phase = if (active) {
        val transition = rememberInfiniteTransition(label = "wholeAppAmbient")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 16000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "ambientPhase"
        ).value
    } else {
        0f
    }

    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.tertiary

    val blobStrength = if (isDark) 0.14f else 0.07f
    val mistStrength = if (isDark) 0.09f else 0.05f

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        // Horizon Breath — Top-Right Blob
        val topX = w * (0.86f + 0.10f * cos(phase))
        val topY = h * (0.08f + 0.06f * sin(phase))
        val topR = w * (0.68f + 0.05f * sin(phase * 1.4f))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    primary.copy(alpha = blobStrength * wakeAlpha),
                    Color.Transparent
                ),
                center = Offset(topX, topY),
                radius = topR
            ),
            center = Offset(topX, topY),
            radius = topR
        )

        // Horizon Breath — Bottom-Left Blob
        val botX = w * (0.14f + 0.11f * sin(phase * 0.9f))
        val botY = h * (0.88f + 0.05f * cos(phase * 1.1f))
        val botR = w * (0.64f + 0.05f * cos(phase * 1.2f))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    secondary.copy(alpha = blobStrength * 0.92f * wakeAlpha),
                    Color.Transparent
                ),
                center = Offset(botX, botY),
                radius = botR
            ),
            center = Offset(botX, botY),
            radius = botR
        )

        // Top Header Mist — Soft horizontal glide behind title bars
        val mistShift = w * 0.25f * sin(phase * 1.3f)
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(
                    Color.Transparent,
                    primary.copy(alpha = mistStrength * wakeAlpha),
                    secondary.copy(alpha = mistStrength * 0.65f * wakeAlpha),
                    Color.Transparent
                ),
                startX = -w * 0.2f + mistShift,
                endX = w * 1.2f + mistShift
            ),
            topLeft = Offset.Zero,
            size = Size(w, h * 0.16f)
        )
    }
}

/**
 * V74: Subtle sweeping top-edge rim shimmer for MiniPlayerBar and Expanding Tab Dock.
 * Animates only while playing and exhales smoothly to transparent on pause.
 */
@Composable
fun Modifier.livingGlassRim(
    isPlaying: Boolean,
    accentColor: Color,
    alphaPeak: Float = 0.34f
): Modifier {
    val wake by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = tween(durationMillis = if (isPlaying) 450 else 600),
        label = "rimWake"
    )
    val sweep = if (isPlaying) {
        val transition = rememberInfiniteTransition(label = "livingGlassRim")
        transition.animateFloat(
            initialValue = -0.35f,
            targetValue = 1.35f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 4600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "rimSweep"
        ).value
    } else {
        0.5f
    }

    return this.drawWithContent {
        drawContent()
        if (wake > 0.01f && size.width > 0f) {
            val bandW = size.width * 0.42f
            val center = size.width * sweep
            val strokeH = 1.5.dp.toPx()
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color.Transparent,
                        accentColor.copy(alpha = alphaPeak * wake),
                        Color.Transparent
                    ),
                    startX = center - bandW / 2f,
                    endX = center + bandW / 2f
                ),
                topLeft = Offset.Zero,
                size = Size(size.width, strokeH)
            )
        }
    }
}
