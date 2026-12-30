package com.minimalpulse.music.core.sync

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.minimalpulse.music.BuildConfig
import com.minimalpulse.music.MainActivity
import com.minimalpulse.music.R
import com.minimalpulse.music.core.prefs.PlayerSettingsPreferences
import com.minimalpulse.music.core.update.OtaUpdateHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class RemoteFlags(
    val automixEnabled: Boolean = true,
    val maintenanceMode: Boolean = false,
    val maintenanceMessage: String = "Quick server tune-up in progress.",
    val betaOtaEnabled: Boolean = true,
    val allowDownloads: Boolean = true
)

data class RemoteBroadcast(
    val id: String,
    val kind: String,
    val title: String,
    val message: String,
    val updatedAtMs: Long
)

data class RemoteConfigResult(
    val flags: RemoteFlags,
    val broadcast: RemoteBroadcast?
)

object RemoteOpsClient {
    const val CHANNEL_REMOTE_PUSH = "pixel_remote_push"
    private const val NOTIF_ID = 9902
    private const val PREFS = "pixel_remote_ops"
    private const val KEY_DISMISSED_ID = "dismissed_broadcast_id"
    private const val KEY_LAST_NOTIFIED_ID = "last_notified_broadcast_id"
    private const val KEY_AUTOMIX = "flag_automix"
    private const val KEY_BETA_OTA = "flag_beta_ota"
    private const val KEY_ALLOW_DL = "flag_allow_dl"
    private const val KEY_MAINT = "flag_maint"
    private const val KEY_MAINT_MSG = "flag_maint_msg"

    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .callTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun getCachedFlags(context: Context): RemoteFlags {
        val p = prefs(context)
        return RemoteFlags(
            automixEnabled = p.getBoolean(KEY_AUTOMIX, true),
            maintenanceMode = p.getBoolean(KEY_MAINT, false),
            maintenanceMessage = p.getString(KEY_MAINT_MSG, null) ?: "Quick server tune-up in progress.",
            betaOtaEnabled = p.getBoolean(KEY_BETA_OTA, true),
            allowDownloads = p.getBoolean(KEY_ALLOW_DL, true)
        )
    }

    fun dismissBroadcast(context: Context, id: String) {
        if (id.isBlank()) return
        prefs(context).edit().putString(KEY_DISMISSED_ID, id).apply()
    }

    private fun isDismissed(context: Context, id: String): Boolean {
        return id.isNotBlank() && prefs(context).getString(KEY_DISMISSED_ID, null) == id
    }

    fun ensureNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_REMOTE_PUSH,
                "Updates & Announcements",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Shows update alerts and announcements in your notification panel"
            }
            mgr.createNotificationChannel(channel)
        }
    }

    fun postBroadcastNotificationIfNew(context: Context, msg: RemoteBroadcast) {
        if (msg.id.isBlank() || msg.title.isBlank()) return
        val p = prefs(context)
        if (p.getString(KEY_LAST_NOTIFIED_ID, null) == msg.id) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        ensureNotificationChannel(context)

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (msg.kind == "update") {
                putExtra(OtaUpdateHelper.EXTRA_OPEN_OTA_UPDATER, true)
            }
        }
        val pi = PendingIntent.getActivity(
            context,
            NOTIF_ID,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val body = msg.message.ifBlank {
            if (msg.kind == "update") "Tap to check and install the latest Pixel Player update."
            else "Tap to open Pixel Player."
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_REMOTE_PUSH)
            .setSmallIcon(R.drawable.ic_stat_playing)
            .setContentTitle(msg.title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID, notification)
            p.edit().putString(KEY_LAST_NOTIFIED_ID, msg.id).apply()
        }
    }

    suspend fun fetchConfig(context: Context): RemoteConfigResult? = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val base = PlayerSettingsPreferences.getBackendUrl(appCtx).trimEnd('/')
        if (base.isBlank()) return@withContext null
        val email = CloudSyncClient.getSession(appCtx)?.email.orEmpty()
        val url = "$base/admin/api/client-config" +
            "?version=${Uri.encode(BuildConfig.VERSION_NAME)}" +
            "&email=${Uri.encode(email)}"

        runCatching {
            val req = Request.Builder().url(url).get().build()
            http.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@withContext null
                val raw = resp.body?.string().orEmpty()
                val json = JSONObject(raw)
                val fObj = json.optJSONObject("flags")
                val flags = RemoteFlags(
                    automixEnabled = fObj?.optBoolean("automix_enabled", true) ?: true,
                    maintenanceMode = fObj?.optBoolean("maintenance_mode", false) ?: false,
                    maintenanceMessage = fObj?.optString("maintenance_message", "Quick server tune-up in progress.")
                        ?.takeIf { it.isNotBlank() } ?: "Quick server tune-up in progress.",
                    betaOtaEnabled = fObj?.optBoolean("beta_ota_enabled", true) ?: true,
                    allowDownloads = fObj?.optBoolean("allow_downloads", true) ?: true
                )
                prefs(appCtx).edit()
                    .putBoolean(KEY_AUTOMIX, flags.automixEnabled)
                    .putBoolean(KEY_BETA_OTA, flags.betaOtaEnabled)
                    .putBoolean(KEY_ALLOW_DL, flags.allowDownloads)
                    .putBoolean(KEY_MAINT, flags.maintenanceMode)
                    .putString(KEY_MAINT_MSG, flags.maintenanceMessage)
                    .apply()

                val bObj = json.optJSONObject("broadcast")
                val broadcast = if (bObj != null) {
                    val id = bObj.optString("id", "").trim()
                    val title = bObj.optString("title", "").trim()
                    if (id.isNotBlank() && title.isNotBlank() && !isDismissed(appCtx, id)) {
                        RemoteBroadcast(
                            id = id,
                            kind = bObj.optString("kind", "info"),
                            title = title,
                            message = bObj.optString("message", "").trim(),
                            updatedAtMs = bObj.optLong("updated_at_ms", 0L)
                        )
                    } else null
                } else null

                if (broadcast != null) {
                    postBroadcastNotificationIfNew(appCtx, broadcast)
                }

                RemoteConfigResult(flags = flags, broadcast = broadcast)
            }
        }.onFailure { err ->
            if (err is kotlinx.coroutines.CancellationException) throw err
        }.getOrNull()
    }
}
