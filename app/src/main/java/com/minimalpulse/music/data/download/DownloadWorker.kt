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
import com.minimalpulse.music.core.prefs.DownloadOrigin
import com.minimalpulse.music.core.prefs.OfflineMetaStore
import com.minimalpulse.music.core.prefs.PlayerSettingsPreferences
import com.minimalpulse.music.data.local.dao.MusicDao
import com.minimalpulse.music.data.remote.YouTubeInnerTubeClient
import com.minimalpulse.music.domain.model.DownloadStatus
import com.minimalpulse.music.domain.model.Track
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.atomic.AtomicLong
import java.io.RandomAccessFile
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
        val artist = inputData.getString(KEY_ARTIST).orEmpty()
        val album = inputData.getString(KEY_ALBUM).orEmpty()
        val artworkUrl = inputData.getString(KEY_ARTWORK_URL)
        val durationMs = inputData.getLong(KEY_DURATION_MS, 0L)
        val rawStreamUrl = inputData.getString(KEY_STREAM_URL) ?: return@withContext Result.failure()
        val batchId = inputData.getString(KEY_BATCH_ID)
        val inBatch = DownloadBatchTracker.isBatchActive(batchId)
        val origin = runCatching {
            inputData.getString(KEY_ORIGIN)?.let { DownloadOrigin.valueOf(it) }
        }.getOrNull() ?: DownloadOrigin.PINNED
        val trackSnapshot = Track(
            id = trackId,
            title = title,
            artist = artist,
            album = album,
            durationMs = durationMs,
            artworkUrl = artworkUrl,
            streamUrl = rawStreamUrl
        )
        val notificationId = (trackId.hashCode() and 0x7FFFFFFF).coerceAtLeast(1001)
        val safeName = trackId.replace(Regex("[^a-zA-Z0-9._-]"), "_")

        if (!inBatch) {
            val initialNotification = buildProgressNotification(
                title = title,
                percent = 0,
                bytesDownloaded = 0L,
                totalBytes = -1L,
                speedBytesPerSec = 0.0
            )
            postForegroundSafely(notificationId, initialNotification)
        }

        val resolvedYt = if (rawStreamUrl.startsWith("yt://")) {
            YouTubeInnerTubeClient.resolveStream(okHttpClient, rawStreamUrl)
                ?: run {
                    NotificationManagerCompat.from(applicationContext).cancel(notificationId)
                    musicDao.updateDownloadState(trackId, DownloadStatus.FAILED.name, 0f)
                    OfflineMetaStore.recordFailure(applicationContext, trackSnapshot, "Stream unavailable")
                    if (!DownloadBatchTracker.reportResult(applicationContext, batchId, success = false)) {
                        postFailureNotification(notificationId + 100_000, title)
                    }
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
            val startTimeNs = System.nanoTime()
            var lastUpdateNs = startTimeNs
            var lastBytesSample = 0L
            var smoothedSpeed = 0.0
            var lastReportedPercent = -1
            val reportLock = Any()

            suspend fun reportProgress(downloaded: Long, totalBytes: Long) {
                val shouldEmit: Boolean
                val percent: Int
                val uiProgress: Float
                val speedNow: Double
                synchronized(reportLock) {
                    val nowNs = System.nanoTime()
                    val dtSec = (nowNs - lastUpdateNs) / 1_000_000_000.0
                    val fraction = if (totalBytes > 0L) {
                        (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    percent = (fraction * 100).toInt()
                    val isDone = totalBytes > 0L && downloaded >= totalBytes
                    shouldEmit = dtSec >= 0.45 || isDone || (percent >= lastReportedPercent + 8 && totalBytes > 0L)
                    if (shouldEmit) {
                        if (dtSec > 0.05) {
                            val instantSpeed = (downloaded - lastBytesSample) / dtSec
                            smoothedSpeed = if (smoothedSpeed == 0.0) {
                                instantSpeed
                            } else {
                                smoothedSpeed * 0.65 + instantSpeed * 0.35
                            }
                            lastBytesSample = downloaded
                            lastUpdateNs = nowNs
                        }
                        lastReportedPercent = percent
                    }
                    uiProgress = if (totalBytes > 0L) fraction else 0.05f
                    speedNow = smoothedSpeed
                }
                if (shouldEmit) {
                    musicDao.updateDownloadState(
                        trackId = trackId,
                        status = DownloadStatus.DOWNLOADING.name,
                        progress = uiProgress
                    )
                    setProgress(workDataOf(KEY_PROGRESS to uiProgress))
                    if (!inBatch) {
                        val progressNotification = buildProgressNotification(
                            title = title,
                            percent = percent,
                            bytesDownloaded = downloaded,
                            totalBytes = totalBytes,
                            speedBytesPerSec = speedNow
                        )
                        runCatching {
                            NotificationManagerCompat.from(applicationContext).notify(notificationId, progressNotification)
                        }
                    }
                }
            }

            fun newStreamRequest(rangeHeader: String? = null): Request {
                val builder = Request.Builder().url(streamUrl)
                if (!streamUserAgent.isNullOrBlank()) {
                    builder.header("User-Agent", streamUserAgent)
                }
                if (!rangeHeader.isNullOrBlank()) {
                    builder.header("Range", rangeHeader)
                }
                return builder.build()
            }

            var finalBytes = 0L
            val isGoogleVideo = streamUrl.contains("googlevideo.com")

            // Fast parallel chunked HTTP Range download for YouTube (bypasses ~70 KB/s single-socket throttling)
            val chunkedTotalBytes: Long? = if (isGoogleVideo) {
                runCatching {
                    okHttpClient.newCall(newStreamRequest("bytes=0-0")).execute().use { probe ->
                        if (probe.code == 206) {
                            probe.header("Content-Range")
                                ?.substringAfter('/')
                                ?.trim()
                                ?.toLongOrNull()
                                ?.takeIf { it > 0L }
                        } else {
                            null
                        }
                    }
                }.getOrNull()
            } else {
                null
            }

            if (chunkedTotalBytes != null && chunkedTotalBytes > 512L * 1024L) {
                val chunkSize = 512L * 1024L
                val ranges = ArrayList<Pair<Long, Long>>()
                var cursor = 0L
                while (cursor < chunkedTotalBytes) {
                    val end = (cursor + chunkSize - 1L).coerceAtMost(chunkedTotalBytes - 1L)
                    ranges.add(cursor to end)
                    cursor = end + 1L
                }

                RandomAccessFile(tempFile, "rw").use { raf ->
                    raf.setLength(chunkedTotalBytes)
                }

                val totalDownloaded = AtomicLong(0L)
                val semaphore = Semaphore(6)
                val rafWriteLock = Any()

                RandomAccessFile(tempFile, "rw").use { raf ->
                    coroutineScope {
                        ranges.map { (start, end) ->
                            async(Dispatchers.IO) {
                                semaphore.withPermit {
                                    if (isStopped) throw CancellationException("Download stopped")
                                    val expected = (end - start) + 1L
                                    var attempt = 0
                                    while (true) {
                                        if (isStopped) throw CancellationException("Download stopped")
                                        var chunkRead = 0L
                                        try {
                                            okHttpClient.newCall(newStreamRequest("bytes=$start-$end")).execute().use { resp ->
                                                if (resp.code != 206 && resp.code != 200) {
                                                    throw IllegalStateException("HTTP ${resp.code}")
                                                }
                                                val body = resp.body ?: throw IllegalStateException("Empty chunk body")
                                                body.byteStream().use { input ->
                                                    val buffer = ByteArray(64 * 1024)
                                                    var writeOffset = start
                                                    while (true) {
                                                        if (isStopped) throw CancellationException("Download stopped")
                                                        val read = input.read(buffer)
                                                        if (read == -1) break
                                                        synchronized(rafWriteLock) {
                                                            raf.seek(writeOffset)
                                                            raf.write(buffer, 0, read)
                                                        }
                                                        writeOffset += read
                                                        chunkRead += read
                                                        val currentTotal = totalDownloaded.addAndGet(read.toLong())
                                                        reportProgress(currentTotal, chunkedTotalBytes)
                                                    }
                                                }
                                            }
                                            if (chunkRead < expected) {
                                                throw IllegalStateException("Short chunk read: $chunkRead/$expected")
                                            }
                                            break
                                        } catch (e: CancellationException) {
                                            throw e
                                        } catch (e: Exception) {
                                            totalDownloaded.addAndGet(-chunkRead)
                                            attempt += 1
                                            if (attempt >= 3) throw e
                                        }
                                    }
                                }
                            }
                        }.awaitAll()
                    }
                }
                finalBytes = chunkedTotalBytes
            } else {
                okHttpClient.newCall(newStreamRequest()).execute().use { response ->
                    if (!response.isSuccessful) {
                        throw IllegalStateException("HTTP ${response.code}")
                    }
                    val body = response.body ?: throw IllegalStateException("Empty response body")
                    val totalBytes = body.contentLength()
                    var bytesReadTotal = 0L

                    body.byteStream().use { input ->
                        FileOutputStream(tempFile).use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                if (isStopped) throw CancellationException("Download stopped")
                                val read = input.read(buffer)
                                if (read == -1) break
                                output.write(buffer, 0, read)
                                bytesReadTotal += read
                                reportProgress(bytesReadTotal, totalBytes)
                            }
                        }
                    }
                    finalBytes = bytesReadTotal
                }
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
            runCatching { OfflineStorageCleaner.enforceCapIfNeeded(applicationContext, musicDao) }
            // V71: Scan & persist AutoMix profile at download time while online streamUrl is live
            runCatching {
                com.minimalpulse.music.core.sync.AutoMixClient.analyzeIfNeeded(
                    context = applicationContext,
                    trackId = trackId,
                    streamUrl = streamUrl,
                    durationMs = durationMs
                )
            }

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
        if (PlayerSettingsPreferences.getDownloadNotifMode(applicationContext) != "ALL") return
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
        if (PlayerSettingsPreferences.getDownloadNotifMode(applicationContext) == "OFF") return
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
        const val KEY_ARTIST = "artist"
        const val KEY_ALBUM = "album"
        const val KEY_ARTWORK_URL = "artwork_url"
        const val KEY_DURATION_MS = "duration_ms"
        const val KEY_STREAM_URL = "stream_url"
        const val KEY_ORIGIN = "origin"
        const val KEY_BATCH_ID = "batch_id"
        const val KEY_PROGRESS = "progress"
    }
}
