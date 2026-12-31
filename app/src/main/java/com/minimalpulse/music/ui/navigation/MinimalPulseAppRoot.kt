package com.minimalpulse.music.ui.navigation

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarDefaults
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.haze
import dev.chrisbanes.haze.hazeChild
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.minimalpulse.music.core.audio.TrackMetadataHelper
import com.minimalpulse.music.core.permission.AudioPermissionManager
import com.minimalpulse.music.core.prefs.DownloadOrigin
import com.minimalpulse.music.core.prefs.PlayerSettingsPreferences
import com.minimalpulse.music.core.spotify.SpotifyImportHelper
import com.minimalpulse.music.data.remote.YouTubePlaylistImportHelper
import com.minimalpulse.music.core.update.OtaUpdateHelper
import com.minimalpulse.music.core.update.OtaUpdateInfo
import com.minimalpulse.music.data.remote.YouTubeNewPipeExtractor
import com.minimalpulse.music.domain.model.DownloadStatus
import com.minimalpulse.music.domain.model.Track
import com.minimalpulse.music.ui.components.AppTourOverlay
import com.minimalpulse.music.ui.components.LocalTourTargets
import com.minimalpulse.music.ui.components.TourTargets
import com.minimalpulse.music.ui.components.tourTarget
import androidx.compose.runtime.CompositionLocalProvider
import com.minimalpulse.music.ui.components.MiniPlayerBar
import com.minimalpulse.music.ui.components.bouncyPress
import com.minimalpulse.music.core.util.AlbumResolver
import com.minimalpulse.music.ui.components.AlbumDetailSheet
import com.minimalpulse.music.ui.components.ArtistDetailSheet
import com.minimalpulse.music.ui.components.FavoritesSheet
import com.minimalpulse.music.ui.components.LyricsOverlaySheet
import com.minimalpulse.music.core.prefs.PlaylistShareHelper
import com.minimalpulse.music.ui.components.NowPlayingSheet
import com.minimalpulse.music.ui.components.OtaUpdateDialog
import com.minimalpulse.music.ui.components.QueueBottomSheet
import com.minimalpulse.music.ui.components.SuggestionsBottomSheet
import com.minimalpulse.music.ui.components.TrackOptionsBottomSheet
import com.minimalpulse.music.ui.screens.home.HomeScreen
import com.minimalpulse.music.ui.screens.library.LibraryScreen
import com.minimalpulse.music.ui.screens.search.SearchScreen
import com.minimalpulse.music.ui.screens.settings.PixelSettingsScreen
import com.minimalpulse.music.ui.theme.ArtworkColorHelper
import com.minimalpulse.music.ui.theme.ExpressiveEase
import com.minimalpulse.music.ui.theme.PixelPalette
import com.minimalpulse.music.ui.theme.PixelShapes
import com.minimalpulse.music.ui.theme.ThemeMode
import kotlinx.coroutines.launch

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
    openOtaRequested: Boolean = false,
    onOtaRequestConsumed: () -> Unit = {},
    onThemeModeChange: (ThemeMode) -> Unit,
    onPaletteChange: (PixelPalette) -> Unit,
    onAutoPaletteChange: (PixelPalette) -> Unit = onPaletteChange,
    onDynamicSeedChange: (Int?) -> Unit = {},
    onOledChange: (Boolean) -> Unit,
    viewModel: MainViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val playerState by viewModel.playerState.collectAsStateWithLifecycle()
    val allTracks by viewModel.allTracks.collectAsStateWithLifecycle()
    val downloadedTracks by viewModel.downloadedTracks.collectAsStateWithLifecycle()
    val localTracks by viewModel.localTracks.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val playHistory by viewModel.playHistory.collectAsStateWithLifecycle()
    val syncSession by viewModel.syncSession.collectAsStateWithLifecycle()
    val queueNotice by viewModel.queueManager.queueNotice.collectAsStateWithLifecycle()
    LaunchedEffect(queueNotice?.first) {
        if (queueNotice != null) {
            kotlinx.coroutines.delay(2400L)
            viewModel.queueManager.dismissQueueNotice()
        }
    }
    val syncBusy by viewModel.syncBusy.collectAsStateWithLifecycle()
    val spotifyImportState by viewModel.spotifyImportStatus.collectAsStateWithLifecycle()
    val spotifyImportMinimized by viewModel.spotifyImportMinimized.collectAsStateWithLifecycle()
    var confirmStopSpotifyImport by remember { mutableStateOf(false) }
    val suggestions by viewModel.suggestions.collectAsStateWithLifecycle()
    val suggestionsLoading by viewModel.suggestionsLoading.collectAsStateWithLifecycle()
    val suggestionsTitle by viewModel.suggestionsTitle.collectAsStateWithLifecycle()
    val quickPicks by viewModel.quickPicks.collectAsStateWithLifecycle()
    val quickPicksLoading by viewModel.quickPicksLoading.collectAsStateWithLifecycle()
    val offlineOnly by viewModel.offlineOnly.collectAsStateWithLifecycle()
    val offlineStorageCapMb by viewModel.offlineStorageCapMb.collectAsStateWithLifecycle()
    val downloadOrigins by viewModel.downloadOrigins.collectAsStateWithLifecycle()
    val failedDownloads by viewModel.failedDownloads.collectAsStateWithLifecycle()
    val hiddenFolders by viewModel.hiddenFolders.collectAsStateWithLifecycle()
    val albumSheet by viewModel.albumSheet.collectAsStateWithLifecycle()
    val favorites by viewModel.favorites.collectAsStateWithLifecycle()
    val artistSheet by viewModel.artistSheet.collectAsStateWithLifecycle()
    var showFavoritesSheet by remember { mutableStateOf(false) }
    val activeLyrics by viewModel.activeLyrics.collectAsStateWithLifecycle()
    val lyricsLoading by viewModel.lyricsLoading.collectAsStateWithLifecycle()
    var showLyricsSheet by remember { mutableStateOf(false) }
    val favoriteTracks = remember(favorites.trackIds, favorites.trackSnapshots, allTracks) {
        val byId = allTracks.associateBy { it.id }
        favorites.trackIds.mapNotNull { id ->
            byId[id] ?: favorites.trackSnapshots[id]?.toDomain(byId)
        }
    }
    val favoriteOfflineCount = remember(favoriteTracks) {
        favoriteTracks.count { it.isLocal || it.isDownloaded }
    }

    fun playTrackWithOfflineGuard(track: Track, newQueue: List<Track>? = null) {
        if (offlineOnly && !track.isLocal && !track.isDownloaded) {
            android.widget.Toast.makeText(
                context,
                "Offline-Only Mode is ON — download this track first",
                android.widget.Toast.LENGTH_SHORT
            ).show()
            return
        }
        viewModel.queueManager.playTrack(track, newQueue)
    }

    var showSpotifyDialog by remember { mutableStateOf(false) }
    var spotifyUrlInput by remember { mutableStateOf("") }
    var showYouTubeDialog by remember { mutableStateOf(false) }
    var youtubeUrlInput by remember { mutableStateOf("") }

    LaunchedEffect(incomingShareText) {
        val shared = incomingShareText
        if (!shared.isNullOrBlank() && SpotifyImportHelper.extractPlaylistId(shared) != null) {
            spotifyUrlInput = shared
            showSpotifyDialog = true
            onConsumeIncomingShare()
        } else if (!shared.isNullOrBlank() && shared.contains(PlaylistShareHelper.PREFIX)) {
            viewModel.importSharedPlaylistCode(shared)
            onConsumeIncomingShare()
        } else if (!shared.isNullOrBlank() && YouTubePlaylistImportHelper.extractPlaylistId(shared) != null) {
            youtubeUrlInput = shared
            showYouTubeDialog = true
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
    val npDragDismissProgress = remember { mutableFloatStateOf(0f) }
    var autoOtaInfo by remember { mutableStateOf<OtaUpdateInfo?>(null) }
    var remoteBroadcast by remember { mutableStateOf<com.minimalpulse.music.core.sync.RemoteBroadcast?>(null) }
    var showColdSplash by remember { mutableStateOf(!com.minimalpulse.music.ui.components.PixelSplashSession.hasPlayed) }
    var showLoginFlow by remember {
        mutableStateOf(
            com.minimalpulse.music.ui.components.PixelLoginPrefs.shouldShow(
                context = context,
                isLoggedIn = com.minimalpulse.music.core.sync.CloudSyncClient.getSession(context) != null
            )
        )
    }
    var showArtistOnboarding by remember {
        mutableStateOf(com.minimalpulse.music.ui.components.ArtistOnboardingPrefs.shouldShow(context))
    }
    var autoOtaDownloading by remember { mutableStateOf(false) }
    var autoOtaProgress by remember { mutableFloatStateOf(0f) }
    var autoOtaDownloaded by remember { mutableLongStateOf(0L) }
    var autoOtaTotal by remember { mutableLongStateOf(0L) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showSuggestionsSheet by remember { mutableStateOf(false) }
    var showSettingsScreen by remember { mutableStateOf(false) }
    var showAppTour by remember { mutableStateOf(!PlayerSettingsPreferences.isAppTourCompleted(context)) }
    val tourTargets = remember { TourTargets() }
    var selectedTrackForMenu by remember { mutableStateOf<Pair<Track, String?>?>(null) }
    var trackForPlaylistDialog by remember { mutableStateOf<Track?>(null) }
    var trackForEditDialog by remember { mutableStateOf<Track?>(null) }
    var editTitleText by remember { mutableStateOf("") }
    var editArtistText by remember { mutableStateOf("") }
    var trackForInfoDialog by remember { mutableStateOf<Track?>(null) }
    var trackPendingDelete by remember { mutableStateOf<Track?>(null) }
    var hideShortClips by remember { mutableStateOf(PlayerSettingsPreferences.isHideShortClipsEnabled(context)) }
    var autoSave30sEnabled by remember { mutableStateOf(PlayerSettingsPreferences.isAutoSave30sEnabled(context)) }

    val homeTracks = remember(allTracks, hideShortClips) {
        if (hideShortClips) allTracks.filter { !it.isLocal || it.durationMs == 0L || it.durationMs >= 30_000L }
        else allTracks
    }
    val libraryLocalTracks = remember(localTracks, hideShortClips) {
        if (hideShortClips) localTracks.filter { it.durationMs == 0L || it.durationMs >= 30_000L }
        else localTracks
    }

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

    // Real dominant hue extraction from playing album art (uses smooth 500ms theme shift)
    val activeArtworkUrl = playerState.currentTrack?.artworkUrl
    val activeTrackId = playerState.currentTrack?.id
    LaunchedEffect(activeTrackId, activeArtworkUrl, autoMatchArt) {
        if (autoMatchArt && !activeArtworkUrl.isNullOrBlank()) {
            val seed = ArtworkColorHelper.extractSeedColor(context, activeArtworkUrl)
            onDynamicSeedChange(seed)
            if (seed == null) {
                val extracted = ArtworkColorHelper.extractBestPalette(context, activeArtworkUrl)
                if (extracted != null && extracted != palette) {
                    onAutoPaletteChange(extracted)
                }
            }
        } else if (!autoMatchArt) {
            onDynamicSeedChange(null)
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
        if (cur != null && suggestions.isEmpty()) viewModel.refreshSuggestions(cur)
    }

    LaunchedEffect(Unit) {
        YouTubeNewPipeExtractor.preferredQuality = PlayerSettingsPreferences.getAudioQuality(context)
        com.minimalpulse.music.core.sync.RemoteOpsClient.fetchConfig(context)?.let { cfg ->
            if (cfg.broadcast != null) {
                remoteBroadcast = cfg.broadcast
            } else if (cfg.flags.maintenanceMode) {
                remoteBroadcast = com.minimalpulse.music.core.sync.RemoteBroadcast(
                    id = "maint_active",
                    kind = "warning",
                    title = "Server Maintenance",
                    message = cfg.flags.maintenanceMessage,
                    updatedAtMs = System.currentTimeMillis()
                )
            }
        }
        OtaUpdateHelper.checkForUpdate(context).onSuccess { info ->
            if (info != null) {
                OtaUpdateHelper.postUpdateNotificationIfNew(context, info)
                autoOtaInfo = info
            }
        }
    }

    LaunchedEffect(openOtaRequested) {
        if (openOtaRequested) {
            OtaUpdateHelper.checkForUpdate(context)
                .onSuccess { info ->
                    if (info != null) {
                        autoOtaInfo = info
                    } else {
                        android.widget.Toast.makeText(
                            context,
                            "Already on latest version (v${com.minimalpulse.music.BuildConfig.VERSION_NAME})",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                .onFailure { err ->
                    android.widget.Toast.makeText(
                        context,
                        err.message ?: "Update check failed",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
            onOtaRequestConsumed()
        }
    }

    LaunchedEffect(isPlayerExpanded) {
        if (isPlayerExpanded) {
            npDragDismissProgress.floatValue = 0f
            focusManager.clearFocus()
            keyboardController?.hide()
        }
    }

    LaunchedEffect(hasAudioPermission) {
        if (hasAudioPermission) {
            viewModel.scanLocalMusic()
        }
    }

    val noOverlayOpen = !isPlayerExpanded && !showQueueSheet && !showSuggestionsSheet && !showSettingsScreen && albumSheet == null
    BackHandler(enabled = noOverlayOpen && currentTab != AppTab.HOME) {
        currentTab = AppTab.HOME
    }
    BackHandler(enabled = noOverlayOpen && currentTab == AppTab.HOME) {
        (context as? Activity)?.moveTaskToBack(true)
    }

    // Subtle background parallax & dim when PixelSettingsScreen slides in
    val settingsParallaxState = animateFloatAsState(
        targetValue = if (showSettingsScreen) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow),
        label = "settingsParallax"
    )

    CompositionLocalProvider(LocalTourTargets provides tourTargets) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val rootHazeState = remember { HazeState() }
        val settingsHazeState = remember { HazeState() }
        val userDisplayLabel = syncSession?.displayName?.takeIf { it.isNotBlank() } ?: syncSession?.username
        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = settingsParallaxState.value
                    translationX = -p * size.width * 0.14f
                    alpha = 1f - 0.08f * p
                }
                .statusBarsPadding()
        ) {
            Box(modifier = Modifier.weight(1f)) {
                AnimatedContent(
                    modifier = Modifier.haze(state = rootHazeState),
                    targetState = currentTab,
                    transitionSpec = {
                        val forward = targetState.ordinal > initialState.ordinal
                        (slideInHorizontally(tween(220, easing = ExpressiveEase)) { w -> if (forward) w / 12 else -w / 12 } +
                            fadeIn(tween(200, easing = ExpressiveEase)) +
                            scaleIn(initialScale = 0.985f, animationSpec = tween(200, easing = ExpressiveEase))) togetherWith
                            (slideOutHorizontally(tween(140, easing = ExpressiveEase)) { w -> if (forward) -w / 12 else w / 12 } +
                                fadeOut(tween(120)))
                    },
                    label = "tabTransition"
                ) { tab ->
                    when (tab) {
                        AppTab.HOME -> HomeScreen(
                            tracks = homeTracks,
                            playHistory = playHistory,
                            suggestions = suggestions,
                            suggestionsTitle = suggestionsTitle,
                            suggestionsLoading = suggestionsLoading,
                            onRefreshSuggestions = { viewModel.refreshSuggestions(playerState.currentTrack, excludeCurrentBatch = true) },
                            quickPicks = quickPicks,
                            quickPicksLoading = quickPicksLoading,
                            onRefreshQuickPicks = { viewModel.refreshQuickPicks(playerState.currentTrack) },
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
                            onPlayTrack = { track, _ -> playTrackWithOfflineGuard(track, null) },
                            onMoreClick = { track -> selectedTrackForMenu = track to null },
                            userDisplayName = userDisplayLabel,
                            userPhotoUrl = syncSession?.photoUrl,
                            favoriteCount = favoriteTracks.size,
                            favoriteOfflineCount = favoriteOfflineCount,
                            favoriteArtists = favorites.artists,
                            onOpenFavorites = { showFavoritesSheet = true },
                            onOpenArtist = { name, art -> viewModel.openArtist(name, art) },
                            onEditFavoriteArtists = { showArtistOnboarding = true }
                        )

                        AppTab.SEARCH -> SearchScreen(
                            currentTrackId = playerState.currentTrack?.id,
                            liveTracks = allTracks,
                            onPlayTrack = { track, _ -> playTrackWithOfflineGuard(track, null) },
                            onMoreClick = { track -> selectedTrackForMenu = track to null },
                            userDisplayName = userDisplayLabel,
                            userPhotoUrl = syncSession?.photoUrl,
                            onOpenThemeSettings = { showSettingsScreen = true }
                        )

                        AppTab.LIBRARY -> LibraryScreen(
                            allTracks = allTracks,
                            downloadedTracks = downloadedTracks,
                            localTracks = libraryLocalTracks,
                            playlists = playlists,
                            currentTrackId = playerState.currentTrack?.id,
                            offlineOnly = offlineOnly,
                            downloadOrigins = downloadOrigins,
                            failedDownloads = failedDownloads,
                            hiddenFolders = hiddenFolders,
                            onToggleOfflineOnly = { viewModel.setOfflineOnlyEnabled(!offlineOnly) },
                            onToggleHideFolder = viewModel::toggleHideFolder,
                            onClearFailedDownloads = viewModel::clearFailedDownloads,
                            onPlayTrack = { track, list -> playTrackWithOfflineGuard(track, list) },
                            onMoreClick = { track, playlistId -> selectedTrackForMenu = track to playlistId },
                            onDownloadAllOffline = viewModel::downloadAllOffline,
                            onRetryFailedDownloads = viewModel::retryFailedDownloads,
                            onClearAllOffline = viewModel::clearAllOfflineDownloads,
                            onCreatePlaylist = viewModel::createPlaylist,
                            onRenamePlaylist = viewModel::renamePlaylist,
                            onReorderPlaylist = viewModel::reorderPlaylistTracks,
                            onDeletePlaylist = viewModel::deletePlaylist,
                            onDeleteDuplicateTrack = { trackPendingDelete = it },
                            onImportSpotifyClick = { showSpotifyDialog = true },
                            onImportYouTubeClick = { showYouTubeDialog = true },
                            onPlayNext = { track -> viewModel.queueManager.playNext(track) },
                            userDisplayName = userDisplayLabel,
                            userPhotoUrl = syncSession?.photoUrl,
                            onOpenThemeSettings = { showSettingsScreen = true }
                        )
                    }
                }

                // Soft top progressive blur scrim so scrolled titles melt smoothly under status bar
                if (true) {
                    val topFadeBg = MaterialTheme.colorScheme.background
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(22.dp)
                            .align(Alignment.TopCenter)
                            .hazeChild(state = rootHazeState) {
                                backgroundColor = topFadeBg
                                tints = listOf(HazeTint(topFadeBg.copy(alpha = 0.50f)))
                                blurRadius = 16.dp
                                progressive = HazeProgressive.verticalGradient(
                                    startIntensity = 1f,
                                    endIntensity = 0f
                                )
                                fallbackTint = HazeTint(topFadeBg.copy(alpha = 0.78f))
                            }
                            .background(
                                Brush.verticalGradient(
                                    listOf(topFadeBg.copy(alpha = 0.65f), Color.Transparent)
                                )
                            )
                    )
                }

                // Deep 3-stop bottom scrim behind MiniPlayerBar & floating M4 dock (zero bleed-through)
                if (true) {
                    val fadeBg = MaterialTheme.colorScheme.background
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(if (playerState.currentTrack != null) 176.dp else 96.dp)
                            .align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    colorStops = arrayOf(
                                        0.00f to Color.Transparent,
                                        0.36f to fadeBg.copy(alpha = 0.72f),
                                        0.70f to fadeBg.copy(alpha = 0.94f),
                                        1.00f to fadeBg
                                    )
                                )
                            )
                    )
                }

                // M4 Expressive True Floating Split Pill Dock + Detached Search FAB (zero black strip)
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                // V94: Split Pill Floating Glass Dock ([Home • Library] + detached Search circle)
                val dockGlassBg = MaterialTheme.colorScheme.surfaceContainerHigh
                val dockBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)
                val searchSelected = currentTab == AppTab.SEARCH
                val searchFillColor = MaterialTheme.colorScheme.primary
                val searchTintColor by animateColorAsState(
                    targetValue = if (searchSelected) MaterialTheme.colorScheme.onPrimary
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.90f),
                    animationSpec = tween(200),
                    label = "detachedSearchFg"
                )
                val searchScale by animateFloatAsState(
                    targetValue = if (searchSelected) 1.08f else 1f,
                    animationSpec = spring(
                        dampingRatio = 0.65f,
                        stiffness = Spring.StiffnessMedium
                    ),
                    label = "detachedSearchPop"
                )

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left Pill: Home & Library grouped together
                    Row(
                        modifier = Modifier
                            .tourTarget("bottom_dock")
                            .clip(CircleShape)
                            .hazeChild(state = rootHazeState) {
                                backgroundColor = dockGlassBg
                                tints = listOf(HazeTint(dockGlassBg.copy(alpha = 0.74f)))
                                blurRadius = 22.dp
                                noiseFactor = 0.04f
                                fallbackTint = HazeTint(dockGlassBg.copy(alpha = 0.94f))
                            }
                            .border(
                                width = 1.dp,
                                color = dockBorderColor,
                                shape = CircleShape
                            )
                            .animateContentSize(
                                animationSpec = spring(
                                    dampingRatio = 0.80f,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            )
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        listOf(AppTab.HOME, AppTab.LIBRARY).forEach { tab ->
                            val selected = currentTab == tab
                            val pillBg by animateColorAsState(
                                targetValue = if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                                animationSpec = tween(220),
                                label = "expTabBg"
                            )
                            val fgColor by animateColorAsState(
                                targetValue = if (selected) MaterialTheme.colorScheme.onSecondaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.88f),
                                animationSpec = tween(200),
                                label = "expTabFg"
                            )
                            val iconPop by animateFloatAsState(
                                targetValue = if (selected) 1.07f else 1f,
                                animationSpec = spring(
                                    dampingRatio = 0.65f,
                                    stiffness = Spring.StiffnessMedium
                                ),
                                label = "expTabIconPop"
                            )
                            val iconRes = when (tab) {
                                AppTab.HOME -> if (selected) com.minimalpulse.music.R.drawable.ic_nav_home_active else com.minimalpulse.music.R.drawable.ic_nav_home_idle
                                AppTab.LIBRARY -> if (selected) com.minimalpulse.music.R.drawable.ic_nav_library_active else com.minimalpulse.music.R.drawable.ic_nav_library_idle
                                AppTab.SEARCH -> if (selected) com.minimalpulse.music.R.drawable.ic_nav_search_active else com.minimalpulse.music.R.drawable.ic_nav_search_idle
                            }
                            Row(
                                modifier = Modifier
                                    .height(42.dp)
                                    .clip(CircleShape)
                                    .background(pillBg)
                                    .bouncyPress(
                                        scale = 0.93f,
                                        haptic = HapticFeedbackType.TextHandleMove,
                                        onClick = {
                                            if (currentTab != tab) currentTab = tab
                                        }
                                    )
                                    .padding(horizontal = if (selected) 16.dp else 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    painter = androidx.compose.ui.res.painterResource(iconRes),
                                    contentDescription = tab.label,
                                    tint = fgColor,
                                    modifier = Modifier
                                        .size(19.dp)
                                        .graphicsLayer {
                                            scaleX = iconPop
                                            scaleY = iconPop
                                        }
                                )
                                AnimatedVisibility(
                                    visible = selected,
                                    enter = expandHorizontally(
                                        animationSpec = spring(
                                            dampingRatio = 0.80f,
                                            stiffness = Spring.StiffnessMediumLow
                                        )
                                    ) + fadeIn(tween(180)),
                                    exit = shrinkHorizontally(
                                        animationSpec = tween(180)
                                    ) + fadeOut(tween(110))
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Spacer(modifier = Modifier.width(7.dp))
                                        Text(
                                            text = tab.label,
                                            fontSize = 12.5.sp,
                                            lineHeight = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = fgColor,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Right Detached Circle: Search FAB Pill
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .hazeChild(state = rootHazeState) {
                                backgroundColor = if (searchSelected) searchFillColor else dockGlassBg
                                tints = listOf(
                                    HazeTint(
                                        if (searchSelected) searchFillColor.copy(alpha = 0.92f)
                                        else dockGlassBg.copy(alpha = 0.74f)
                                    )
                                )
                                blurRadius = 22.dp
                                noiseFactor = 0.04f
                                fallbackTint = HazeTint(
                                    if (searchSelected) searchFillColor else dockGlassBg.copy(alpha = 0.94f)
                                )
                            }
                            .border(
                                width = 1.dp,
                                color = if (searchSelected) searchFillColor.copy(alpha = 0.55f) else dockBorderColor,
                                shape = CircleShape
                            )
                            .bouncyPress(
                                scale = 0.92f,
                                haptic = HapticFeedbackType.TextHandleMove,
                                onClick = {
                                    if (currentTab != AppTab.SEARCH) currentTab = AppTab.SEARCH
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = androidx.compose.ui.res.painterResource(
                                if (searchSelected) com.minimalpulse.music.R.drawable.ic_nav_search_active
                                else com.minimalpulse.music.R.drawable.ic_nav_search_idle
                            ),
                            contentDescription = AppTab.SEARCH.label,
                            tint = searchTintColor,
                            modifier = Modifier
                                .size(21.dp)
                                .graphicsLayer {
                                    scaleX = searchScale
                                    scaleY = searchScale
                                }
                        )
                    }
                }
            }
            }
        }

        // Full Settings screen triggered from top-right Profile icon (strictly 3 bottom tabs)
        AnimatedVisibility(
            visible = showSettingsScreen,
            enter = slideInHorizontally(
                animationSpec = spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow)
            ) { it } + fadeIn(tween(180)),
            exit = slideOutHorizontally(
                animationSpec = spring(dampingRatio = 0.90f, stiffness = Spring.StiffnessMedium)
            ) { it } + fadeOut(tween(140))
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
                onAutoMatchArtChange = { enabled -> autoMatchArt = enabled; if (!enabled) onPaletteChange(PixelPalette.GRAPHITE) },
                onHideShortClipsChange = { hideShortClips = it },
                onAutoSave30sChange = { autoSave30sEnabled = it },
                offlineOnly = offlineOnly,
                onOfflineOnlyChange = viewModel::setOfflineOnlyEnabled,
                offlineStorageCapMb = offlineStorageCapMb,
                onOfflineStorageCapChange = viewModel::setOfflineStorageCapMb,
                syncSession = syncSession,
                syncBusy = syncBusy,
                onCloudSignIn = viewModel::signInCloudSync,
                onGoogleSignIn = viewModel::signInWithGoogle,
                onCloudPushNow = viewModel::pushCloudSyncNow,
                onCloudPullNow = viewModel::pullCloudSyncNow,
                onCloudLogout = viewModel::logoutCloudSync,
                onReplayTour = {
                    PlayerSettingsPreferences.setAppTourCompleted(context, false)
                    showSettingsScreen = false
                    currentTab = AppTab.HOME
                    showAppTour = true
                },
                onResetTasteProfile = viewModel::resetTasteProfile,
                onClearAllOffline = viewModel::clearAllOfflineDownloads,
                onBackupRestored = viewModel::reloadAfterRestore,
                onBack = { showSettingsScreen = false },
                hazeState = settingsHazeState
            )
        }

        // V62: Unified Persistent Frosted MiniPlayerBar across Home, Search, Library & Settings
        val miniBottomPadding by animateDpAsState(
            targetValue = if (showSettingsScreen) 14.dp else 74.dp,
            animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow),
            label = "unifiedMiniBottomPad"
        )
        MiniPlayerBar(
            state = playerState,
            visible = playerState.currentTrack != null && !isPlayerExpanded && !showQueueSheet && !showSuggestionsSheet && albumSheet == null,
            hazeState = if (showSettingsScreen) settingsHazeState else rootHazeState,
            onExpand = { isPlayerExpanded = true },
            onTogglePlayPause = viewModel.queueManager::togglePlayPause,
            onOpenQueue = { showQueueSheet = true },
            onSkipNext = viewModel.queueManager::skipNext,
            onSkipPrevious = viewModel.queueManager::skipPrevious,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = miniBottomPadding)
                .tourTarget("mini_player")
        )

        // Animated backdrop scrim behind NowPlayingSheet (fades smoothly during drag-to-dismiss)
        AnimatedVisibility(
            visible = isPlayerExpanded && playerState.currentTrack != null,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(180))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = (1f - npDragDismissProgress.floatValue).coerceIn(0f, 1f)
                    }
                    .background(Color.Black.copy(alpha = 0.45f))
            )
        }

        AnimatedVisibility(
            visible = isPlayerExpanded && playerState.currentTrack != null,
            enter = slideInVertically(
                initialOffsetY = { it },
                animationSpec = spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
            ) + fadeIn(tween(180)),
            exit = slideOutVertically(
                targetOffsetY = { it },
                animationSpec = spring(dampingRatio = 0.92f, stiffness = Spring.StiffnessMedium)
            ) + fadeOut(tween(180))
        ) {
            val liveCurrentTrack = remember(playerState.currentTrack, allTracks) {
                playerState.currentTrack?.let { cur ->
                    allTracks.firstOrNull { it.id == cur.id } ?: cur
                }
            }
            val sheetParallaxScale by animateFloatAsState(
                targetValue = 1f,
                animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow),
                label = "sheetParallaxScale"
            )
            Box(
                modifier = Modifier.fillMaxSize()
            ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = sheetParallaxScale
                        scaleY = sheetParallaxScale
                    }
            ) {
            NowPlayingSheet(
                state = playerState,
                liveTrack = liveCurrentTrack,
                autoSave30sEnabled = autoSave30sEnabled,
                onCollapse = {
                    npDragDismissProgress.floatValue = 0f
                    isPlayerExpanded = false
                },
                onDragDismissProgress = { frac ->
                    npDragDismissProgress.floatValue = frac
                },
                onTogglePlayPause = viewModel.queueManager::togglePlayPause,
                onSeekTo = viewModel.queueManager::seekTo,
                onSkipNext = viewModel.queueManager::skipNext,
                onSkipPrevious = viewModel.queueManager::skipPrevious,
                onToggleShuffle = viewModel.queueManager::toggleShuffle,
                isFavorite = (liveCurrentTrack ?: playerState.currentTrack)?.id in favorites.trackIds,
                onToggleFavorite = {
                    val target = liveCurrentTrack ?: playerState.currentTrack
                    if (target != null) viewModel.toggleFavoriteTrack(target)
                },
                onOpenQueue = { showQueueSheet = true },
                onOpenLyrics = {
                    val target = liveCurrentTrack ?: playerState.currentTrack
                    if (target != null) {
                        viewModel.loadLyricsForTrack(target)
                        showLyricsSheet = true
                    }
                },
                onOpenSuggestions = {
                    showSuggestionsSheet = true
                    if (suggestions.isEmpty()) viewModel.refreshSuggestions(liveCurrentTrack ?: playerState.currentTrack)
                },
                onAddToPlaylist = { trackForPlaylistDialog = liveCurrentTrack ?: playerState.currentTrack },
                onOpenMenu = { (liveCurrentTrack ?: playerState.currentTrack)?.let { selectedTrackForMenu = it to null } },
                onDownloadClick = {
                    val target = liveCurrentTrack ?: playerState.currentTrack
                    if (target != null) {
                        when (target.downloadStatus) {
                            DownloadStatus.DOWNLOADED -> {
                                com.minimalpulse.music.ui.components.PixelToastManager.show(
                                    message = "Offline",
                                    kind = com.minimalpulse.music.ui.components.PixelToastKind.OFFLINE
                                )
                            }
                            else -> viewModel.onDownloadAction(target)
                        }
                    }
                }
            )
            }
            }
        }

        if (showSuggestionsSheet) {
            val enrichedSuggestions = remember(suggestions, allTracks) {
                val downloadedById = allTracks
                    .filter { it.isLocal || it.isDownloaded || it.downloadStatus == DownloadStatus.DOWNLOADED }
                    .associateBy { it.id }
                val savedOfflineIds = com.minimalpulse.music.core.prefs.SavedOfflineStore.load(context)
                    .map { it.id }
                    .toSet()
                suggestions.map { s ->
                    val localMatch = downloadedById[s.id]
                    when {
                        localMatch != null -> s.copy(
                            downloadStatus = DownloadStatus.DOWNLOADED,
                            localPath = localMatch.localPath ?: s.localPath
                        )
                        s.id in savedOfflineIds -> s.copy(
                            downloadStatus = DownloadStatus.DOWNLOADED
                        )
                        else -> s
                    }
                }
            }
            SuggestionsBottomSheet(
                title = suggestionsTitle,
                suggestions = enrichedSuggestions,
                isLoading = suggestionsLoading,
                currentTrackId = playerState.currentTrack?.id,
                onDismiss = { showSuggestionsSheet = false },
                onRefresh = { viewModel.refreshSuggestions(playerState.currentTrack, excludeCurrentBatch = true) },
                onPlayTrack = { track -> playTrackWithOfflineGuard(track, null) },
                onMoreClick = { track -> selectedTrackForMenu = track to null }
            )
        }

        AnimatedVisibility(
            visible = albumSheet != null,
            enter = slideInHorizontally(spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow)) { it } + fadeIn(tween(180)),
            exit = slideOutHorizontally(spring(dampingRatio = 0.90f, stiffness = Spring.StiffnessMedium)) { it } + fadeOut(tween(140))
        ) {
            albumSheet?.let { album ->
                val albumLiveMap = remember(allTracks) { allTracks.associateBy { it.id } }
                val liveAlbumTracks = remember(album.tracks, albumLiveMap) { album.tracks.map { t -> albumLiveMap[t.id] ?: t } }
                AlbumDetailSheet(
                    albumName = album.albumName,
                    artistName = album.artistName,
                    artworkUrl = album.artworkUrl,
                    tracks = liveAlbumTracks,
                    isLoadingOnline = album.isLoadingOnline,
                    currentTrackId = playerState.currentTrack?.id,
                    downloadOrigins = downloadOrigins,
                    onBack = viewModel::closeAlbum,
                    onPlayTrack = { track, list -> playTrackWithOfflineGuard(track, list) },
                    onShufflePlay = { list ->
                        val shuffled = list.shuffled()
                        shuffled.firstOrNull()?.let { first -> playTrackWithOfflineGuard(first, shuffled) }
                    },
                    onDownloadAll = { list -> viewModel.downloadAlbumOffline(list) },
                    onMoreClick = { selectedTrackForMenu = it to null },
                    isRawLocalTrack = (liveCurrentTrack ?: playerState.currentTrack)?.let {
                        com.minimalpulse.music.core.vibe.VibeEngine.isRawLocalTrack(it)
                    } == true
                )
            }
        }

        if (showFavoritesSheet) {
            FavoritesSheet(
                favoriteTracks = favoriteTracks,
                currentTrackId = playerState.currentTrack?.id,
                autoSaveOffline = favorites.autoSaveOffline,
                onDismiss = { showFavoritesSheet = false },
                onPlayAll = { list ->
                    list.firstOrNull()?.let { first -> playTrackWithOfflineGuard(first, list) }
                },
                onShufflePlay = { list ->
                    val shuffled = list.shuffled()
                    shuffled.firstOrNull()?.let { first -> playTrackWithOfflineGuard(first, shuffled) }
                },
                onDownloadAllOffline = { list -> viewModel.downloadAllFavoritesOffline(list) },
                onToggleAutoSaveOffline = { enabled -> viewModel.setAutoSaveFavoritesOffline(enabled) },
                onPlayTrack = { track, list -> playTrackWithOfflineGuard(track, list) },
                onToggleFavorite = { track -> viewModel.toggleFavoriteTrack(track) },
                onMoreClick = { track -> selectedTrackForMenu = track to null }
            )
        }

        artistSheet?.let { artist ->
            val artistLiveMap = remember(allTracks) { allTracks.associateBy { it.id } }
            val liveArtistTracks = remember(artist.tracks, artistLiveMap) {
                artist.tracks.map { t -> artistLiveMap[t.id] ?: t }
            }
            val isFollowingArtist = favorites.artists.any {
                it.name.equals(artist.artistName, ignoreCase = true)
            }
            ArtistDetailSheet(
                artistName = artist.artistName,
                artworkUrl = artist.artworkUrl,
                tracks = liveArtistTracks,
                isLoadingOnline = artist.isLoadingOnline,
                isFollowing = isFollowingArtist,
                currentTrackId = playerState.currentTrack?.id,
                onDismiss = viewModel::closeArtist,
                onToggleFollow = { viewModel.toggleFollowArtist(artist.artistName, artist.artworkUrl) },
                onPlayTrack = { track, list -> playTrackWithOfflineGuard(track, list) },
                onPlayTop = { list ->
                    list.firstOrNull()?.let { first -> playTrackWithOfflineGuard(first, list) }
                },
                onShuffleRadio = { list ->
                    val shuffled = list.shuffled()
                    shuffled.firstOrNull()?.let { first -> playTrackWithOfflineGuard(first, shuffled) }
                },
                onSaveAllOffline = { list -> viewModel.downloadAllFavoritesOffline(list) },
                onMoreClick = { track -> selectedTrackForMenu = track to null }
            )
        }

        if (showLyricsSheet) {
            val lyrTrack = allTracks.firstOrNull { it.id == playerState.currentTrack?.id } ?: playerState.currentTrack
            if (lyrTrack != null) {
                LyricsOverlaySheet(
                    title = lyrTrack.title,
                    artist = lyrTrack.artist,
                    lyrics = activeLyrics,
                    isLoading = lyricsLoading,
                    positionMs = playerState.positionMs,
                    onSeekTo = viewModel.queueManager::seekTo,
                    onDismiss = { showLyricsSheet = false },
                    artworkUrl = lyrTrack.artworkUrl,
                    trackId = (liveCurrentTrack ?: playerState.currentTrack)?.id.orEmpty()
                )
            }
        }

        if (showQueueSheet) {
            QueueBottomSheet(
                queue = playerState.queue,
                currentIndex = playerState.currentIndex,
                isPlaying = playerState.isPlaying,
                repeatMode = playerState.repeatMode,
                onCycleRepeat = viewModel.queueManager::cycleRepeatMode,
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
                isPinnedOffline = downloadOrigins[menuTrack.id] == DownloadOrigin.PINNED,
                isFavorite = menuTrack.id in favorites.trackIds,
                onToggleFavorite = { viewModel.toggleFavoriteTrack(menuTrack) },
                onGoToArtist = if (menuTrack.artist.isNotBlank()) {
                    { viewModel.openArtist(menuTrack.artist, menuTrack.artworkUrl, menuTrack) }
                } else null,
                onGoToArtistByName = { chosenArtist ->
                    viewModel.openArtist(chosenArtist, menuTrack.artworkUrl, menuTrack)
                },
                onDismiss = { selectedTrackForMenu = null },
                onPlayNext = { viewModel.queueManager.playNext(menuTrack) },
                onAddToQueue = { viewModel.queueManager.addToQueue(menuTrack) },
                onAddToPlaylist = { trackForPlaylistDialog = menuTrack },
                onRemoveFromPlaylist = menuPlaylistId?.let { plId ->
                    { viewModel.removeTrackFromPlaylist(plId, menuTrack.id) }
                },
                onDownloadAction = { viewModel.onDownloadAction(menuTrack) },
                onTogglePinOffline = { viewModel.togglePinOffline(menuTrack.id) },
                albumLabel = AlbumResolver.resolveAlbumName(menuTrack),
                onGoToAlbum = { viewModel.openAlbum(menuTrack) },
                onGoToQueue = { showQueueSheet = true },
                sleepRemainingSec = playerState.sleepRemainingSec,
                sleepEndOfTrack = playerState.sleepEndOfTrack,
                onSetSleepTimerMinutes = viewModel.queueManager::setSleepTimerMinutes,
                onSetSleepTimerEndOfTrack = viewModel.queueManager::setSleepTimerEndOfTrack,
                onEditTags = {
                    editTitleText = menuTrack.title
                    editArtistText = menuTrack.artist
                    trackForEditDialog = menuTrack
                },
                onFixMetadata = { viewModel.fixTrackMetadata(menuTrack) },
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

        remoteBroadcast?.let { msg ->
            AlertDialog(
                onDismissRequest = {
                    if (msg.id != "maint_active") {
                        com.minimalpulse.music.core.sync.RemoteOpsClient.dismissBroadcast(context, msg.id)
                    }
                    remoteBroadcast = null
                },
                title = { Text(msg.title) },
                text = { if (msg.message.isNotBlank()) Text(msg.message) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            if (msg.id != "maint_active") {
                                com.minimalpulse.music.core.sync.RemoteOpsClient.dismissBroadcast(context, msg.id)
                            }
                            val isUpdate = msg.kind == "update"
                            remoteBroadcast = null
                            if (isUpdate) {
                                coroutineScope.launch {
                                    OtaUpdateHelper.checkForUpdate(context)
                                        .onSuccess { info ->
                                            if (info != null) {
                                                autoOtaInfo = info
                                            } else {
                                                android.widget.Toast.makeText(
                                                    context,
                                                    "Already on latest version (v${com.minimalpulse.music.BuildConfig.VERSION_NAME})",
                                                    android.widget.Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                        .onFailure { err ->
                                            android.widget.Toast.makeText(
                                                context,
                                                err.message ?: "Update check failed",
                                                android.widget.Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                }
                            }
                        }
                    ) {
                        Text(if (msg.kind == "update") "Check Update" else "Got it")
                    }
                },
                dismissButton = if (msg.kind == "update") {
                    {
                        TextButton(
                            onClick = {
                                com.minimalpulse.music.core.sync.RemoteOpsClient.dismissBroadcast(context, msg.id)
                                remoteBroadcast = null
                            }
                        ) {
                            Text("Later")
                        }
                    }
                } else null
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

        // V66: First-launch 7-step Spotlight App Tour (includes Check App Updates!)
        AnimatedVisibility(
            visible = showAppTour && !showSettingsScreen && !isPlayerExpanded,
            enter = fadeIn(tween(240)),
            exit = fadeOut(tween(180))
        ) {
            AppTourOverlay(
                targets = tourTargets,
                onDismiss = {
                    showAppTour = false
                    PlayerSettingsPreferences.setAppTourCompleted(context, true)
                },
                onOpenSettingsForUpdates = {
                    showAppTour = false
                    PlayerSettingsPreferences.setAppTourCompleted(context, true)
                    showSettingsScreen = true
                }
            )
        }

        // Custom Material You Floating Queue Pill (replaces green system Toast — never overlaps Play button)
    androidx.compose.animation.AnimatedVisibility(
        visible = queueNotice != null,
        enter = androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(180)) +
            androidx.compose.animation.slideInVertically(androidx.compose.animation.core.tween(220)) { -it },
        exit = androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(150)) +
            androidx.compose.animation.slideOutVertically(androidx.compose.animation.core.tween(180)) { -it },
        modifier = Modifier
            .align(Alignment.TopCenter)
            .statusBarsPadding()
            .padding(top = 8.dp, start = 16.dp, end = 16.dp)
    ) {
        val noticeText = queueNotice?.second.orEmpty()
        Row(
            modifier = Modifier
                .shadow(12.dp, CircleShape)
                .clip(CircleShape)
                .background(Color(0xFF281E1A).copy(alpha = 0.96f))
                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f), CircleShape)
                .padding(horizontal = 13.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            // Mini Expressive Bars App Icon mark
            Row(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1B1412)),
                horizontalArrangement = Arrangement.spacedBy(1.5.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.width(2.2.dp).height(6.dp).clip(CircleShape).background(Color(0xFFF4BFA3)))
                Box(Modifier.width(2.2.dp).height(11.dp).clip(CircleShape).background(Color(0xFFFFDBCA)))
                Box(Modifier.width(2.2.dp).height(8.5.dp).clip(CircleShape).background(Color(0xFFE6946B)))
                Box(Modifier.width(2.2.dp).height(4.5.dp).clip(CircleShape).background(Color(0xFFB5613A)))
            }
            Text(
                text = noticeText,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFFFFEFE6),
                maxLines = 1
            )
            Box(
                modifier = Modifier
                    .width(1.dp)
                    .height(14.dp)
                    .background(Color.White.copy(alpha = 0.16f))
            )
            val isErrorNotice = noticeText.startsWith("Stream ") ||
                noticeText.startsWith("Playback error") ||
                noticeText.startsWith("Blocked in region")
            Text(
                text = if (isErrorNotice) "Retry" else "View",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable {
                        viewModel.queueManager.dismissQueueNotice()
                        if (isErrorNotice) {
                            viewModel.queueManager.retryCurrentTrack()
                        } else {
                            showQueueSheet = true
                        }
                    }
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }
    }


        if (showYouTubeDialog) {
            AlertDialog(
                onDismissRequest = { showYouTubeDialog = false },
                shape = PixelShapes.Dialog,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                title = { Text("Import YouTube Music") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Paste a public or unlisted YouTube Music playlist link.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = youtubeUrlInput,
                            onValueChange = { youtubeUrlInput = it },
                            placeholder = { Text("https://music.youtube.com/playlist?list=…") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = YouTubePlaylistImportHelper.extractPlaylistId(youtubeUrlInput) != null,
                        onClick = {
                            val targetUrl = youtubeUrlInput.trim()
                            showYouTubeDialog = false
                            youtubeUrlInput = ""
                            viewModel.importYouTubePlaylist(targetUrl)
                        }
                    ) { Text("Import") }
                },
                dismissButton = {
                    TextButton(onClick = { showYouTubeDialog = false }) { Text("Cancel") }
                }
            )
        }

    if (showSpotifyDialog) {
            AlertDialog(
                onDismissRequest = { showSpotifyDialog = false },
                shape = PixelShapes.Dialog,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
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
                            shape = PixelShapes.Input,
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
        if (impState != null && !spotifyImportMinimized && !confirmStopSpotifyImport) {
            val targetFrac = if (impState.total > 0) {
                (impState.processed.toFloat() / impState.total.toFloat()).coerceIn(0f, 1f)
            } else 0f
            val animatedFrac by animateFloatAsState(
                targetValue = targetFrac,
                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                label = "spotifyImportProgress"
            )
            AlertDialog(
                onDismissRequest = { viewModel.minimizeSpotifyImport() },
                shape = PixelShapes.Dialog,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                title = { Text("Importing Spotify…") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = impState.playlistName,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp
                        )
                        if (impState.total > 0) {
                            LinearProgressIndicator(
                                progress = { animatedFrac },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(CircleShape)
                            )
                            Text(
                                text = "Matching ${impState.processed} / ${impState.total}  •  Added ${impState.matched}",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(CircleShape)
                            )
                        }
                        Text(
                            text = "Minimize to keep matching & downloading in the background.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                        )
                    }
                },
                confirmButton = {
                    TextButton(onClick = { viewModel.minimizeSpotifyImport() }) {
                        Text("Minimize", fontWeight = FontWeight.SemiBold)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmStopSpotifyImport = true }) {
                        Text(
                            "Stop & Delete",
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            )
        }

        if (impState != null && confirmStopSpotifyImport) {
            AlertDialog(
                onDismissRequest = { confirmStopSpotifyImport = false },
                shape = PixelShapes.Dialog,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                title = { Text("Stop & delete import?") },
                text = {
                    Text(
                        "Stop importing \"${impState.playlistName}\" (${impState.matched} songs added so far) and delete the partial playlist?",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                confirmButton = {
                    Button(
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        onClick = {
                            confirmStopSpotifyImport = false
                            viewModel.cancelSpotifyImport(deletePlaylist = true)
                        }
                    ) {
                        Text("Yes, Stop & Delete")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { confirmStopSpotifyImport = false }) {
                        Text("Keep Importing")
                    }
                }
            )
        }

        // Compact floating background pill when Spotify import is minimized
        if (impState != null && spotifyImportMinimized && !isPlayerExpanded) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = if (playerState.currentTrack != null) 146.dp else 84.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f))
                    .border(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.42f),
                        shape = CircleShape
                    )
                    .bouncyPress(scale = 0.95f) { viewModel.expandSpotifyImport() }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                androidx.compose.material3.CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = if (impState.total > 0) {
                        "${impState.playlistName} • ${impState.processed}/${impState.total}"
                    } else {
                        impState.playlistName
                    },
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
            }
        }

        val editTrack = trackForEditDialog
        if (editTrack != null) {
            AlertDialog(
                onDismissRequest = { trackForEditDialog = null },
                shape = PixelShapes.Dialog,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                title = { Text("Edit title & artist") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = editTitleText,
                            onValueChange = { editTitleText = it },
                            singleLine = true,
                            label = { Text("Title") },
                            shape = PixelShapes.Input,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = editArtistText,
                            onValueChange = { editArtistText = it },
                            singleLine = true,
                            label = { Text("Artist") },
                            shape = PixelShapes.Input,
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
                shape = PixelShapes.Dialog,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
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
                                Text(
                                    v,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
                                )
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
                shape = PixelShapes.Dialog,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                title = { Text("Delete from device?") },
                text = { Text("\"${delTrack.title}\" will be permanently deleted from your phone storage.") },
                confirmButton = {
                    TextButton(onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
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
                shape = PixelShapes.Dialog,
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                title = { Text("Add to Playlist") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (playlists.isNotEmpty()) {
                            playlists.forEach { pl ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(PixelShapes.Input)
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .clickable {
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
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
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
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
                            shape = PixelShapes.Input,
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

        if (showLoginFlow && !showColdSplash && !openOtaRequested) {
            com.minimalpulse.music.ui.components.PixelLoginFlowOverlay(
                onGoogleSignInComplete = { auth ->
                    viewModel.saveLocalGoogleSession(auth.email, auth.displayName, auth.photoUrl)
                },
                onSkip = {
                    showLoginFlow = false
                },
                onFinished = {
                    showLoginFlow = false
                }
            )
        }

        if (showArtistOnboarding && !showLoginFlow && !showColdSplash && !openOtaRequested) {
            com.minimalpulse.music.ui.components.ArtistOnboardingOverlay(
                onConfirm = { picked ->
                    picked.forEach { name ->
                        viewModel.toggleFollowArtist(name, null)
                    }
                    com.minimalpulse.music.ui.components.ArtistOnboardingPrefs.markDone(context)
                    showArtistOnboarding = false
                },
                onSkip = {
                    com.minimalpulse.music.ui.components.ArtistOnboardingPrefs.markDone(context)
                    showArtistOnboarding = false
                }
            )
        }

        com.minimalpulse.music.ui.components.PixelMicroPillHost(
            bottomOffset = if (isPlayerExpanded) 128.dp else 164.dp,
            modifier = Modifier.align(Alignment.BottomCenter)
        )

        if (showColdSplash && !openOtaRequested) {
            com.minimalpulse.music.ui.components.PixelSplashOverlay(
                onFinished = { showColdSplash = false }
            )
        }
    }
    }
}
