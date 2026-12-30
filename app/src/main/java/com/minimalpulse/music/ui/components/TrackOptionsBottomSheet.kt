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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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

/**
 * Overhauled V83 grouped Material 3 Expressive track options sheet:
 * Header + instant Favorite toggle, 4 quick-action tiles, grouped Navigate & Manage cards,
 * and compact Sleep Timer pills.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackOptionsBottomSheet(
    track: Track,
    isInsidePlaylist: Boolean,
    isPinnedOffline: Boolean = false,
    isFavorite: Boolean = false,
    onToggleFavorite: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onRemoveFromPlaylist: (() -> Unit)? = null,
    onDownloadAction: () -> Unit,
    onTogglePinOffline: (() -> Unit)? = null,
    albumLabel: String? = null,
    onGoToArtist: (() -> Unit)? = null,
    onGoToArtistByName: ((String) -> Unit)? = null,
    onGoToAlbum: (() -> Unit)? = null,
    onGoToQueue: () -> Unit,
    onEditTags: () -> Unit,
    onFixMetadata: (() -> Unit)? = null,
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
    val heartColor = Color(0xFFFF6B8A)
    val isDark = sheetIsDark()
    val sheetBg = if (isDark) Color(0xFF000000) else MaterialTheme.colorScheme.surfaceContainerLow
    val tileBg = if (isDark) Color(0xFF1A1A1E) else MaterialTheme.colorScheme.surfaceContainerHighest
    var showArtistPicker by remember(track.id) { mutableStateOf(false) }

    val parsedArtists = remember(track.artist) {
        track.artist
            .split(Regex("\\s*(?:,|&|\\bfeat\\.?\\b|\\bft\\.?\\b|\\bwith\\b|\\bx\\b)\\s*", RegexOption.IGNORE_CASE))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinctBy { it.lowercase() }
    }

    InWindowBottomSheet(
        onDismiss = onDismiss,
        containerColor = sheetBg
    ) { requestDismiss ->
        val dismissAndRun: (Boolean, () -> Unit) -> Unit = { useHaptic, action ->
            if (useHaptic) {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            requestDismiss()
            action()
        }

        if (showArtistPicker && onGoToArtistByName != null && parsedArtists.size > 1) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp)
                    .padding(top = 6.dp, bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(tileBg)
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showArtistPicker = false
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Select Artist",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                GroupedSheetCard {
                    parsedArtists.forEachIndexed { idx, artistName ->
                        if (idx > 0) CardRowDivider()
                        GroupedOptionRow(
                            icon = Icons.Rounded.Person,
                            label = artistName,
                            showChevron = true,
                            onClick = { dismissAndRun(true) { onGoToArtistByName(artistName) } }
                        )
                    }
                }
            }
        } else Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(top = 6.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header: Album Art + Title/Subtitle + Instant Favorite Toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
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

                Spacer(Modifier.width(13.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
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
                        append(" • ")
                        append(meta)
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                if (onToggleFavorite != null) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                if (isFavorite) heartColor.copy(alpha = 0.16f)
                                else tileBg
                            )
                            .clickable {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onToggleFavorite()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedContent(
                            targetState = isFavorite,
                            transitionSpec = {
                                (fadeIn(tween(140)) + scaleIn(
                                    initialScale = 0.65f,
                                    animationSpec = spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium)
                                )) togetherWith (fadeOut(tween(90)) + scaleOut(targetScale = 0.65f))
                            },
                            label = "sheetFavHeart"
                        ) { fav ->
                            Icon(
                                imageVector = if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = if (fav) "Remove from Favorites" else "Add to Favorites",
                                tint = if (fav) heartColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
            }

            // 4 Quick Action Tiles: Play Next / Queue / Offline / Share
            val isDownloading = track.downloadStatus == DownloadStatus.QUEUED ||
                track.downloadStatus == DownloadStatus.DOWNLOADING
            val isDownloaded = track.downloadStatus == DownloadStatus.DOWNLOADED
            val animatedProgress by animateFloatAsState(
                targetValue = track.downloadProgress.coerceIn(0.05f, 1f),
                animationSpec = spring(stiffness = Spring.StiffnessLow),
                label = "sheetQuickDownloadProgress"
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickActionTile(
                    icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                    label = "Play Next",
                    modifier = Modifier.weight(1f),
                    onClick = { dismissAndRun(true, onPlayNext) }
                )
                QuickActionTile(
                    icon = Icons.AutoMirrored.Rounded.QueueMusic,
                    label = "Queue",
                    modifier = Modifier.weight(1f),
                    onClick = { dismissAndRun(true, onAddToQueue) }
                )
                if (!track.isLocal) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(
                                if (isDownloaded) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                else tileBg
                            )
                            .clickable { dismissAndRun(true, onDownloadAction) }
                            .padding(vertical = 12.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier.size(22.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                isDownloading -> CircularProgressIndicator(
                                    progress = { animatedProgress },
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary,
                                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                                )
                                isDownloaded -> Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Offline saved",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(21.dp)
                                )
                                else -> Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = "Save offline",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                        Text(
                            text = when {
                                isDownloading -> "${(track.downloadProgress * 100).toInt()}%"
                                isDownloaded -> "Saved"
                                else -> "Offline"
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isDownloaded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1
                        )
                    }
                } else {
                    QuickActionTile(
                        icon = Icons.AutoMirrored.Rounded.FormatListBulleted,
                        label = "Up Next",
                        modifier = Modifier.weight(1f),
                        onClick = { dismissAndRun(true, onGoToQueue) }
                    )
                }
                QuickActionTile(
                    icon = Icons.Rounded.Share,
                    label = "Share",
                    modifier = Modifier.weight(1f),
                    onClick = { dismissAndRun(true, onShare) }
                )
            }

            // Grouped Navigation Card: Add to playlist / Go to Artist / Go to Album
            GroupedSheetCard {
                GroupedOptionRow(
                    icon = Icons.Rounded.AddCircleOutline,
                    label = "Add to playlist",
                    onClick = { dismissAndRun(true, onAddToPlaylist) }
                )
                if ((onGoToArtist != null || onGoToArtistByName != null) && track.artist.isNotBlank()) {
                    CardRowDivider()
                    GroupedOptionRow(
                        icon = Icons.Rounded.Person,
                        label = "Go to artist",
                        subtitle = track.artist,
                        showChevron = true,
                        onClick = {
                            if (parsedArtists.size > 1 && onGoToArtistByName != null) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                showArtistPicker = true
                            } else if (onGoToArtist != null) {
                                dismissAndRun(true, onGoToArtist)
                            } else if (onGoToArtistByName != null) {
                                dismissAndRun(true) { onGoToArtistByName(parsedArtists.firstOrNull() ?: track.artist) }
                            }
                        }
                    )
                }
                if (onGoToAlbum != null) {
                    CardRowDivider()
                    GroupedOptionRow(
                        icon = Icons.Rounded.Album,
                        label = "Go to album",
                        subtitle = albumLabel?.takeIf { it.isNotBlank() } ?: "Tap to find album",
                        showChevron = true,
                        onClick = { dismissAndRun(true, onGoToAlbum) }
                    )
                }
                if (!track.isLocal) {
                    CardRowDivider()
                    GroupedOptionRow(
                        icon = Icons.AutoMirrored.Rounded.FormatListBulleted,
                        label = "Go to Queue",
                        showChevron = true,
                        onClick = { dismissAndRun(true, onGoToQueue) }
                    )
                }
            }

            // Grouped Manage Card: Pin Offline / Edit tags / Audio specs
            GroupedSheetCard {
                var needsDivider = false
                if (!track.isLocal && isDownloaded && onTogglePinOffline != null) {
                    GroupedOptionRow(
                        icon = Icons.Rounded.PushPin,
                        label = if (isPinnedOffline) "Unpin Offline" else "Pin Offline",
                        subtitle = if (isPinnedOffline) "Protected from auto-cleanup" else "Keep saved permanently",
                        tint = if (isPinnedOffline) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        onClick = { dismissAndRun(true, onTogglePinOffline) }
                    )
                    needsDivider = true
                }
                if (needsDivider) CardRowDivider()
                GroupedOptionRow(
                    icon = Icons.Rounded.Edit,
                    label = "Edit title & artist",
                    onClick = { dismissAndRun(true, onEditTags) }
                )
                if (onFixMetadata != null && (albumLabel.isNullOrBlank() || track.artworkUrl.isNullOrBlank())) {
                    CardRowDivider()
                    GroupedOptionRow(
                        icon = Icons.Rounded.AutoFixHigh,
                        label = "Fix artwork & album",
                        subtitle = "Auto-lookup missing metadata online",
                        onClick = { dismissAndRun(true, onFixMetadata) }
                    )
                }
                CardRowDivider()
                GroupedOptionRow(
                    icon = Icons.Rounded.Info,
                    label = "Track info & audio specs",
                    onClick = { dismissAndRun(true, onShowInfo) }
                )
            }

            // Sleep Timer Card
            if (onSetSleepTimerMinutes != null && onSetSleepTimerEndOfTrack != null) {
                GroupedSheetCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Bedtime,
                                    contentDescription = "Sleep Timer",
                                    tint = if (sleepEndOfTrack || sleepRemainingSec > 0) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(19.dp)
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
                                            else if (isDark) Color(0xFF1F1F24)
                                            else MaterialTheme.colorScheme.surfaceContainerHigh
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
            }

            // Destructive actions grouped at bottom
            if ((isInsidePlaylist && onRemoveFromPlaylist != null) || track.isLocal) {
                GroupedSheetCard {
                    if (isInsidePlaylist && onRemoveFromPlaylist != null) {
                        GroupedOptionRow(
                            icon = Icons.Rounded.RemoveCircleOutline,
                            label = "Remove from this playlist",
                            tint = MaterialTheme.colorScheme.error,
                            onClick = { dismissAndRun(false, onRemoveFromPlaylist) }
                        )
                        if (track.isLocal) CardRowDivider()
                    }
                    if (track.isLocal) {
                        GroupedOptionRow(
                            icon = Icons.Rounded.DeleteForever,
                            label = "Delete from device",
                            tint = MaterialTheme.colorScheme.error,
                            onClick = { dismissAndRun(false, onDeleteFromDevice) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun sheetIsDark(): Boolean {
    val bg = MaterialTheme.colorScheme.background
    val lum = 0.2126f * bg.red + 0.7152f * bg.green + 0.0722f * bg.blue
    return lum < 0.5f
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val tileBg = if (sheetIsDark()) Color(0xFF1A1A1E) else MaterialTheme.colorScheme.surfaceContainerHighest
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(tileBg)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(21.dp)
        )
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
    }
}

@Composable
private fun GroupedSheetCard(content: @Composable () -> Unit) {
    val cardBg = if (sheetIsDark()) Color(0xFF101012) else MaterialTheme.colorScheme.surfaceContainerHighest
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(cardBg)
    ) {
        content()
    }
}

@Composable
private fun CardRowDivider() {
    HorizontalDivider(
        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
        modifier = Modifier.padding(start = 52.dp, end = 14.dp)
    )
}

@Composable
private fun GroupedOptionRow(
    icon: ImageVector,
    label: String,
    subtitle: String? = null,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    showChevron: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 13.dp),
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
                modifier = Modifier.size(21.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = if (tint == MaterialTheme.colorScheme.error) tint else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (showChevron) {
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
