package com.minimalpulse.music.ui.navigation

import android.content.Context
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.minimalpulse.music.core.prefs.PlayHistoryEntry
import com.minimalpulse.music.core.prefs.DownloadOrigin
import com.minimalpulse.music.core.prefs.FailedDownloadEntry
import com.minimalpulse.music.core.prefs.OfflineMetaStore
import com.minimalpulse.music.core.prefs.FavoriteArtistEntry
import com.minimalpulse.music.core.prefs.FavoritesSnapshot
import com.minimalpulse.music.core.prefs.FavoritesStore
import com.minimalpulse.music.core.util.AlbumResolver
import com.minimalpulse.music.core.util.ArtistPhotoResolver
import com.minimalpulse.music.core.util.LyricsClient
import com.minimalpulse.music.core.util.TrackLyrics
import com.minimalpulse.music.core.prefs.PlaylistShareHelper
import com.minimalpulse.music.core.prefs.PlayerSettingsPreferences
import com.minimalpulse.music.core.prefs.PlaylistStore
import com.minimalpulse.music.core.prefs.SavedOfflineStore
import com.minimalpulse.music.core.prefs.UserPlaylist
import com.minimalpulse.music.core.prefs.TasteProfileStore
import com.minimalpulse.music.core.spotify.SpotifyImportHelper
import com.minimalpulse.music.data.remote.YouTubeInnerTubeClient
import com.minimalpulse.music.data.remote.YouTubePlaylistImportHelper
import com.minimalpulse.music.core.sync.CloudSyncClient
import com.minimalpulse.music.core.sync.CloudSyncSession
import com.minimalpulse.music.data.repository.MusicRepository
import okhttp3.OkHttpClient
import com.minimalpulse.music.domain.model.DownloadStatus
import com.minimalpulse.music.domain.model.PlayerUiState
import com.minimalpulse.music.domain.model.Track
import com.minimalpulse.music.playback.QueueManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class MainViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val repository: MusicRepository,
    private val okHttpClient: OkHttpClient,
    val queueManager: QueueManager
) : ViewModel() {

    val playerState: StateFlow<PlayerUiState> = queueManager.state

    val allTracks: StateFlow<List<Track>> = repository.allTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val downloadedTracks: StateFlow<List<Track>> = repository.downloadedTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val localTracks: StateFlow<List<Track>> = repository.localTracks
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _playlists = MutableStateFlow(PlaylistStore.load(appContext))
    val playlists: StateFlow<List<UserPlaylist>> = _playlists.asStateFlow()

    val playHistory: StateFlow<List<PlayHistoryEntry>> = queueManager.history

    private val _syncSession = MutableStateFlow(CloudSyncClient.getSession(appContext))
    val syncSession: StateFlow<CloudSyncSession?> = _syncSession.asStateFlow()

    private val _syncBusy = MutableStateFlow(false)
    val syncBusy: StateFlow<Boolean> = _syncBusy.asStateFlow()

    private val _suggestions = MutableStateFlow<List<Track>>(emptyList())
    val suggestions: StateFlow<List<Track>> = _suggestions.asStateFlow()

    private val _suggestionsLoading = MutableStateFlow(false)
    val suggestionsLoading: StateFlow<Boolean> = _suggestionsLoading.asStateFlow()

    private val _suggestionsTitle = MutableStateFlow("Made for you")
    val suggestionsTitle: StateFlow<String> = _suggestionsTitle.asStateFlow()

    // V76: Independent Quick Picks (strictly 6 unique songs) + rolling anti-repeat memory
    private val _quickPicks = MutableStateFlow<List<Track>>(emptyList())
    val quickPicks: StateFlow<List<Track>> = _quickPicks.asStateFlow()
    private val _quickPicksLoading = MutableStateFlow(false)
    val quickPicksLoading: StateFlow<Boolean> = _quickPicksLoading.asStateFlow()
    private val recentSuggestedIds = ArrayDeque<String>()
    private val recentQuickPickIds = ArrayDeque<String>()
    private var quickPickPool: List<Track> = emptyList()

    private fun rememberRecentIds(queue: ArrayDeque<String>, ids: Collection<String>, maxKeep: Int = 60) {
        ids.forEach { id ->
            queue.remove(id)
            queue.addLast(id)
        }
        while (queue.size > maxKeep) queue.removeFirst()
    }

    private fun pickStrictSix(
        pool: List<Track>,
        excludeMfy: Set<String>
    ): List<Track> {
        val result = ArrayList<Track>(6)
        val used = HashSet<String>(excludeMfy)

        fun addFrom(candidates: List<Track>, skipRecent: Boolean) {
            for (t in candidates) {
                if (result.size >= 6) break
                if (t.id in used) continue
                if (skipRecent && t.id in recentQuickPickIds) continue
                result.add(t)
                used.add(t.id)
            }
        }

        // 1. Fresh unseen songs from pool (excluding Made for you & last ~60 quick picks)
        addFrom(pool.shuffled(), skipRecent = true)
        // 2. Fallback to older songs from pool (still excluding Made for you)
        if (result.size < 6) addFrom(pool.shuffled(), skipRecent = false)
        // 3. Pad from offline/local/library tracks so grid is NEVER 3, 4, or 5!
        val libraryPool = (downloadedTracks.value + localTracks.value + allTracks.value).distinctBy { it.id }
        if (result.size < 6) addFrom(libraryPool.shuffled(), skipRecent = true)
        if (result.size < 6) addFrom(libraryPool.shuffled(), skipRecent = false)
        // 4. Absolute last-resort fill even if library is tiny
        if (result.size < 6) {
            for (t in libraryPool.shuffled()) {
                if (result.size >= 6) break
                if (result.none { it.id == t.id }) result.add(t)
            }
        }
        return result.take(6)
    }

    fun refreshQuickPicks(seedTrack: Track? = null) {
        if (_quickPicksLoading.value) return
        val mfyIds = _suggestions.value.take(12).map { it.id }.toSet()
        // Instant 0ms local rotation if cached pool has fresh tracks
        val freshInPool = quickPickPool.filter { it.id !in mfyIds && it.id !in recentQuickPickIds }
        if (freshInPool.size >= 6) {
            val nextSix = pickStrictSix(quickPickPool, mfyIds)
            _quickPicks.value = nextSix
            rememberRecentIds(recentQuickPickIds, nextSix.map { it.id })
            return
        }

        val seed = seedTrack
            ?: _quickPicks.value.randomOrNull()
            ?: playerState.value.currentTrack
            ?: downloadedTracks.value.randomOrNull()
            ?: localTracks.value.firstOrNull()
            ?: allTracks.value.firstOrNull()

        viewModelScope.launch {
            _quickPicksLoading.value = true
            val offlineOnly = PlayerSettingsPreferences.isOfflineOnlyEnabled(appContext)
            if (!offlineOnly && seed != null) {
                val fetched = runCatching {
                    val seedVideoId = if (seed.id.startsWith("yt:")) {
                        seed.id.removePrefix("yt:")
                    } else {
                        val q = "${seed.title} ${seed.artist}".trim()
                        YouTubeInnerTubeClient.searchSongs(okHttpClient, q, limit = 3)
                            .firstOrNull()?.id?.removePrefix("yt:")
                    }
                    if (seedVideoId != null) {
                        YouTubeInnerTubeClient.fetchRadioUpNext(okHttpClient, seedVideoId, limit = 30)
                            .filter { it.id != seed.id }
                    } else emptyList()
                }.getOrDefault(emptyList())
                if (fetched.isNotEmpty()) {
                    quickPickPool = (fetched + quickPickPool).distinctBy { it.id }.take(60)
                }
            }
            val nextSix = pickStrictSix(quickPickPool, mfyIds)
            _quickPicks.value = nextSix
            rememberRecentIds(recentQuickPickIds, nextSix.map { it.id })
            _quickPicksLoading.value = false
        }
    }

    private val _offlineOnly = MutableStateFlow(PlayerSettingsPreferences.isOfflineOnlyEnabled(appContext))
    val offlineOnly: StateFlow<Boolean> = _offlineOnly.asStateFlow()

    private val _offlineStorageCapMb = MutableStateFlow(PlayerSettingsPreferences.getOfflineStorageCapMb(appContext))
    val offlineStorageCapMb: StateFlow<Int> = _offlineStorageCapMb.asStateFlow()

    private val _downloadOrigins = MutableStateFlow(OfflineMetaStore.loadOrigins(appContext))
    val downloadOrigins: StateFlow<Map<String, DownloadOrigin>> = _downloadOrigins.asStateFlow()

    private val _failedDownloads = MutableStateFlow(OfflineMetaStore.loadFailedDownloads(appContext))
    val failedDownloads: StateFlow<List<FailedDownloadEntry>> = _failedDownloads.asStateFlow()

    private val _hiddenFolders = MutableStateFlow(OfflineMetaStore.loadHiddenFolders(appContext))
    val hiddenFolders: StateFlow<Set<String>> = _hiddenFolders.asStateFlow()

    data class AlbumSheetState(
        val albumName: String,
        val artistName: String,
        val artworkUrl: String?,
        val tracks: List<Track> = emptyList(),
        val isLoadingOnline: Boolean = false
    )

    private val _albumSheet = MutableStateFlow<AlbumSheetState?>(null)
    val albumSheet: StateFlow<AlbumSheetState?> = _albumSheet.asStateFlow()
    private var albumLookupJob: kotlinx.coroutines.Job? = null

    fun openAlbum(track: Track, allowRecursiveLookup: Boolean = true) {
        albumLookupJob?.cancel()
        val albumName = AlbumResolver.resolveAlbumName(track)
        if (albumName.isNullOrBlank()) {
            if (_offlineOnly.value || !allowRecursiveLookup) {
                Toast.makeText(appContext, "No album info for this track", Toast.LENGTH_SHORT).show()
                return
            }
            val primaryArtist = track.artist
                .split(",", "&", " feat.", " ft.", " x ")
                .firstOrNull()?.trim().orEmpty()
            val lookupQuery = listOf(track.title.trim(), primaryArtist)
                .filter { it.isNotBlank() }
                .joinToString(" ")
            Toast.makeText(appContext, "Finding album…", Toast.LENGTH_SHORT).show()
            albumLookupJob = viewModelScope.launch {
                val candidates = try {
                    repository.fuzzySearch(lookupQuery, includeOnline = true)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyList()
                }
                val resolvedAlbum = candidates
                    .asSequence()
                    .mapNotNull { AlbumResolver.resolveAlbumName(it) }
                    .firstOrNull { it.isNotBlank() }
                if (!resolvedAlbum.isNullOrBlank()) {
                    openAlbum(track.copy(album = resolvedAlbum), allowRecursiveLookup = false)
                } else {
                    Toast.makeText(appContext, "No album info for this track", Toast.LENGTH_SHORT).show()
                }
            }
            return
        }
        val localMatches = allTracks.value
            .filter { AlbumResolver.matchesAlbum(it, albumName) }
        val seedList = (listOf(track) + localMatches).distinctBy { it.id }
        val allowOnline = !_offlineOnly.value
        _albumSheet.value = AlbumSheetState(
            albumName = albumName,
            artistName = track.artist,
            artworkUrl = track.artworkUrl ?: seedList.firstOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl,
            tracks = seedList,
            isLoadingOnline = allowOnline
        )
        if (!allowOnline) return

        albumLookupJob = viewModelScope.launch {
            val onlineRaw = try {
                repository.fuzzySearch(albumName, includeOnline = true)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
            val current = _albumSheet.value ?: return@launch
            if (current.albumName != albumName) return@launch
            val onlineMatched = onlineRaw.filter { AlbumResolver.matchesAlbum(it, albumName) }
            val merged = (current.tracks + onlineMatched)
                .groupBy { "${it.title.lowercase().trim()}|${it.artist.lowercase().trim()}" }
                .values
                .mapNotNull { group ->
                    group.minByOrNull { t ->
                        when {
                            t.isLocal -> 0
                            t.isDownloaded -> 1
                            t.id.startsWith("js:") -> 2
                            t.id.startsWith("yt:") -> 3
                            else -> 4
                        }
                    }
                }
            _albumSheet.value = current.copy(
                tracks = merged,
                isLoadingOnline = false
            )
        }
    }

    fun closeAlbum() {
        _albumSheet.value = null
    }

    fun downloadAlbumOffline(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        viewModelScope.launch {
            val queued = repository.downloadBatch(tracks, DownloadOrigin.PINNED)
            refreshOfflineMeta()
            val msg = if (queued > 0) "Downloading $queued album songs offline" else "All album songs already saved or queued"
            Toast.makeText(appContext, msg, Toast.LENGTH_SHORT).show()
        }
    }

    // V83: Favorites (liked songs + followed artists) & Artist sheet
    private val _favorites = MutableStateFlow(FavoritesStore.load(appContext))
    val favorites: StateFlow<FavoritesSnapshot> = _favorites.asStateFlow()

    data class ArtistSheetState(
        val artistName: String,
        val artworkUrl: String?,
        val tracks: List<Track> = emptyList(),
        val isLoadingOnline: Boolean = false
    )

    private val _artistSheet = MutableStateFlow<ArtistSheetState?>(null)
    val artistSheet: StateFlow<ArtistSheetState?> = _artistSheet.asStateFlow()

    fun toggleFavoriteTrack(track: Track) {
        val (updated, added) = FavoritesStore.toggleTrack(appContext, track.id, track)
        _favorites.value = updated
        if (added && updated.autoSaveOffline && !track.isLocal && !track.isDownloaded) {
            viewModelScope.launch {
                repository.downloadBatch(listOf(track), DownloadOrigin.PINNED)
                refreshOfflineMeta()
            }
        }
        if (added) {
            com.minimalpulse.music.ui.components.PixelToastManager.show(
                message = "Liked",
                kind = com.minimalpulse.music.ui.components.PixelToastKind.FAVORITE_ADD
            )
        } else {
            com.minimalpulse.music.ui.components.PixelToastManager.show(
                message = "Removed",
                kind = com.minimalpulse.music.ui.components.PixelToastKind.FAVORITE_REMOVE,
                undoLabel = "Undo",
                onUndo = { toggleFavoriteTrack(track) }
            )
        }
    }

    private fun resolveArtistPhotoAsync(artistName: String) {
        val clean = FavoritesStore.parsePrimaryArtist(artistName)
        if (clean.isBlank() || _offlineOnly.value) return
        viewModelScope.launch {
            val realPhoto = ArtistPhotoResolver.resolveArtistPhoto(appContext, clean) ?: return@launch
            _favorites.value = FavoritesStore.updateArtistPhoto(appContext, clean, realPhoto)
            val sheet = _artistSheet.value
            if (sheet != null && sheet.artistName.equals(clean, ignoreCase = true)) {
                _artistSheet.value = sheet.copy(artworkUrl = realPhoto)
            }
        }
    }

    fun refreshFollowedArtistPhotos() {
        if (_offlineOnly.value) return
        val needPhoto = _favorites.value.artists.filter {
            !ArtistPhotoResolver.isRealArtistPhoto(it.artworkUrl)
        }
        needPhoto.take(12).forEach { entry ->
            resolveArtistPhotoAsync(entry.name)
        }
    }

    fun toggleFollowArtist(artistName: String, artworkUrl: String?) {
        val clean = FavoritesStore.parsePrimaryArtist(artistName)
        if (clean.isBlank()) return
        val preferredArt = ArtistPhotoResolver.getCached(appContext, clean) ?: artworkUrl
        val (updated, followed) = FavoritesStore.toggleArtist(appContext, clean, preferredArt)
        _favorites.value = updated
        if (followed && !ArtistPhotoResolver.isRealArtistPhoto(preferredArt)) {
            resolveArtistPhotoAsync(clean)
        }
        Toast.makeText(
            appContext,
            if (followed) "Following $clean" else "Unfollowed $clean",
            Toast.LENGTH_SHORT
        ).show()
    }

    fun setAutoSaveFavoritesOffline(enabled: Boolean) {
        _favorites.value = FavoritesStore.setAutoSaveOffline(appContext, enabled)
    }

    fun downloadAllFavoritesOffline(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        viewModelScope.launch {
            val queued = repository.downloadBatch(tracks, DownloadOrigin.PINNED)
            refreshOfflineMeta()
            val msg = if (queued > 0) "Downloading $queued favorite songs offline" else "All favorites already saved or queued"
            Toast.makeText(appContext, msg, Toast.LENGTH_SHORT).show()
        }
    }

    fun openArtist(artistName: String, artworkUrl: String? = null, seedTrack: Track? = null) {
        val clean = FavoritesStore.parsePrimaryArtist(artistName)
        if (clean.isBlank()) {
            Toast.makeText(appContext, "No artist info for this track", Toast.LENGTH_SHORT).show()
            return
        }
        val localMatches = allTracks.value.filter {
            it.artist.contains(clean, ignoreCase = true)
        }
        val seedList = ((if (seedTrack != null) listOf(seedTrack) else emptyList()) + localMatches)
            .distinctBy { it.id }
        val cachedArtistPhoto = ArtistPhotoResolver.getCached(appContext, clean)
        val resolvedArt = cachedArtistPhoto
            ?: artworkUrl
            ?: seedTrack?.artworkUrl
            ?: seedList.firstOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl
        val allowOnline = !_offlineOnly.value
        _artistSheet.value = ArtistSheetState(
            artistName = clean,
            artworkUrl = resolvedArt,
            tracks = seedList,
            isLoadingOnline = allowOnline
        )
        if (!allowOnline) return

        if (!ArtistPhotoResolver.isRealArtistPhoto(cachedArtistPhoto)) {
            resolveArtistPhotoAsync(clean)
        }

        viewModelScope.launch {
            val onlineRaw = runCatching {
                repository.fuzzySearch(clean, includeOnline = true)
            }.getOrDefault(emptyList())
            val current = _artistSheet.value ?: return@launch
            if (!current.artistName.equals(clean, ignoreCase = true)) return@launch
            val onlineMatched = onlineRaw.filter {
                it.artist.contains(clean, ignoreCase = true)
            }.ifEmpty { onlineRaw.take(15) }
            val merged = (current.tracks + onlineMatched)
                .groupBy { "${it.title.lowercase().trim()}|${it.artist.lowercase().trim()}" }
                .values
                .mapNotNull { group ->
                    group.minByOrNull { t ->
                        when {
                            t.isLocal -> 0
                            t.isDownloaded -> 1
                            t.id.startsWith("js:") -> 2
                            t.id.startsWith("yt:") -> 3
                            else -> 4
                        }
                    }
                }
            _artistSheet.value = current.copy(
                artworkUrl = current.artworkUrl ?: merged.firstOrNull { !it.artworkUrl.isNullOrBlank() }?.artworkUrl,
                tracks = merged,
                isLoadingOnline = false
            )
        }
    }

    fun closeArtist() {
        _artistSheet.value = null
    }

    // V87: Synced Lyrics state & loader
    private val _activeLyrics = MutableStateFlow<TrackLyrics?>(null)
    val activeLyrics: StateFlow<TrackLyrics?> = _activeLyrics.asStateFlow()
    private val _lyricsLoading = MutableStateFlow(false)
    val lyricsLoading: StateFlow<Boolean> = _lyricsLoading.asStateFlow()
    private var lyricsForTrackId: String? = null

    fun loadLyricsForTrack(track: Track) {
        if (lyricsForTrackId == track.id && _activeLyrics.value != null) return
        lyricsForTrackId = track.id
        _activeLyrics.value = LyricsClient.getCached(appContext, track.id)
        if (_activeLyrics.value != null) {
            _lyricsLoading.value = false
            return
        }
        viewModelScope.launch {
            _lyricsLoading.value = true
            val fetched = runCatching {
                LyricsClient.fetchLyrics(
                    context = appContext,
                    trackId = track.id,
                    title = track.title,
                    artist = track.artist,
                    durationMs = track.durationMs
                )
            }.getOrNull()
            if (lyricsForTrackId == track.id) {
                _activeLyrics.value = fetched
                _lyricsLoading.value = false
            }
        }
    }

    fun importSharedPlaylistCode(rawText: String): Boolean {
        val payload = PlaylistShareHelper.decode(rawText) ?: run {
            Toast.makeText(appContext, "Invalid Pixel Player playlist code", Toast.LENGTH_SHORT).show()
            return false
        }
        val createdList = PlaylistStore.createPlaylist(appContext, payload.name)
        val newPl = createdList.firstOrNull() ?: return false
        val liveMap = allTracks.value.associateBy { it.id }
        var cur = createdList
        payload.tracks.forEach { saved ->
            cur = PlaylistStore.addTrack(appContext, newPl.id, saved.toDomain(liveMap)).first
        }
        _playlists.value = cur
        Toast.makeText(appContext, "Imported ${payload.name} (${payload.tracks.size} songs)", Toast.LENGTH_SHORT).show()
        return true
    }

    fun refreshOfflineMeta() {
        _downloadOrigins.value = OfflineMetaStore.loadOrigins(appContext)
        _failedDownloads.value = OfflineMetaStore.loadFailedDownloads(appContext)
        _hiddenFolders.value = OfflineMetaStore.loadHiddenFolders(appContext)
    }

    fun setOfflineOnlyEnabled(enabled: Boolean) {
        PlayerSettingsPreferences.setOfflineOnlyEnabled(appContext, enabled)
        _offlineOnly.value = enabled
        Toast.makeText(
            appContext,
            if (enabled) "Offline-Only Mode ON" else "Offline-Only Mode OFF",
            Toast.LENGTH_SHORT
        ).show()
    }

    fun setOfflineStorageCapMb(capMb: Int) {
        PlayerSettingsPreferences.setOfflineStorageCapMb(appContext, capMb)
        _offlineStorageCapMb.value = capMb
        if (capMb > 0) {
            viewModelScope.launch {
                val evicted = repository.enforceStorageCap(appContext)
                refreshOfflineMeta()
                if (evicted > 0) {
                    Toast.makeText(
                        appContext,
                        "Cleaned $evicted old auto-downloads",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    fun togglePinOffline(trackId: String) {
        val (next, updatedMap) = OfflineMetaStore.togglePin(appContext, trackId)
        _downloadOrigins.value = updatedMap
        Toast.makeText(
            appContext,
            if (next == DownloadOrigin.PINNED) "Pinned offline (protected)" else "Set to Auto-offline",
            Toast.LENGTH_SHORT
        ).show()
    }

    fun toggleHideFolder(folderName: String) {
        _hiddenFolders.value = OfflineMetaStore.toggleFolderHidden(appContext, folderName)
    }

    fun clearFailedDownloads() {
        OfflineMetaStore.clearFailures(appContext)
        _failedDownloads.value = emptyList()
        viewModelScope.launch {
            runCatching { repository.clearFailedDownloads() }
        }
    }

    private fun buildOfflineSuggestions(seed: Track, previousIds: Set<String>): List<Track> {
        val pool = (downloadedTracks.value + localTracks.value)
            .distinctBy { it.id }
            .filter { it.id != seed.id }
        if (pool.isEmpty()) return emptyList()
        val freshPool = if (previousIds.isNotEmpty()) {
            val f = pool.filter { it.id !in previousIds }
            if (f.size >= 5) f else pool
        } else pool
        val ranked = freshPool.map { cand ->
            cand to TasteProfileStore.scoreCandidate(appContext, cand, 0, seedTrack = seed)
        }.sortedByDescending { it.second }.map { it.first }
        return TasteProfileStore.applyDiversityGuard(ranked, maxPerArtist = 2, limit = 16)
    }

    fun refreshSuggestions(seedTrack: Track? = null, excludeCurrentBatch: Boolean = false) {
        if (_suggestionsLoading.value) return
        val seed = seedTrack
            ?: playerState.value.currentTrack
            ?: downloadedTracks.value.firstOrNull()
            ?: localTracks.value.firstOrNull()
            ?: allTracks.value.firstOrNull()
        if (seed == null) return
        val previousIds = if (excludeCurrentBatch) (recentSuggestedIds.toSet() + _suggestions.value.map { it.id }) else emptySet()
        viewModelScope.launch {
            _suggestionsLoading.value = true
            val offlineOnly = PlayerSettingsPreferences.isOfflineOnlyEnabled(appContext)
            if (offlineOnly) {
                _suggestionsTitle.value = "Offline picks • ${seed.title}"
                _suggestions.value = buildOfflineSuggestions(seed, previousIds)
                _suggestionsLoading.value = false
                return@launch
            }

            _suggestionsTitle.value = "Because you played ${seed.title}"
            val onlineResult = runCatching {
                val seedVideoId = if (seed.id.startsWith("yt:")) {
                    seed.id.removePrefix("yt:")
                } else {
                    val q = "${seed.title} ${seed.artist}".trim()
                    YouTubeInnerTubeClient.searchSongs(okHttpClient, q, limit = 3)
                        .firstOrNull()?.id?.removePrefix("yt:")
                }
                if (seedVideoId != null) {
                    val rawRadio = YouTubeInnerTubeClient.fetchRadioUpNext(okHttpClient, seedVideoId, limit = 25)
                        .filter { it.id != seed.id }
                    val freshRadio = if (previousIds.isNotEmpty()) {
                        val filtered = rawRadio.filter { it.id !in previousIds }
                        if (filtered.size >= 5) filtered else rawRadio
                    } else rawRadio
                    val ranked = freshRadio.mapIndexed { idx, cand ->
                        val bonus = (25 - idx).coerceAtLeast(0)
                        cand to TasteProfileStore.scoreCandidate(appContext, cand, bonus, seedTrack = seed)
                    }.sortedByDescending { it.second }.map { it.first }
                    TasteProfileStore.applyDiversityGuard(ranked, maxPerArtist = 2, limit = 18)
                } else emptyList()
            }.getOrDefault(emptyList())

            val finalBatch = if (onlineResult.isNotEmpty()) {
                onlineResult
            } else {
                _suggestionsTitle.value = "Offline picks • ${seed.title}"
                buildOfflineSuggestions(seed, previousIds)
            }
            val mfyBatch = finalBatch.take(12)
            _suggestions.value = mfyBatch
            rememberRecentIds(recentSuggestedIds, mfyBatch.map { it.id })

            // Feed overflow into quickPickPool; only populate _quickPicks automatically on first load (never overwrite user's quick picks!)
            val overflow = finalBatch.drop(12)
            if (overflow.isNotEmpty()) {
                quickPickPool = (overflow + quickPickPool).distinctBy { it.id }.take(60)
            }
            if (_quickPicks.value.size < 6) {
                val initialSix = pickStrictSix(quickPickPool, mfyBatch.map { it.id }.toSet())
                _quickPicks.value = initialSix
                rememberRecentIds(recentQuickPickIds, initialSix.map { it.id })
            }
            _suggestionsLoading.value = false
        }
    }

    private val _spotifyImportStatus = MutableStateFlow<SpotifyImportUiState?>(null)
    val spotifyImportStatus: StateFlow<SpotifyImportUiState?> = _spotifyImportStatus.asStateFlow()

    private val _spotifyImportMinimized = MutableStateFlow(false)
    val spotifyImportMinimized: StateFlow<Boolean> = _spotifyImportMinimized.asStateFlow()

    private var spotifyImportJob: kotlinx.coroutines.Job? = null
    private var activeSpotifyPlaylistId: String? = null
    private var activeSpotifyPlaylistName: String? = null

    fun minimizeSpotifyImport() {
        if (_spotifyImportStatus.value != null) _spotifyImportMinimized.value = true
    }

    fun expandSpotifyImport() {
        _spotifyImportMinimized.value = false
    }

    fun cancelSpotifyImport(deletePlaylist: Boolean) {
        val pid = activeSpotifyPlaylistId
        val pname = activeSpotifyPlaylistName ?: "Spotify playlist"
        spotifyImportJob?.cancel()
        spotifyImportJob = null
        activeSpotifyPlaylistId = null
        activeSpotifyPlaylistName = null
        _spotifyImportStatus.value = null
        _spotifyImportMinimized.value = false
        if (deletePlaylist && pid != null) {
            deletePlaylist(pid)
            Toast.makeText(
                appContext,
                "Stopped import & deleted \"$pname\"",
                Toast.LENGTH_SHORT
            ).show()
        } else {
            _playlists.value = PlaylistStore.load(appContext)
            autoPushSyncIfSignedIn()
            Toast.makeText(appContext, "Spotify import stopped", Toast.LENGTH_SHORT).show()
        }
    }

    private var autoSyncDebounceJob: kotlinx.coroutines.Job? = null
    private var initialOfflineSnapshotSeen = false

    private fun autoPushSyncIfSignedIn() {
        if (CloudSyncClient.getSession(appContext) == null) return
        CloudSyncClient.markPending(appContext, true)
        autoSyncDebounceJob?.cancel()
        autoSyncDebounceJob = viewModelScope.launch {
            kotlinx.coroutines.delay(2500L)
            val res = CloudSyncClient.pushData(appContext, okHttpClient)
            if (res.ok) _syncSession.value = CloudSyncClient.getSession(appContext)
        }
    }

    fun saveLocalGoogleSession(email: String, displayName: String, photoUrl: String? = null) {
        CloudSyncClient.saveLocalGoogleSession(appContext, email, displayName, photoUrl)
        _syncSession.value = CloudSyncClient.getSession(appContext)
    }

    fun signInWithGoogle(idToken: String, email: String, displayName: String, photoUrl: String? = null) {
        if (_syncBusy.value) return
        viewModelScope.launch {
            _syncBusy.value = true
            val res = CloudSyncClient.signInWithGoogle(appContext, okHttpClient, idToken, email, displayName, photoUrl)
            if (res.ok) {
                _syncSession.value = CloudSyncClient.getSession(appContext)
                if (res.isNewUser) {
                    CloudSyncClient.pushData(appContext, okHttpClient)
                } else {
                    val pulled = CloudSyncClient.pullData(appContext, okHttpClient)
                    if (pulled.ok && (pulled.playlistsCount > 0 || pulled.historyCount > 0 || pulled.offlineCount > 0)) {
                        reloadAfterRestore()
                    } else if (pulled.ok) {
                        CloudSyncClient.pushData(appContext, okHttpClient)
                    }
                }
                _syncSession.value = CloudSyncClient.getSession(appContext)
            }
            _syncBusy.value = false
            Toast.makeText(appContext, res.message, Toast.LENGTH_SHORT).show()
        }
    }

    fun signInCloudSync(phone: String, name: String, pin: String) {
        if (_syncBusy.value) return
        viewModelScope.launch {
            _syncBusy.value = true
            val res = CloudSyncClient.signInOrRegister(appContext, okHttpClient, phone, name, pin)
            if (res.ok) {
                _syncSession.value = CloudSyncClient.getSession(appContext)
                if (res.isNewUser) {
                    CloudSyncClient.pushData(appContext, okHttpClient)
                } else {
                    val pulled = CloudSyncClient.pullData(appContext, okHttpClient)
                    if (pulled.ok && (pulled.playlistsCount > 0 || pulled.historyCount > 0 || pulled.offlineCount > 0)) {
                        reloadAfterRestore()
                    } else if (pulled.ok) {
                        CloudSyncClient.pushData(appContext, okHttpClient)
                    }
                }
                _syncSession.value = CloudSyncClient.getSession(appContext)
            }
            _syncBusy.value = false
            Toast.makeText(appContext, res.message, Toast.LENGTH_SHORT).show()
        }
    }

    fun pushCloudSyncNow() {
        if (_syncBusy.value) return
        viewModelScope.launch {
            _syncBusy.value = true
            val res = CloudSyncClient.pushData(appContext, okHttpClient)
            _syncSession.value = CloudSyncClient.getSession(appContext)
            _syncBusy.value = false
            Toast.makeText(appContext, res.message, Toast.LENGTH_SHORT).show()
        }
    }

    fun pullCloudSyncNow() {
        if (_syncBusy.value) return
        viewModelScope.launch {
            _syncBusy.value = true
            val res = CloudSyncClient.pullData(appContext, okHttpClient)
            if (res.ok) reloadAfterRestore()
            _syncSession.value = CloudSyncClient.getSession(appContext)
            _syncBusy.value = false
            Toast.makeText(appContext, res.message, Toast.LENGTH_SHORT).show()
        }
    }

    fun logoutCloudSync() {
        CloudSyncClient.logout(appContext)
        _syncSession.value = null
        Toast.makeText(appContext, "Signed out of sync", Toast.LENGTH_SHORT).show()
    }


    fun importYouTubePlaylist(rawUrl: String) {
        if (_spotifyImportStatus.value != null) return
        _spotifyImportMinimized.value = false
        activeSpotifyPlaylistId = null
        activeSpotifyPlaylistName = null
        spotifyImportJob = viewModelScope.launch {
            try {
                _spotifyImportStatus.value = SpotifyImportUiState(
                    playlistName = "Fetching YouTube Music playlist…",
                    processed = 0,
                    total = 0,
                    matched = 0
                )
                val fetchRes = YouTubePlaylistImportHelper.fetchPublicPlaylist(okHttpClient, rawUrl)
                val data = fetchRes.getOrElse { err ->
                    _spotifyImportStatus.value = null
                    _spotifyImportMinimized.value = false
                    Toast.makeText(
                        appContext,
                        err.message ?: "Failed to read YouTube Music playlist",
                        Toast.LENGTH_LONG
                    ).show()
                    return@launch
                }
                val total = data.tracks.size
                val createdList = PlaylistStore.createPlaylist(appContext, data.name)
                val playlistId = createdList.firstOrNull { it.name.equals(data.name, ignoreCase = true) }?.id
                    ?: createdList.firstOrNull()?.id
                if (playlistId == null) {
                    _spotifyImportStatus.value = null
                    _spotifyImportMinimized.value = false
                    Toast.makeText(appContext, "Could not create playlist", Toast.LENGTH_SHORT).show()
                    return@launch
                }
                activeSpotifyPlaylistId = playlistId
                activeSpotifyPlaylistName = data.name

                var addedCount = 0
                val autoDl = PlayerSettingsPreferences.isAutoDownloadPlaylistEnabled(appContext)
                val wifiOnly = PlayerSettingsPreferences.isAutoOfflineWifiOnly(appContext)
                val canAutoDl = autoDl && (!wifiOnly || PlayerSettingsPreferences.isOnWifi(appContext))

                data.tracks.forEachIndexed { index, track ->
                    if (!kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]?.isActive.let { it != false }) return@launch
                    val (updated, added) = PlaylistStore.addTrack(appContext, playlistId, track)
                    _playlists.value = updated
                    if (added) {
                        addedCount += 1
                        if (canAutoDl && !track.isLocal && !track.isDownloaded) {
                            repository.downloadTrack(track, DownloadOrigin.AUTO)
                        }
                    }
                    _spotifyImportStatus.value = SpotifyImportUiState(
                        playlistName = data.name,
                        processed = index + 1,
                        total = total,
                        matched = addedCount
                    )
                }

                _playlists.value = PlaylistStore.load(appContext)
                _spotifyImportStatus.value = null
                _spotifyImportMinimized.value = false
                activeSpotifyPlaylistId = null
                activeSpotifyPlaylistName = null
                spotifyImportJob = null
                autoPushSyncIfSignedIn()
                Toast.makeText(
                    appContext,
                    "Imported $addedCount / $total songs into \"${data.name}\"",
                    Toast.LENGTH_LONG
                ).show()
            } catch (_: kotlinx.coroutines.CancellationException) {
                // Cleanly stopped by user via Stop & Delete
            }
        }
    }

    fun importSpotifyPlaylist(rawUrl: String) {
        if (_spotifyImportStatus.value != null) return
        _spotifyImportMinimized.value = false
        activeSpotifyPlaylistId = null
        activeSpotifyPlaylistName = null
        spotifyImportJob = viewModelScope.launch {
            try {
            _spotifyImportStatus.value = SpotifyImportUiState(
                playlistName = "Fetching Spotify playlist…",
                processed = 0,
                total = 0,
                matched = 0
            )
            val fetchRes = SpotifyImportHelper.fetchPublicPlaylist(okHttpClient, rawUrl)
            val data = fetchRes.getOrElse { err ->
                _spotifyImportStatus.value = null
                Toast.makeText(
                    appContext,
                    err.message ?: "Failed to read Spotify playlist",
                    Toast.LENGTH_LONG
                ).show()
                return@launch
            }

            val total = data.tracks.size
            val createdList = PlaylistStore.createPlaylist(appContext, data.name)
            val playlistId = createdList.firstOrNull { it.name.equals(data.name, ignoreCase = true) }?.id
                ?: createdList.firstOrNull()?.id
            if (playlistId == null) {
                _spotifyImportStatus.value = null
                _spotifyImportMinimized.value = false
                Toast.makeText(appContext, "Could not create playlist", Toast.LENGTH_SHORT).show()
                return@launch
            }
            activeSpotifyPlaylistId = playlistId
            activeSpotifyPlaylistName = data.name

            var matchedCount = 0
            val autoDl = PlayerSettingsPreferences.isAutoDownloadPlaylistEnabled(appContext)
            val wifiOnly = PlayerSettingsPreferences.isAutoOfflineWifiOnly(appContext)
            val canAutoDl = autoDl && (!wifiOnly || PlayerSettingsPreferences.isOnWifi(appContext))

            data.tracks.forEachIndexed { index, seed ->
                if (!kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]?.isActive.let { it != false }) return@launch
                _spotifyImportStatus.value = SpotifyImportUiState(
                    playlistName = data.name,
                    processed = index,
                    total = total,
                    matched = matchedCount
                )
                val q = "${seed.title} ${seed.artist}".trim()
                val candidates = runCatching {
                    repository.fuzzySearch(q, includeOnline = true)
                }.getOrDefault(emptyList())
                val best = pickBestSpotifyMatch(seed, candidates)
                if (best != null) {
                    val (updated, added) = PlaylistStore.addTrack(appContext, playlistId, best)
                    _playlists.value = updated
                    if (added) {
                        matchedCount += 1
                        if (canAutoDl && !best.isLocal && !best.isDownloaded) {
                            repository.downloadTrack(best, DownloadOrigin.AUTO)
                        }
                    }
                }
            }

            _playlists.value = PlaylistStore.load(appContext)
            _spotifyImportStatus.value = null
            _spotifyImportMinimized.value = false
            activeSpotifyPlaylistId = null
            activeSpotifyPlaylistName = null
            spotifyImportJob = null
            autoPushSyncIfSignedIn()
            Toast.makeText(
                appContext,
                "Imported $matchedCount / $total songs into \"${data.name}\"",
                Toast.LENGTH_LONG
            ).show()
            } catch (_: kotlinx.coroutines.CancellationException) {
                // Cleanly stopped by user via Stop & Delete
            }
        }
    }


    private fun pickBestSpotifyMatch(
        seed: com.minimalpulse.music.core.spotify.SpotifyTrackSeed,
        candidates: List<Track>
    ): Track? {
        if (candidates.isEmpty()) return null

        val nonChars = Regex("[^\\p{L}\\p{N}\\s]")
        fun norm(str: String): String = str.lowercase().replace(nonChars, " ").replace(Regex("\\s+"), " ").trim()
        fun tokens(str: String): Set<String> = norm(str).split(" ").filter { it.length >= 2 }.toSet()

        val seedTitleNorm = norm(seed.title)
        val seedTitleTokens = tokens(seed.title)
        val primaryArtist = seed.artist.split(",", "&", "feat.", "ft.", "x ").firstOrNull().orEmpty()
        val seedArtistTokens = tokens(primaryArtist).ifEmpty { tokens(seed.artist) }
        val allSeedArtistTokens = tokens(seed.artist)

        val junkWords = listOf(
            "karaoke", "originally performed", "originally perfomed", "tribute",
            "cover", "ringtone", "lullaby", "piano version", "guitar version",
            "8d audio", "slowed", "sped up", "nightcore", "chipmunk", "melody version"
        )

        var bestTrack: Track? = null
        var bestScore = Int.MIN_VALUE

        for (c in candidates) {
            if (c.isLocal) continue
            val cTitleNorm = norm(c.title)
            val cArtistNorm = norm(c.artist)
            val cCombined = "$cTitleNorm $cArtistNorm"
            val cTitleTokens = tokens(c.title)
            val cArtistTokens = tokens(c.artist)

            var score = 0

            // 1. Title similarity
            if (cTitleNorm == seedTitleNorm) {
                score += 60
            } else if (seedTitleTokens.isNotEmpty()) {
                val titleHits = seedTitleTokens.count { it in cTitleTokens || it in cCombined }
                val ratio = titleHits.toFloat() / seedTitleTokens.size.toFloat()
                score += (ratio * 40).toInt()
                if (ratio < 0.5f) score -= 30
            }

            // 2. Artist matching (CRITICAL: prevents wrong covers/karaoke with same title!)
            val primaryHits = seedArtistTokens.count { it in cArtistTokens }
            val allArtistHits = allSeedArtistTokens.count { it in cArtistTokens }
            val artistInTitle = seedArtistTokens.count { it in cTitleTokens }
            when {
                seedArtistTokens.isEmpty() -> score += 0
                primaryHits == seedArtistTokens.size -> score += 50
                primaryHits > 0 || allArtistHits > 0 -> score += 32
                artistInTitle == seedArtistTokens.size -> score += 28
                artistInTitle > 0 -> score += 16
                else -> score -= 45
            }

            // 3. Reject karaoke / covers / tributes unless the Spotify seed itself has that word
            for (bad in junkWords) {
                if (cCombined.contains(bad) && !seedTitleNorm.contains(bad)) {
                    score -= 70
                    break
                }
            }

            // 4. Small bonus for official YT Music / JioSaavn matches over random Audius uploads
            if (c.id.startsWith("yt:")) score += 6
            else if (c.id.startsWith("js:")) score += 5

            // 5. Reject extra unrelated fluff words in title slightly
            val extraLen = (cTitleNorm.length - seedTitleNorm.length).coerceAtLeast(0)
            score -= (extraLen / 12).coerceAtMost(12)

            if (score > bestScore) {
                bestScore = score
                bestTrack = c
            }
        }

        // Only accept confident matches (prevents adding completely wrong songs)
        return if (bestScore >= 25) bestTrack else null
    }

    // V73 2-Hour Non-Stop Session Radio Brain state
    private val sessionPlayedIds = LinkedHashSet<String>()
    private val sessionRecentSeeds = ArrayDeque<Track>()
    private val sessionRecentArtists = ArrayDeque<String>()
    private val sessionArtistMood = mutableMapOf<String, Int>()

    private fun primaryArtistKey(artist: String): String {
        return artist.split(",", "&", "feat.", "ft.", "x", "•")
            .firstOrNull()
            ?.trim()
            ?.lowercase()
            .orEmpty()
    }

    private fun recordSessionTrack(track: Track) {
        sessionPlayedIds.add(track.id)
        if (sessionPlayedIds.size > 160) {
            val first = sessionPlayedIds.firstOrNull()
            if (first != null) sessionPlayedIds.remove(first)
        }
        sessionRecentSeeds.removeAll { it.id == track.id }
        sessionRecentSeeds.addFirst(track)
        while (sessionRecentSeeds.size > 3) sessionRecentSeeds.removeLast()
        val aKey = primaryArtistKey(track.artist)
        if (aKey.isNotEmpty()) {
            sessionRecentArtists.remove(aKey)
            sessionRecentArtists.addFirst(aKey)
            while (sessionRecentArtists.size > 4) sessionRecentArtists.removeLast()
        }
    }

    init {
        refreshFollowedArtistPhotos()
        queueManager.onResolveStreamUrl = { track, forceRefresh -> repository.resolveStreamUrl(track, forceRefresh = forceRefresh) }
        queueManager.onTrackCompleted = { track ->
            TasteProfileStore.recordCompletion(appContext, track)
            com.minimalpulse.music.core.vibe.TimeAwareTasteBrain.recordPlay(appContext, track)
            recordSessionTrack(track)
            val aKey = primaryArtistKey(track.artist)
            if (aKey.isNotEmpty()) {
                sessionArtistMood[aKey] = ((sessionArtistMood[aKey] ?: 0) + 12).coerceIn(-60, 36)
            }
            autoPushSyncIfSignedIn()
        }
        queueManager.onTrackEarlySkipped = { track ->
            TasteProfileStore.recordEarlySkip(appContext, track)
            recordSessionTrack(track)
            val aKey = primaryArtistKey(track.artist)
            if (aKey.isNotEmpty()) {
                sessionArtistMood[aKey] = ((sessionArtistMood[aKey] ?: 0) - 28).coerceIn(-60, 36)
            }
        }
        queueManager.onRequestAutoplayNext = { seedTrack, existingQueueIds ->
            if (!PlayerSettingsPreferences.isSmartAutoplayEnabled(appContext)) {
                null
            } else {
                pickSmartAutoplayTrack(seedTrack, existingQueueIds)
            }
        }
        queueManager.onAutoOfflineTrigger = { track ->
            val enabled = PlayerSettingsPreferences.isAutoSave30sEnabled(appContext)
            val wifiOnly = PlayerSettingsPreferences.isAutoOfflineWifiOnly(appContext)
            val offlineOnly = PlayerSettingsPreferences.isOfflineOnlyEnabled(appContext)
            if (!offlineOnly && enabled && (!wifiOnly || PlayerSettingsPreferences.isOnWifi(appContext))) {
                viewModelScope.launch {
                    repository.downloadTrack(track, DownloadOrigin.AUTO)
                    refreshOfflineMeta()
                }
            }
        }
        viewModelScope.launch {
            downloadedTracks.collect { list ->
                refreshOfflineMeta()
                val changed = SavedOfflineStore.syncFromTracks(appContext, list)
                if (initialOfflineSnapshotSeen && changed) {
                    autoPushSyncIfSignedIn()
                }
                initialOfflineSnapshotSeen = true
            }
        }
        viewModelScope.launch {
            if (CloudSyncClient.getSession(appContext) != null && CloudSyncClient.isPending(appContext)) {
                val res = CloudSyncClient.pushData(appContext, okHttpClient)
                if (res.ok) _syncSession.value = CloudSyncClient.getSession(appContext)
            }
        }
        viewModelScope.launch {
            allTracks.collect { _failedDownloads.value = OfflineMetaStore.loadFailedDownloads(appContext) }
        }
        viewModelScope.launch {
            if (!PlayerSettingsPreferences.isOfflineOnlyEnabled(appContext)) {
                repository.refreshTrendingOnline()
            }
        }
    }

    fun scanLocalMusic() {
        viewModelScope.launch {
            repository.refreshLocalLibrary()
        }
    }

    fun createPlaylist(name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        _playlists.value = PlaylistStore.createPlaylist(appContext, clean)
        Toast.makeText(appContext, "Playlist \"$clean\" created", Toast.LENGTH_SHORT).show()
        autoPushSyncIfSignedIn()
    }

    fun createPlaylistAndAddTrack(name: String, track: Track) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val created = PlaylistStore.createPlaylist(appContext, clean)
        val newId = created.firstOrNull { it.name.equals(clean, ignoreCase = true) }?.id
            ?: created.lastOrNull()?.id
        if (newId != null) {
            val (updated, _) = PlaylistStore.addTrack(appContext, newId, track)
            _playlists.value = updated
            if (!track.isLocal && !track.isDownloaded &&
                PlayerSettingsPreferences.isAutoDownloadPlaylistEnabled(appContext) &&
                !PlayerSettingsPreferences.isOfflineOnlyEnabled(appContext)
            ) {
                val wifiOnly = PlayerSettingsPreferences.isAutoOfflineWifiOnly(appContext)
                if (!wifiOnly || PlayerSettingsPreferences.isOnWifi(appContext)) {
                    viewModelScope.launch { repository.downloadTrack(track, DownloadOrigin.AUTO) }
                }
            }
            Toast.makeText(appContext, "Added to \"$clean\"", Toast.LENGTH_SHORT).show()
        autoPushSyncIfSignedIn()
        } else {
            _playlists.value = created
            Toast.makeText(appContext, "Playlist \"$clean\" created", Toast.LENGTH_SHORT).show()
        }
    }

    fun deletePlaylist(playlistId: String) {
        _playlists.value = PlaylistStore.deletePlaylist(appContext, playlistId)
        Toast.makeText(appContext, "Playlist deleted", Toast.LENGTH_SHORT).show()
        autoPushSyncIfSignedIn()
    }

    fun renamePlaylist(playlistId: String, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        _playlists.value = PlaylistStore.renamePlaylist(appContext, playlistId, clean)
        Toast.makeText(appContext, "Renamed to \"$clean\"", Toast.LENGTH_SHORT).show()
        autoPushSyncIfSignedIn()
    }

    fun reorderPlaylistTracks(playlistId: String, orderedIds: List<String>) {
        _playlists.value = PlaylistStore.reorderTracks(appContext, playlistId, orderedIds)
    }

    fun addTrackToPlaylist(playlistId: String, track: Track) {
        val (updated, added) = PlaylistStore.addTrack(appContext, playlistId, track)
        _playlists.value = updated
        if (added && !track.isLocal && !track.isDownloaded &&
            PlayerSettingsPreferences.isAutoDownloadPlaylistEnabled(appContext) &&
            !PlayerSettingsPreferences.isOfflineOnlyEnabled(appContext)
        ) {
            val wifiOnly = PlayerSettingsPreferences.isAutoOfflineWifiOnly(appContext)
            if (!wifiOnly || PlayerSettingsPreferences.isOnWifi(appContext)) {
                viewModelScope.launch { repository.downloadTrack(track, DownloadOrigin.AUTO) }
            }
        }
        val msg = if (added) "Added to playlist" else "Already in playlist"
        if (added) TasteProfileStore.recordPlaylistOrOfflineSave(appContext, track)
        Toast.makeText(appContext, msg, Toast.LENGTH_SHORT).show()
        autoPushSyncIfSignedIn()
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        _playlists.value = PlaylistStore.removeTrack(appContext, playlistId, trackId)
            autoPushSyncIfSignedIn()
    }

    fun downloadAllOffline(tracks: List<Track>) {
        val pending = tracks.filter {
            !it.isLocal &&
                !it.isDownloaded &&
                it.downloadStatus != DownloadStatus.DOWNLOADED &&
                it.downloadStatus != DownloadStatus.QUEUED &&
                it.downloadStatus != DownloadStatus.DOWNLOADING
        }.distinctBy { it.id }
        if (pending.isEmpty()) {
            Toast.makeText(appContext, "All songs already downloaded", Toast.LENGTH_SHORT).show()
            return
        }
        viewModelScope.launch {
            repository.downloadBatch(pending, DownloadOrigin.PINNED)
            refreshOfflineMeta()
        }
        Toast.makeText(appContext, "Downloading ${pending.size} track(s) offline", Toast.LENGTH_SHORT).show()
    }

    fun onDownloadAction(track: Track) {
        viewModelScope.launch {
            when (track.downloadStatus) {
                DownloadStatus.DOWNLOADED -> repository.deleteDownload(track.id)
                DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING -> repository.cancelDownload(track.id)
                DownloadStatus.NOT_DOWNLOADED, DownloadStatus.FAILED -> repository.downloadTrack(track, DownloadOrigin.PINNED)
            }
            refreshOfflineMeta()
        }
    }

    fun retryFailedDownloads() {
        val liveMap = allTracks.value.associateBy { it.id }
        val metaFailed = OfflineMetaStore.loadFailedDownloads(appContext).map { it.toDomain(liveMap) }
        val roomFailed = allTracks.value.filter { !it.isLocal && it.downloadStatus == DownloadStatus.FAILED }
        val failed = (metaFailed + roomFailed)
            .distinctBy { it.id }
            .filter { !it.isLocal && !it.isDownloaded }
        if (failed.isEmpty()) {
            clearFailedDownloads()
            return
        }
        OfflineMetaStore.clearFailures(appContext)
        _failedDownloads.value = emptyList()
        viewModelScope.launch {
            repository.downloadBatch(failed, DownloadOrigin.PINNED)
            refreshOfflineMeta()
        }
        Toast.makeText(appContext, "Retrying ${failed.size} failed download(s)", Toast.LENGTH_SHORT).show()
    }

    fun clearAllOfflineDownloads() {
        val saved = downloadedTracks.value.filter { !it.isLocal }
        if (saved.isEmpty()) return
        viewModelScope.launch {
            saved.forEach { repository.deleteDownload(it.id) }
            OfflineMetaStore.clearOrigins(appContext)
            refreshOfflineMeta()
        }
        Toast.makeText(appContext, "Deleted ${saved.size} downloads", Toast.LENGTH_SHORT).show()
    }

    fun fixTrackMetadata(track: Track) {
        if (_offlineOnly.value) {
            Toast.makeText(appContext, "Turn off Offline Only to fix metadata", Toast.LENGTH_SHORT).show()
            return
        }
        val primaryArtist = track.artist
            .split(",", "&", " feat.", " ft.", " x ")
            .firstOrNull()?.trim().orEmpty()
        val query = listOf(track.title.trim(), primaryArtist).filter { it.isNotBlank() }.joinToString(" ")
        Toast.makeText(appContext, "Searching artwork & album…", Toast.LENGTH_SHORT).show()
        viewModelScope.launch {
            val candidates = try {
                repository.fuzzySearch(query, includeOnline = true)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
            val currentAlbum = AlbumResolver.resolveAlbumName(track)
            val titleNorm = track.title.trim().lowercase()
            val matched = candidates.filter { cand ->
                val ct = cand.title.trim().lowercase()
                ct.contains(titleNorm) || titleNorm.contains(ct)
            }.ifEmpty { candidates }
            val bestAlbum = matched.asSequence()
                .mapNotNull { AlbumResolver.resolveAlbumName(it) }
                .firstOrNull { it.isNotBlank() }
            val bestArt = matched.asSequence()
                .mapNotNull { it.artworkUrl?.takeIf { u -> u.isNotBlank() && u != track.artworkUrl } }
                .firstOrNull()

            val updateAlbum = if (currentAlbum.isNullOrBlank() && !bestAlbum.isNullOrBlank()) bestAlbum else null
            val updateArt = bestArt

            if (updateAlbum == null && updateArt == null) {
                Toast.makeText(appContext, "No newer artwork or album found", Toast.LENGTH_SHORT).show()
                return@launch
            }
            runCatching {
                repository.updateTrackMetadata(track, updateAlbum, updateArt)
                val newAlb = updateAlbum ?: track.album
                val newArt = updateArt ?: track.artworkUrl
                _suggestions.value = _suggestions.value.map { item ->
                    if (item.id == track.id) item.copy(album = newAlb, artworkUrl = newArt) else item
                }
                val savedChanged = SavedOfflineStore.updateTrackMetadata(appContext, track.id, updateAlbum, updateArt)
                if (savedChanged) autoPushSyncIfSignedIn()
            }.onSuccess {
                val msg = when {
                    updateAlbum != null && updateArt != null -> "Updated artwork & album: $updateAlbum"
                    updateArt != null -> "Updated artwork"
                    else -> "Updated album: $updateAlbum"
                }
                Toast.makeText(appContext, msg, Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(appContext, "Could not save metadata", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun updateTrackTags(track: Track, newTitle: String, newArtist: String) {
        viewModelScope.launch {
            repository.updateTrackTags(track, newTitle, newArtist)
        }
        Toast.makeText(appContext, "Track updated", Toast.LENGTH_SHORT).show()
    }

    fun removeLocalTrackFromLibrary(trackId: String) {
        viewModelScope.launch {
            repository.deleteTrackRecord(trackId)
        }
        Toast.makeText(appContext, "Deleted from device", Toast.LENGTH_SHORT).show()
    }


    private fun scoreWithSessionBrain(candidate: Track, orderBonus: Int, seedTrack: Track): Double {
        val seeds = if (sessionRecentSeeds.isNotEmpty()) {
            (listOf(seedTrack) + sessionRecentSeeds.filter { it.id != seedTrack.id }).take(3)
        } else listOf(seedTrack)
        val weights = listOf(0.55, 0.30, 0.15)
        var blended = 0.0
        for ((idx, s) in seeds.withIndex()) {
            val w = weights.getOrElse(idx) { 0.15 }
            blended += TasteProfileStore.scoreCandidate(appContext, candidate, orderBonus, seedTrack = s) * w
        }
        val aKey = primaryArtistKey(candidate.artist)
        val moodDelta = if (aKey.isNotEmpty()) (sessionArtistMood[aKey] ?: 0) else 0
        val cooldownPenalty = when {
            aKey.isEmpty() -> 0
            sessionRecentArtists.take(1).contains(aKey) -> 42
            sessionRecentArtists.take(3).contains(aKey) -> 24
            else -> 0
        }
        return blended + moodDelta - cooldownPenalty
    }

    private suspend fun pickSmartAutoplayTrack(seedTrack: Track, existingQueueIds: Set<String>): Track? {
        recordSessionTrack(seedTrack)
        val blockedIds = existingQueueIds + seedTrack.id
        if (PlayerSettingsPreferences.isOfflineOnlyEnabled(appContext)) {
            val fullPool = (downloadedTracks.value + localTracks.value).distinctBy { it.id }
            val freshOffline = fullPool.filter { it.id !in blockedIds && it.id !in sessionPlayedIds }
            val offlinePool = freshOffline.ifEmpty {
                fullPool.filter { it.id !in blockedIds }
            }
            if (offlinePool.isEmpty()) return null
            return offlinePool
                .maxByOrNull { scoreWithSessionBrain(it, 0, seedTrack) }
        }

        val seedVideoId = if (seedTrack.id.startsWith("yt:")) {
            seedTrack.id.removePrefix("yt:")
        } else {
            val q = "${seedTrack.title} ${seedTrack.artist}".trim()
            YouTubeInnerTubeClient.searchSongs(okHttpClient, q, limit = 3)
                .firstOrNull()?.id?.removePrefix("yt:")
        } ?: return null

        val rawRadio = YouTubeInnerTubeClient.fetchRadioUpNext(okHttpClient, seedVideoId, limit = 24)
        val freshRadio = rawRadio.filter { it.id !in blockedIds && it.id !in sessionPlayedIds }
        val radioCandidates = freshRadio.ifEmpty {
            rawRadio.filter { it.id !in blockedIds }
        }
        if (radioCandidates.isEmpty()) {
            // Seamless offline fallback if network blips during a long ride
            val offlinePool = (downloadedTracks.value + localTracks.value)
                .distinctBy { it.id }
                .filter { it.id !in blockedIds }
            return offlinePool.maxByOrNull { scoreWithSessionBrain(it, 0, seedTrack) }
        }

        return radioCandidates
            .mapIndexed { idx, candidate ->
                val orderBonus = (24 - idx).coerceAtLeast(0)
                candidate to scoreWithSessionBrain(candidate, orderBonus, seedTrack)
            }
            .maxByOrNull { it.second }
            ?.first
    }

    fun resetTasteProfile() {
        TasteProfileStore.reset(appContext)
        autoPushSyncIfSignedIn()
        Toast.makeText(appContext, "History reset", Toast.LENGTH_SHORT).show()
    }

    fun reloadAfterRestore() {
        _playlists.value = PlaylistStore.load(appContext)
        queueManager.reloadHistory()
        // Auto re-download any restored offline songs missing on this device
        val saved = SavedOfflineStore.load(appContext)
        val localIds = downloadedTracks.value.map { it.id }.toSet()
        val missing = saved.filter { it.id !in localIds }
        if (missing.isNotEmpty() && !PlayerSettingsPreferences.isOfflineOnlyEnabled(appContext)) {
            Toast.makeText(
                appContext,
                "Restoring ${missing.size} saved song(s) in background...",
                Toast.LENGTH_LONG
            ).show()
            viewModelScope.launch {
                for (item in missing) {
                    runCatching { repository.downloadTrack(item.toDomain(), DownloadOrigin.PINNED) }
                }
            }
        }
    }
}

data class SpotifyImportUiState(
    val playlistName: String,
    val processed: Int,
    val total: Int,
    val matched: Int
)
