package com.minimalpulse.music.data.download

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.minimalpulse.music.data.local.dao.MusicDao
import com.minimalpulse.music.data.local.entity.TrackEntity
import com.minimalpulse.music.domain.model.DownloadStatus
import com.minimalpulse.music.domain.model.Track
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OfflineDownloadManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val workManager: WorkManager,
    private val musicDao: MusicDao
) {
    suspend fun enqueueDownload(track: Track) {
        if (track.isLocal || track.isDownloaded) return
        val existing = musicDao.getTrackById(track.id)
        if (existing != null && (
                existing.downloadStatus == DownloadStatus.DOWNLOADED.name ||
                    existing.downloadStatus == DownloadStatus.QUEUED.name ||
                    existing.downloadStatus == DownloadStatus.DOWNLOADING.name
                )
        ) {
            return
        }

        val queued = track.copy(
            downloadStatus = DownloadStatus.QUEUED,
            downloadProgress = 0f
        )
        musicDao.upsertTrack(TrackEntity.fromDomain(queued))

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setConstraints(constraints)
            .setInputData(
                workDataOf(
                    DownloadWorker.KEY_TRACK_ID to track.id,
                    DownloadWorker.KEY_TITLE to track.title,
                    DownloadWorker.KEY_STREAM_URL to track.streamUrl
                )
            )
            .addTag(workTag(track.id))
            .build()

        workManager.enqueueUniqueWork(
            workName(track.id),
            ExistingWorkPolicy.KEEP,
            request
        )
    }

    suspend fun cancelDownload(trackId: String) {
        workManager.cancelUniqueWork(workName(trackId))
        musicDao.updateDownloadState(
            trackId = trackId,
            status = DownloadStatus.NOT_DOWNLOADED.name,
            progress = 0f,
            localPath = null
        )
    }

    suspend fun deleteDownload(trackId: String) = withContext(Dispatchers.IO) {
        workManager.cancelUniqueWork(workName(trackId))
        val existing = musicDao.getTrackById(trackId)
        existing?.localPath?.let { path ->
            runCatching { File(path).delete() }
        }
        val reset = existing?.copy(
            localPath = null,
            downloadStatus = DownloadStatus.NOT_DOWNLOADED.name,
            downloadProgress = 0f,
            updatedAtMs = System.currentTimeMillis()
        )
        if (reset != null) {
            musicDao.upsertTrack(reset)
        }
    }

    private fun workName(trackId: String) = "download_track_$trackId"
    private fun workTag(trackId: String) = "tag_download_$trackId"
}
