package com.minimalpulse.music.core.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.minimalpulse.music.BuildConfig
import com.minimalpulse.music.MainActivity
import com.minimalpulse.music.R
import com.minimalpulse.music.core.sync.CloudSyncClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

data class ReleaseChangelogItem(
    val tag: String,
    val name: String,
    val notes: String,
    val publishedDate: String
)

data class OtaUpdateInfo(
    val versionName: String,
    val buildNumber: Int,
    val notes: String,
    val apkUrl: String,
    val sizeBytes: Long = 0L
)

object OtaUpdateHelper {

    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/Roshan0746/PixelPlayer-Releases/releases/latest"
    private const val CHANNEL_ID = "pixel_ota_updates"
    const val EXTRA_OPEN_OTA_UPDATER = "extra_open_ota_updater"
    private const val NOTIF_ID = 9901
    private const val PREFS_NAME = "pixel_ota_prefs"
    private const val KEY_NOTIFIED_BUILD = "last_notified_build"
    private const val EXPECTED_CERT_SHA256 = "66:D8:71:4A:12:A1:57:49:3F:43:A1:B7:F7:63:29:B2:AD:C2:71:14:BE:6B:97:F9:3B:4A:C4:D4:C7:61:5F:04"

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    suspend fun checkForUpdate(context: Context? = null): Result<OtaUpdateInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val isBeta = context != null && CloudSyncClient.isBetaOwner(context)
            val targetUrl = if (isBeta) {
                "https://api.github.com/repos/Roshan0746/PixelPlayer-Releases/releases?per_page=10"
            } else {
                LATEST_RELEASE_URL
            }
            val req = Request.Builder()
                .url(targetUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "PixelPlayer-OTA")
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("GitHub returned HTTP ${resp.code}")
                }
                val raw = resp.body?.string() ?: throw IllegalStateException("Empty response")
                val json = if (isBeta) {
                    val arr = org.json.JSONArray(raw)
                    var best: JSONObject? = null
                    var bestCode = -1
                    for (i in 0 until arr.length()) {
                        val candidate = arr.optJSONObject(i) ?: continue
                        val cCode = parseBuildNumber(candidate.optString("tag_name"))
                        if (cCode > bestCode) {
                            bestCode = cCode
                            best = candidate
                        }
                    }
                    best ?: return@use null
                } else {
                    JSONObject(raw)
                }
                val tag = json.optString("tag_name").trim()
                val rawBody = json.optString("body").trim()
                val notes = formatChangelog(rawBody)
                val assets = json.optJSONArray("assets") ?: return@use null

                var apkUrl: String? = null
                var apkSize = 0L
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url").takeIf { it.isNotBlank() }
                        apkSize = asset.optLong("size", 0L)
                        break
                    }
                }
                if (apkUrl.isNullOrBlank()) return@use null

                val buildNumber = parseBuildNumber(tag)
                if (buildNumber > BuildConfig.VERSION_CODE) {
                    OtaUpdateInfo(
                        versionName = tag.ifBlank { "v1.0.$buildNumber" },
                        buildNumber = buildNumber,
                        notes = notes,
                        apkUrl = apkUrl,
                        sizeBytes = apkSize
                    )
                } else {
                    null
                }
            }
        }
    }


    suspend fun fetchRecentChangelogs(limit: Int = 10): Result<List<ReleaseChangelogItem>> =
        withContext(Dispatchers.IO) {
            runCatching<List<ReleaseChangelogItem>> {
                val url = "https://api.github.com/repos/Roshan0746/PixelPlayer-Releases/releases?per_page=$limit"
                val req = Request.Builder()
                    .url(url)
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "PixelPlayer-OTA")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        throw IllegalStateException("GitHub API ${resp.code}")
                    }
                    val raw = resp.body?.string() ?: throw IllegalStateException("Empty response")
                    val arr = org.json.JSONArray(raw)
                    val out = mutableListOf<ReleaseChangelogItem>()
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val tag = obj.optString("tag_name").ifBlank { "Release" }
                        val name = obj.optString("name").ifBlank { tag }
                        val date = obj.optString("published_at").take(10)
                        val body = formatChangelog(obj.optString("body").trim())
                        out.add(ReleaseChangelogItem(tag = tag, name = name, notes = body, publishedDate = date))
                    }
                    out
                }
            }
        }

    private fun formatChangelog(raw: String): String {
        if (raw.isBlank()) return "• Performance improvements & bug fixes."
        val cleaned = raw
            .lines()
            .map { it.trim() }
            .filter { line ->
                line.isNotEmpty() &&
                    !line.startsWith("**Full Changelog**:", ignoreCase = true) &&
                    !line.startsWith("Full Changelog:", ignoreCase = true)
            }
            .joinToString("\n") { line ->
                line.replace("**", "")
                    .replace("## ", "")
                    .replace("* ", "• ")
                    .replace("- ", "• ")
            }
            .trim()
        return cleaned.ifBlank { "• Bug fixes, stability & OTA improvements." }.take(1200)
    }

    fun postUpdateNotificationIfNew(context: Context, info: OtaUpdateInfo) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getInt(KEY_NOTIFIED_BUILD, -1) >= info.buildNumber) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            mgr?.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "App Updates",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Notifies when a new Pixel Player OTA update is available"
                }
            )
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_OTA_UPDATER, true)
        }
        val pi = PendingIntent.getActivity(
            context,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val preview = info.notes.lines().firstOrNull()?.take(90) ?: "Tap to view changelog & update."
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_playing)
            .setContentTitle("Pixel Player ${info.versionName} available")
            .setContentText(preview)
            .setStyle(NotificationCompat.BigTextStyle().bigText(info.notes))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIF_ID, notification)
            prefs.edit().putInt(KEY_NOTIFIED_BUILD, info.buildNumber).apply()
        }
    }

    suspend fun downloadAndInstall(
        context: Context,
        apkUrl: String,
        onProgress: (Float, Long, Long) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val allowedUrl = apkUrl.startsWith("https://github.com/Roshan0746/PixelPlayer-Releases/") ||
                apkUrl.startsWith("https://objects.githubusercontent.com/")
            if (!allowedUrl) {
                throw SecurityException("Untrusted OTA download URL blocked")
            }
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            val apkFile = File(updatesDir, "PixelPlayer-update.apk")
            if (apkFile.exists()) apkFile.delete()

            val req = Request.Builder()
                .url(apkUrl)
                .header("User-Agent", "PixelPlayer-OTA")
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Download failed: HTTP ${resp.code}")
                }
                val body = resp.body ?: throw IllegalStateException("Empty APK body")
                val total = body.contentLength()
                var downloaded = 0L
                var lastEmitMs = 0L
                body.byteStream().use { input ->
                    FileOutputStream(apkFile).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastEmitMs >= 120L || (total > 0L && downloaded >= total)) {
                                lastEmitMs = now
                                val pct = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                                withContext(Dispatchers.Main) { onProgress(pct, downloaded, total) }
                            }
                        }
                    }
                }
            }

            if (!verifyApkSignature(context, apkFile)) {
                apkFile.delete()
                throw SecurityException("OTA APK signature mismatch — install blocked")
            }

            withContext(Dispatchers.Main) {
                launchInstaller(context, apkFile)
            }
        }
    }


    @Suppress("DEPRECATION")
    private fun verifyApkSignature(context: Context, apkFile: File): Boolean {
        return runCatching {
            val pm = context.packageManager
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                PackageManager.GET_SIGNING_CERTIFICATES
            } else {
                PackageManager.GET_SIGNATURES
            }
            val pkgInfo = pm.getPackageArchiveInfo(apkFile.absolutePath, flags) ?: return false
            if (pkgInfo.packageName != context.packageName) return false
            val certBytesList: List<ByteArray> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val signingInfo = pkgInfo.signingInfo ?: return false
                val signers = if (signingInfo.hasMultipleSigners()) {
                    signingInfo.apkContentsSigners
                } else {
                    signingInfo.signingCertificateHistory
                }
                signers.map { it.toByteArray() }
            } else {
                pkgInfo.signatures?.map { it.toByteArray() }.orEmpty()
            }
            if (certBytesList.isEmpty()) return false
            val md = MessageDigest.getInstance("SHA-256")
            certBytesList.any { bytes ->
                val hex = md.digest(bytes).joinToString(":") { b -> "%02X".format(b) }
                hex.equals(EXPECTED_CERT_SHA256, ignoreCase = true)
            }
        }.getOrDefault(false)
    }

    fun launchInstaller(context: Context, apkFile: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(permIntent)
            return
        }

        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
    }

    private fun parseBuildNumber(tag: String): Int {
        val clean = tag.removePrefix("v").removePrefix("V").trim()
        val lastPart = clean.substringAfterLast('.')
        return lastPart.filter { it.isDigit() }.toIntOrNull() ?: 0
    }
}
