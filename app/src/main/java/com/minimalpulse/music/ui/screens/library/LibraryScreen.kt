package com.minimalpulse.music.ui.screens.library

import android.content.ContentUris
import android.os.Build
import android.provider.MediaStore
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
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
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.minimalpulse.music.core.prefs.DownloadOrigin
import com.minimalpulse.music.core.prefs.FailedDownloadEntry
import com.minimalpulse.music.core.prefs.UserPlaylist
import com.minimalpulse.music.domain.model.DownloadStatus
import com.minimalpulse.music.domain.model.Track
import com.minimalpulse.music.ui.components.TrackRowItem
import com.minimalpulse.music.ui.components.bouncyPress
import com.minimalpulse.music.ui.theme.ExpressiveEase
import com.minimalpulse.music.ui.theme.PixelShapes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private enum class PlaylistSort(val label: String) {
    MANUAL("Manual"),
    TITLE("Title A–Z"),
    ARTIST("Artist"),
    RECENT("Recent")
}

private data class StorageStats(
    val offlineAudioBytes: Long = 0L,
    val artCacheBytes: Long = 0L,
    val perTrackLabels: Map<String, String> = emptyMap()
)

private data class FolderInfo(
    val trackFolders: Map<String, String> = emptyMap(),
    val allFolders: List<String> = emptyList()
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(
    allTracks: List<Track>,
    downloadedTracks: List<Track>,
    localTracks: List<Track>,
    playlists: List<UserPlaylist>,
    currentTrackId: String?,
    offlineOnly: Boolean = false,
    downloadOrigins: Map<String, DownloadOrigin> = emptyMap(),
    failedDownloads: List<FailedDownloadEntry> = emptyList(),
    hiddenFolders: Set<String> = emptySet(),
    onToggleOfflineOnly: () -> Unit = {},
    onToggleHideFolder: (String) -> Unit = {},
    onClearFailedDownloads: () -> Unit = {},
    onPlayTrack: (Track, List<Track>?) -> Unit,
    onMoreClick: (Track, String?) -> Unit,
    onDownloadAllOffline: (List<Track>) -> Unit,
    onRetryFailedDownloads: () -> Unit,
    onClearAllOffline: () -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onRenamePlaylist: (String, String) -> Unit,
    onReorderPlaylist: (String, List<String>) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onImportSpotifyClick: () -> Unit = {}
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current

    var selectedFilter by remember { mutableIntStateOf(0) } // 0 = Downloads, 1 = Device, 2 = Playlists
    var openedPlaylistId by remember { mutableStateOf<String?>(null) }
    var playlistSort by remember { mutableStateOf(PlaylistSort.MANUAL) }
    var selectedFolder by remember { mutableStateOf("All") }
    var showManageFoldersDialog by remember { mutableStateOf(false) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showClearOfflineDialog by remember { mutableStateOf(false) }
    var newPlaylistName by remember { mutableStateOf("") }
    var renameText by remember { mutableStateOf("") }
    var libraryQuery by remember { mutableStateOf("") }

    val liveMap = remember(allTracks, downloadedTracks, localTracks) {
        (allTracks + downloadedTracks + localTracks).associateBy { it.id }
    }
    val openedPlaylist = playlists.firstOrNull { it.id == openedPlaylistId }

    // Off-main-thread storage stats & per-row file sizes cached in a Map<String, String>
    val storageStats by produceState(
        initialValue = StorageStats(),
        key1 = downloadedTracks
    ) {
        value = withContext(Dispatchers.IO) {
            var totalAudio = 0L
            val labels = HashMap<String, String>(downloadedTracks.size)
            for (t in downloadedTracks) {
                val path = t.localPath
                if (!path.isNullOrBlank()) {
                    val len = runCatching { File(path).length() }.getOrDefault(0L)
                    if (!t.isLocal) totalAudio += len
                    if (len > 0L) labels[t.id] = formatMb(len)
                }
            }
            val artBytes = runCatching { folderSizeBytes(File(context.cacheDir, "image_cache")) }.getOrDefault(0L)
            StorageStats(
                offlineAudioBytes = totalAudio,
                artCacheBytes = artBytes,
                perTrackLabels = labels
            )
        }
    }

    // Off-main-thread local folder lookup via MediaStore
    val folderInfo by produceState(
        initialValue = FolderInfo(),
        key1 = localTracks
    ) {
        value = withContext(Dispatchers.IO) {
            resolveLocalTrackFolders(context, localTracks)
        }
    }

    val roomFailedCount = remember(allTracks) {
        allTracks.count { !it.isLocal && it.downloadStatus == DownloadStatus.FAILED }
    }
    val totalFailedCount = remember(failedDownloads, roomFailedCount) {
        maxOf(failedDownloads.size, roomFailedCount)
    }
    val latestFailReason = remember(failedDownloads) {
        failedDownloads.firstOrNull()?.reason
    }

    // Exclude hidden folders from Device tab list & chip count
    val visibleLocalTracks = remember(localTracks, folderInfo, hiddenFolders) {
        if (hiddenFolders.isEmpty()) localTracks
        else localTracks.filter { track ->
            val folder = folderInfo.trackFolders[track.id] ?: "Device"
            folder !in hiddenFolders
        }
    }

    val visibleFolders = remember(folderInfo, hiddenFolders) {
        folderInfo.allFolders.filter { it !in hiddenFolders }
    }

    LaunchedEffect(visibleFolders, selectedFolder) {
        if (selectedFolder != "All" && selectedFolder !in visibleFolders) {
            selectedFolder = "All"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Library",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (offlineOnly) {
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .bouncyPress(
                                scale = 0.92f,
                                haptic = HapticFeedbackType.TextHandleMove,
                                onClick = onToggleOfflineOnly
                            )
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WifiOff,
                            contentDescription = "Offline-Only Mode active",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "Offline-Only",
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
            if (selectedFilter == 2 && openedPlaylist == null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .bouncyPress(
                                scale = 0.94f,
                                haptic = HapticFeedbackType.TextHandleMove,
                                onClick = onImportSpotifyClick
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "Spotify",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .bouncyPress(
                                scale = 0.94f,
                                haptic = HapticFeedbackType.TextHandleMove,
                                onClick = { showCreateDialog = true }
                            )
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "New playlist",
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "New",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            item {
                FilterChip(
                    selected = selectedFilter == 0,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedFilter = 0
                        openedPlaylistId = null
                    },
                    label = {
                        Text(
                            "Downloads (${downloadedTracks.size})",
                            maxLines = 1,
                            softWrap = false,
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                )
            }
            item {
                FilterChip(
                    selected = selectedFilter == 1,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedFilter = 1
                        openedPlaylistId = null
                    },
                    label = {
                        Text(
                            "Device (${visibleLocalTracks.size})",
                            maxLines = 1,
                            softWrap = false,
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                )
            }
            item {
                FilterChip(
                    selected = selectedFilter == 2,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        selectedFilter = 2
                    },
                    label = {
                        Text(
                            "Playlists (${playlists.size})",
                            maxLines = 1,
                            softWrap = false,
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        // Filled CircleShape inline search pill matching SearchScreen
        OutlinedTextField(
            value = libraryQuery,
            onValueChange = { libraryQuery = it },
            singleLine = true,
            placeholder = {
                Text(
                    when {
                        openedPlaylist != null -> "Search in ${openedPlaylist.name}…"
                        selectedFilter == 0 -> "Search in Downloads…"
                        selectedFilter == 1 -> "Search in Device…"
                        else -> "Search playlists…"
                    },
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            leadingIcon = {
                Icon(
                    Icons.Rounded.Search,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            trailingIcon = {
                if (libraryQuery.isNotEmpty()) {
                    IconButton(onClick = { libraryQuery = "" }) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Clear",
                            modifier = Modifier.size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            shape = CircleShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 2.dp)
        )

        Spacer(Modifier.height(6.dp))

        val q = libraryQuery.trim().lowercase()
        val filteredDownloads = remember(downloadedTracks, q) {
            if (q.isEmpty()) downloadedTracks
            else downloadedTracks.filter { it.title.lowercase().contains(q) || it.artist.lowercase().contains(q) }
        }
        val filteredLocal = remember(visibleLocalTracks, folderInfo, selectedFolder, q) {
            val byFolder = if (selectedFolder == "All") visibleLocalTracks
            else visibleLocalTracks.filter { (folderInfo.trackFolders[it.id] ?: "Device") == selectedFolder }
            if (q.isEmpty()) byFolder
            else byFolder.filter { it.title.lowercase().contains(q) || it.artist.lowercase().contains(q) }
        }
        val filteredPlaylists = remember(playlists, q) {
            if (q.isEmpty()) playlists
            else playlists.filter { it.name.lowercase().contains(q) }
        }

        AnimatedContent(
            targetState = selectedFilter,
            transitionSpec = {
                val forward = targetState > initialState
                (slideInHorizontally(tween(220, easing = ExpressiveEase)) { w -> if (forward) w / 12 else -w / 12 } +
                    fadeIn(tween(200, easing = ExpressiveEase))) togetherWith
                    (slideOutHorizontally(tween(140, easing = ExpressiveEase)) { w -> if (forward) -w / 12 else w / 12 } +
                        fadeOut(tween(120)))
            },
            label = "librarySubTabTransition"
        ) { filterTab ->
            when (filterTab) {
                0 -> {
                    val offlineAudioBytes = storageStats.offlineAudioBytes
                    val artCacheBytes = storageStats.artCacheBytes
                    val totalBytes = (offlineAudioBytes + artCacheBytes).coerceAtLeast(1L)
                    val targetDlRatio = (offlineAudioBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                    val dlRatioState = animateFloatAsState(
                        targetValue = targetDlRatio,
                        animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessLow),
                        label = "storageBarRatio"
                    )
                    val barPrimary = MaterialTheme.colorScheme.primary

                    LazyColumn(contentPadding = PaddingValues(bottom = 176.dp)) {
                        // Offline Storage Manager Card
                        item(key = "storage_card") {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                                    .clip(PixelShapes.Card)
                                    .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f))
                                    .padding(16.dp)
                            ) {
                                Text(
                                    text = formatMb(offlineAudioBytes),
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum")
                                )
                                Text(
                                    text = "${downloadedTracks.size} offline track(s)",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
                                )

                                Spacer(Modifier.height(10.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
                                        .drawBehind {
                                            val fillW = size.width * dlRatioState.value.coerceIn(0f, 1f)
                                            if (fillW > 0f) {
                                                drawRoundRect(
                                                    color = barPrimary,
                                                    size = Size(fillW, size.height),
                                                    cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                                                )
                                            }
                                        }
                                )
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Audio: ${formatMb(offlineAudioBytes)}",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
                                    )
                                    Text(
                                        text = "Art cache: ${formatMb(artCacheBytes)}",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
                                    )
                                }
                            }
                        }

                        // Failed Downloads Queue Banner with 1-tap Retry Failed (N) & Clear
                        if (totalFailedCount > 0) {
                            item(key = "failed_banner") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 4.dp)
                                        .clip(PixelShapes.SmallCard)
                                        .background(MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f))
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "$totalFailedCount download(s) failed",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
                                        )
                                        if (!latestFailReason.isNullOrBlank()) {
                                            Text(
                                                text = "Latest: $latestFailReason",
                                                fontSize = 11.sp,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.78f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        TextButton(
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onClearFailedDownloads()
                                            },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                "Clear",
                                                fontSize = 11.5.sp,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                                            )
                                        }
                                        Button(
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onRetryFailedDownloads()
                                            },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            shape = CircleShape
                                        ) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(
                                                "Retry ($totalFailedCount)",
                                                fontSize = 11.5.sp,
                                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (downloadedTracks.isEmpty()) {
                            item(key = "dl_empty") {
                                Text(
                                    text = "No offline tracks yet. Tap ⋮ on any song and hit Save offline.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp)
                                )
                            }
                        } else {
                            items(items = filteredDownloads, key = { it.id }) { track ->
                                val sizeLabel = storageStats.perTrackLabels[track.id]
                                val displayTrack = remember(track, sizeLabel) {
                                    if (sizeLabel != null) track.copy(artist = "${track.artist}  •  $sizeLabel")
                                    else track
                                }
                                val originBadge = when (downloadOrigins[track.id]) {
                                    DownloadOrigin.PINNED -> "Pinned"
                                    DownloadOrigin.AUTO -> "Auto"
                                    null -> null
                                }
                                TrackRowItem(
                                    track = displayTrack,
                                    isCurrentTrack = track.id == currentTrackId,
                                    offlineOriginBadge = originBadge,
                                    onPlayClick = { onPlayTrack(track, null) },
                                    onMoreClick = { onMoreClick(track, null) },
                                    modifier = Modifier.animateItem(
                                        fadeInSpec = tween(180),
                                        placementSpec = spring(0.82f, Spring.StiffnessMediumLow),
                                        fadeOutSpec = tween(120)
                                    )
                                )
                            }
                        }
                    }
                }

                1 -> {
                    val deviceListState = rememberLazyListState()
                    val scrubScope = rememberCoroutineScope()
                    val letters = remember(filteredLocal) {
                        filteredLocal.mapNotNull { it.title.firstOrNull()?.uppercaseChar() }
                            .filter { it in 'A'..'Z' }
                            .distinct()
                            .sorted()
                    }
                    Column(modifier = Modifier.fillMaxSize()) {
                        // Local Folder Filter Chips (long-press to hide) + Manage button
                        if (folderInfo.allFolders.size > 1 || hiddenFolders.isNotEmpty()) {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                item(key = "folder_all") {
                                    val selected = selectedFolder == "All"
                                    val bg by animateColorAsState(
                                        targetValue = if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant,
                                        animationSpec = tween(160),
                                        label = "folderAllBg"
                                    )
                                    val fg by animateColorAsState(
                                        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        animationSpec = tween(160),
                                        label = "folderAllFg"
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(bg)
                                            .bouncyPress(
                                                scale = 0.94f,
                                                haptic = HapticFeedbackType.TextHandleMove,
                                                onClick = { selectedFolder = "All" }
                                            )
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = "All",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = fg
                                        )
                                    }
                                }
                                items(items = visibleFolders, key = { "folder_$it" }) { folderName ->
                                    val selected = selectedFolder == folderName
                                    val bg by animateColorAsState(
                                        targetValue = if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant,
                                        animationSpec = tween(160),
                                        label = "folderChipBg"
                                    )
                                    val fg by animateColorAsState(
                                        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        animationSpec = tween(160),
                                        label = "folderChipFg"
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(bg)
                                            .combinedClickable(
                                                onClick = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    selectedFolder = folderName
                                                },
                                                onLongClick = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    onToggleHideFolder(folderName)
                                                }
                                            )
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = folderName,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = fg,
                                            maxLines = 1
                                        )
                                    }
                                }
                                item(key = "folder_manage") {
                                    Row(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                            .bouncyPress(
                                                scale = 0.94f,
                                                haptic = HapticFeedbackType.TextHandleMove,
                                                onClick = { showManageFoldersDialog = true }
                                            )
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.FolderOff,
                                            contentDescription = "Manage folders",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = if (hiddenFolders.isNotEmpty()) "Manage (${hiddenFolders.size})" else "Folders",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
                                        )
                                    }
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            LazyColumn(
                                state = deviceListState,
                                contentPadding = PaddingValues(end = if (letters.size >= 5) 22.dp else 0.dp, bottom = 176.dp)
                            ) {
                                if (visibleLocalTracks.isEmpty()) {
                                    item(key = "local_empty") {
                                        Text(
                                            text = if (hiddenFolders.isNotEmpty()) {
                                                "All local folders are hidden. Tap Folders above to unhide."
                                            } else {
                                                "No local audio files found on this device."
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp)
                                        )
                                    }
                                } else {
                                    items(items = filteredLocal, key = { it.id }) { track ->
                                        TrackRowItem(
                                            track = track,
                                            isCurrentTrack = track.id == currentTrackId,
                                            onPlayClick = { onPlayTrack(track, null) },
                                            onMoreClick = { onMoreClick(track, null) },
                                            modifier = Modifier.animateItem(
                                                fadeInSpec = tween(180),
                                                placementSpec = spring(0.82f, Spring.StiffnessMediumLow),
                                                fadeOutSpec = tween(120)
                                            )
                                        )
                                    }
                                }
                            }

                            // Sleek A–Z fast-jump scrubber rail for 300+ Device songs
                            if (letters.size >= 5 && q.isEmpty()) {
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .padding(end = 3.dp, bottom = 176.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))
                                        .padding(horizontal = 3.dp, vertical = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    letters.forEach { letter ->
                                        Text(
                                            text = letter.toString(),
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .bouncyPress(
                                                    scale = 0.90f,
                                                    haptic = HapticFeedbackType.TextHandleMove,
                                                    showRipple = false,
                                                    onClick = {
                                                        val targetIdx = filteredLocal.indexOfFirst {
                                                            it.title.firstOrNull()?.uppercaseChar() == letter
                                                        }
                                                        if (targetIdx >= 0) {
                                                            scrubScope.launch {
                                                                deviceListState.scrollToItem(targetIdx)
                                                            }
                                                        }
                                                    }
                                                )
                                                .padding(vertical = 1.dp, horizontal = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    AnimatedContent(
                        targetState = openedPlaylist,
                        transitionSpec = {
                            val opening = targetState != null && initialState == null
                            (slideInHorizontally(tween(240, easing = ExpressiveEase)) { w -> if (opening) w / 4 else -w / 6 } +
                                fadeIn(tween(200, easing = ExpressiveEase))) togetherWith
                                (slideOutHorizontally(tween(160, easing = ExpressiveEase)) { w -> if (opening) -w / 6 else w / 4 } +
                                    fadeOut(tween(120)))
                        },
                        label = "playlistDetailTransition"
                    ) { activePl ->
                        if (activePl != null) {
                            val baseTracks = remember(activePl, liveMap) {
                                activePl.tracks.map { it.toDomain(liveMap) }
                            }
                            val missingOfflineCount = remember(baseTracks) {
                                baseTracks.count {
                                    !it.isLocal &&
                                        !it.isDownloaded &&
                                        it.downloadStatus != DownloadStatus.DOWNLOADED
                                }
                            }
                            val filteredBase = remember(baseTracks, q) {
                                if (q.isEmpty()) baseTracks
                                else baseTracks.filter { it.title.lowercase().contains(q) || it.artist.lowercase().contains(q) }
                            }
                            val sortedTracks = remember(filteredBase, playlistSort) {
                                when (playlistSort) {
                                    PlaylistSort.MANUAL -> filteredBase
                                    PlaylistSort.TITLE -> filteredBase.sortedBy { it.title.lowercase() }
                                    PlaylistSort.ARTIST -> filteredBase.sortedBy { it.artist.lowercase() }
                                    PlaylistSort.RECENT -> filteredBase.reversed()
                                }
                            }

                            val dragList = remember { mutableStateListOf<Track>() }
                            LaunchedEffect(baseTracks) {
                                dragList.clear()
                                dragList.addAll(baseTracks)
                            }
                            var draggedTrackId by remember { mutableStateOf<String?>(null) }
                            var dragOffsetY by remember { mutableFloatStateOf(0f) }
                            var rowHeightPx by remember { mutableFloatStateOf(160f) }

                            Column(modifier = Modifier.fillMaxSize()) {
                                // Playlist Pro Header with 2x2 Mosaic + Rename
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = { openedPlaylistId = null }) {
                                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                                    }
                                    PlaylistMosaicArt(tracks = baseTracks, sizeDp = 56)
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = activePl.name,
                                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${baseTracks.size} songs • Local + Online",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
                                        )
                                    }
                                    IconButton(onClick = {
                                        renameText = activePl.name
                                        showRenameDialog = true
                                    }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "Rename playlist")
                                    }
                                    IconButton(onClick = {
                                        onDeletePlaylist(activePl.id)
                                        openedPlaylistId = null
                                    }) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete playlist",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }

                                // Actions: Play All + One-Tap Download All (N) / All Offline ✓
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Button(
                                        onClick = {
                                            val first = sortedTracks.firstOrNull() ?: return@Button
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onPlayTrack(first, sortedTracks)
                                        },
                                        enabled = sortedTracks.isNotEmpty(),
                                        shape = PixelShapes.SmallCard,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Play All")
                                    }
                                    Button(
                                        onClick = {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            onDownloadAllOffline(baseTracks)
                                        },
                                        enabled = missingOfflineCount > 0,
                                        shape = PixelShapes.SmallCard,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (missingOfflineCount > 0) MaterialTheme.colorScheme.secondaryContainer
                                            else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                            contentColor = if (missingOfflineCount > 0) MaterialTheme.colorScheme.onSecondaryContainer
                                            else MaterialTheme.colorScheme.onPrimaryContainer
                                        ),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = if (missingOfflineCount > 0) Icons.Rounded.Download else Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = if (missingOfflineCount > 0) "Download All ($missingOfflineCount)" else "All Offline ✓",
                                            maxLines = 1,
                                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
                                        )
                                    }
                                }

                                // Sort Chips
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    items(PlaylistSort.entries, key = { it.name }) { sort ->
                                        FilterChip(
                                            selected = playlistSort == sort,
                                            onClick = {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                playlistSort = sort
                                            },
                                            label = { Text(sort.label, fontSize = 12.sp) }
                                        )
                                    }
                                }

                                LazyColumn(contentPadding = PaddingValues(bottom = 176.dp)) {
                                    if (baseTracks.isEmpty()) {
                                        item(key = "pl_empty") {
                                            Text(
                                                text = "Playlist is empty. Tap ⋮ on any local or online song and pick Add to playlist.",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp)
                                            )
                                        }
                                    } else if (playlistSort == PlaylistSort.MANUAL && q.isEmpty()) {
                                        itemsIndexed(items = dragList, key = { _, t -> t.id }) { _, track ->
                                            val isDragging = draggedTrackId == track.id
                                            val liftScaleState = animateFloatAsState(
                                                targetValue = if (isDragging) 1.03f else 1f,
                                                animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
                                                label = "plDragLift"
                                            )
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .zIndex(if (isDragging) 1f else 0f)
                                                    .then(
                                                        if (isDragging) Modifier
                                                        else Modifier.animateItem(
                                                            fadeInSpec = tween(180),
                                                            placementSpec = spring(0.82f, Spring.StiffnessMediumLow),
                                                            fadeOutSpec = tween(120)
                                                        )
                                                    )
                                                    .onSizeChanged { sz ->
                                                        if (sz.height > 40 && !isDragging) rowHeightPx = sz.height.toFloat()
                                                    }
                                                    .graphicsLayer {
                                                        translationY = if (isDragging) dragOffsetY else 0f
                                                        val s = liftScaleState.value
                                                        scaleX = s
                                                        scaleY = s
                                                        shape = PixelShapes.DragRow
                                                        clip = isDragging
                                                        shadowElevation = if (isDragging) 10f else 0f
                                                    }
                                                    .background(
                                                        if (isDragging) MaterialTheme.colorScheme.surfaceContainerHigh
                                                        else MaterialTheme.colorScheme.background
                                                    ),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .padding(start = 10.dp)
                                                        .size(32.dp)
                                                        .pointerInput(track.id) {
                                                            detectDragGestures(
                                                                onDragStart = {
                                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                    draggedTrackId = track.id
                                                                    dragOffsetY = 0f
                                                                },
                                                                onDrag = { change, dragAmount ->
                                                                    change.consume()
                                                                    val pos = dragList.indexOfFirst { it.id == track.id }
                                                                    if (pos < 0) return@detectDragGestures
                                                                    dragOffsetY += dragAmount.y
                                                                    val threshold = rowHeightPx * 0.55f
                                                                    if (dragOffsetY > threshold && pos < dragList.lastIndex) {
                                                                        val item = dragList.removeAt(pos)
                                                                        dragList.add(pos + 1, item)
                                                                        dragOffsetY -= rowHeightPx
                                                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                    } else if (dragOffsetY < -threshold && pos > 0) {
                                                                        val item = dragList.removeAt(pos)
                                                                        dragList.add(pos - 1, item)
                                                                        dragOffsetY += rowHeightPx
                                                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                                    }
                                                                },
                                                                onDragEnd = {
                                                                    onReorderPlaylist(activePl.id, dragList.map { it.id })
                                                                    draggedTrackId = null
                                                                    dragOffsetY = 0f
                                                                },
                                                                onDragCancel = {
                                                                    draggedTrackId = null
                                                                    dragOffsetY = 0f
                                                                }
                                                            )
                                                        },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.DragHandle,
                                                        contentDescription = "Reorder",
                                                        tint = if (isDragging) MaterialTheme.colorScheme.primary
                                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(20.dp)
                                                    )
                                                }
                                                TrackRowItem(
                                                    track = track,
                                                    isCurrentTrack = track.id == currentTrackId,
                                                    offlineOriginBadge = when (downloadOrigins[track.id]) {
                                                        DownloadOrigin.PINNED -> "Pinned"
                                                        DownloadOrigin.AUTO -> "Auto"
                                                        null -> null
                                                    },
                                                    onPlayClick = { onPlayTrack(track, null) },
                                                    onMoreClick = { onMoreClick(track, activePl.id) },
                                                    modifier = Modifier.weight(1f)
                                                )
                                            }
                                        }
                                    } else {
                                        items(items = sortedTracks, key = { it.id }) { track ->
                                            TrackRowItem(
                                                track = track,
                                                isCurrentTrack = track.id == currentTrackId,
                                                offlineOriginBadge = when (downloadOrigins[track.id]) {
                                                    DownloadOrigin.PINNED -> "Pinned"
                                                    DownloadOrigin.AUTO -> "Auto"
                                                    null -> null
                                                },
                                                onPlayClick = { onPlayTrack(track, null) },
                                                onMoreClick = { onMoreClick(track, activePl.id) },
                                                modifier = Modifier.animateItem(
                                                    fadeInSpec = tween(180),
                                                    placementSpec = spring(0.82f, Spring.StiffnessMediumLow),
                                                    fadeOutSpec = tween(120)
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 176.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (playlists.isEmpty()) {
                                    item(key = "playlists_empty") {
                                        Text(
                                            text = "No playlists yet. Tap + New to mix Local & Online songs together.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(vertical = 24.dp)
                                        )
                                    }
                                } else {
                                    items(items = filteredPlaylists, key = { it.id }) { pl ->
                                        val resolved = remember(pl, liveMap) { pl.tracks.map { it.toDomain(liveMap) } }
                                        val offlineCount = remember(resolved) { resolved.count { it.isLocal || it.isDownloaded } }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .animateItem(
                                                    fadeInSpec = tween(180),
                                                    placementSpec = spring(0.82f, Spring.StiffnessMediumLow),
                                                    fadeOutSpec = tween(120)
                                                )
                                                .clip(PixelShapes.MediumCard)
                                                .background(MaterialTheme.colorScheme.surface)
                                                .bouncyPress(
                                                    scale = 0.975f,
                                                    onClick = {
                                                        openedPlaylistId = pl.id
                                                        playlistSort = PlaylistSort.MANUAL
                                                    }
                                                )
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            PlaylistMosaicArt(tracks = resolved, sizeDp = 54)
                                            Spacer(Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                // Explicit high-contrast onSurface color fixes invisible titles in Dark/OLED/Light
                                                Text(
                                                    text = pl.name,
                                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${pl.tracks.size} songs • $offlineCount offline",
                                                    fontSize = 12.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
                                                )
                                            }
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showManageFoldersDialog) {
        AlertDialog(
            onDismissRequest = { showManageFoldersDialog = false },
            shape = PixelShapes.Dialog,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Manage Device Folders") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Uncheck folders to hide them from the Device tab (files are never deleted).",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    folderInfo.allFolders.forEach { folder ->
                        val visible = folder !in hiddenFolders
                        val count = folderInfo.trackFolders.values.count { it == folder }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(PixelShapes.Input)
                                .combinedClickable(
                                    onClick = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onToggleHideFolder(folder)
                                    }
                                )
                                .padding(vertical = 4.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Checkbox(
                                    checked = visible,
                                    onCheckedChange = {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onToggleHideFolder(folder)
                                    }
                                )
                                Text(
                                    text = folder,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "$count",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showManageFoldersDialog = false }) { Text("Done") }
            }
        )
    }

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            shape = PixelShapes.Dialog,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("New Playlist") },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    singleLine = true,
                    label = { Text("Playlist name") },
                    shape = PixelShapes.Input,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = newPlaylistName.trim()
                    if (clean.isNotEmpty()) {
                        onCreatePlaylist(clean)
                        newPlaylistName = ""
                    }
                    showCreateDialog = false
                }) { Text("Create") }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showRenameDialog && openedPlaylist != null) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            shape = PixelShapes.Dialog,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Rename Playlist") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    label = { Text("New name") },
                    shape = PixelShapes.Input,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val clean = renameText.trim()
                    if (clean.isNotEmpty()) {
                        onRenamePlaylist(openedPlaylist.id, clean)
                    }
                    showRenameDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showClearOfflineDialog) {
        AlertDialog(
            onDismissRequest = { showClearOfflineDialog = false },
            shape = PixelShapes.Dialog,
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Clear all offline downloads?") },
            text = {
                Text(
                    "This deletes ${downloadedTracks.count { !it.isLocal }} downloaded online track(s) (${formatMb(storageStats.offlineAudioBytes)}). Your local device music won't be touched."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        showClearOfflineDialog = false
                        onClearAllOffline()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Clear All") }
            },
            dismissButton = {
                TextButton(onClick = { showClearOfflineDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PlaylistMosaicArt(tracks: List<Track>, sizeDp: Int) {
    val context = LocalContext.current
    val arts = remember(tracks) {
        tracks.mapNotNull { it.artworkUrl?.takeIf { u -> u.isNotBlank() } }.distinct().take(4)
    }
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(PixelShapes.Input)
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center
    ) {
        when {
            arts.size >= 4 -> Column(modifier = Modifier.fillMaxSize()) {
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    AsyncImage(
                        model = remember(arts[0]) { ImageRequest.Builder(context).data(arts[0]).crossfade(220).build() },
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    AsyncImage(
                        model = remember(arts[1]) { ImageRequest.Builder(context).data(arts[1]).crossfade(220).build() },
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    AsyncImage(
                        model = remember(arts[2]) { ImageRequest.Builder(context).data(arts[2]).crossfade(220).build() },
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                    AsyncImage(
                        model = remember(arts[3]) { ImageRequest.Builder(context).data(arts[3]).crossfade(220).build() },
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.weight(1f).fillMaxHeight()
                    )
                }
            }
            arts.isNotEmpty() -> AsyncImage(
                model = remember(arts[0]) { ImageRequest.Builder(context).data(arts[0]).crossfade(220).build() },
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            else -> Icon(
                imageVector = Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size((sizeDp / 2).dp)
            )
        }
    }
}

private fun resolveLocalTrackFolders(
    context: android.content.Context,
    localTracks: List<Track>
): FolderInfo {
    if (localTracks.isEmpty()) return FolderInfo()
    val folderByMediaId = HashMap<Long, String>()
    runCatching {
        val projection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.RELATIVE_PATH)
        } else {
            @Suppress("DEPRECATION")
            arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DATA)
        }
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            null,
            null,
            null
        )?.use { cursor ->
            val idCol = cursor.getColumnIndex(MediaStore.Audio.Media._ID)
            val pathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
            } else {
                @Suppress("DEPRECATION")
                cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
            }
            if (idCol >= 0 && pathCol >= 0) {
                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idCol)
                    val rawPath = cursor.getString(pathCol).orEmpty().trim()
                    val folder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        rawPath.trimEnd('/').substringAfterLast('/').ifBlank { "Device" }
                    } else {
                        File(rawPath).parentFile?.name?.ifBlank { "Device" } ?: "Device"
                    }
                    folderByMediaId[mediaId] = folder
                }
            }
        }
    }

    val trackFolders = HashMap<String, String>(localTracks.size)
    val uniqueFolders = LinkedHashSet<String>()
    for (t in localTracks) {
        val parsedId = runCatching {
            val uri = android.net.Uri.parse(t.streamUrl)
            ContentUris.parseId(uri)
        }.getOrNull()
        val folder = (parsedId?.let { folderByMediaId[it] } ?: "Device").ifBlank { "Device" }
        trackFolders[t.id] = folder
        uniqueFolders.add(folder)
    }
    return FolderInfo(
        trackFolders = trackFolders,
        allFolders = uniqueFolders.sortedBy { it.lowercase() }
    )
}

private fun folderSizeBytes(dir: File): Long {
    if (!dir.exists()) return 0L
    return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
}

private fun formatMb(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) {
        String.format(Locale.US, "%.1f MB", mb)
    } else {
        val kb = (bytes / 1024.0).coerceAtLeast(0.0)
        String.format(Locale.US, "%.0f KB", kb)
    }
}
