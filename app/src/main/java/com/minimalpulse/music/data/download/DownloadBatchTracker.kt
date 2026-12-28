package com.minimalpulse.music.data.download

import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.minimalpulse.music.MinimalPulseApp

/**
 * Coordinates single live summary notifications for batch downloads of 2+ tracks
 * instead of spamming individual per-track "Saved offline" notifications.
 */
object DownloadBatchTracker {
    const val BATCH_NOTIFICATION_ID = 900_901

    private val lock = Any()
    private var activeBatchId: String? = null
    private var totalCount: Int = 0
    private var successCount: Int = 0
    private var failedCount: Int = 0

    fun startBatch(context: Context, batchId: String, total: Int) {
        if (total < 2) return
        synchronized(lock) {
            activeBatchId = batchId
            totalCount = total
            successCount = 0
            failedCount = 0
        }
        postProgressNotification(context, done = 0, total = total)
    }

    fun isBatchActive(batchId: String?): Boolean {
        if (batchId.isNullOrBlank()) return false
        return synchronized(lock) {
            activeBatchId == batchId && totalCount >= 2
        }
    }

    fun reportResult(context: Context, batchId: String?, success: Boolean): Boolean {
        if (batchId.isNullOrBlank()) return false
        val snapshot: Triple<Int, Int, Int>?
        val finished: Boolean
        synchronized(lock) {
            if (activeBatchId != batchId || totalCount < 2) return false
            if (success) successCount += 1 else failedCount += 1
            val done = successCount + failedCount
            finished = done >= totalCount
            snapshot = Triple(successCount, failedCount, totalCount)
            if (finished) {
                activeBatchId = null
                totalCount = 0
                successCount = 0
                failedCount = 0
            }
        }

        val (saved, failed, total) = snapshot
        val done = saved + failed
        if (finished) {
            postSummaryNotification(context, saved = saved, failed = failed)
        } else {
            postProgressNotification(context, done = done, total = total)
        }
        return true
    }

    private fun postProgressNotification(context: Context, done: Int, total: Int) {
        val note = NotificationCompat.Builder(context, MinimalPulseApp.CHANNEL_DOWNLOADS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Downloading $done / $total • Pixel Player")
            .setContentText("Saving playlist offline…")
            .setProgress(total.coerceAtLeast(1), done.coerceIn(0, total.coerceAtLeast(1)), false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(BATCH_NOTIFICATION_ID, note)
        }
    }

    private fun postSummaryNotification(context: Context, saved: Int, failed: Int) {
        val title = if (failed > 0) {
            "Saved $saved songs offline • $failed failed"
        } else {
            "Saved $saved songs offline"
        }
        val text = if (failed > 0) {
            "Tap Library → Downloads to retry failed tracks"
        } else {
            "All playlist tracks are ready offline"
        }
        val note = NotificationCompat.Builder(context, MinimalPulseApp.CHANNEL_DOWNLOADS)
            .setSmallIcon(
                if (failed > 0 && saved == 0) android.R.drawable.stat_notify_error
                else android.R.drawable.stat_sys_download_done
            )
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(BATCH_NOTIFICATION_ID, note)
        }
    }
}
