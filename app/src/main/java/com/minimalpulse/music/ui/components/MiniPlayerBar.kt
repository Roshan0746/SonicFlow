package com.minimalpulse.music.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.minimalpulse.music.core.util.ArtworkHdResolver
import com.minimalpulse.music.domain.model.PlayerUiState
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild
import kotlinx.coroutines.launch
import kotlin.math.abs

private fun formatMiniTime(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1000L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return "$min:${sec.toString().padStart(2, '0')}"
}

/**
 * Concept A — Floating Glass Dock Mini-Player:
 * - Crisp 24dp frosted card with solid backing (zero text bleed-through over Home cards)
 * - Clean 46dp rounded-square album art (HD cached via ArtworkHdResolver)
 * - Dedicated slide-only seek row with live left/right tabular timestamps (taps ignored)
 * - Smooth zero-bounce 120Hz micro-animations
 */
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
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val rawProgress = if (state.durationMs > 0L) {
        (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val smoothProgress = remember { Animatable(rawProgress) }
    LaunchedEffect(track?.id) {
        smoothProgress.snapTo(rawProgress)
    }
    LaunchedEffect(rawProgress, state.isPlaying) {
        val diff = abs(rawProgress - smoothProgress.value)
        if (diff > 0.05f || !state.isPlaying) {
            smoothProgress.snapTo(rawProgress)
        } else {
            smoothProgress.animateTo(
                targetValue = rawProgress,
                animationSpec = tween(durationMillis = 480, easing = LinearEasing)
            )
        }
    }

    AnimatedVisibility(
        visible = visible && track != null,
        enter = slideInVertically(
            initialOffsetY = { it / 2 },
            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
        ) + fadeIn(tween(180)),
        exit = slideOutVertically(
            targetOffsetY = { it / 2 },
            animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)
        ) + fadeOut(tween(150)),
        modifier = modifier
    ) {
        if (track == null) return@AnimatedVisibility

        val cardShape = RoundedCornerShape(24.dp)
        val swipeX = remember { Animatable(0f) }
        var isMiniSliding by remember { mutableStateOf(false) }
        var miniSlideFraction by remember { mutableFloatStateOf(rawProgress) }
        var miniBarWidthPx by remember { mutableFloatStateOf(1f) }

        val activeSeekFrac = if (isMiniSliding) miniSlideFraction else smoothProgress.value.coerceIn(0f, 1f)
        val displayPositionMs = if (isMiniSliding && state.durationMs > 0L) {
            (miniSlideFraction * state.durationMs).toLong().coerceIn(0L, state.durationMs)
        } else {
            state.positionMs
        }

        val surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh
        val primaryColor = MaterialTheme.colorScheme.primary
        val trackBgColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f)
        val hdArtUrl = remember(track.id, track.artworkUrl) {
            ArtworkHdResolver.getCachedHdUrl(context, track.id)
                ?: ArtworkHdResolver.upgradeExistingUrl(track.artworkUrl)
        }

        val hazeModifier = if (hazeState != null) {
            Modifier.hazeChild(state = hazeState) {
                backgroundColor = surfaceColor.copy(alpha = 0.78f)
                tints = listOf(HazeTint(surfaceColor.copy(alpha = 0.86f)))
                blurRadius = 24.dp
                noiseFactor = 0.03f
                fallbackTint = HazeTint(surfaceColor.copy(alpha = 0.94f))
            }
        } else {
            Modifier
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .graphicsLayer {
                    translationX = swipeX.value
                }
                .shadow(
                    elevation = 14.dp,
                    shape = cardShape,
                    clip = false,
                    ambientColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.24f),
                    spotColor = MaterialTheme.colorScheme.scrim.copy(alpha = 0.24f)
                )
                .clip(cardShape)
                .then(hazeModifier)
                .background(surfaceColor.copy(alpha = if (hazeState != null) 0.92f else 0.97f))
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f),
                    shape = cardShape
                )
                .pointerInput(track.id) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val dx = swipeX.value
                            if (dx < -96f) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSkipNext()
                            } else if (dx > 96f) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSkipPrevious()
                            }
                            scope.launch {
                                swipeX.animateTo(
                                    targetValue = 0f,
                                    animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing)
                                )
                            }
                        },
                        onDragCancel = {
                            scope.launch {
                                swipeX.animateTo(
                                    targetValue = 0f,
                                    animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing)
                                )
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            val next = (swipeX.value + dragAmount * 0.65f).coerceIn(-140f, 140f)
                            scope.launch { swipeX.snapTo(next) }
                        }
                    )
                }
                .padding(start = 11.dp, end = 11.dp, top = 10.dp, bottom = 7.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // Top Row: Rounded-square HD Art + Title/Artist + Queue + Play/Pause
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onExpand() },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(13.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .border(
                            width = 0.75.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
                            shape = RoundedCornerShape(13.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (!hdArtUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = remember(hdArtUrl) {
                                ImageRequest.Builder(context)
                                    .data(hdArtUrl)
                                    .crossfade(180)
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
                            tint = primaryColor.copy(alpha = 0.7f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                AnimatedContent(
                    targetState = track,
                    transitionSpec = {
                        (fadeIn(tween(180)) + slideInHorizontally(tween(200, easing = FastOutSlowInEasing)) { it / 6 })
                            .togetherWith(fadeOut(tween(120)) + slideOutHorizontally(tween(160)) { -it / 6 })
                    },
                    label = "miniTrackInfo",
                    modifier = Modifier.weight(1f)
                ) { cur ->
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = cur.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = cur.artist,
                            style = MaterialTheme.typography.bodySmall,
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = onOpenQueue,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = "Queue",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }

                MorphingPlayPauseButton(
                    isPlaying = state.isPlaying,
                    onClick = onTogglePlayPause,
                    size = 42.dp,
                    iconSize = 22.dp,
                    playingCorner = 13.dp
                )
            }

            // Bottom Row: Left Timestamp + Dedicated Slide-Only Seek Track + Right Timestamp
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = formatMiniTime(displayPositionMs),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isMiniSliding) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    modifier = Modifier.widthIn(min = 28.dp),
                    maxLines = 1
                )

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(18.dp)
                        .onSizeChanged { if (it.width > 0) miniBarWidthPx = it.width.toFloat() }
                        .pointerInput(state.durationMs) {
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    isMiniSliding = true
                                    miniSlideFraction = (offset.x / miniBarWidthPx.coerceAtLeast(1f)).coerceIn(0f, 1f)
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
                        }
                        drawCircle(
                            color = primaryColor,
                            radius = if (isMiniSliding) 6.5.dp.toPx() else 4.dp.toPx(),
                            center = Offset(w * p, cy)
                        )
                    }
                }

                Text(
                    text = formatMiniTime(state.durationMs),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    modifier = Modifier.widthIn(min = 28.dp),
                    maxLines = 1
                )
            }
        }
    }
}
