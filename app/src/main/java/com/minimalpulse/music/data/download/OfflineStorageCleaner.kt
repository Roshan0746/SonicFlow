package com.minimalpulse.music.data.download

import android.content.Context
import com.minimalpulse.music.core.prefs.DownloadOrigin
import com.minimalpulse.music.core.prefs.OfflineMetaStore
import com.minimalpulse.music.core.prefs.PlayHistoryStore
import com.minimalpulse.music.core.prefs.PlayerSettingsPreferences
import com.minimalpulse.music.data.local.dao.MusicDao
import com.minimalpulse.music.domain.model.DownloadStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Smart Storage Cap cleaner.
 * - Runs strictly on Dispatchers.IO.
 * - When offline usage exceeds the configured cap, evicts the oldest / least-recently-played
 *   AUTO tracks until usage drops below 90% of the cap.
 * - NEVER deletes PINNED tracks or local device audio files.
 */
object OfflineStorageCleaner {

    suspend fun enforceCapIfNeeded(context: Context, musicDao: MusicDao): Int =
        withContext(Dispatchers.IO) {
            val capMb = PlayerSettingsPreferences.getOfflineStorageCapMb(context)
            if (capMb <= 0) return@withContext 0

            val capBytes = capMb.toLong() * 1024L * 1024L
            val targetBytes = (capBytes * 0.90).toLong()

            val downloadsDir = File(context.filesDir, "downloads")
            if (!downloadsDir.exists()) return@withContext 0

            var currentBytes = downloadsDir.listFiles()
                ?.filter { it.isFile && it.name.endsWith(".audio") }
                ?.sumOf { it.length() }
                ?: 0L

            if (currentBytes <= capBytes) return@withContext 0

            val origins = OfflineMetaStore.loadOrigins(context)
            val lastPlayedMap = PlayHistoryStore.load(context)
                .associate { it.track.id to it.lastPlayedAtMs }

            val downloadedEntities = musicDao.observeDownloadedTracks().first()
            // Strictly evict ONLY AUTO-origin online downloads; never touch PINNED or local files
            val candidates = downloadedEntities
                .filter { entity ->
                    entity.source != "LOCAL" &&
                        !entity.localPath.isNullOrBlank() &&
                        origins[entity.id] == DownloadOrigin.AUTO
                }
                .sortedWith(
                    compareBy<com.minimalpulse.music.data.local.entity.TrackEntity> {
                        lastPlayedMap[it.id] ?: 0L
                    }.thenBy { it.updatedAtMs }
                )

            var evicted = 0
            for (entity in candidates) {
                if (currentBytes <= targetBytes) break
                val path = entity.localPath ?: continue
                val file = File(path)
                val size = if (file.exists()) file.length() else 0L
                val deleted = if (file.exists()) runCatching { file.delete() }.getOrDefault(false) else true
                if (deleted) {
                    currentBytes = (currentBytes - size).coerceAtLeast(0L)
                    musicDao.updateDownloadState(
                        trackId = entity.id,
                        status = DownloadStatus.NOT_DOWNLOADED.name,
                        progress = 0f,
                        localPath = null
                    )
                    OfflineMetaStore.removeOrigin(context, entity.id)
                    evicted += 1
                }
            }
            evicted
        }

    suspend fun getOfflineAudioBytes(context: Context): Long = withContext(Dispatchers.IO) {
        val downloadsDir = File(context.filesDir, "downloads")
        if (!downloadsDir.exists()) return@withContext 0L
        downloadsDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".audio") }
            ?.sumOf { it.length() }
            ?: 0L
    }
}
