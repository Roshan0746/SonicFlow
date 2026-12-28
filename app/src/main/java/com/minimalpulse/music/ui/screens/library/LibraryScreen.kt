package com.minimalpulse.music.ui.screens.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import com.minimalpulse.music.core.prefs.UserPlaylist
import com.minimalpulse.music.domain.model.DownloadStatus
import com.minimalpulse.music.domain.model.Track
import com.minimalpulse.music.ui.components.TrackRowItem
import java.io.File
import java.util.Locale

private enum class PlaylistSort(val label: String) {
    MANUAL("Manual"),
    TITLE("Title A–Z"),
    ARTIST("Artist"),
    RECENT("Recent")
}

@Composable
fun LibraryScreen(
    allTracks: List<Track>,
    downloadedTracks: List<Track>,
    localTracks: List<Track>,
    playlists: List<UserPlaylist>,
    currentTrackId: String?,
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

    // Real storage calculation for offline downloads
    val offlineAudioBytes = remember(downloadedTracks) {
        downloadedTracks.filter { !it.isLocal }.sumOf { t ->
            val path = t.localPath
            if (!path.isNullOrBlank()) runCatching { File(path).length() }.getOrDefault(0L) else 0L
        }
    }
    val artCacheBytes = remember(downloadedTracks.size) {
        runCatching { folderSizeBytes(File(context.cacheDir, "image_cache")) }.getOrDefault(0L)
    }
    val failedCount = remember(allTracks) {
        allTracks.count { !it.isLocal && it.downloadStatus == DownloadStatus.FAILED }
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
            Text(
                text = "Library",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (selectedFilter == 2 && openedPlaylist == null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable(onClick = onImportSpotifyClick)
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
                            .clickable { showCreateDialog = true }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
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
                    onClick = { selectedFilter = 0; openedPlaylistId = null },
                    label = { Text("Downloads (${downloadedTracks.size})", maxLines = 1, softWrap = false) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                )
            }
            item {
                FilterChip(
                    selected = selectedFilter == 1,
                    onClick = { selectedFilter = 1; openedPlaylistId = null },
                    label = { Text("Device (${localTracks.size})", maxLines = 1, softWrap = false) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                )
            }
            item {
                FilterChip(
                    selected = selectedFilter == 2,
                    onClick = { selectedFilter = 2 },
                    label = { Text("Playlists (${playlists.size})", maxLines = 1, softWrap = false) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        // Crisp inline search pill for filtering 300+ Device, Downloads, or Playlist songs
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
                    fontSize = 13.sp
                )
            },
            leadingIcon = {
                Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp))
            },
            trailingIcon = {
                if (libraryQuery.isNotEmpty()) {
                    IconButton(onClick = { libraryQuery = "" }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear", modifier = Modifier.size(18.dp))
                    }
                }
            },
            shape = RoundedCornerShape(999.dp),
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
        val filteredLocal = remember(localTracks, q) {
            if (q.isEmpty()) localTracks
            else localTracks.filter { it.title.lowercase().contains(q) || it.artist.lowercase().contains(q) }
        }
        val filteredPlaylists = remember(playlists, q) {
            if (q.isEmpty()) playlists
            else playlists.filter { it.name.lowercase().contains(q) }
        }

        when (selectedFilter) {
            0 -> {
                LazyColumn(contentPadding = PaddingValues(bottom = 140.dp)) {
                    // Offline Storage Manager Card
                    item {
                        val totalBytes = (offlineAudioBytes + artCacheBytes).coerceAtLeast(1L)
                        val dlRatio = (offlineAudioBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f))
                                .padding(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = formatMb(offlineAudioBytes),
                                        fontSize = 24.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = "${downloadedTracks.size} offline track(s)",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (downloadedTracks.any { !it.isLocal }) {
                                    TextButton(
                                        onClick = { showClearOfflineDialog = true },
                                        colors = ButtonDefaults.textButtonColors(
                                            contentColor = MaterialTheme.colorScheme.error
                                        )
                                    ) {
                                        Text("Clear All", fontWeight = FontWeight.Bold)
                                    }
                                }
                            }

                            Spacer(Modifier.height(10.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxHeight()
                                        .fillMaxWidth(dlRatio)
                                        .clip(RoundedCornerShape(99.dp))
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Audio: ${formatMb(offlineAudioBytes)}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Art cache: ${formatMb(artCacheBytes)}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // Failed Download Retry Banner
                    if (failedCount > 0) {
                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.65f))
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "$failedCount download(s) failed",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Button(
                                    onClick = onRetryFailedDownloads,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    shape = RoundedCornerShape(99.dp)
                                ) {
                                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Retry", fontSize = 12.sp)
                                }
                            }
                        }
                    }

                    if (downloadedTracks.isEmpty()) {
                        item {
                            Text(
                                text = "No offline tracks yet. Tap ⋮ on any song and hit Save offline.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp)
                            )
                        }
                    } else {
                        items(items = filteredDownloads, key = { it.id }) { track ->
                            val sizeLabel = track.localPath?.let { path ->
                                val len = runCatching { File(path).length() }.getOrDefault(0L)
                                if (len > 0L) formatMb(len) else null
                            }
                            val displayTrack = if (sizeLabel != null) {
                                track.copy(artist = "${track.artist}  •  $sizeLabel")
                            } else {
                                track
                            }
                            TrackRowItem(
                                track = displayTrack,
                                isCurrentTrack = track.id == currentTrackId,
                                onPlayClick = { onPlayTrack(track, null) },
                                onMoreClick = { onMoreClick(track, null) }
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
                Box(modifier = Modifier.fillMaxSize()) {
                    LazyColumn(
                        state = deviceListState,
                        contentPadding = PaddingValues(end = if (letters.size >= 5) 22.dp else 0.dp, bottom = 140.dp)
                    ) {
                        if (localTracks.isEmpty()) {
                            item {
                                Text(
                                    text = "No local audio files found on this device.",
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
                                    onMoreClick = { onMoreClick(track, null) }
                                )
                            }
                        }
                    }

                    // Sleek A–Z fast-jump scrubber rail for 300+ Device songs
                    if (letters.size >= 5 && q.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 3.dp, bottom = 84.dp)
                                .clip(RoundedCornerShape(99.dp))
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
                                        .clickable {
                                            val targetIdx = filteredLocal.indexOfFirst {
                                                it.title.firstOrNull()?.uppercaseChar() == letter
                                            }
                                            if (targetIdx >= 0) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                scrubScope.launch {
                                                    deviceListState.scrollToItem(targetIdx)
                                                }
                                            }
                                        }
                                        .padding(vertical = 1.dp, horizontal = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            2 -> {
                if (openedPlaylist != null) {
                    val baseTracks = remember(openedPlaylist, liveMap) {
                        openedPlaylist.tracks.map { it.toDomain(liveMap) }
                    }
                    val filteredBase = remember(baseTracks, q) { if (q.isEmpty()) baseTracks else baseTracks.filter { it.title.lowercase().contains(q) || it.artist.lowercase().contains(q) } }
                    val sortedTracks = remember(filteredBase, playlistSort) {
                        when (playlistSort) {
                            PlaylistSort.MANUAL -> filteredBase
                            PlaylistSort.TITLE -> filteredBase.sortedBy { it.title.lowercase() }
                            PlaylistSort.ARTIST -> filteredBase.sortedBy { it.artist.lowercase() }
                            PlaylistSort.RECENT -> filteredBase.reversed()
                        }
                    }

                    // Local 120Hz reorder list (only active in Manual sort mode)
                    val dragList = remember { mutableStateListOf<Track>() }
                    LaunchedEffect(baseTracks) {
                        dragList.clear()
                        dragList.addAll(baseTracks)
                    }
                    var draggedIndex by remember { mutableIntStateOf(-1) }
                    var dragOffsetY by remember { mutableFloatStateOf(0f) }
                    var rowHeightPx by remember { mutableFloatStateOf(160f) }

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
                        PlaylistMosaicArt(
                            tracks = baseTracks,
                            sizeDp = 56
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = openedPlaylist.name,
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${baseTracks.size} songs • Local + Online",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = {
                            renameText = openedPlaylist.name
                            showRenameDialog = true
                        }) {
                            Icon(Icons.Rounded.Edit, contentDescription = "Rename playlist")
                        }
                        IconButton(onClick = {
                            onDeletePlaylist(openedPlaylist.id)
                            openedPlaylistId = null
                        }) {
                            Icon(
                                Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete playlist",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    // Actions: Play All + Save All Offline
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                val first = sortedTracks.firstOrNull() ?: return@Button
                                onPlayTrack(first, sortedTracks)
                            },
                            enabled = sortedTracks.isNotEmpty(),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Play All")
                        }
                        Button(
                            onClick = { onDownloadAllOffline(baseTracks) },
                            enabled = baseTracks.any { !it.isLocal && !it.isDownloaded },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Save Offline")
                        }
                    }

                    // Sort Chips
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(PlaylistSort.entries) { sort ->
                            FilterChip(
                                selected = playlistSort == sort,
                                onClick = { playlistSort = sort },
                                label = { Text(sort.label, fontSize = 12.sp) }
                            )
                        }
                    }

                    LazyColumn(contentPadding = PaddingValues(bottom = 140.dp)) {
                        if (baseTracks.isEmpty()) {
                            item {
                                Text(
                                    text = "Playlist is empty. Tap ⋮ on any local or online song and pick Add to playlist.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp)
                                )
                            }
                        } else if (playlistSort == PlaylistSort.MANUAL && q.isEmpty()) {
                            itemsIndexed(items = dragList, key = { _, t -> t.id }) { index, track ->
                                val isDragging = index == draggedIndex
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .zIndex(if (isDragging) 1f else 0f)
                                        .onSizeChanged { sz ->
                                            if (sz.height > 40) rowHeightPx = sz.height.toFloat()
                                        }
                                        .graphicsLayer {
                                            translationY = if (isDragging) dragOffsetY else 0f
                                            scaleX = if (isDragging) 1.02f else 1f
                                            scaleY = if (isDragging) 1.02f else 1f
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
                                            .pointerInput(dragList.size) {
                                                detectDragGestures(
                                                    onDragStart = {
                                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        draggedIndex = dragList.indexOfFirst { it.id == track.id }
                                                        dragOffsetY = 0f
                                                    },
                                                    onDrag = { change, dragAmount ->
                                                        change.consume()
                                                        if (draggedIndex < 0) return@detectDragGestures
                                                        dragOffsetY += dragAmount.y
                                                        val threshold = rowHeightPx * 0.55f
                                                        if (dragOffsetY > threshold && draggedIndex < dragList.lastIndex) {
                                                            val item = dragList.removeAt(draggedIndex)
                                                            draggedIndex += 1
                                                            dragList.add(draggedIndex, item)
                                                            dragOffsetY -= rowHeightPx
                                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        } else if (dragOffsetY < -threshold && draggedIndex > 0) {
                                                            val item = dragList.removeAt(draggedIndex)
                                                            draggedIndex -= 1
                                                            dragList.add(draggedIndex, item)
                                                            dragOffsetY += rowHeightPx
                                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        }
                                                    },
                                                    onDragEnd = {
                                                        onReorderPlaylist(openedPlaylist.id, dragList.map { it.id })
                                                        draggedIndex = -1
                                                        dragOffsetY = 0f
                                                    },
                                                    onDragCancel = {
                                                        draggedIndex = -1
                                                        dragOffsetY = 0f
                                                    }
                                                )
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DragHandle,
                                            contentDescription = "Reorder",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    TrackRowItem(
                                        track = track,
                                        isCurrentTrack = track.id == currentTrackId,
                                        onPlayClick = { onPlayTrack(track, null) },
                                        onMoreClick = { onMoreClick(track, openedPlaylist.id) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        } else {
                            items(items = sortedTracks, key = { it.id }) { track ->
                                TrackRowItem(
                                    track = track,
                                    isCurrentTrack = track.id == currentTrackId,
                                    onPlayClick = { onPlayTrack(track, null) },
                                    onMoreClick = { onMoreClick(track, openedPlaylist.id) }
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 140.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (playlists.isEmpty()) {
                            item {
                                Text(
                                    text = "No playlists yet. Tap + New to mix Local & Online songs together.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 24.dp)
                                )
                            }
                        } else {
                            items(items = filteredPlaylists, key = { it.id }) { pl ->
                                val resolved = pl.tracks.map { it.toDomain(liveMap) }
                                val offlineCount = resolved.count { it.isLocal || it.isDownloaded }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(MaterialTheme.colorScheme.surface)
                                        .clickable {
                                            openedPlaylistId = pl.id
                                            playlistSort = PlaylistSort.MANUAL
                                        }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    PlaylistMosaicArt(tracks = resolved, sizeDp = 54)
                                    Spacer(Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = pl.name,
                                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${pl.tracks.size} songs • $offlineCount offline",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.Rounded.PlaylistPlay,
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

    if (showCreateDialog) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("New Playlist") },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    singleLine = true,
                    label = { Text("Playlist name") },
                    shape = RoundedCornerShape(14.dp),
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
            title = { Text("Rename Playlist") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    label = { Text("New name") },
                    shape = RoundedCornerShape(14.dp),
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
            title = { Text("Clear all offline downloads?") },
            text = {
                Text(
                    "This deletes ${downloadedTracks.count { !it.isLocal }} downloaded online track(s) (${formatMb(offlineAudioBytes)}). Your local device music won't be touched."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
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
    val arts = remember(tracks) {
        tracks.mapNotNull { it.artworkUrl?.takeIf { u -> u.isNotBlank() } }.distinct().take(4)
    }
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center
    ) {
        when {
            arts.size >= 4 -> Column(modifier = Modifier.fillMaxSize()) {
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    AsyncImage(model = arts[0], contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxHeight())
                    AsyncImage(model = arts[1], contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxHeight())
                }
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    AsyncImage(model = arts[2], contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxHeight())
                    AsyncImage(model = arts[3], contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.weight(1f).fillMaxHeight())
                }
            }
            arts.isNotEmpty() -> AsyncImage(
                model = arts[0],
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
