package com.minimalpulse.music.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.minimalpulse.music.domain.model.PlayerUiState
import com.minimalpulse.music.ui.theme.PixelShapes
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild
import kotlin.math.abs

@Composable
fun MiniPlayerBar(
    state: PlayerUiState,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onOpenQueue: () -> Unit,
    onSkipNext: () -> Unit = {},
    onSkipPrevious: () -> Unit = {},
    onSeekTo: (Long) -> Unit = {},
    modifier: Modifier = Modifier,
    visible: Boolean = state.currentTrack != null,
    hazeState: HazeState? = null
) {
    val track = state.currentTrack
    val context = LocalContext.current
    val rawProgress = if (state.durationMs > 0L) {
        (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    // Smooth linear progress; snap immediately on track change or seek jumps (> 5%)
    val smoothProgress = remember { Animatable(rawProgress) }
    LaunchedEffect(track?.id) {
        smoothProgress.snapTo(rawProgress)
    }
    LaunchedEffect(rawProgress) {
        val delta = rawProgress - smoothProgress.value
        if (delta < 0f || abs(delta) > 0.05f) {
            smoothProgress.snapTo(rawProgress)
        } else {
            smoothProgress.animateTo(
                targetValue = rawProgress,
                animationSpec = tween(durationMillis = 250, easing = LinearEasing)
            )
        }
    }

    AnimatedVisibility(
        visible = visible && track != null,
        enter = slideInVertically(
            animationSpec = spring(dampingRatio = 1.0f, stiffness = Spring.StiffnessMediumLow)
        ) { it } + fadeIn(tween(180)),
        exit = slideOutVertically(
            animationSpec = spring(dampingRatio = 1.0f, stiffness = Spring.StiffnessMedium)
        ) { it } + fadeOut(tween(140)),
        modifier = modifier
    ) {
        if (track == null) return@AnimatedVisibility

        val primaryColor = MaterialTheme.colorScheme.primary
        val trackBgColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
        val miniGlassBg = MaterialTheme.colorScheme.surfaceContainerHigh
        val miniGlassBorder = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.52f)
        val vinylSpinAngle = if (state.isPlaying) {
            val inf = rememberInfiniteTransition(label = "miniVinylSpin")
            inf.animateFloat(
                initialValue = 0f,
                targetValue = 360f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 12000, easing = LinearEasing),
                    repeatMode = RepeatMode.Restart
                ),
                label = "miniVinylAngle"
            ).value
        } else {
            0f
        }

        val haptics = LocalHapticFeedback.current
        val scope = rememberCoroutineScope()
        val dragOffsetX = remember { Animatable(0f) }
        val density = LocalDensity.current
        val swipeThresholdPx = with(density) { 64.dp.toPx() }
        val expandThresholdPx = with(density) { 40.dp.toPx() }
        var triggeredHaptic by remember { mutableStateOf(false) }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .graphicsLayer {
                    translationX = dragOffsetX.value
                }
                .pointerInput(track.id) {
                    var totalDx = 0f
                    var totalDy = 0f
                    detectDragGestures(
                        onDragStart = {
                            totalDx = 0f
                            totalDy = 0f
                            triggeredHaptic = false
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            totalDx += dragAmount.x
                            totalDy += dragAmount.y
                            if (kotlin.math.abs(totalDx) >= kotlin.math.abs(totalDy)) {
                                val clamped = (totalDx * 0.65f).coerceIn(-160f, 160f)
                                scope.launch { dragOffsetX.snapTo(clamped) }
                                if (!triggeredHaptic && kotlin.math.abs(totalDx) >= swipeThresholdPx) {
                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    triggeredHaptic = true
                                }
                            }
                        },
                        onDragEnd = {
                            when {
                                totalDy <= -expandThresholdPx && kotlin.math.abs(totalDy) > kotlin.math.abs(totalDx) -> {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onExpand()
                                }
                                totalDx <= -swipeThresholdPx -> {
                                    onSkipNext()
                                }
                                totalDx >= swipeThresholdPx -> {
                                    onSkipPrevious()
                                }
                            }
                            scope.launch {
                                dragOffsetX.animateTo(
                                    0f,
                                    spring(dampingRatio = 1.0f, stiffness = Spring.StiffnessMedium)
                                )
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                dragOffsetX.animateTo(
                                    0f,
                                    spring(dampingRatio = 1.0f, stiffness = Spring.StiffnessMedium)
                                )
                            }
                        }
                    )
                }
                .clip(CircleShape)
                .then(
                    if (hazeState != null) {
                        Modifier.hazeChild(state = hazeState) {
                            backgroundColor = miniGlassBg
                            tints = listOf(HazeTint(miniGlassBg.copy(alpha = 0.94f)))
                            blurRadius = 14.dp
                            noiseFactor = 0.02f
                            fallbackTint = HazeTint(miniGlassBg.copy(alpha = 0.97f))
                        }
                    } else {
                        Modifier.background(miniGlassBg.copy(alpha = 0.97f))
                    }
                )
                .border(
                    width = 1.dp,
                    color = miniGlassBorder,
                    shape = CircleShape
                )
                .bouncyPress(scale = 0.98f, onClick = onExpand)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(62.dp)
                    .padding(start = 9.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .graphicsLayer { rotationZ = vinylSpinAngle }
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .border(1.5.dp, Color.White.copy(alpha = 0.14f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    if (!track.artworkUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = remember(track.artworkUrl) {
                                ImageRequest.Builder(context)
                                    .data(com.minimalpulse.music.core.util.ArtworkHdResolver.getCachedHdUrl(context, track.id) ?: com.minimalpulse.music.core.util.ArtworkHdResolver.upgradeExistingUrl(track.artworkUrl))
                                    .crossfade(260)
                                    .build()
                            },
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    androidx.compose.animation.AnimatedVisibility(
                        visible = state.isPlaying,
                        enter = fadeIn(tween(180)),
                        exit = fadeOut(tween(160))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.42f)),
                            contentAlignment = Alignment.Center
                        ) {
                            ExpressiveEqBars(
                                isPlaying = state.isPlaying,
                                color = Color.White,
                                barWidth = 3.dp,
                                barSpacing = 2.5.dp,
                                maxHeight = 16.dp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    AnimatedContent(
                        targetState = track.title,
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                        label = "miniTitleCrossfade"
                    ) { title ->
                        Text(
                            text = title,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = if (state.isPlaying) {
                                Modifier
                                    .horizontalFadeEdge(10.dp)
                                    .basicMarquee(
                                        iterations = Int.MAX_VALUE,
                                        initialDelayMillis = 1200,
                                        repeatDelayMillis = 2200,
                                        velocity = 36.dp
                                    )
                            } else {
                                Modifier
                            }
                        )
                    }
                    Text(
                        text = track.artist,
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(PixelShapes.MediumCard)
                        .bouncyPress(
                            scale = 0.90f,
                            haptic = HapticFeedbackType.TextHandleMove,
                            onClick = onOpenQueue
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = "Queue",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                MorphingPlayPauseButton(
                    isPlaying = state.isPlaying,
                    onClick = onTogglePlayPause,
                    size = 42.dp,
                    iconSize = 22.dp,
                    playingCorner = 14.dp
                )
            }

            // Dedicated slide-only seek bar (single taps are ignored so opening Now Playing stays safe)
            var isMiniSliding by remember { mutableStateOf(false) }
            var miniSlideFraction by remember { mutableFloatStateOf(rawProgress) }
            var miniBarWidthPx by remember { mutableFloatStateOf(1f) }
            val activeSeekFrac = if (isMiniSliding) miniSlideFraction else smoothProgress.value.coerceIn(0f, 1f)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 2.dp)
                    .height(18.dp)
                    .onSizeChanged { if (it.width > 0) miniBarWidthPx = it.width.toFloat() }
                    .pointerInput(state.durationMs) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                isMiniSliding = true
                                miniSlideFraction = (offset.x / miniBarWidthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                            },
                            onDragEnd = {
                                if (isMiniSliding && state.durationMs > 0L) {
                                    onSeekTo((miniSlideFraction * state.durationMs).toLong().coerceIn(0L, state.durationMs))
                                }
                                isMiniSliding = false
                            },
                            onDragCancel = {
                                isMiniSliding = false
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                miniSlideFraction = (change.position.x / miniBarWidthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (isMiniSliding) 6.dp else 4.dp)
                ) {
                    val cy = size.height / 2f
                    val w = size.width
                    val p = activeSeekFrac.coerceIn(0f, 1f)
                    drawLine(
                        color = trackBgColor,
                        start = Offset(0f, cy),
                        end = Offset(w, cy),
                        strokeWidth = size.height,
                        cap = StrokeCap.Round
                    )
                    if (p > 0f) {
                        drawLine(
                            color = primaryColor,
                            start = Offset(0f, cy),
                            end = Offset(w * p, cy),
                            strokeWidth = size.height,
                            cap = StrokeCap.Round
                        )
                        drawCircle(
                            color = primaryColor,
                            radius = if (isMiniSliding) 6.5.dp.toPx() else 4.dp.toPx(),
                            center = Offset(w * p, cy)
                        )
                    }
                }
            }
        }
    }
}
