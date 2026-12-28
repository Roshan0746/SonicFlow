package com.minimalpulse.music.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.CircularProgressIndicator
import com.minimalpulse.music.domain.model.DownloadStatus
import com.minimalpulse.music.domain.model.Track
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.launch
import kotlin.math.abs
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.minimalpulse.music.domain.model.PlayerUiState
import com.minimalpulse.music.domain.model.RepeatMode

@Composable
fun NowPlayingSheet(
    state: PlayerUiState,
    liveTrack: Track? = state.currentTrack,
    autoSave30sEnabled: Boolean = true,
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenSuggestions: () -> Unit = {},
    onAddToPlaylist: () -> Unit = {},
    onDownloadClick: () -> Unit = {}
) {
    val track = state.currentTrack ?: return
    val displayTrack = liveTrack ?: track
    val isDownloading = !displayTrack.isLocal && (
        displayTrack.downloadStatus == DownloadStatus.QUEUED ||
            displayTrack.downloadStatus == DownloadStatus.DOWNLOADING
    )
    val isDownloaded = displayTrack.isDownloaded || displayTrack.downloadStatus == DownloadStatus.DOWNLOADED
    val downloadPct = (displayTrack.downloadProgress * 100f).toInt().coerceIn(0, 100)
    var dragAccumulated by remember { mutableFloatStateOf(0f) }

    BackHandler(enabled = true, onBack = onCollapse)

    val artScale by animateFloatAsState(
        targetValue = if (state.isPlaying) 1.0f else 0.90f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "pixelArtScale"
    )
    val durationMs = state.durationMs.coerceAtLeast(1L)
    val progress = (state.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (dragAccumulated > 140f) onCollapse()
                        dragAccumulated = 0f
                    },
                    onDragCancel = { dragAccumulated = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        if (dragAmount > 0f) dragAccumulated += dragAmount
                    }
                )
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable(onClick = onCollapse),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Collapse",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "NOW PLAYING",
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val npStatus = if (state.sleepRemainingSec > 0) {
                        "Sleep in ${formatTime(state.sleepRemainingSec * 1000L)}"
                    } else if (isDownloading) {
                        if (downloadPct > 0) "Saving offline $downloadPct%…" else "Saving offline…"
                    } else if (state.isBuffering) {
                        "Buffering audio…"
                    } else if (isDownloaded) {
                        "Offline • Ready"
                    } else {
                        "Pixel Player • Stream"
                    }
                    if (state.isBuffering || isDownloading || !isDownloaded) {
                        ShimmerText(
                            text = npStatus,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            baseColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.72f),
                            highlightColor = MaterialTheme.colorScheme.primary,
                            durationMillis = 2400
                        )
                    } else {
                        Text(
                            text = npStatus,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable(onClick = onOpenQueue),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.QueueMusic,
                        contentDescription = "Queue",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            // Subtle top gesture hint: swipe down on art for Taste Suggestions
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onOpenSuggestions)
                    .padding(horizontal = 10.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Suggestions",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = "Suggestions",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))

            // Expressive Rounded Album Art with 120Hz Bouncy Swipe Left/Right to Skip
            val haptics = LocalHapticFeedback.current
            val swipeScope = rememberCoroutineScope()
            val swipeOffsetX = remember { Animatable(0f) }
            val dragFactor = (abs(swipeOffsetX.value) / 600f).coerceIn(0f, 1f)
            val bounceScale = artScale * (1f - dragFactor * 0.08f)
            val tiltDeg = (swipeOffsetX.value / 48f).coerceIn(-10f, 10f)

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .graphicsLayer {
                        translationX = swipeOffsetX.value
                        rotationZ = tiltDeg
                        scaleX = bounceScale
                        scaleY = bounceScale
                        alpha = 1f - dragFactor * 0.25f
                    }
                    .pointerInput(track.id) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                val current = swipeOffsetX.value
                                val threshold = size.width * 0.22f
                                if (current <= -threshold) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    swipeScope.launch {
                                        swipeOffsetX.animateTo(
                                            targetValue = -size.width * 1.1f,
                                            animationSpec = spring(stiffness = Spring.StiffnessMedium)
                                        )
                                        onSkipNext()
                                        swipeOffsetX.snapTo(size.width * 0.45f)
                                        swipeOffsetX.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessMediumLow
                                            )
                                        )
                                    }
                                } else if (current >= threshold) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    swipeScope.launch {
                                        swipeOffsetX.animateTo(
                                            targetValue = size.width * 1.1f,
                                            animationSpec = spring(stiffness = Spring.StiffnessMedium)
                                        )
                                        onSkipPrevious()
                                        swipeOffsetX.snapTo(-size.width * 0.45f)
                                        swipeOffsetX.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessMediumLow
                                            )
                                        )
                                    }
                                } else {
                                    swipeScope.launch {
                                        swipeOffsetX.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                                stiffness = Spring.StiffnessMediumLow
                                            )
                                        )
                                    }
                                }
                            },
                            onDragCancel = {
                                swipeScope.launch {
                                    swipeOffsetX.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessMediumLow
                                        )
                                    )
                                }
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                swipeScope.launch {
                                    swipeOffsetX.snapTo(swipeOffsetX.value + dragAmount)
                                }
                            }
                        )
                    }
                    .pointerInput(track.id + "_vert") {
                        var vertSum = 0f
                        detectVerticalDragGestures(
                            onDragEnd = {
                                if (vertSum > 110f) onOpenSuggestions()
                                else if (vertSum < -110f) onOpenQueue()
                                vertSum = 0f
                            },
                            onDragCancel = { vertSum = 0f },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                vertSum += dragAmount
                            }
                        )
                    }
                    .shadow(20.dp, RoundedCornerShape(34.dp))
                    .clip(RoundedCornerShape(34.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (!track.artworkUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = track.artworkUrl,
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(72.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            // Subtle bottom gesture hint: swipe up on art for Queue
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onOpenQueue)
                    .padding(horizontal = 10.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = "Queue",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = "Queue",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            // Track Info + quick Add to Playlist
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.4).sp,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = track.artist,
                        fontSize = 15.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!displayTrack.isLocal) {
                    NowPlayingOfflineCircle(
                        downloadStatus = displayTrack.downloadStatus,
                        downloadProgress = displayTrack.downloadProgress,
                        positionMs = state.positionMs,
                        autoSave30sEnabled = autoSave30sEnabled,
                        onClick = onDownloadClick
                    )
                }
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable(onClick = onAddToPlaylist),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        contentDescription = "Add to playlist",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Signature Pixel Wavy Seekbar
            WavySeekbar(
                progress = progress,
                isPlaying = state.isPlaying,
                onSeek = { frac -> onSeekTo((frac * durationMs).toLong()) }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatTime(state.positionMs),
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = formatTime(state.durationMs),
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // M3 Expressive Chunky 5-Button Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (state.shuffleEnabled) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                        .clickable(onClick = onToggleShuffle),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = "Shuffle",
                        tint = if (state.shuffleEnabled) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurface
                    )
                }

                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .clickable(onClick = onSkipPrevious),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous",
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(30.dp)
                    )
                }

                MorphingPlayPauseButton(
                    isPlaying = state.isPlaying,
                    onClick = onTogglePlayPause,
                    size = 78.dp,
                    iconSize = 36.dp,
                    playingCorner = 26.dp
                )

                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .clickable(onClick = onSkipNext),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next",
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(30.dp)
                    )
                }

                val repeatActive = state.repeatMode != RepeatMode.OFF
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (repeatActive) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant
                        )
                        .clickable(onClick = onCycleRepeat),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (state.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        contentDescription = "Repeat",
                        tint = if (repeatActive) MaterialTheme.colorScheme.onPrimaryContainer
                        else MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L)) / 1000L
    val minutes = totalSec / 60L
    val seconds = totalSec % 60L
    return "%d:%02d".format(minutes, seconds)
}


@Composable
private fun NowPlayingOfflineCircle(
    downloadStatus: DownloadStatus,
    downloadProgress: Float,
    positionMs: Long,
    autoSave30sEnabled: Boolean,
    onClick: () -> Unit
) {
    val downloadPct = (downloadProgress * 100f).toInt().coerceIn(0, 100)
    val animatedDownloadProgress by animateFloatAsState(
        targetValue = downloadProgress.coerceIn(0.05f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "npDownloadProgress"
    )
    val autoWaitProgress = (positionMs.toFloat() / 30_000f).coerceIn(0f, 1f)
    val animatedWaitProgress by animateFloatAsState(
        targetValue = autoWaitProgress,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "npAutoWaitProgress"
    )

    val visualState = when (downloadStatus) {
        DownloadStatus.DOWNLOADED -> 2
        DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING -> 1
        DownloadStatus.NOT_DOWNLOADED, DownloadStatus.FAILED -> 0
    }

    AnimatedContent(
        targetState = visualState,
        transitionSpec = {
            (fadeIn() + scaleIn(
                initialScale = 0.72f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )) togetherWith (fadeOut() + scaleOut(targetScale = 0.72f))
        },
        label = "npOfflineBadgeTransition"
    ) { state ->
        when (state) {
            2 -> {
                // Saved offline checkmark badge
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f))
                        .clickable(onClick = onClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Saved offline",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            1 -> {
                // Live circular download animation + percentage
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                        .clickable(onClick = onClick),
                    contentAlignment = Alignment.Center
                ) {
                    if (downloadPct > 0) {
                        CircularProgressIndicator(
                            progress = { animatedDownloadProgress },
                            modifier = Modifier.size(28.dp),
                            strokeWidth = 2.6.dp,
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                        )
                        Text(
                            text = "$downloadPct",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1
                        )
                    } else {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.4.dp,
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                        )
                    }
                }
            }
            else -> {
                if (!autoSave30sEnabled) {
                    // Compact tiny download button when Auto-Download is OFF
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f))
                            .clickable(onClick = onClick),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Download offline",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                } else {
                    // Subtle 30s auto-save countdown ring (tappable for instant download)
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                            .clickable(onClick = onClick),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            progress = { animatedWaitProgress },
                            modifier = Modifier.size(26.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                            trackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.16f)
                        )
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Auto-saving at 30s (tap to save now)",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                            modifier = Modifier.size(13.dp)
                        )
                    }
                }
            }
        }
    }
}
