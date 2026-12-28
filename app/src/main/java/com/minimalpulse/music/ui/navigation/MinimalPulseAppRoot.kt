package com.minimalpulse.music.ui.navigation

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.result.IntentSenderRequest
import com.minimalpulse.music.core.audio.TrackMetadataHelper
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.minimalpulse.music.core.permission.AudioPermissionManager
import com.minimalpulse.music.core.prefs.PlayerSettingsPreferences
import com.minimalpulse.music.data.remote.YouTubeNewPipeExtractor
import com.minimalpulse.music.ui.components.OtaUpdateDialog
import com.minimalpulse.music.core.update.OtaUpdateInfo
import com.minimalpulse.music.core.update.OtaUpdateHelper
import com.minimalpulse.music.core.spotify.SpotifyImportHelper
import com.minimalpulse.music.ui.components.MiniPlayerBar
import com.minimalpulse.music.ui.components.NowPlayingSheet
import com.minimalpulse.music.domain.model.Track
import com.minimalpulse.music.ui.components.QueueBottomSheet
import com.minimalpulse.music.ui.components.SuggestionsBottomSheet
import com.minimalpulse.music.ui.components.TrackOptionsBottomSheet
import com.minimalpulse.music.ui.screens.home.HomeScreen
import com.minimalpulse.music.ui.screens.library.LibraryScreen
import com.minimalpulse.music.ui.screens.search.SearchScreen
import com.minimalpulse.music.ui.screens.settings.PixelSettingsScreen
import com.minimalpulse.music.ui.theme.ArtworkColorHelper
import com.minimalpulse.music.ui.theme.PixelPalette
import com.minimalpulse.music.ui.theme.ThemeMode
import kotlin.math.abs

enum class AppTab(val label: String, val icon: ImageVector) {
    HOME("Home", Icons.Rounded.Home),
    SEARCH("Search", Icons.Rounded.Search),
    LIBRARY("Library", Icons.Rounded.LibraryMusic)
}

@Composable
fun MinimalPulseAppRoot(
    themeMode: ThemeMode,
    palette: PixelPalette,
    oledPureBlack: Boolean,
    incomingShareText: String? = null,
    onConsumeIncomingShare: () -> Unit = {},
    onThemeModeChange: (ThemeMode) -> Unit,
    onPaletteChange: (PixelPalette) -> Unit,
    onOledChange: (Boolean) -> Unit,
    viewModel: MainViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val playerState by viewModel.playerState.collectAsState()
    val allTracks by viewModel.allTracks.collectAsState()
    val downloadedTracks by viewModel.downloadedTracks.collectAsState()
    val localTracks by viewModel.localTracks.collectAsState()
    val playlists by viewModel.playlists.collectAsState()
    val playHistory by viewModel.playHistory.collectAsState()
    val syncSession by viewModel.syncSession.collectAsState()
    val syncBusy by viewModel.syncBusy.collectAsState()
    val spotifyImportState by viewModel.spotifyImportStatus.collectAsState()
    var showSpotifyDialog by remember { mutableStateOf(false) }
    var spotifyUrlInput by remember { mutableStateOf("") }

    LaunchedEffect(incomingShareText) {
        val shared = incomingShareText
        if (!shared.isNullOrBlank() && SpotifyImportHelper.extractPlaylistId(shared) != null) {
            spotifyUrlInput = shared
            showSpotifyDialog = true
            onConsumeIncomingShare()
        } else if (!shared.isNullOrBlank()) {
            onConsumeIncomingShare()
        }
    }

    val isSystemDark = isSystemInDarkTheme()
    val isDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    var currentTab by remember { mutableStateOf(AppTab.HOME) }
    var isPlayerExpanded by remember { mutableStateOf(false) }
    var autoOtaInfo by remember { mutableStateOf<OtaUpdateInfo?>(null) }
    var autoOtaDownloading by remember { mutableStateOf(false) }
    var autoOtaProgress by remember { mutableFloatStateOf(0f) }
    var autoOtaDownloaded by remember { mutableLongStateOf(0L) }
    var autoOtaTotal by remember { mutableLongStateOf(0L) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showSuggestionsSheet by remember { mutableStateOf(false) }
    val suggestions by viewModel.suggestions.collectAsState()
    val suggestionsLoading by viewModel.suggestionsLoading.collectAsState()
    val suggestionsTitle by viewModel.suggestionsTitle.collectAsState()
    var showSettingsScreen by remember { mutableStateOf(false) }
    var selectedTrackForMenu by remember { mutableStateOf<Pair<Track, String?>?>(null) }
    var trackForPlaylistDialog by remember { mutableStateOf<Track?>(null) }
    var trackForEditDialog by remember { mutableStateOf<Track?>(null) }
    var editTitleText by remember { mutableStateOf("") }
    var editArtistText by remember { mutableStateOf("") }
    var trackForInfoDialog by remember { mutableStateOf<Track?>(null) }
    var trackPendingDelete by remember { mutableStateOf<Track?>(null) }
    var hideShortClips by remember { mutableStateOf(PlayerSettingsPreferences.isHideShortClipsEnabled(context)) }
    var autoSave30sEnabled by remember { mutableStateOf(PlayerSettingsPreferences.isAutoSave30sEnabled(context)) }

    val deleteRequestLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val deleted = trackPendingDelete
        if (result.resultCode == Activity.RESULT_OK && deleted != null) {
            viewModel.removeLocalTrackFromLibrary(deleted.id)
        }
        trackPendingDelete = null
    }
    var quickPlaylistName by remember { mutableStateOf("") }
    var autoMatchArt by remember { mutableStateOf(PlayerSettingsPreferences.isAutoMatchArtEnabled(context)) }
    var hasAudioPermission by remember {
        mutableStateOf(AudioPermissionManager.hasAudioPermission(context))
    }

    // Real dominant hue extraction from playing album art when Auto-Match Album Art is ON
    val activeArtworkUrl = playerState.currentTrack?.artworkUrl
    val activeTrackId = playerState.currentTrack?.id
    LaunchedEffect(activeTrackId, activeArtworkUrl, autoMatchArt) {
        if (autoMatchArt && !activeArtworkUrl.isNullOrBlank()) {
            val extracted = ArtworkColorHelper.extractBestPalette(context, activeArtworkUrl)
            if (extracted != null && extracted != palette) {
                onPaletteChange(extracted)
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasAudioPermission = AudioPermissionManager.hasAudioPermission(context)
        if (hasAudioPermission) {
            viewModel.scanLocalMusic()
        }
    }

    LaunchedEffect(playerState.currentTrack?.id) {
        val cur = playerState.currentTrack
        if (cur != null) viewModel.refreshSuggestions(cur)
    }

    LaunchedEffect(Unit) {
        YouTubeNewPipeExtractor.preferredQuality = PlayerSettingsPreferences.getAudioQuality(context)
        OtaUpdateHelper.checkForUpdate().onSuccess { info ->
            if (info != null) {
                OtaUpdateHelper.postUpdateNotificationIfNew(context, info)
                autoOtaInfo = info
            }
        }
    }

    LaunchedEffect(isPlayerExpanded) {
        if (isPlayerExpanded) {
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }

    LaunchedEffect(hasAudioPermission) {
        if (hasAudioPermission) {
            viewModel.scanLocalMusic()
        }
    }

    BackHandler(enabled = !isPlayerExpanded && !showQueueSheet && !showSettingsScreen && currentTab != AppTab.HOME) {
        currentTab = AppTab.HOME
    }

    // Option 1: Back on Home minimizes cleanly to background (never destroys Activity)
    BackHandler(enabled = !isPlayerExpanded && !showQueueSheet && !showSettingsScreen && currentTab == AppTab.HOME) {
        (context as? Activity)?.moveTaskToBack(true)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            Box(modifier = Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = currentTab,
                    transitionSpec = { fadeIn() togetherWith fadeOut() },
                    label = "tabTransition"
                ) { tab ->
                    when (tab) {
                        AppTab.HOME -> HomeScreen(
                            tracks = remember(allTracks, hideShortClips) {
                                if (hideShortClips) allTracks.filter { !it.isLocal || it.durationMs == 0L || it.durationMs >= 30_000L }
                                else allTracks
                            },
                            playHistory = playHistory,
                            suggestions = suggestions,
                            suggestionsTitle = suggestionsTitle,
                            playerState = playerState,
                            offlineCount = downloadedTracks.size,
                            needsAudioPermission = !hasAudioPermission,
                            onRequestPermission = {
                                permissionLauncher.launch(AudioPermissionManager.requiredPermissions())
                            },
                            onOpenSettings = { AudioPermissionManager.openAppSettings(context) },
                            onOpenThemeSettings = { showSettingsScreen = true },
                            onOpenSearch = { currentTab = AppTab.SEARCH },
                            onOpenOfflineTab = { currentTab = AppTab.LIBRARY },
                            onOpenQueue = { showQueueSheet = true },
                            onExpandPlayer = { isPlayerExpanded = true },
                            onTogglePlayPause = viewModel.queueManager::togglePlayPause,
                            onSeekTo = viewModel.queueManager::seekTo,
                            // Strict manual queue: tapping a song only plays that selected song
                            onPlayTrack = { track, _ -> viewModel.queueManager.playTrack(track) },
                            onMoreClick = { track -> selectedTrackForMenu = track to null }
                        )

                        AppTab.SEARCH -> SearchScreen(
                            currentTrackId = playerState.currentTrack?.id,
                            liveTracks = allTracks,
                            // Strict manual queue: no random bulk search results dumped into queue
                            onPlayTrack = { track, _ -> viewModel.queueManager.playTrack(track) },
                            onMoreClick = { track -> selectedTrackForMenu = track to null }
                        )

                        AppTab.LIBRARY -> LibraryScreen(
                            allTracks = allTracks,
                            downloadedTracks = downloadedTracks,
                            localTracks = remember(localTracks, hideShortClips) {
                                if (hideShortClips) localTracks.filter { it.durationMs == 0L || it.durationMs >= 30_000L }
                                else localTracks
                            },
                            playlists = playlists,
                            currentTrackId = playerState.currentTrack?.id,
                            onPlayTrack = { track, list -> viewModel.queueManager.playTrack(track, list) },
                            onMoreClick = { track, playlistId -> selectedTrackForMenu = track to playlistId },
                            onDownloadAllOffline = viewModel::downloadAllOffline,
                            onRetryFailedDownloads = viewModel::retryFailedDownloads,
                            onClearAllOffline = viewModel::clearAllOfflineDownloads,
                            onCreatePlaylist = viewModel::createPlaylist,
                            onRenamePlaylist = viewModel::renamePlaylist,
                            onReorderPlaylist = viewModel::reorderPlaylistTracks,
                            onDeletePlaylist = viewModel::deletePlaylist,
                            onImportSpotifyClick = { showSpotifyDialog = true }
                        )
                    }
                }

                if (currentTab != AppTab.HOME) {
                    MiniPlayerBar(
                        state = playerState,
                        onExpand = { isPlayerExpanded = true },
                        onTogglePlayPause = viewModel.queueManager::togglePlayPause,
                        onOpenQueue = { showQueueSheet = true },
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }

            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
                modifier = Modifier.navigationBarsPadding()
            ) {
                AppTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { currentTab = tab },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            selectedTextColor = MaterialTheme.colorScheme.onSurface,
                            indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    )
                }
            }
        }

        // Full Settings screen triggered from top-right Profile icon (no 5th bottom nav tab)
        AnimatedVisibility(
            visible = showSettingsScreen,
            enter = slideInHorizontally(initialOffsetX = { it }) + fadeIn(),
            exit = slideOutHorizontally(targetOffsetX = { it }) + fadeOut()
        ) {
            PixelSettingsScreen(
                themeMode = themeMode,
                palette = palette,
                oledPureBlack = oledPureBlack,
                isDark = isDark,
                sleepRemainingSec = playerState.sleepRemainingSec,
                playlistCount = playlists.size,
                onThemeModeChange = onThemeModeChange,
                onPaletteChange = onPaletteChange,
                onOledChange = onOledChange,
                onSetSleepTimerMinutes = viewModel.queueManager::setSleepTimerMinutes,
                onAutoMatchArtChange = { autoMatchArt = it },
                onHideShortClipsChange = { hideShortClips = it },
                onAutoSave30sChange = { autoSave30sEnabled = it },
                syncSession = syncSession,
                syncBusy = syncBusy,
                onCloudSignIn = viewModel::signInCloudSync,
                onCloudPushNow = viewModel::pushCloudSyncNow,
                onCloudPullNow = viewModel::pullCloudSyncNow,
                onCloudLogout = viewModel::logoutCloudSync,
                onResetTasteProfile = viewModel::resetTasteProfile,
                onClearAllOffline = viewModel::clearAllOfflineDownloads,
                onBackupRestored = viewModel::reloadAfterRestore,
                onBack = { showSettingsScreen = false }
            )
        }

        AnimatedVisibility(
            visible = isPlayerExpanded && playerState.currentTrack != null,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
            ) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
        ) {
            val liveCurrentTrack = playerState.currentTrack?.let { cur ->
                allTracks.firstOrNull { it.id == cur.id } ?: cur
            }
            NowPlayingSheet(
                state = playerState,
                liveTrack = liveCurrentTrack,
                autoSave30sEnabled = autoSave30sEnabled,
                onCollapse = { isPlayerExpanded = false },
                onTogglePlayPause = viewModel.queueManager::togglePlayPause,
                onSeekTo = viewModel.queueManager::seekTo,
                onSkipNext = viewModel.queueManager::skipNext,
                onSkipPrevious = viewModel.queueManager::skipPrevious,
                onToggleShuffle = viewModel.queueManager::toggleShuffle,
                onCycleRepeat = viewModel.queueManager::cycleRepeatMode,
                onOpenQueue = { showQueueSheet = true },
                onOpenSuggestions = {
                    showSuggestionsSheet = true
                    if (suggestions.isEmpty()) viewModel.refreshSuggestions(liveCurrentTrack ?: playerState.currentTrack)
                },
                onAddToPlaylist = { trackForPlaylistDialog = liveCurrentTrack ?: playerState.currentTrack },
                onDownloadClick = {
                    val target = liveCurrentTrack ?: playerState.currentTrack
                    if (target != null) {
                        when (target.downloadStatus) {
                            com.minimalpulse.music.domain.model.DownloadStatus.DOWNLOADED -> {
                                Toast.makeText(context, "Saved offline", Toast.LENGTH_SHORT).show()
                            }
                            else -> viewModel.onDownloadAction(target)
                        }
                    }
                }
            )
        }

        if (showSuggestionsSheet) {
            SuggestionsBottomSheet(
                title = suggestionsTitle,
                suggestions = suggestions,
                isLoading = suggestionsLoading,
                currentTrackId = playerState.currentTrack?.id,
                onDismiss = { showSuggestionsSheet = false },
                onRefresh = { viewModel.refreshSuggestions(playerState.currentTrack) },
                onPlayTrack = { track -> viewModel.queueManager.playTrack(track) },
                onMoreClick = { track -> selectedTrackForMenu = track to null }
            )
        }

        if (showQueueSheet) {
            QueueBottomSheet(
                queue = playerState.queue,
                currentIndex = playerState.currentIndex,
                onDismiss = { showQueueSheet = false },
                onSelectIndex = viewModel.queueManager::playQueueIndex,
                onMoveItem = viewModel.queueManager::moveQueueItem,
                onRemoveIndex = viewModel.queueManager::removeFromQueue,
                onClearQueue = { viewModel.queueManager.clearQueue(keepCurrent = true) }
            )
        }

        val menuEntry = selectedTrackForMenu
        if (menuEntry != null) {
            val (rawMenuTrack, menuPlaylistId) = menuEntry
            val menuTrack = allTracks.firstOrNull { it.id == rawMenuTrack.id } ?: rawMenuTrack
            TrackOptionsBottomSheet(
                track = menuTrack,
                isInsidePlaylist = menuPlaylistId != null,
                onDismiss = { selectedTrackForMenu = null },
                onPlayNext = { viewModel.queueManager.playNext(menuTrack) },
                onAddToQueue = { viewModel.queueManager.addToQueue(menuTrack) },
                onAddToPlaylist = { trackForPlaylistDialog = menuTrack },
                onRemoveFromPlaylist = menuPlaylistId?.let { plId ->
                    { viewModel.removeTrackFromPlaylist(plId, menuTrack.id) }
                },
                onDownloadAction = { viewModel.onDownloadAction(menuTrack) },
                onGoToQueue = { showQueueSheet = true },
                onEditTags = {
                    editTitleText = menuTrack.title
                    editArtistText = menuTrack.artist
                    trackForEditDialog = menuTrack
                },
                onShowInfo = { trackForInfoDialog = menuTrack },
                onDeleteFromDevice = { trackPendingDelete = menuTrack },
                onShare = {
                    runCatching {
                        val shareText = if (menuTrack.artist.isNotBlank()) {
                            "${menuTrack.title} — ${menuTrack.artist}"
                        } else {
                            menuTrack.title
                        }
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, menuTrack.title)
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        context.startActivity(Intent.createChooser(intent, "Share song"))
                    }
                }
            )
        }

        autoOtaInfo?.let { info ->
        OtaUpdateDialog(
            info = info,
            isDownloading = autoOtaDownloading,
            progress = autoOtaProgress,
            downloadedBytes = autoOtaDownloaded,
            totalBytes = autoOtaTotal,
            onDismiss = { autoOtaInfo = null },
            onUpdateClick = {
                autoOtaDownloading = true
                autoOtaProgress = 0f
                autoOtaDownloaded = 0L
                autoOtaTotal = info.sizeBytes
                coroutineScope.launch {
                    val res = OtaUpdateHelper.downloadAndInstall(context, info.apkUrl) { pct, dl, tot ->
                        autoOtaProgress = pct
                        autoOtaDownloaded = dl
                        autoOtaTotal = tot
                    }
                    autoOtaDownloading = false
                    res.onFailure { err ->
                        Toast.makeText(
                            context,
                            "OTA failed: ${err.message ?: "error"}",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )
    }

    if (showSpotifyDialog) {
            AlertDialog(
                onDismissRequest = { showSpotifyDialog = false },
                title = { Text("Import Spotify Playlist") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Paste a public Spotify playlist link (or share directly from Spotify). Songs are auto-matched using JioSaavn, YT Music & Audius.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = spotifyUrlInput,
                            onValueChange = { spotifyUrlInput = it },
                            singleLine = true,
                            label = { Text("Spotify playlist URL") },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = SpotifyImportHelper.extractPlaylistId(spotifyUrlInput) != null,
                        onClick = {
                            val targetUrl = spotifyUrlInput.trim()
                            showSpotifyDialog = false
                            spotifyUrlInput = ""
                            viewModel.importSpotifyPlaylist(targetUrl)
                        }
                    ) { Text("Import") }
                },
                dismissButton = {
                    TextButton(onClick = { showSpotifyDialog = false }) { Text("Cancel") }
                }
            )
        }

        val impState = spotifyImportState
        if (impState != null) {
            AlertDialog(
                onDismissRequest = {},
                title = { Text("Importing Spotify…") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = impState.playlistName,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp
                        )
                        if (impState.total > 0) {
                            val frac = (impState.processed.toFloat() / impState.total.toFloat()).coerceIn(0f, 1f)
                            LinearProgressIndicator(
                                progress = { frac },
                                modifier = Modifier.fillMaxWidth()
                            )
                            Text(
                                text = "Matching ${impState.processed} / ${impState.total}  •  Added ${impState.matched}",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                    }
                },
                confirmButton = {}
            )
        }

        val editTrack = trackForEditDialog
        if (editTrack != null) {
            AlertDialog(
                onDismissRequest = { trackForEditDialog = null },
                title = { Text("Edit title & artist") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = editTitleText,
                            onValueChange = { editTitleText = it },
                            singleLine = true,
                            label = { Text("Title") },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = editArtistText,
                            onValueChange = { editArtistText = it },
                            singleLine = true,
                            label = { Text("Artist") },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        viewModel.updateTrackTags(editTrack, editTitleText, editArtistText)
                        trackForEditDialog = null
                    }) { Text("Save") }
                },
                dismissButton = {
                    TextButton(onClick = { trackForEditDialog = null }) { Text("Cancel") }
                }
            )
        }

        val infoTrack = trackForInfoDialog
        if (infoTrack != null) {
            val specs = remember(infoTrack.id) { TrackMetadataHelper.inspect(context, infoTrack) }
            AlertDialog(
                onDismissRequest = { trackForInfoDialog = null },
                title = { Text(infoTrack.title, maxLines = 1) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            "Artist" to infoTrack.artist,
                            "Format" to specs.format,
                            "Bitrate" to specs.bitrate,
                            "Sample Rate" to specs.sampleRate,
                            "File Size" to specs.fileSize,
                            "Duration" to specs.duration,
                            "Source" to specs.sourceLabel,
                            "Location" to specs.location
                        ).forEach { (k, v) ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(k, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(v, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { trackForInfoDialog = null }) { Text("Close") }
                }
            )
        }

        val delTrack = trackPendingDelete
        if (delTrack != null) {
            AlertDialog(
                onDismissRequest = { trackPendingDelete = null },
                title = { Text("Delete from device?") },
                text = { Text("\"${delTrack.title}\" will be permanently deleted from your phone storage.") },
                confirmButton = {
                    TextButton(onClick = {
                        val rawUri = delTrack.streamUrl
                        val ok = runCatching {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && rawUri.startsWith("content://")) {
                                val pi = MediaStore.createDeleteRequest(
                                    context.contentResolver,
                                    listOf(Uri.parse(rawUri))
                                )
                                deleteRequestLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                                true
                            } else {
                                false
                            }
                        }.getOrDefault(false)
                        if (!ok) {
                            val removed = runCatching {
                                if (rawUri.startsWith("content://")) {
                                    context.contentResolver.delete(Uri.parse(rawUri), null, null) > 0
                                } else {
                                    false
                                }
                            }.getOrDefault(false)
                            if (removed) {
                                viewModel.removeLocalTrackFromLibrary(delTrack.id)
                            } else {
                                Toast.makeText(context, "Could not delete file on this Android version", Toast.LENGTH_SHORT).show()
                            }
                            trackPendingDelete = null
                        }
                    }) {
                        Text("Delete", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { trackPendingDelete = null }) { Text("Cancel") }
                }
            )
        }

        val trackToSave = trackForPlaylistDialog
        if (trackToSave != null) {
            AlertDialog(
                onDismissRequest = { trackForPlaylistDialog = null },
                title = { Text("Add to Playlist") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (playlists.isNotEmpty()) {
                            playlists.forEach { pl ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .clickable {
                                            viewModel.addTrackToPlaylist(pl.id, trackToSave)
                                            trackForPlaylistDialog = null
                                        }
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = pl.name,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${pl.tracks.size}",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                        }
                        OutlinedTextField(
                            value = quickPlaylistName,
                            onValueChange = { quickPlaylistName = it },
                            singleLine = true,
                            label = { Text("Or create new playlist") },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            val clean = quickPlaylistName.trim()
                            if (clean.isNotEmpty()) {
                                viewModel.createPlaylistAndAddTrack(clean, trackToSave)
                                quickPlaylistName = ""
                            }
                            trackForPlaylistDialog = null
                        }
                    ) {
                        Text(if (quickPlaylistName.isNotBlank()) "Create" else "Done")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { trackForPlaylistDialog = null }) {
                        Text("Close")
                    }
                }
            )
        }
    }
}
