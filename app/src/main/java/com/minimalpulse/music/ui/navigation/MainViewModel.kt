package com.minimalpulse.music.ui.navigation

import android.content.Context
import android.widget.Toast
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.minimalpulse.music.core.prefs.PlayHistoryEntry
import com.minimalpulse.music.core.prefs.PlayerSettingsPreferences
import com.minimalpulse.music.core.prefs.PlaylistStore
import com.minimalpulse.music.core.prefs.UserPlaylist
import com.minimalpulse.music.core.prefs.TasteProfileStore
import com.minimalpulse.music.core.spotify.SpotifyImportHelper
import com.minimalpulse.music.data.remote.YouTubeInnerTubeClient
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

    fun refreshSuggestions(seedTrack: Track? = null) {
        if (_suggestionsLoading.value) return
        val seed = seedTrack ?: playerState.value.currentTrack ?: allTracks.value.firstOrNull()
        if (seed == null) return
        viewModelScope.launch {
            _suggestionsLoading.value = true
            _suggestionsTitle.value = "Because you played ${seed.title}"
            val seedVideoId = if (seed.id.startsWith("yt:")) {
                seed.id.removePrefix("yt:")
            } else {
                val q = "${seed.title} ${seed.artist}".trim()
                YouTubeInnerTubeClient.searchSongs(okHttpClient, q, limit = 3)
                    .firstOrNull()?.id?.removePrefix("yt:")
            }
            if (seedVideoId != null) {
                val radio = YouTubeInnerTubeClient.fetchRadioUpNext(okHttpClient, seedVideoId, limit = 20)
                    .filter { it.id != seed.id }
                val ranked = radio.mapIndexed { idx, cand ->
                    val bonus = (20 - idx).coerceAtLeast(0)
                    cand to TasteProfileStore.scoreCandidate(appContext, cand, bonus)
                }.sortedByDescending { it.second }.map { it.first }
                _suggestions.value = ranked
            }
            _suggestionsLoading.value = false
        }
    }

    private val _spotifyImportStatus = MutableStateFlow<SpotifyImportUiState?>(null)
    val spotifyImportStatus: StateFlow<SpotifyImportUiState?> = _spotifyImportStatus.asStateFlow()

    private fun autoPushSyncIfSignedIn() {
        if (CloudSyncClient.getSession(appContext) == null) return
        viewModelScope.launch {
            val res = CloudSyncClient.pushData(appContext, okHttpClient)
            if (res.ok) _syncSession.value = CloudSyncClient.getSession(appContext)
        }
    }

    fun signInCloudSync(username: String, pin: String) {
        if (_syncBusy.value) return
        viewModelScope.launch {
            _syncBusy.value = true
            val res = CloudSyncClient.signInOrRegister(appContext, okHttpClient, username, pin)
            if (res.ok) {
                _syncSession.value = CloudSyncClient.getSession(appContext)
                if (res.isNewUser) {
                    CloudSyncClient.pushData(appContext, okHttpClient)
                } else {
                    val pulled = CloudSyncClient.pullData(appContext, okHttpClient)
                    if (pulled.ok && (pulled.playlistsCount > 0 || pulled.historyCount > 0)) {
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

    fun importSpotifyPlaylist(rawUrl: String) {
        if (_spotifyImportStatus.value != null) return
        viewModelScope.launch {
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
                Toast.makeText(appContext, "Could not create playlist", Toast.LENGTH_SHORT).show()
                return@launch
            }

            var matchedCount = 0
            val autoDl = PlayerSettingsPreferences.isAutoDownloadPlaylistEnabled(appContext)
            val wifiOnly = PlayerSettingsPreferences.isAutoOfflineWifiOnly(appContext)
            val canAutoDl = autoDl && (!wifiOnly || PlayerSettingsPreferences.isOnWifi(appContext))

            data.tracks.forEachIndexed { index, seed ->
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
                val best = candidates.firstOrNull { !it.isLocal && it.id.startsWith("js:") }
                    ?: candidates.firstOrNull { !it.isLocal && it.id.startsWith("yt:") }
                    ?: candidates.firstOrNull()
                if (best != null) {
                    val (updated, added) = PlaylistStore.addTrack(appContext, playlistId, best)
                    _playlists.value = updated
                    if (added) {
                        matchedCount += 1
                        if (canAutoDl && !best.isLocal && !best.isDownloaded) {
                            repository.downloadTrack(best)
                        }
                    }
                }
            }

            _playlists.value = PlaylistStore.load(appContext)
            _spotifyImportStatus.value = null
            autoPushSyncIfSignedIn()
            Toast.makeText(
                appContext,
                "Imported $matchedCount / $total songs into \"${data.name}\"",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    init {
        queueManager.onResolveStreamUrl = { track -> repository.resolveStreamUrl(track) }
        queueManager.onTrackCompleted = { track ->
            TasteProfileStore.recordCompletion(appContext, track)
            autoPushSyncIfSignedIn()
        }
        queueManager.onTrackEarlySkipped = { track ->
            TasteProfileStore.recordEarlySkip(appContext, track)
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
            if (enabled && (!wifiOnly || PlayerSettingsPreferences.isOnWifi(appContext))) {
                viewModelScope.launch { repository.downloadTrack(track) }
            }
        }
        viewModelScope.launch {
            repository.refreshTrendingOnline()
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
                PlayerSettingsPreferences.isAutoDownloadPlaylistEnabled(appContext)
            ) {
                val wifiOnly = PlayerSettingsPreferences.isAutoOfflineWifiOnly(appContext)
                if (!wifiOnly || PlayerSettingsPreferences.isOnWifi(appContext)) {
                    viewModelScope.launch { repository.downloadTrack(track) }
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
            PlayerSettingsPreferences.isAutoDownloadPlaylistEnabled(appContext)
        ) {
            val wifiOnly = PlayerSettingsPreferences.isAutoOfflineWifiOnly(appContext)
            if (!wifiOnly || PlayerSettingsPreferences.isOnWifi(appContext)) {
                viewModelScope.launch { repository.downloadTrack(track) }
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
                it.downloadStatus != DownloadStatus.DOWNLOADED &&
                it.downloadStatus != DownloadStatus.QUEUED &&
                it.downloadStatus != DownloadStatus.DOWNLOADING
        }
        if (pending.isEmpty()) {
            Toast.makeText(appContext, "All tracks are already offline", Toast.LENGTH_SHORT).show()
            return
        }
        viewModelScope.launch {
            pending.forEach { track -> repository.downloadTrack(track) }
        }
        Toast.makeText(appContext, "Downloading ${pending.size} tracks offline", Toast.LENGTH_SHORT).show()
    }

    fun onDownloadAction(track: Track) {
        viewModelScope.launch {
            when (track.downloadStatus) {
                DownloadStatus.DOWNLOADED -> repository.deleteDownload(track.id)
                DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING -> repository.cancelDownload(track.id)
                DownloadStatus.NOT_DOWNLOADED, DownloadStatus.FAILED -> repository.downloadTrack(track)
            }
        }
    }

    fun retryFailedDownloads() {
        val failed = allTracks.value.filter { !it.isLocal && it.downloadStatus == DownloadStatus.FAILED }
        if (failed.isEmpty()) return
        viewModelScope.launch {
            failed.forEach { repository.downloadTrack(it) }
        }
        Toast.makeText(appContext, "Retrying ${failed.size} failed download(s)", Toast.LENGTH_SHORT).show()
    }

    fun clearAllOfflineDownloads() {
        val saved = downloadedTracks.value.filter { !it.isLocal }
        if (saved.isEmpty()) return
        viewModelScope.launch {
            saved.forEach { repository.deleteDownload(it.id) }
        }
        Toast.makeText(appContext, "Cleared ${saved.size} offline tracks", Toast.LENGTH_SHORT).show()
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


    private suspend fun pickSmartAutoplayTrack(seedTrack: Track, existingQueueIds: Set<String>): Track? {
        val seedVideoId = if (seedTrack.id.startsWith("yt:")) {
            seedTrack.id.removePrefix("yt:")
        } else {
            val q = "${seedTrack.title} ${seedTrack.artist}".trim()
            YouTubeInnerTubeClient.searchSongs(okHttpClient, q, limit = 3)
                .firstOrNull()?.id?.removePrefix("yt:")
        } ?: return null

        val radioCandidates = YouTubeInnerTubeClient.fetchRadioUpNext(okHttpClient, seedVideoId, limit = 20)
            .filter { it.id !in existingQueueIds && it.id != seedTrack.id }
        if (radioCandidates.isEmpty()) return null

        val best = radioCandidates
            .mapIndexed { idx, candidate ->
                val orderBonus = (20 - idx).coerceAtLeast(0)
                val totalScore = TasteProfileStore.scoreCandidate(appContext, candidate, orderBonus)
                candidate to totalScore
            }
            .maxByOrNull { it.second }
            ?.first
            ?: return null

        // Return canonical yt:// Track; QueueManager resolves fresh URI right before playback
        return best
    }

    fun resetTasteProfile() {
        TasteProfileStore.reset(appContext)
        autoPushSyncIfSignedIn()
        Toast.makeText(appContext, "Taste profile reset", Toast.LENGTH_SHORT).show()
    }

    fun reloadAfterRestore() {
        _playlists.value = PlaylistStore.load(appContext)
        queueManager.reloadHistory()
    }
}

data class SpotifyImportUiState(
    val playlistName: String,
    val processed: Int,
    val total: Int,
    val matched: Int
)
