package com.minimalpulse.music.data.repository

import com.minimalpulse.music.core.search.FuzzySearchEngine
import com.minimalpulse.music.data.download.OfflineDownloadManager
import com.minimalpulse.music.data.local.dao.MusicDao
import com.minimalpulse.music.data.local.entity.RecentSearchEntity
import com.minimalpulse.music.data.local.entity.TrackEntity
import com.minimalpulse.music.data.local.scanner.LocalAudioScanner
import com.minimalpulse.music.data.remote.AudiusApiClient
import com.minimalpulse.music.data.remote.MusicApiService
import com.minimalpulse.music.data.remote.YouTubeInnerTubeClient
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import okhttp3.OkHttpClient
import com.minimalpulse.music.domain.model.DownloadStatus
import com.minimalpulse.music.domain.model.Track
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Coordinates Local MediaStore audio, Offline Downloaded cache, and Online API catalog.
 * Exposes unified reactive Flows + hybrid Fuzzy Search.
 */
@Singleton
class MusicRepository @Inject constructor(
    private val musicDao: MusicDao,
    private val localScanner: LocalAudioScanner,
    private val apiService: MusicApiService,
    private val okHttpClient: OkHttpClient,
    private val downloadManager: OfflineDownloadManager
) {
    val allTracks: Flow<List<Track>> = musicDao.observeAllTracks()
        .map { entities -> entities.map { it.toDomain() } }
        .flowOn(Dispatchers.Default)

    val downloadedTracks: Flow<List<Track>> = musicDao.observeDownloadedTracks()
        .map { entities -> entities.map { it.toDomain() } }
        .flowOn(Dispatchers.Default)

    val localTracks: Flow<List<Track>> = musicDao.observeLocalTracks()
        .map { entities -> entities.map { it.toDomain() } }
        .flowOn(Dispatchers.Default)

    val recentSearches: Flow<List<String>> = musicDao.observeRecentSearches()
        .map { list -> list.map { it.query } }

    suspend fun refreshLocalLibrary() = withContext(Dispatchers.IO) {
        val scanned = localScanner.scanLocalAudio()
        if (scanned.isNotEmpty()) {
            musicDao.upsertTracks(scanned.map { TrackEntity.fromDomain(it) })
        }
        musicDao.pruneRemovedLocalTracks(scanned.map { it.id })
    }

    suspend fun refreshTrendingOnline(): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val remote = apiService.getTrendingTracks(limit = 25).results.map { it.toDomain() }
            // Preserve existing offline download status if a track is already cached
            val merged = remote.map { track ->
                val existing = musicDao.getTrackById(track.id)?.toDomain()
                if (existing != null && (existing.isDownloaded ||
                        existing.downloadStatus == DownloadStatus.QUEUED ||
                        existing.downloadStatus == DownloadStatus.DOWNLOADING)) {
                    existing
                } else {
                    track
                }
            }
            musicDao.upsertTracks(merged.map { TrackEntity.fromDomain(it) })
        }
    }

    /**
     * Hybrid search:
     * 1. Instantly fuzzy-matches local + offline + cached tracks
     * 2. Merges live online API results (when available) and re-ranks with FuzzySearchEngine
     */
    suspend fun fuzzySearch(query: String, includeOnline: Boolean = true): List<Track> =
        withContext(Dispatchers.Default) {
            val cached = allTracks.first()
            val onlineResults = if (includeOnline && query.length >= 2) {
                coroutineScope {
                    val saavnDeferred = async {
                        try {
                            apiService.searchTracks(query = query, limit = 25).results.map { it.toDomain() }
                        } catch (ce: CancellationException) { throw ce } catch (_: Throwable) { emptyList() }
                    }
                    val ytDeferred = async {
                        try {
                            YouTubeInnerTubeClient.searchSongs(okHttpClient = okHttpClient, query = query, limit = 15)
                        } catch (ce: CancellationException) { throw ce } catch (_: Throwable) { emptyList() }
                    }
                    val audiusDeferred = async {
                        try {
                            AudiusApiClient.searchTracks(okHttpClient = okHttpClient, query = query, limit = 12)
                        } catch (ce: CancellationException) { throw ce } catch (_: Throwable) { emptyList() }
                    }
                    saavnDeferred.await() + ytDeferred.await() + audiusDeferred.await()
                }
            } else {
                emptyList()
            }

            if (onlineResults.isNotEmpty()) {
                val toCache = onlineResults.filter { remote ->
                    cached.none {
                        it.id == remote.id && (
                            it.isDownloaded ||
                                it.downloadStatus == DownloadStatus.QUEUED ||
                                it.downloadStatus == DownloadStatus.DOWNLOADING
                            )
                    }
                }
                if (toCache.isNotEmpty()) {
                    try {
                        musicDao.upsertTracks(toCache.map { TrackEntity.fromDomain(it) })
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Throwable) {
                        // Never abort search results if Room cache upsert fails
                    }
                }
            }

            val merged = (cached + onlineResults)
                .distinctBy { it.id }

            FuzzySearchEngine.search(query = query, tracks = merged)
        }

    suspend fun saveRecentSearch(query: String) {
        val clean = query.trim()
        if (clean.isNotEmpty()) {
            musicDao.saveRecentSearch(RecentSearchEntity(clean))
        }
    }

    suspend fun clearFailedDownloads() {
        musicDao.clearFailedDownloadStatuses()
    }

    suspend fun clearRecentSearches() = musicDao.clearRecentSearches()

    suspend fun resolveStreamUrl(track: Track, forceRefresh: Boolean = false): String? {
        if (track.isDownloaded && !track.localPath.isNullOrBlank()) return track.localPath
        return if (track.streamUrl.startsWith("yt://")) {
            YouTubeInnerTubeClient.resolveStreamUrl(okHttpClient, track.streamUrl, forceRefresh = forceRefresh)
        } else {
            track.streamUrl
        }
    }

    suspend fun downloadTrack(
        track: Track,
        origin: com.minimalpulse.music.core.prefs.DownloadOrigin = com.minimalpulse.music.core.prefs.DownloadOrigin.PINNED
    ) = downloadManager.enqueueDownload(track, origin = origin)

    suspend fun downloadBatch(
        tracks: List<Track>,
        origin: com.minimalpulse.music.core.prefs.DownloadOrigin = com.minimalpulse.music.core.prefs.DownloadOrigin.PINNED
    ): Int = downloadManager.enqueueBatch(tracks, origin = origin)

    suspend fun enforceStorageCap(context: android.content.Context): Int =
        com.minimalpulse.music.data.download.OfflineStorageCleaner.enforceCapIfNeeded(context, musicDao)

    suspend fun cancelDownload(trackId: String) = downloadManager.cancelDownload(trackId)

    suspend fun deleteDownload(trackId: String) = downloadManager.deleteDownload(trackId)

    suspend fun deleteTrackRecord(trackId: String) = withContext(Dispatchers.IO) {
        musicDao.deleteTrackById(trackId)
    }

    suspend fun updateTrackMetadata(
        track: Track,
        newAlbum: String?,
        newArtworkUrl: String?
    ) = withContext(Dispatchers.IO) {
        musicDao.updateTrackMetadataById(
            trackId = track.id,
            newAlbum = newAlbum?.takeIf { it.isNotBlank() },
            newArtworkUrl = newArtworkUrl?.takeIf { it.isNotBlank() },
            updatedAtMs = System.currentTimeMillis()
        )
    }

    suspend fun updateTrackTags(track: Track, newTitle: String, newArtist: String) = withContext(Dispatchers.IO) {
        val updated = track.copy(
            title = newTitle.trim().ifEmpty { track.title },
            artist = newArtist.trim().ifEmpty { track.artist }
        )
        musicDao.upsertTrack(TrackEntity.fromDomain(updated))
    }
}
