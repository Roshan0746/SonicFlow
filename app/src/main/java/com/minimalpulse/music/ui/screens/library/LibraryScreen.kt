package com.minimalpulse.music.ui.screens.library

import android.content.ContentUris
import android.os.Build
import android.os.StatFs
import android.provider.MediaStore
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.border
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOff
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import com.minimalpulse.music.ui.components.AccountSettingsAvatar
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.ui.graphics.StrokeCap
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
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.minimalpulse.music.core.prefs.DownloadOrigin
import com.minimalpulse.music.core.prefs.FailedDownloadEntry
import com.minimalpulse.music.core.prefs.PlayerSettingsPreferences
import com.minimalpulse.music.core.prefs.UserPlaylist
import com.minimalpulse.music.domain.model.DownloadStatus
import com.minimalpulse.music.domain.model.Track
import com.minimalpulse.music.ui.components.OfflineListeningStatsCard
import com.minimalpulse.music.ui.components.SmartPlaylistsRow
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
    onDeleteDuplicateTrack: (Track) -> Unit = {},
    onImportSpotifyClick: () -> Unit,
    onImportYouTubeClick: () -> Unit = {},
    onPlayNext: (Track) -> Unit = {},
    userDisplayName: String? = null,
    userPhotoUrl: String? = null,
    onOpenThemeSettings: () -> Unit = {}
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current

    var selectedFilter by remember { mutableIntStateOf(2) } // 2 = Unified Playlists Hub (default), 0 = Downloads, 1 = Device
    var openedPlaylistId by remember { mutableStateOf<String?>(null) }
    var playlistSort by remember { mutableStateOf(PlaylistSort.MANUAL) }
    var selectedFolder by remember { mutableStateOf("All") }
    var showManageFoldersDialog by remember { mutableStateOf(false) }
    var showAddMenu by remember { mutableStateOf(false) }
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
    BackHandler(enabled = openedPlaylistId != null) { openedPlaylistId = null }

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
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.28f),
                            shape = CircleShape
                        )
                        .bouncyPress(
                            scale = 0.90f,
                            haptic = HapticFeedbackType.TextHandleMove,
                            onClick = {
                                selectedFilter = 2
                                openedPlaylistId = null
                                showCreateDialog = true
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "New playlist",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                AccountSettingsAvatar(
                    userDisplayName = userDisplayName,
                    photoUrl = userPhotoUrl,
                    onClick = onOpenThemeSettings,
                    size = 40.dp
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        // V56 M4 Frosted Glass Split Filter Pill + Detached Shuffle FAB
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.80f))
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f),
                        shape = CircleShape
                    )
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val filterTabs = listOf(
                    Triple(2, "Playlists", playlists.size),
                    Triple(0, "Downloads", downloadedTracks.size),
                    Triple(1, "Device", visibleLocalTracks.size)
                )
                filterTabs.forEach { (idx, label, count) ->
                    val isSelected = selectedFilter == idx
                    val pillBg by animateColorAsState(
                        targetValue = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                        animationSpec = tween(200),
                        label = "libFilterBg"
                    )
                    val pillFg by animateColorAsState(
                        targetValue = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = tween(180),
                        label = "libFilterFg"
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(pillBg)
                            .bouncyPress(
                                scale = 0.94f,
                                haptic = HapticFeedbackType.TextHandleMove,
                                onClick = {
                                    selectedFilter = idx
                                    if (idx != 2) openedPlaylistId = null
                                }
                            )
                            .padding(horizontal = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (isSelected) "$label $count" else label,
                            fontSize = 11.5.sp,
                            lineHeight = 13.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = pillFg,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
                        )
                    }
                }
            }

            val shufflePool = when (selectedFilter) {
                0 -> downloadedTracks
                1 -> visibleLocalTracks
                else -> downloadedTracks.ifEmpty { visibleLocalTracks }
            }
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(
                        if (shufflePool.isNotEmpty()) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f)
                        else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.60f)
                    )
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f),
                        shape = CircleShape
                    )
                    .bouncyPress(
                        scale = 0.92f,
                        haptic = HapticFeedbackType.TextHandleMove,
                        onClick = {
                            if (shufflePool.isNotEmpty()) {
                                val shuffled = shufflePool.shuffled()
                                onPlayTrack(shuffled.first(), shuffled)
                            }
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = "Shuffle",
                    tint = if (shufflePool.isNotEmpty()) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        // Compact 42.dp pill search bar matching the rest of the M3 Expressive UI
        val searchPlaceholder = when {
            openedPlaylist != null -> "Search in ${openedPlaylist.name}…"
            selectedFilter == 0 -> "Search in Downloads…"
            selectedFilter == 1 -> "Search in Device…"
            else -> "Search playlists…"
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(42.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.88f))
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                    shape = CircleShape
                )
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Search,
                contentDescription = null,
                modifier = Modifier.size(17.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (libraryQuery.isEmpty()) {
                    Text(
                        text = searchPlaceholder,
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.82f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = libraryQuery,
                    onValueChange = { libraryQuery = it },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (libraryQuery.isNotEmpty()) {
                IconButton(
                    onClick = { libraryQuery = "" },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear",
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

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
                    val capMb = remember(downloadedTracks.size, offlineAudioBytes) {
                        PlayerSettingsPreferences.getOfflineStorageCapMb(context)
                    }
                    val deviceFreeBytes = remember(downloadedTracks.size, offlineAudioBytes) {
                        runCatching {
                            val stat = StatFs(context.filesDir.absolutePath)
                            stat.availableBytes
                        }.getOrDefault(0L)
                    }
                    val targetDlRatio = if (capMb > 0) {
                        val capBytes = capMb.toLong() * 1024L * 1024L
                        (offlineAudioBytes.toFloat() / capBytes.toFloat()).coerceIn(0f, 1f)
                    } else {
                        val usedPool = (offlineAudioBytes + artCacheBytes).toFloat()
                        val denom = (usedPool + deviceFreeBytes.toFloat()).coerceAtLeast(1f)
                        (usedPool / denom).coerceIn(if (usedPool > 0f) 0.04f else 0f, 1f)
                    }
                    val dlRatioState = animateFloatAsState(
                        targetValue = targetDlRatio,
                        animationSpec = spring(dampingRatio = 1.0f, stiffness = Spring.StiffnessLow),
                        label = "storageBarRatio"
                    )
                    val barPrimary = MaterialTheme.colorScheme.primary
                    var showFailedDetails by remember { mutableStateOf(false) }
                    var dlOriginFilter by remember { mutableIntStateOf(0) } // 0=All, 1=Pinned, 2=Auto
                    var dlSortMode by remember { mutableIntStateOf(0) } // 0=Recent, 1=Size, 2=A-Z
                    val visibleDownloads = remember(filteredDownloads, dlOriginFilter, dlSortMode, downloadOrigins, storageStats.perTrackLabels) {
                        val filteredByOrigin = when (dlOriginFilter) {
                            1 -> filteredDownloads.filter { downloadOrigins[it.id] == DownloadOrigin.PINNED }
                            2 -> filteredDownloads.filter { downloadOrigins[it.id] == DownloadOrigin.AUTO }
                            else -> filteredDownloads
                        }
                        when (dlSortMode) {
                            1 -> filteredByOrigin.sortedByDescending {
                                storageStats.perTrackLabels[it.id]?.substringBefore(" ")?.toDoubleOrNull() ?: 0.0
                            }
                            2 -> filteredByOrigin.sortedBy { it.title.lowercase() }
                            else -> filteredByOrigin
                        }
                    }

                    LazyColumn(contentPadding = PaddingValues(bottom = 178.dp)) {
                        // Flagship M3 Expressive Circular Storage Ring Hero
                        item(key = "storage_card") {
                            val pctUsed = (dlRatioState.value * 100f).toInt().coerceIn(0, 100)
                            val limitShort = if (capMb > 0) {
                                "/ ${if (capMb >= 1024) "${capMb / 1024} GB" else "$capMb MB"}"
                            } else if (deviceFreeBytes > 0L) {
                                "• ${formatGb(deviceFreeBytes)} free"
                            } else {
                                "• Unlimited"
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f))
                                    .padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier.size(66.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(
                                        progress = { dlRatioState.value.coerceIn(0.02f, 1f) },
                                        modifier = Modifier.size(66.dp),
                                        color = barPrimary,
                                        trackColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.11f),
                                        strokeWidth = 6.5.dp,
                                        strokeCap = StrokeCap.Round
                                    )
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = "$pctUsed%",
                                            fontSize = 15.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
                                        )
                                        Text(
                                            text = "used",
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.Bottom,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(
                                            text = formatMb(offlineAudioBytes),
                                            fontSize = 19.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum")
                                        )
                                        Text(
                                            text = limitShort,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(bottom = 2.dp),
                                            maxLines = 1
                                        )
                                    }
                                    Text(
                                        text = "${downloadedTracks.size} songs ready offline",
                                        fontSize = 11.5.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum")
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(top = 6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .height(30.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.72f))
                                                .border(
                                                    width = 1.dp,
                                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                                    shape = CircleShape
                                                )
                                                .padding(horizontal = 11.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = "Art ${formatMb(artCacheBytes)}",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                maxLines = 1
                                            )
                                        }
                                        if (downloadedTracks.isNotEmpty()) {
                                            Row(
                                                modifier = Modifier
                                                    .height(30.dp)
                                                    .clip(CircleShape)
                                                    .background(MaterialTheme.colorScheme.primary)
                                                    .bouncyPress(
                                                        scale = 0.94f,
                                                        haptic = HapticFeedbackType.TextHandleMove,
                                                        onClick = {
                                                            val shuffled = downloadedTracks.shuffled()
                                                            shuffled.firstOrNull()?.let { first ->
                                                                onPlayTrack(first, shuffled)
                                                            }
                                                        }
                                                    )
                                                    .padding(horizontal = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Shuffle,
                                                    contentDescription = "Shuffle downloads",
                                                    tint = MaterialTheme.colorScheme.onPrimary,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                                Text(
                                                    text = "Shuffle",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onPrimary,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Expandable Failed Downloads Queue Banner (tap to see exact songs in small text)
                        if (totalFailedCount > 0) {
                            item(key = "failed_banner") {
                                val fallbackFailed = remember(allTracks, failedDownloads) {
                                    if (failedDownloads.isNotEmpty()) emptyList()
                                    else allTracks.filter { !it.isLocal && it.downloadStatus == DownloadStatus.FAILED }
                                }
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 4.dp)
                                        .clip(PixelShapes.SmallCard)
                                        .background(MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f))
                                        .padding(horizontal = 14.dp, vertical = 9.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    showFailedDetails = !showFailedDetails
                                                }
                                                .padding(vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "$totalFailedCount download(s) failed",
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
                                                )
                                                if (!latestFailReason.isNullOrBlank() && !showFailedDetails) {
                                                    Text(
                                                        text = "Tap to view • $latestFailReason",
                                                        fontSize = 10.5.sp,
                                                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.78f),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                } else if (!showFailedDetails) {
                                                    Text(
                                                        text = "Tap to see which song(s)",
                                                        fontSize = 10.5.sp,
                                                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.75f),
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                            Icon(
                                                imageVector = if (showFailedDetails) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                                contentDescription = if (showFailedDetails) "Hide failed list" else "Show failed list",
                                                tint = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        Spacer(Modifier.width(6.dp))
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            TextButton(
                                                onClick = {
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    showFailedDetails = false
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

                                    AnimatedVisibility(
                                        visible = showFailedDetails,
                                        enter = expandVertically(tween(180)) + fadeIn(tween(150)),
                                        exit = shrinkVertically(tween(140)) + fadeOut(tween(110))
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 6.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            if (failedDownloads.isNotEmpty()) {
                                                failedDownloads.forEach { entry ->
                                                    val shortReason = entry.reason.takeIf { it.isNotBlank() } ?: "Download failed"
                                                    Text(
                                                        text = "• ${entry.track.title} — $shortReason",
                                                        fontSize = 11.sp,
                                                        lineHeight = 14.sp,
                                                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.88f),
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            } else {
                                                fallbackFailed.forEach { t ->
                                                    Text(
                                                        text = "• ${t.title} — ${t.artist}",
                                                        fontSize = 11.sp,
                                                        lineHeight = 14.sp,
                                                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.88f),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (downloadedTracks.isNotEmpty()) {
                            item(key = "dl_filter_sort_row") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf("All", "Pinned", "Auto").forEachIndexed { idx, label ->
                                            val selected = dlOriginFilter == idx
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (selected) MaterialTheme.colorScheme.primary
                                                        else MaterialTheme.colorScheme.surfaceVariant
                                                    )
                                                    .bouncyPress(
                                                        scale = 0.94f,
                                                        haptic = HapticFeedbackType.TextHandleMove,
                                                        onClick = { dlOriginFilter = idx }
                                                    )
                                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                                            ) {
                                                Text(
                                                    text = label,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                                    color = if (selected) MaterialTheme.colorScheme.onPrimary
                                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                    val sortLabel = when (dlSortMode) {
                                        1 -> "Size"
                                        2 -> "A–Z"
                                        else -> "Recent"
                                    }
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .bouncyPress(
                                                scale = 0.94f,
                                                haptic = HapticFeedbackType.TextHandleMove,
                                                onClick = { dlSortMode = (dlSortMode + 1) % 3 }
                                            )
                                            .padding(horizontal = 11.dp, vertical = 5.dp)
                                    ) {
                                        Text(
                                            text = "Sort: $sortLabel ▾",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        if (downloadedTracks.isEmpty()) {
                            item(key = "dl_empty") {
                                Text(
                                    text = "No downloads yet. Tap ⋮ on any song to save offline.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp)
                                )
                            }
                        } else {
                            items(items = visibleDownloads, key = { it.id }) { track ->
                                val sizeLabel = storageStats.perTrackLabels[track.id]
                                val originText = when (downloadOrigins[track.id]) {
                                    DownloadOrigin.PINNED -> "Pinned"
                                    DownloadOrigin.AUTO -> "Auto"
                                    null -> null
                                }
                                val originBadge = listOfNotNull(originText, sizeLabel).joinToString(" • ").ifBlank { null }
                                var dragOffsetX by remember(track.id) { mutableFloatStateOf(0f) }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .animateItem(
                                            fadeInSpec = tween(180),
                                            placementSpec = spring(0.82f, Spring.StiffnessMediumLow),
                                            fadeOutSpec = tween(120)
                                        )
                                        .pointerInput(track.id) {
                                            detectHorizontalDragGestures(
                                                onDragEnd = {
                                                    if (dragOffsetX >= 140f) {
                                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                        onPlayNext(track)
                                                    }
                                                    dragOffsetX = 0f
                                                },
                                                onDragCancel = { dragOffsetX = 0f },
                                                onHorizontalDrag = { change, dragAmount ->
                                                    val next = (dragOffsetX + dragAmount).coerceIn(0f, 180f)
                                                    if (next > 0f) {
                                                        change.consume()
                                                        dragOffsetX = next
                                                    }
                                                }
                                            )
                                        }
                                ) {
                                    if (dragOffsetX > 16f) {
                                        Box(
                                            modifier = Modifier
                                                .matchParentSize()
                                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = (dragOffsetX / 150f).coerceIn(0.2f, 0.9f)))
                                                .padding(start = 18.dp),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            Text(
                                                text = "Play Next",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                    Box(
                                        modifier = Modifier.offset { IntOffset(dragOffsetX.toInt(), 0) }
                                    ) {
                                        TrackRowItem(
                                            track = track,
                                            isCurrentTrack = track.id == currentTrackId,
                                            offlineOriginBadge = originBadge,
                                            onPlayClick = { onPlayTrack(track, visibleDownloads) },
                                            onMoreClick = { onMoreClick(track, null) }
                                        )
                                    }
                                }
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
                                item(key = "folder_dups") {
                                    var showDupSheetLocal by remember { mutableStateOf(false) }
                                    val dupCount = remember(visibleLocalTracks) {
                                        com.minimalpulse.music.ui.components.findDuplicateGroups(visibleLocalTracks).sumOf { it.extras.size }
                                    }
                                    if (dupCount > 0) {
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.primaryContainer)
                                                .bouncyPress(
                                                    scale = 0.94f,
                                                    haptic = HapticFeedbackType.TextHandleMove,
                                                    onClick = { showDupSheetLocal = true }
                                                )
                                                .padding(horizontal = 11.dp, vertical = 6.dp)
                                        ) {
                                            Text(
                                                text = "Duplicates $dupCount",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                    if (showDupSheetLocal) {
                                        com.minimalpulse.music.ui.components.DuplicateCleanerSheet(
                                            tracks = visibleLocalTracks,
                                            onDeleteTrack = { extra -> onDeleteDuplicateTrack(extra) },
                                            onDeleteAllExtras = { extras ->
                                                extras.firstOrNull()?.let { onDeleteDuplicateTrack(it) }
                                                showDupSheetLocal = false
                                            },
                                            onDismiss = { showDupSheetLocal = false }
                                        )
                                    }
                                }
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
                                contentPadding = PaddingValues(end = if (letters.size >= 5) 22.dp else 0.dp, bottom = 178.dp)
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
                                            onPlayClick = { onPlayTrack(track, filteredLocal) },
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
                                        .padding(end = 3.dp, bottom = 172.dp)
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

                                LazyColumn(contentPadding = PaddingValues(bottom = 178.dp)) {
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
                                                animationSpec = spring(dampingRatio = 1.0f, stiffness = Spring.StiffnessMedium),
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
                                                    onPlayClick = { onPlayTrack(track, dragList.toList()) },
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
                                                onPlayClick = { onPlayTrack(track, sortedTracks) },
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
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 178.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                item(key = "unified_library_bento") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(20.dp))
                                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
                                                .border(
                                                    width = 1.dp,
                                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.22f),
                                                    shape = RoundedCornerShape(20.dp)
                                                )
                                                .bouncyPress(
                                                    scale = 0.96f,
                                                    haptic = HapticFeedbackType.TextHandleMove,
                                                    onClick = { selectedFilter = 0 }
                                                )
                                                .padding(horizontal = 12.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(9.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.DownloadDone,
                                                    contentDescription = "Downloads",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "Downloads",
                                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    maxLines = 1
                                                )
                                                Text(
                                                    text = "${downloadedTracks.size} songs",
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.80f),
                                                    maxLines = 1,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(20.dp))
                                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                                .border(
                                                    width = 1.dp,
                                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.32f),
                                                    shape = RoundedCornerShape(20.dp)
                                                )
                                                .bouncyPress(
                                                    scale = 0.96f,
                                                    haptic = HapticFeedbackType.TextHandleMove,
                                                    onClick = { selectedFilter = 1 }
                                                )
                                                .padding(horizontal = 12.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(9.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(34.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(MaterialTheme.colorScheme.secondaryContainer),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.MusicNote,
                                                    contentDescription = "On Device",
                                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "On Device",
                                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1
                                                )
                                                Text(
                                                    text = "${visibleLocalTracks.size} songs",
                                                    fontSize = 11.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
                                                )
                                            }
                                        }
                                    }
                                }
                                item(key = "listening_stats_card") {
                                    OfflineListeningStatsCard(
                                        allTracks = allTracks,
                                        onPlayTrack = { track -> onPlayTrack(track, allTracks) }
                                    )
                                }
                                item(key = "smart_playlists_row") {
                                    SmartPlaylistsRow(
                                        allTracks = allTracks,
                                        onPlayList = { list ->
                                            list.firstOrNull()?.let { first -> onPlayTrack(first, list) }
                                        },
                                        onPlayTrackFromList = { track, list ->
                                            onPlayTrack(track, list)
                                        }
                                    )
                                }
                                item(key = "add_new_playlist_row") {
                                    Box {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(PixelShapes.MediumCard)
                                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                                .bouncyPress(
                                                    scale = 0.98f,
                                                    haptic = HapticFeedbackType.TextHandleMove,
                                                    onClick = { showAddMenu = true }
                                                )
                                                .padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .clip(RoundedCornerShape(13.dp))
                                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Add,
                                                    contentDescription = "Add new playlist",
                                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "Add new playlist",
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = "Create or import from Spotify / YT Music",
                                                    fontSize = 11.5.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        DropdownMenu(
                                            expanded = showAddMenu,
                                            onDismissRequest = { showAddMenu = false },
                                            shape = RoundedCornerShape(18.dp),
                                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                                        ) {
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = "New playlist",
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Add,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                },
                                                onClick = {
                                                    showAddMenu = false
                                                    showCreateDialog = true
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = "Import from Spotify",
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Rounded.MusicNote,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.primary
                                                    )
                                                },
                                                onClick = {
                                                    showAddMenu = false
                                                    onImportSpotifyClick()
                                                }
                                            )
                                            DropdownMenuItem(
                                                text = {
                                                    Text(
                                                        text = "Import from YouTube Music",
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Rounded.PlayArrow,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.error
                                                    )
                                                },
                                                onClick = {
                                                    showAddMenu = false
                                                    onImportYouTubeClick()
                                                }
                                            )
                                        }
                                    }
                                }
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
                                                    text = "${pl.tracks.size} ${if (pl.tracks.size == 1) "song" else "songs"} • $offlineCount offline",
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

private fun formatGb(bytes: Long): String {
    val gb = bytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
    return if (gb >= 10.0) String.format(java.util.Locale.getDefault(), "%.0f GB", gb)
    else String.format(java.util.Locale.getDefault(), "%.1f GB", gb)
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
