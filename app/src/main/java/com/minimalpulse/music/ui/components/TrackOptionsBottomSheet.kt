package com.minimalpulse.music.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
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
import kotlinx.coroutines.launch

/**
 * Clean Spotify-inspired, Material 3 Expressive track options bottom sheet
 * triggered from the trailing 3-dot button on any track row.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackOptionsBottomSheet(
    track: Track,
    isInsidePlaylist: Boolean,
    isPinnedOffline: Boolean = false,
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    onDownloadAction: () -> Unit,
    onTogglePinOffline: (() -> Unit)? = null,
    albumLabel: String? = null,
    onGoToAlbum: (() -> Unit)? = null,
    onGoToQueue: () -> Unit,
    onEditTags: () -> Unit,
    onShowInfo: () -> Unit,
    onDeleteFromDevice: () -> Unit,
    onShare: () -> Unit,
    sleepRemainingSec: Int = 0,
    sleepEndOfTrack: Boolean = false,
    onSetSleepTimerMinutes: ((Int) -> Unit)? = null,
    onSetSleepTimerEndOfTrack: (() -> Unit)? = null
) {
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    InWindowBottomSheet(
        onDismiss = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) { requestDismiss ->
        val dismissAndRun: (Boolean, () -> Unit) -> Unit = { useHaptic, action ->
            if (useHaptic) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            requestDismiss()
            action()
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            // Header: Album Art + Title + Artist • Album/Source
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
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
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Spacer(Modifier.width(14.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = buildString {
                        append(track.artist)
                        val meta = when {
                            track.album.isNotBlank() -> track.album
                            track.isLocal -> "Device Audio"
                            track.isDownloaded -> "Offline"
                            else -> "Online"
                        }
                        append("  •  ")
                        append(meta)
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.height(4.dp))
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                modifier = Modifier.padding(horizontal = 20.dp)
            )
            Spacer(Modifier.height(8.dp))

            OptionSheetRow(
                icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                label = "Play Next",
                onClick = { dismissAndRun(true, onPlayNext) }
            )

            OptionSheetRow(
                icon = Icons.AutoMirrored.Rounded.QueueMusic,
                label = "Add to Queue",
                onClick = { dismissAndRun(true, onAddToQueue) }
            )

            OptionSheetRow(
                icon = Icons.Rounded.AddCircleOutline,
                label = "Add to playlist",
                onClick = { dismissAndRun(true, onAddToPlaylist) }
            )

            if (isInsidePlaylist && onRemoveFromPlaylist != null) {
                // Keep destructive menu row silent; confirmation dialog handles LongPress if needed
                OptionSheetRow(
                    icon = Icons.Rounded.RemoveCircleOutline,
                    label = "Remove from this playlist",
                    tint = MaterialTheme.colorScheme.error,
                    onClick = { dismissAndRun(false, onRemoveFromPlaylist) }
                )
            }

            if (!track.isLocal) {
                val isDownloading = track.downloadStatus == DownloadStatus.QUEUED ||
                    track.downloadStatus == DownloadStatus.DOWNLOADING
                val isDownloaded = track.downloadStatus == DownloadStatus.DOWNLOADED
                val animatedProgress by animateFloatAsState(
                    targetValue = track.downloadProgress.coerceIn(0.05f, 1f),
                    animationSpec = spring(stiffness = Spring.StiffnessLow),
                    label = "sheetDownloadProgress"
                )
                val dlVisualState = when {
                    isDownloading -> 1
                    isDownloaded -> 2
                    else -> 0
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { dismissAndRun(true, onDownloadAction) }
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.size(26.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedContent(
                            targetState = dlVisualState,
                            transitionSpec = {
                                (fadeIn(tween(150)) + scaleIn(
                                    initialScale = 0.72f,
                                    animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium)
                                )) togetherWith (fadeOut(tween(100)) + scaleOut(targetScale = 0.72f))
                            },
                            label = "sheetDownloadIcon"
                        ) { state ->
                            when (state) {
                                1 -> CircularProgressIndicator(
                                    progress = { animatedProgress },
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                )
                                2 -> Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(24.dp)
                                )
                                else -> Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.width(18.dp))

                    Text(
                        text = when {
                            isDownloading -> "Cancel download (${(track.downloadProgress * 100).toInt()}%)"
                            isDownloaded -> "Remove offline download"
                            else -> "Save offline"
                        },
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.Medium,
                            fontFeatureSettings = "tnum"
                        ),
                        color = if (isDownloaded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }

                if (isDownloaded && onTogglePinOffline != null) {
                    OptionSheetRow(
                        icon = Icons.Rounded.PushPin,
                        label = if (isPinnedOffline) "Unpin (allow Auto-cleanup)" else "Pin Offline (protect)",
                        tint = if (isPinnedOffline) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = { dismissAndRun(true, onTogglePinOffline) }
                    )
                }
            }

            OptionSheetRow(
                icon = Icons.AutoMirrored.Rounded.FormatListBulleted,
                label = "Go to Queue",
                onClick = { dismissAndRun(true, onGoToQueue) }
            )

            if (onGoToAlbum != null) {
                val albumRowTitle = if (!albumLabel.isNullOrBlank()) {
                    "Go to album • $albumLabel"
                } else {
                    "Go to album"
                }
                OptionSheetRow(
                    icon = Icons.Rounded.Album,
                    label = albumRowTitle,
                    onClick = { dismissAndRun(true, onGoToAlbum) }
                )
            }

            OptionSheetRow(
                icon = Icons.Rounded.Edit,
                label = "Edit title & artist",
                onClick = { dismissAndRun(true, onEditTags) }
            )

            OptionSheetRow(
                icon = Icons.Rounded.Info,
                label = "Track info & audio specs",
                onClick = { dismissAndRun(true, onShowInfo) }
            )

            if (onSetSleepTimerMinutes != null && onSetSleepTimerEndOfTrack != null) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bedtime,
                                contentDescription = "Sleep Timer",
                                tint = if (sleepEndOfTrack || sleepRemainingSec > 0) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Sleep Timer",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Text(
                            text = when {
                                sleepEndOfTrack -> "End of track"
                                sleepRemainingSec > 0 -> "${(sleepRemainingSec + 59) / 60}m left"
                                else -> "Off"
                            },
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (sleepEndOfTrack || sleepRemainingSec > 0) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val timerItems = listOf(
                            "Off" to (-1),
                            "End" to (-2),
                            "15m" to 15,
                            "30m" to 30,
                            "45m" to 45,
                            "60m" to 60
                        )
                        timerItems.forEach { (label, code) ->
                            val isActive = when (code) {
                                -1 -> !sleepEndOfTrack && sleepRemainingSec == 0
                                -2 -> sleepEndOfTrack
                                else -> !sleepEndOfTrack && sleepRemainingSec > 0 && ((sleepRemainingSec + 59) / 60) == code
                            }
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(CircleShape)
                                    .background(
                                        if (isActive) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant
                                    )
                                    .clickable {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        when (code) {
                                            -1 -> onSetSleepTimerMinutes(0)
                                            -2 -> onSetSleepTimerEndOfTrack()
                                            else -> onSetSleepTimerMinutes(code)
                                        }
                                    }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isActive) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            OptionSheetRow(
                icon = Icons.Rounded.Share,
                label = "Share",
                onClick = { dismissAndRun(true, onShare) }
            )

            if (track.isLocal) {
                OptionSheetRow(
                    icon = Icons.Rounded.DeleteForever,
                    label = "Delete from device",
                    tint = MaterialTheme.colorScheme.error,
                    onClick = { dismissAndRun(false, onDeleteFromDevice) }
                )
            }
        }
    }
}

@Composable
private fun OptionSheetRow(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier.size(26.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(24.dp)
            )
        }
        Spacer(Modifier.width(18.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
            color = if (tint == MaterialTheme.colorScheme.error) tint else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
