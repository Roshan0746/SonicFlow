package com.minimalpulse.music.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

enum class PixelToastKind {
    FAVORITE_ADD,
    FAVORITE_REMOVE,
    QUEUE,
    OFFLINE,
    INFO,
    ERROR
}

data class PixelToastState(
    val id: Long,
    val message: String,
    val kind: PixelToastKind = PixelToastKind.INFO,
    val durationMs: Long = 2400L,
    val undoLabel: String? = null,
    val onUndo: (() -> Unit)? = null
)

/**
 * Process-safe in-app micro-pill notification bus.
 * Avoids Context leaks and replaces overlapping system Toasts across Pixel Player.
 */
object PixelToastManager {
    private val _current = MutableStateFlow<PixelToastState?>(null)
    val current: StateFlow<PixelToastState?> = _current.asStateFlow()

    @Volatile
    private var nextId: Long = 1L

    fun show(
        message: String,
        kind: PixelToastKind = PixelToastKind.INFO,
        durationMs: Long = 2400L,
        undoLabel: String? = null,
        onUndo: (() -> Unit)? = null
    ) {
        val clean = message.trim()
        if (clean.isEmpty()) return
        val id = nextId++
        _current.value = PixelToastState(
            id = id,
            message = clean,
            kind = kind,
            durationMs = durationMs.coerceIn(1400L, 4500L),
            undoLabel = if (onUndo != null) (undoLabel ?: "Undo") else null,
            onUndo = onUndo
        )
    }

    fun dismiss(id: Long? = null) {
        if (id == null || _current.value?.id == id) {
            _current.value = null
        }
    }
}

/**
 * Ultra-slim 36dp Material 3 Expressive micro-pill with center-out elastic pull animation.
 * Anchored above controls so Play/Pause/Prev/Next & Heart stay 100% unobstructed.
 */
@Composable
fun PixelMicroPillHost(
    bottomOffset: Dp,
    modifier: Modifier = Modifier
) {
    val toast by PixelToastManager.current.collectAsState()
    val state = toast ?: return

    val density = LocalDensity.current
    val slideStartPx = remember(density) { with(density) { 30.dp.toPx() } }

    val scaleXAnim = remember(state.id) { Animatable(0.16f) }
    val scaleYAnim = remember(state.id) { Animatable(0.42f) }
    val translateYAnim = remember(state.id) { Animatable(slideStartPx) }
    val alphaAnim = remember(state.id) { Animatable(0f) }
    val contentAlpha = remember(state.id) { Animatable(0f) }
    val iconScale = remember(state.id) { Animatable(0.35f) }
    val timerScale = remember(state.id) { Animatable(1f) }
    var dismissedId by remember { mutableLongStateOf(0L) }

    LaunchedEffect(state.id) {
        // Phase 1: Center-out elastic pull upward from above the control deck
        launch { alphaAnim.animateTo(1f, tween(150, easing = FastOutSlowInEasing)) }
        launch {
            scaleXAnim.animateTo(
                1f,
                spring(dampingRatio = 0.56f, stiffness = Spring.StiffnessMediumLow)
            )
        }
        launch {
            scaleYAnim.animateTo(
                1f,
                spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMedium)
            )
        }
        launch {
            translateYAnim.animateTo(
                0f,
                spring(dampingRatio = 0.58f, stiffness = Spring.StiffnessMediumLow)
            )
        }
        // Staggered icon & label pop-in
        launch {
            delay(55L)
            launch { contentAlpha.animateTo(1f, tween(180, easing = FastOutSlowInEasing)) }
            iconScale.animateTo(
                1f,
                spring(dampingRatio = 0.48f, stiffness = Spring.StiffnessMedium)
            )
        }
        // Hairline center-shrinking auto-dismiss timer
        launch {
            delay(200L)
            timerScale.animateTo(0f, tween(state.durationMs.toInt(), easing = LinearEasing))
        }

        delay(state.durationMs + 220L)
        if (dismissedId != state.id) {
            launch { alphaAnim.animateTo(0f, tween(180, easing = FastOutSlowInEasing)) }
            launch { scaleXAnim.animateTo(0.22f, tween(210, easing = FastOutSlowInEasing)) }
            launch { scaleYAnim.animateTo(0.50f, tween(210, easing = FastOutSlowInEasing)) }
            translateYAnim.animateTo(slideStartPx * 0.7f, tween(210, easing = FastOutSlowInEasing))
            PixelToastManager.dismiss(state.id)
        }
    }

    val scheme = MaterialTheme.colorScheme
    val rose = Color(0xFFFF6B8A)
    val okGreen = Color(0xFF4FD08B)

    val (icon, iconTint, iconBg) = remember(state.kind, scheme.primary, scheme.onSurfaceVariant, scheme.error) {
        when (state.kind) {
            PixelToastKind.FAVORITE_ADD -> Triple(Icons.Rounded.Favorite, rose, rose.copy(alpha = 0.20f))
            PixelToastKind.FAVORITE_REMOVE -> Triple(Icons.Rounded.FavoriteBorder, scheme.onSurfaceVariant, scheme.surfaceContainerHighest)
            PixelToastKind.QUEUE -> Triple(Icons.Rounded.QueueMusic, scheme.primary, scheme.primaryContainer)
            PixelToastKind.OFFLINE -> Triple(Icons.Rounded.Check, okGreen, okGreen.copy(alpha = 0.20f))
            PixelToastKind.ERROR -> Triple(Icons.Rounded.ErrorOutline, scheme.error, scheme.errorContainer.copy(alpha = 0.75f))
            PixelToastKind.INFO -> Triple(Icons.Rounded.Info, scheme.primary, scheme.primaryContainer)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(start = 20.dp, end = 20.dp, bottom = bottomOffset),
        contentAlignment = Alignment.BottomCenter
    ) {
        val timerColor = scheme.primary.copy(alpha = 0.80f)
        Box(
            modifier = Modifier
                .widthIn(max = 260.dp)
                .height(34.dp)
                .graphicsLayer {
                    scaleX = scaleXAnim.value
                    scaleY = scaleYAnim.value
                    translationY = translateYAnim.value
                    alpha = alphaAnim.value
                    transformOrigin = TransformOrigin(0.5f, 0.5f)
                }
                .shadow(elevation = 10.dp, shape = CircleShape, clip = false)
                .clip(CircleShape)
                .background(scheme.surfaceContainerHigh.copy(alpha = 0.96f))
                .border(1.dp, scheme.primary.copy(alpha = 0.36f), CircleShape)
                .drawBehind {
                    // Zero-width-inflation hairline center-shrinking timer bar
                    val insetPx = 13.dp.toPx()
                    val availW = (size.width - insetPx * 2f).coerceAtLeast(0f)
                    val barW = availW * timerScale.value.coerceIn(0f, 1f)
                    val barH = 1.8.dp.toPx()
                    val startX = (size.width - barW) / 2f
                    if (barW > 1f) {
                        drawRoundRect(
                            color = timerColor,
                            topLeft = Offset(startX, size.height - barH),
                            size = Size(barW, barH),
                            cornerRadius = CornerRadius(barH, barH)
                        )
                    }
                }
        ) {
            Row(
                modifier = Modifier
                    .height(34.dp)
                    .padding(
                        start = 6.dp,
                        end = if (state.onUndo != null) 5.dp else 13.dp
                    )
                    .graphicsLayer { alpha = contentAlpha.value },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .graphicsLayer {
                            scaleX = iconScale.value
                            scaleY = iconScale.value
                        }
                        .clip(CircleShape)
                        .background(iconBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(12.5.dp)
                    )
                }

                Text(
                    text = state.message,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.1).sp,
                    color = scheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                val undoCallback = state.onUndo
                val undoText = state.undoLabel
                if (undoCallback != null && undoText != null) {
                    Box(
                        modifier = Modifier
                            .height(23.dp)
                            .clip(CircleShape)
                            .background(scheme.primaryContainer)
                            .clickable {
                                dismissedId = state.id
                                PixelToastManager.dismiss(state.id)
                                undoCallback()
                            }
                            .padding(horizontal = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = undoText,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = scheme.onPrimaryContainer,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
