package com.minimalpulse.music.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.minimalpulse.music.domain.model.PlayerUiState
import com.minimalpulse.music.ui.theme.LocalAmbientColors
import com.minimalpulse.music.ui.theme.LocalIsDarkTheme
import com.minimalpulse.music.ui.theme.PixelShapes
import kotlin.math.abs

@Composable
fun MiniPlayerBar(
    state: PlayerUiState,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onOpenQueue: () -> Unit,
    modifier: Modifier = Modifier,
    visible: Boolean = state.currentTrack != null
) {
    val track = state.currentTrack
    val context = LocalContext.current
    val ambient = LocalAmbientColors.current
    val isDark = LocalIsDarkTheme.current
    val rawProgress = if (state.durationMs > 0L) {
        (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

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
            animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
        ) { it } + fadeIn(tween(180)),
        exit = slideOutVertically(
            animationSpec = spring(dampingRatio = 0.90f, stiffness = Spring.StiffnessMedium)
        ) { it } + fadeOut(tween(140)),
        modifier = modifier
    ) {
        if (track == null) return@AnimatedVisibility

        val accentColor = ambient.accent
        val trackBgColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)
        val capsuleShape = RoundedCornerShape(20.dp)
        val glassBg = if (isDark) {
            Color(0xFF16151E).copy(alpha = 0.88f)
        } else {
            Color.White.copy(alpha = 0.92f)
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .shadow(
                    elevation = if (isDark) 16.dp else 10.dp,
                    shape = capsuleShape,
                    ambientColor = Color.Black.copy(alpha = 0.45f),
                    spotColor = Color.Black.copy(alpha = 0.45f)
                )
                .clip(capsuleShape)
                .background(glassBg)
                .border(1.dp, ambient.glassBorder, capsuleShape)
                .bouncyPress(scale = 0.985f, onClick = onExpand)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .padding(horizontal = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    if (!track.artworkUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = remember(track.artworkUrl) {
                                ImageRequest.Builder(context)
                                    .data(track.artworkUrl)
                                    .crossfade(240)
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
                            tint = accentColor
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
                                .background(Color.Black.copy(alpha = 0.44f)),
                            contentAlignment = Alignment.Center
                        ) {
                            ExpressiveEqBars(
                                isPlaying = state.isPlaying,
                                color = Color.White,
                                barWidth = 2.5.dp,
                                barSpacing = 2.dp,
                                maxHeight = 14.dp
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
                            fontSize = 13.5.sp,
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
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Box(
                    modifier = Modifier
                        .size(38.dp)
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
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }

                Spacer(modifier = Modifier.width(2.dp))

                MorphingPlayPauseButton(
                    isPlaying = state.isPlaying,
                    onClick = onTogglePlayPause,
                    size = 40.dp,
                    iconSize = 20.dp,
                    playingCorner = 12.dp
                )
            }

            // Draw-phase hairline progress bar
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
            ) {
                val cy = size.height / 2f
                val w = size.width
                val p = smoothProgress.value.coerceIn(0f, 1f)
                drawLine(
                    color = trackBgColor,
                    start = Offset(0f, cy),
                    end = Offset(w, cy),
                    strokeWidth = size.height,
                    cap = StrokeCap.Butt
                )
                if (p > 0f) {
                    drawLine(
                        color = accentColor,
                        start = Offset(0f, cy),
                        end = Offset(w * p, cy),
                        strokeWidth = size.height,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}
