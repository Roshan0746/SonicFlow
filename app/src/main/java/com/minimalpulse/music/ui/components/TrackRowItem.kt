package com.minimalpulse.music.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import com.minimalpulse.music.domain.model.DownloadStatus
import com.minimalpulse.music.domain.model.Track
import com.minimalpulse.music.ui.theme.PixelShapes

/**
 * Clean Spotify-style track list item:
 * - Tap row: Play now (strict manual queue, silent haptic to avoid scroll/tap buzz)
 * - Smooth one-shot spring pop on download ring & CheckCircle completion
 * - High-contrast dark scrim overlay for current playing track in both Light & Dark modes
 * - Trailing 3-dot button: Opens TrackOptionsBottomSheet
 */
@Composable
fun TrackRowItem(
    track: Track,
    isCurrentTrack: Boolean,
    onPlayClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
    offlineOriginBadge: String? = null
) {
    val context = LocalContext.current
    val titleColor by animateColorAsState(
        targetValue = if (isCurrentTrack) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        animationSpec = tween(180),
        label = "trackTitleColor"
    )
    val artScaleState = animateFloatAsState(
        targetValue = if (isCurrentTrack) 1.04f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "trackArtScale"
    )
    val isDownloading = !track.isLocal && (
        track.downloadStatus == DownloadStatus.QUEUED ||
            track.downloadStatus == DownloadStatus.DOWNLOADING
    )
    val isDownloaded = !track.isLocal && track.downloadStatus == DownloadStatus.DOWNLOADED
    val downloadPct = (track.downloadProgress * 100f).toInt().coerceIn(0, 100)
    val animatedProgress by animateFloatAsState(
        targetValue = track.downloadProgress.coerceIn(0.05f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "rowDownloadProgress"
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .bouncyPress(scale = 0.985f, onClick = onPlayClick)
            .padding(start = 16.dp, end = 6.dp, top = 9.dp, bottom = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .graphicsLayer {
                    val s = artScaleState.value
                    scaleX = s
                    scaleY = s
                }
                .clip(PixelShapes.RowArt)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            if (!track.artworkUrl.isNullOrBlank()) {
                AsyncImage(
                    model = remember(track.artworkUrl) {
                        ImageRequest.Builder(context)
                            .data(track.artworkUrl)
                            .crossfade(220)
                            .build()
                    },
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.matchParentSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = isCurrentTrack,
                enter = fadeIn(tween(180)),
                exit = fadeOut(tween(140))
            ) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(Color.Black.copy(alpha = 0.42f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.GraphicEq,
                        contentDescription = "Playing",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        Spacer(Modifier.width(12.dp))

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = isDownloaded,
                    enter = scaleIn(
                        initialScale = 0.65f,
                        animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow)
                    ) + fadeIn(tween(160)),
                    exit = scaleOut(targetScale = 0.65f) + fadeOut(tween(120))
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Downloaded offline",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(13.dp)
                    )
                }
                if (isDownloaded && !offlineOriginBadge.isNullOrBlank()) {
                    val isPinnedBadge = offlineOriginBadge.equals("Pinned", ignoreCase = true)
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(
                                if (isPinnedBadge) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f)
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = offlineOriginBadge,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isPinnedBadge) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
                if (isDownloading) {
                    ShimmerText(
                        text = if (downloadPct > 0) "Downloading $downloadPct%  •  ${track.artist}"
                        else "Starting download…  •  ${track.artist}",
                        style = MaterialTheme.typography.bodyMedium,
                        baseColor = MaterialTheme.colorScheme.primary,
                        highlightColor = MaterialTheme.colorScheme.onSurface
                    )
                } else {
                    val sourceLabel = when {
                        track.isLocal -> null
                        track.id.startsWith("yt:") -> "YT"
                        track.id.startsWith("aud:") -> "AUD"
                        else -> null
                    }
                    if (sourceLabel != null) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        ) {
                            Text(
                                text = sourceLabel,
                                fontSize = 8.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1
                            )
                        }
                    }
                    Text(
                        text = track.artist,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Crisp live circular download indicator with one-shot spring pop
        androidx.compose.animation.AnimatedVisibility(
            visible = isDownloading,
            enter = scaleIn(
                initialScale = 0.65f,
                animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMediumLow)
            ) + fadeIn(tween(160)),
            exit = scaleOut(targetScale = 0.65f) + fadeOut(tween(120))
        ) {
            Box(
                modifier = Modifier
                    .padding(end = 4.dp)
                    .size(28.dp),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier.size(24.dp),
                    strokeWidth = 2.6.dp,
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                )
                if (downloadPct > 0) {
                    Text(
                        text = "$downloadPct",
                        fontSize = 7.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
                    )
                }
            }
        }

        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .bouncyPress(
                    scale = 0.88f,
                    haptic = HapticFeedbackType.TextHandleMove,
                    onClick = onMoreClick
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "Track options",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
