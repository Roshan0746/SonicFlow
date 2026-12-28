package com.minimalpulse.music.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sin

/**
 * Deterministic vertical-bar audio waveform seekbar rendered strictly in Canvas draw phase.
 * Generates consistent pseudo-musical bar heights seeded by trackKey (zero FFT overhead, 120Hz locked).
 */
@Composable
fun WaveformSeekbar(
    progress: Float,
    trackKey: String,
    activeColor: Color,
    inactiveColor: Color,
    onSeek: (Float) -> Unit,
    onScrubChange: ((Boolean, Float) -> Unit)? = null,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
    barCount: Int = 44
) {
    val bars = remember(trackKey, barCount) {
        val seed = trackKey.hashCode()
        FloatArray(barCount) { idx ->
            val phase = idx * 0.42f + ((seed and 0xFF) * 0.05f)
            val hashMix = (abs((seed * 31 + idx * 97) xor (idx * 17)) % 100) / 100f
            val env = 0.45f + 0.55f * sin((idx.toFloat() / (barCount - 1).coerceAtLeast(1)) * Math.PI).toFloat()
            val raw = (0.28f + 0.42f * abs(sin(phase)) + 0.30f * hashMix) * env
            raw.coerceIn(0.16f, 1.0f)
        }
    }

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(progress.coerceIn(0f, 1f)) }
    var lastCommitMs by remember { mutableLongStateOf(0L) }

    val displayProgress = if (isDragging) dragFraction else progress.coerceIn(0f, 1f)

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .pointerInput(trackKey) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    onSeek(frac)
                }
            }
            .pointerInput(trackKey) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        val frac = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        dragFraction = frac
                        onScrubChange?.invoke(true, frac)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        val frac = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        dragFraction = frac
                        onScrubChange?.invoke(true, frac)
                        val now = System.currentTimeMillis()
                        if (now - lastCommitMs >= 120L) {
                            lastCommitMs = now
                            onSeek(frac)
                        }
                    },
                    onDragEnd = {
                        onSeek(dragFraction)
                        isDragging = false
                        onScrubChange?.invoke(false, dragFraction)
                    },
                    onDragCancel = {
                        isDragging = false
                        onScrubChange?.invoke(false, dragFraction)
                    }
                )
            }
    ) {
        val w = size.width
        val h = size.height
        val count = bars.size
        val gap = (w * 0.0085f).coerceAtLeast(2.dp.toPx())
        val barWidth = ((w - gap * (count - 1)) / count).coerceAtLeast(2.dp.toPx())
        val radius = CornerRadius(barWidth / 2f, barWidth / 2f)
        val activeIndex = (displayProgress * count).toInt()

        for (i in 0 until count) {
            val barH = (bars[i] * h * 0.90f).coerceAtLeast(4.dp.toPx())
            val x = i * (barWidth + gap)
            val y = (h - barH) / 2f
            val isPlayed = i < activeIndex || (displayProgress >= 0.99f)
            val isCursor = isDragging && i == activeIndex.coerceIn(0, count - 1)
            val color = when {
                isCursor -> activeColor
                isPlayed -> activeColor
                else -> inactiveColor
            }
            drawRoundRect(
                color = color,
                topLeft = Offset(x, y),
                size = Size(barWidth, barH),
                cornerRadius = radius
            )
        }
    }
}
