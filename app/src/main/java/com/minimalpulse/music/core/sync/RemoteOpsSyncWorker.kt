package com.minimalpulse.music.core.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.minimalpulse.music.core.update.OtaUpdateHelper
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

class RemoteOpsSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        // 1. Automatic GitHub Releases OTA check -> posts Android Quick Panel notification on new build
        runCatching {
            OtaUpdateHelper.checkForUpdate(applicationContext).onSuccess { info ->
                if (info != null) {
                    OtaUpdateHelper.postUpdateNotificationIfNew(applicationContext, info)
                }
            }
        }.onFailure { err ->
            if (err is CancellationException) throw err
        }

        // 2. Optional static GitHub ops.json announcement check (silent skip if file absent)
        runCatching {
            RemoteOpsClient.fetchConfig(applicationContext)
        }.onFailure { err ->
            if (err is CancellationException) throw err
        }

        return Result.success()
    }

    companion object {
        private const val UNIQUE_NAME = "pixel_remote_ops_sync"

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = PeriodicWorkRequestBuilder<RemoteOpsSyncWorker>(15, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                req
            )
        }
    }
}
