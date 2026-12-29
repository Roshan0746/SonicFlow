package com.minimalpulse.music.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.minimalpulse.music.ui.theme.PixelShapes

/**
 * 120Hz draw-phase shimmer text.
 * Reads animated shift strictly inside drawWithContent (zero recompositions per frame).
 * Defaults highlight to onSurface for clean legibility in both Light and Dark modes.
 */
@Composable
fun ShimmerText(
    text: String,
    style: TextStyle,
    baseColor: Color = MaterialTheme.colorScheme.primary,
    highlightColor: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
    maxLines: Int = 1,
    durationMillis: Int = 1500,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "shimmerText")
    val progressState = transition.animateFloat(
        initialValue = -0.6f,
        targetValue = 1.6f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = durationMillis, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "shimmerOffset"
    )

    Text(
        text = text,
        style = style.copy(color = baseColor),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            .drawWithContent {
                drawContent()
                val band = (size.width * 0.45f).coerceAtLeast(120f)
                val startX = progressState.value * size.width
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(baseColor, highlightColor, baseColor),
                        start = Offset(startX, 0f),
                        end = Offset(startX + band, size.height)
                    ),
                    blendMode = BlendMode.SrcAtop
                )
            }
    )
}

/**
 * 120Hz draw-phase shimmer skeleton list shown while Search/Suggestions load.
 */
@Composable
fun SearchShimmerList(
    count: Int = 6,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "shimmerSkeleton")
    val shiftState: State<Float> = transition.animateFloat(
        initialValue = -0.45f,
        targetValue = 1.45f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "skeletonShift"
    )
    val base = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    val glow = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.95f)

    val shimmerBoxModifier = Modifier.drawBehind {
        val band = (size.width * 0.7f).coerceAtLeast(220f)
        val x = shiftState.value * (size.width + band) - band * 0.5f
        drawRect(
            brush = Brush.linearGradient(
                colors = listOf(base, glow, base),
                start = Offset(x, 0f),
                end = Offset(x + band, 0f)
            )
        )
    }

    Column(modifier = modifier.fillMaxWidth()) {
        repeat(count) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(50.dp)
                        .clip(PixelShapes.RowArt)
                        .then(shimmerBoxModifier)
                )
                Spacer(Modifier.width(12.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.68f)
                            .height(14.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .then(shimmerBoxModifier)
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.42f)
                            .height(11.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .then(shimmerBoxModifier)
                    )
                }
            }
        }
    }
}
