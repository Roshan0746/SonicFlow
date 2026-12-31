package com.minimalpulse.music.ui.components

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.launch
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import kotlin.math.PI
import kotlin.math.sin

/**
 * Reusable spring press-scale helper read strictly inside [graphicsLayer] for 0-recomposition
 * 120Hz tactile feedback.
 */
@Composable
fun rememberBouncyScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.92f
): State<Float> {
    val pressed by interactionSource.collectIsPressedAsState()
    return animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = 2200f
        ),
        label = "bouncyPressScale"
    )
}

/**
 * Clickable modifier with draw-phase spring scale bounce and optional subtle haptic feedback.
 */
fun Modifier.bouncyPress(
    scale: Float = 0.92f,
    enabled: Boolean = true,
    haptic: HapticFeedbackType? = null,
    role: Role? = null,
    showRipple: Boolean = true,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val scaleState = rememberBouncyScale(interactionSource, pressedScale = scale)
    val haptics = LocalHapticFeedback.current
    val indication = if (showRipple) LocalIndication.current else null

    this
        .graphicsLayer {
            val s = scaleState.value
            scaleX = s
            scaleY = s
        }
        .clickable(
            interactionSource = interactionSource,
            indication = indication,
            enabled = enabled,
            role = role,
            onClick = {
                if (haptic != null) {
                    haptics.performHapticFeedback(haptic)
                }
                onClick()
            }
        )
}

/**
 * Soft horizontal edge alpha fade mask for marquee / scrolling labels.
 */
fun Modifier.horizontalFadeEdge(edgeWidth: Dp = 14.dp): Modifier = this
    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
    .drawWithContent {
        drawContent()
        val w = size.width
        if (w <= 0f) return@drawWithContent
        val edgePx = edgeWidth.toPx().coerceAtMost(w * 0.22f)
        val frac = (edgePx / w).coerceIn(0.01f, 0.22f)
        drawRect(
            brush = Brush.horizontalGradient(
                colorStops = arrayOf(
                    0.0f to Color.Transparent,
                    frac to Color.Black,
                    (1f - frac) to Color.Black,
                    1.0f to Color.Transparent
                )
            ),
            blendMode = BlendMode.DstIn
        )
    }

/**
 * Draw-phase-only animated 3-bar equalizer (zero layout passes per frame).
 * Smoothly settles down to minimal resting dots when paused.
 */
@Composable
fun ExpressiveEqBars(
    isPlaying: Boolean,
    color: Color,
    barWidth: Dp = 3.dp,
    barSpacing: Dp = 2.5.dp,
    maxHeight: Dp = 18.dp,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "eqBars")
    val p1 = transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(420, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq1"
    )
    val p2 = transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.30f,
        animationSpec = infiniteRepeatable(tween(520, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq2"
    )
    val p3 = transition.animateFloat(
        initialValue = 0.42f,
        targetValue = 0.90f,
        animationSpec = infiniteRepeatable(tween(370, easing = LinearEasing), RepeatMode.Reverse),
        label = "eq3"
    )
    val activeFactor = animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
        label = "eqActive"
    )

    val totalWidth = barWidth * 3 + barSpacing * 2
    Canvas(
        modifier = modifier
            .width(totalWidth)
            .height(maxHeight)
    ) {
        val w = barWidth.toPx()
        val gap = barSpacing.toPx()
        val maxH = size.height
        val minH = w
        val active = activeFactor.value
        val radius = CornerRadius(w / 2f, w / 2f)

        val fracs = floatArrayOf(p1.value, p2.value, p3.value)
        for (i in 0..2) {
            val h = lerp(minH, maxH * fracs[i], active)
            val x = i * (w + gap)
            drawRoundRect(
                color = color,
                topLeft = Offset(x, maxH - h),
                size = Size(w, h),
                cornerRadius = radius
            )
        }
    }
}

/**
 * Signature Google Pixel / Material 3 Expressive wavy seekbar.
 * - Unconditional infinite transition + draw-phase-only reads (0 recompositions per frame).
 * - Smoothly flattens wave when paused via animated amplitude.
 * - Local drag fraction + throttled seek commits + thumb morph + optional floating time pill.
 */
@Composable
fun WavySeekbar(
    progress: Float,
    isPlaying: Boolean,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    progressProvider: (() -> Float)? = null,
    onScrubbingChange: ((isScrubbing: Boolean, fraction: Float) -> Unit)? = null,
    tooltipFormatter: ((Float) -> String)? = null
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f)
    val onPrimaryColor = MaterialTheme.colorScheme.onPrimary
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current

    // M3 Expressive Thick Split Seekbar (zero idle infinite loop = cooler & smoother 120Hz)

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(progress.coerceIn(0f, 1f)) }
    var lastSeekEmitMs by remember { mutableLongStateOf(0L) }
    var barWidthPx by remember { mutableIntStateOf(0) }

    val thumbMorphState = animateFloatAsState(
        targetValue = if (isDragging) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium),
        label = "thumbMorph"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { barWidthPx = it.width }
    ) {
        if (tooltipFormatter != null) {
            AnimatedVisibility(
                visible = isDragging,
                enter = fadeIn(tween(110)) + scaleIn(
                    initialScale = 0.8f,
                    animationSpec = spring(dampingRatio = 0.68f, stiffness = Spring.StiffnessMedium)
                ),
                exit = fadeOut(tween(120)) + scaleOut(targetScale = 0.85f),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(y = (-28).dp)
                    .graphicsLayer {
                        val frac = dragFraction.coerceIn(0f, 1f)
                        val maxX = (barWidthPx - size.width).coerceAtLeast(0f)
                        val targetX = (frac * barWidthPx - size.width / 2f).coerceIn(0f, maxX)
                        translationX = targetX
                    }
            ) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(activeColor)
                        .padding(horizontal = 9.dp, vertical = 3.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tooltipFormatter(dragFraction),
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                            fontSize = 11.sp
                        ),
                        color = onPrimaryColor,
                        maxLines = 1
                    )
                }
            }
        }

        val currentOnSeek by rememberUpdatedState(onSeek)
        val currentOnScrubbingChange by rememberUpdatedState(onScrubbingChange)
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(32.dp)
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        if (size.width > 0) {
                            val frac = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentOnSeek(frac)
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            val frac = if (size.width > 0) {
                                (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                            dragFraction = frac
                            lastSeekEmitMs = SystemClock.uptimeMillis()
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentOnScrubbingChange?.invoke(true, frac)
                        },
                        onDragEnd = {
                            val finalFrac = dragFraction
                            isDragging = false
                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentOnScrubbingChange?.invoke(false, finalFrac)
                            currentOnSeek(finalFrac)
                        },
                        onDragCancel = {
                            isDragging = false
                            currentOnScrubbingChange?.invoke(false, dragFraction)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            if (size.width > 0) {
                                val frac = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                dragFraction = frac
                                currentOnScrubbingChange?.invoke(true, frac)
                                val now = SystemClock.uptimeMillis()
                                if (now - lastSeekEmitMs >= 120L) {
                                    lastSeekEmitMs = now
                                    currentOnSeek(frac)
                                }
                            }
                        }
                    )
                }
        ) {
            val w = size.width
            val cy = size.height / 2f
            val liveFrac = if (isDragging) {
                dragFraction
            } else {
                (progressProvider?.invoke() ?: progress).coerceIn(0f, 1f)
            }
            val thumbT = thumbMorphState.value
            val playedX = w * liveFrac
            val trackH = with(density) { lerp(7f, 9f, thumbT).dp.toPx() }
            val trackR = trackH / 2f
            val thumbW = with(density) { lerp(4.5f, 6f, thumbT).dp.toPx() }
            val thumbH = with(density) { lerp(20f, 26f, thumbT).dp.toPx() }
            val gapPx = with(density) { lerp(5f, 6.5f, thumbT).dp.toPx() }
            val thumbCenterX = playedX.coerceIn(thumbW / 2f, (w - thumbW / 2f).coerceAtLeast(thumbW / 2f))

            // Left played chunky rounded bar (with clean split gap before thumb)
            val leftEnd = (thumbCenterX - thumbW / 2f - gapPx).coerceAtLeast(0f)
            if (leftEnd > 1f) {
                drawRoundRect(
                    color = activeColor,
                    topLeft = Offset(0f, cy - trackH / 2f),
                    size = Size(leftEnd, trackH),
                    cornerRadius = CornerRadius(trackR, trackR)
                )
            }

            // Right unplayed chunky rounded bar (with clean split gap after thumb)
            val rightStart = (thumbCenterX + thumbW / 2f + gapPx).coerceAtMost(w)
            if (w - rightStart > 1f) {
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(rightStart, cy - trackH / 2f),
                    size = Size(w - rightStart, trackH),
                    cornerRadius = CornerRadius(trackR, trackR)
                )
            }

            // Soft drag glow behind thumb
            if (thumbT > 0.01f) {
                drawCircle(
                    color = activeColor.copy(alpha = 0.22f * thumbT),
                    radius = with(density) { lerp(9f, 16f, thumbT).dp.toPx() },
                    center = Offset(thumbCenterX, cy)
                )
            }

            // Crisp M3 Expressive vertical capsule thumb
            drawRoundRect(
                color = activeColor,
                topLeft = Offset(thumbCenterX - thumbW / 2f, cy - thumbH / 2f),
                size = Size(thumbW, thumbH),
                cornerRadius = CornerRadius(thumbW / 2f, thumbW / 2f)
            )
        }
    }
}

/**
 * Morphing M3 Expressive Play/Pause button:
 * Rounded squircle when playing -> full circle when paused.
 * Pure draw-phase corner morph + spring press bounce (zero shape allocations per frame).
 */
@Composable
fun MorphingPlayPauseButton(
    isPlaying: Boolean,
    onClick: () -> Unit,
    size: Dp = 52.dp,
    iconSize: Dp = 24.dp,
    playingCorner: Dp = 16.dp,
    showHalo: Boolean = true,
    playingWidthBonus: Dp = 0.dp,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val onPrimaryColor = MaterialTheme.colorScheme.onPrimary

    val interactionSource = remember { MutableInteractionSource() }
    val pressScaleState = rememberBouncyScale(interactionSource, pressedScale = 0.92f)
    val morphState = animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.68f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "morphCornerFraction"
    )
    val animatedWidth by androidx.compose.animation.core.animateDpAsState(
        targetValue = if (isPlaying) size + playingWidthBonus else size,
        animationSpec = spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "morphPlayWidth"
    )
    // Ambient breathing halo runs strictly while playing (zero idle frames when paused)
    val haloPulse: Float = if (isPlaying && showHalo) {
        val haloTransition = rememberInfiniteTransition(label = "playHalo")
        haloTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "playHaloVal"
        ).value
    } else {
        0f
    }

    Box(
        modifier = modifier
            .width(animatedWidth)
            .height(size)
            .graphicsLayer {
                val s = pressScaleState.value
                scaleX = s
                scaleY = s
            }
            .drawBehind {
                val fullRadius = this.size.minDimension / 2f
                val targetCorner = playingCorner.toPx()
                val r = lerp(fullRadius, targetCorner, morphState.value)

                if (showHalo && morphState.value > 0.05f) {
                    val expandPx = lerp(2f, 5f, haloPulse).dp.toPx() * morphState.value
                    val haloAlpha = lerp(0.08f, 0.20f, haloPulse) * morphState.value
                    drawRoundRect(
                        color = primaryColor.copy(alpha = haloAlpha),
                        topLeft = Offset(-expandPx, -expandPx),
                        size = Size(this.size.width + expandPx * 2f, this.size.height + expandPx * 2f),
                        cornerRadius = CornerRadius(r + expandPx, r + expandPx)
                    )
                }

                drawRoundRect(
                    color = primaryColor,
                    cornerRadius = CornerRadius(r, r)
                )
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button
            ) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = isPlaying,
            transitionSpec = {
                (fadeIn(tween(120)) + scaleIn(
                    initialScale = 0.7f,
                    animationSpec = spring(
                        dampingRatio = 0.6f,
                        stiffness = Spring.StiffnessMedium
                    )
                )) togetherWith (fadeOut(tween(90)) + scaleOut(targetScale = 0.7f))
            },
            label = "morphIcon"
        ) { playing ->
            Icon(
                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (playing) "Pause" else "Play",
                tint = onPrimaryColor,
                modifier = Modifier
                    .size(iconSize)
                    .offset(x = if (playing) 0.dp else 1.5.dp)
            )
        }
    }
}


/**
 * Butter-smooth same-window GPU bottom sheet.
 * Avoids Android Dialog Window allocation & SurfaceFlinger layer hitches from stock ModalBottomSheet.
 * All slide/scrim/drag animations run strictly in graphicsLayer with VelocityTracker fling handoff.
 */
@Composable
fun InWindowBottomSheet(
    onDismiss: () -> Unit,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh,
    scrimAlpha: Float = 0.48f,
    content: @Composable ColumnScope.(requestDismiss: () -> Unit) -> Unit
) {
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(1f) } // 1f = hidden below, 0f = fully open
    var sheetHeightPx by remember { mutableFloatStateOf(1600f) }
    var isDismissing by remember { mutableStateOf(false) }

    fun animateDismiss() {
        if (isDismissing) return
        isDismissing = true
        scope.launch {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 200)
            )
            onDismiss()
        }
    }

    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 0f,
            animationSpec = spring(
                dampingRatio = 0.86f,
                stiffness = Spring.StiffnessMediumLow
            )
        )
    }

    BackHandler(enabled = !isDismissing) {
        animateDismiss()
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Scrim overlay (GPU alpha only)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = (1f - progress.value).coerceIn(0f, 1f) * scrimAlpha
                }
                .background(Color.Black)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { animateDismiss() }
                )
        )

        // Sheet container sliding strictly in graphicsLayer
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .onSizeChanged { if (it.height > 0) sheetHeightPx = it.height.toFloat() }
                .graphicsLayer {
                    translationY = progress.value * sheetHeightPx
                }
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(containerColor)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                )
        ) {
            // Drag handle zone with 1:1 VelocityTracker swipe-down dismiss
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        val velocityTracker = VelocityTracker()
                        detectVerticalDragGestures(
                            onDragStart = {
                                velocityTracker.resetTracking()
                            },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                if (!isDismissing && sheetHeightPx > 0f) {
                                    val next = (progress.value + (dragAmount / sheetHeightPx)).coerceIn(0f, 1f)
                                    scope.launch { progress.snapTo(next) }
                                }
                            },
                            onDragEnd = {
                                val velocityY = velocityTracker.calculateVelocity().y
                                if (progress.value > 0.28f || velocityY > 1200f) {
                                    animateDismiss()
                                } else {
                                    scope.launch {
                                        progress.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = 0.86f,
                                                stiffness = Spring.StiffnessMediumLow
                                            )
                                        )
                                    }
                                }
                            },
                            onDragCancel = {
                                scope.launch {
                                    progress.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = 0.86f,
                                            stiffness = Spring.StiffnessMediumLow
                                        )
                                    )
                                }
                            }
                        )
                    }
                    .padding(top = 12.dp, bottom = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(36.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.34f))
                )
            }

            content { animateDismiss() }
        }
    }
}
