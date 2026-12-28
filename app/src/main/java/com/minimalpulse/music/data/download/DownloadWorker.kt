package com.minimalpulse.music.data.download

import android.app.Notification
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.minimalpulse.music.MinimalPulseApp
import com.minimalpulse.music.data.local.dao.MusicDao
import com.minimalpulse.music.data.remote.YouTubeInnerTubeClient
import com.minimalpulse.music.domain.model.DownloadStatus
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

/**
 * Crash-safe background offline audio downloader using WorkManager + OkHttp.
 * - Uses Android 14+ safe dataSync foreground service (declared in Manifest) with graceful fallback.
 * - Reports live speed (KB/s or MB/s), downloaded/total MB, percentage, and progress bar in notification.
 * - Writes sanitized filenames so JioSaavn IDs containing ':' never fail on disk.
 */
@HiltWorker
class DownloadWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val okHttpClient: OkHttpClient,
    private val musicDao: MusicDao
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val trackId = inputData.getString(KEY_TRACK_ID) ?: return@withContext Result.failure()
        val title = inputData.getString(KEY_TITLE) ?: "Track"
        val rawStreamUrl = inputData.getString(KEY_STREAM_URL) ?: return@withContext Result.failure()
        val notificationId = (trackId.hashCode() and 0x7FFFFFFF).coerceAtLeast(1001)
        val safeName = trackId.replace(Regex("[^a-zA-Z0-9._-]"), "_")

        val initialNotification = buildProgressNotification(
            title = title,
            percent = 0,
            bytesDownloaded = 0L,
            totalBytes = -1L,
            speedBytesPerSec = 0.0
        )
        postForegroundSafely(notificationId, initialNotification)

        val resolvedYt = if (rawStreamUrl.startsWith("yt://")) {
            YouTubeInnerTubeClient.resolveStream(okHttpClient, rawStreamUrl)
                ?: run {
                    NotificationManagerCompat.from(applicationContext).cancel(notificationId)
                    musicDao.updateDownloadState(trackId, DownloadStatus.FAILED.name, 0f)
                    return@withContext Result.failure()
                }
        } else {
            null
        }
        val streamUrl = resolvedYt?.url ?: rawStreamUrl
        val streamUserAgent = resolvedYt?.userAgent

        musicDao.updateDownloadState(
            trackId = trackId,
            status = DownloadStatus.DOWNLOADING.name,
            progress = 0.01f
        )

        val downloadsDir = File(applicationContext.filesDir, "downloads").apply { mkdirs() }
        val tempFile = File(downloadsDir, "$safeName.part")
        val targetFile = File(downloadsDir, "$safeName.audio")

        try {
            val requestBuilder = Request.Builder().url(streamUrl)
            if (!streamUserAgent.isNullOrBlank()) {
                requestBuilder.header("User-Agent", streamUserAgent)
            }
            val request = requestBuilder.build()
            var finalBytes = 0L

            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("HTTP ${response.code}")
                }
                val body = response.body ?: throw IllegalStateException("Empty response body")
                val totalBytes = body.contentLength()
                var bytesReadTotal = 0L
                val startTimeNs = System.nanoTime()
                var lastUpdateNs = startTimeNs
                var lastBytesSample = 0L
                var smoothedSpeed = 0.0
                var lastReportedPercent = -1

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            if (isStopped) throw CancellationException("Download stopped")
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            bytesReadTotal += read

                            val nowNs = System.nanoTime()
                            val dtSec = (nowNs - lastUpdateNs) / 1_000_000_000.0
                            val fraction = if (totalBytes > 0L) {
                                (bytesReadTotal.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            } else {
                                0f
                            }
                            val percent = (fraction * 100).toInt()
                            val isDone = totalBytes > 0L && bytesReadTotal >= totalBytes

                            if (dtSec >= 0.45 || isDone || (percent >= lastReportedPercent + 8 && totalBytes > 0L)) {
                                if (dtSec > 0.05) {
                                    val instantSpeed = (bytesReadTotal - lastBytesSample) / dtSec
                                    smoothedSpeed = if (smoothedSpeed == 0.0) {
                                        instantSpeed
                                    } else {
                                        smoothedSpeed * 0.65 + instantSpeed * 0.35
                                    }
                                    lastBytesSample = bytesReadTotal
                                    lastUpdateNs = nowNs
                                }

                                lastReportedPercent = percent
                                val uiProgress = if (totalBytes > 0L) fraction else 0.05f
                                musicDao.updateDownloadState(
                                    trackId = trackId,
                                    status = DownloadStatus.DOWNLOADING.name,
                                    progress = uiProgress
                                )
                                setProgress(workDataOf(KEY_PROGRESS to uiProgress))

                                val progressNotification = buildProgressNotification(
                                    title = title,
                                    percent = percent,
                                    bytesDownloaded = bytesReadTotal,
                                    totalBytes = totalBytes,
                                    speedBytesPerSec = smoothedSpeed
                                )
                                postForegroundSafely(notificationId, progressNotification)
                            }
                        }
                    }
                }
                finalBytes = bytesReadTotal
            }

            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            musicDao.updateDownloadState(
                trackId = trackId,
                status = DownloadStatus.DOWNLOADED.name,
                progress = 1f,
                localPath = targetFile.absolutePath
            )

            runCatching { NotificationManagerCompat.from(applicationContext).cancel(notificationId) }
            postCompletionNotification(
                notificationId = notificationId + 100_000,
                title = title,
                bytes = finalBytes
            )
            Result.success()
        } catch (e: CancellationException) {
            runCatching { tempFile.delete() }
            runCatching { NotificationManagerCompat.from(applicationContext).cancel(notificationId) }
            throw e
        } catch (e: Exception) {
            runCatching { NotificationManagerCompat.from(applicationContext).cancel(notificationId) }
            tempFile.delete()
            musicDao.updateDownloadState(
                trackId = trackId,
                status = DownloadStatus.FAILED.name,
                progress = 0f
            )
            if (runAttemptCount < 2) {
                Result.retry()
            } else {
                postFailureNotification(notificationId + 100_000, title)
                Result.failure()
            }
        }
    }

    private suspend fun postForegroundSafely(notificationId: Int, notification: Notification) {
        val foregroundInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                notificationId,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(notificationId, notification)
        }
        val promoted = runCatching { setForeground(foregroundInfo) }.isSuccess
        if (!promoted) {
            runCatching {
                NotificationManagerCompat.from(applicationContext).notify(notificationId, notification)
            }
        }
    }

    private fun buildProgressNotification(
        title: String,
        percent: Int,
        bytesDownloaded: Long,
        totalBytes: Long,
        speedBytesPerSec: Double
    ): Notification {
        val sizeText = if (totalBytes > 0L) {
            "${formatBytes(bytesDownloaded)} / ${formatBytes(totalBytes)}"
        } else if (bytesDownloaded > 0L) {
            formatBytes(bytesDownloaded)
        } else {
            "Starting..."
        }

        val speedText = if (speedBytesPerSec > 100.0) "${formatSpeed(speedBytesPerSec)}" else null
        val contentLine = buildString {
            if (totalBytes > 0L) {
                append("$percent%  •  ")
            }
            append(sizeText)
            if (speedText != null) {
                append("  •  ")
                append(speedText)
            }
        }

        val builder = NotificationCompat.Builder(applicationContext, MinimalPulseApp.CHANNEL_DOWNLOADS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(contentLine)
            .setSubText(if (totalBytes > 0L) "$percent%" else "Offline")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(100, percent.coerceIn(0, 100), totalBytes <= 0L)

        return builder.build()
    }

    private fun postCompletionNotification(notificationId: Int, title: String, bytes: Long) {
        val note = NotificationCompat.Builder(applicationContext, MinimalPulseApp.CHANNEL_DOWNLOADS)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Saved offline")
            .setContentText("$title  •  ${formatBytes(bytes)}")
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        runCatching {
            NotificationManagerCompat.from(applicationContext).notify(notificationId, note)
        }
    }

    private fun postFailureNotification(notificationId: Int, title: String) {
        val note = NotificationCompat.Builder(applicationContext, MinimalPulseApp.CHANNEL_DOWNLOADS)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle("Download failed")
            .setContentText(title)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        runCatching {
            NotificationManagerCompat.from(applicationContext).notify(notificationId, note)
        }
    }

    private fun formatBytes(bytes: Long): String {
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return when {
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
            else -> "$bytes B"
        }
    }

    private fun formatSpeed(bytesPerSec: Double): String {
        val kb = bytesPerSec / 1024.0
        val mb = kb / 1024.0
        return when {
            mb >= 1.0 -> String.format(Locale.US, "%.2f MB/s", mb)
            else -> String.format(Locale.US, "%.0f KB/s", kb.coerceAtLeast(1.0))
        }
    }

    companion object {
        const val KEY_TRACK_ID = "track_id"
        const val KEY_TITLE = "title"
        const val KEY_STREAM_URL = "stream_url"
        const val KEY_PROGRESS = "progress"
    }
}
