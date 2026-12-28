package com.minimalpulse.music.core.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.minimalpulse.music.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class OtaUpdateInfo(
    val versionName: String,
    val buildNumber: Int,
    val notes: String,
    val apkUrl: String
)

object OtaUpdateHelper {

    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/Roshan0746/SonicFlow/releases/latest"

    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    suspend fun checkForUpdate(): Result<OtaUpdateInfo?> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url(LATEST_RELEASE_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "PixelPlayer-OTA")
                .build()

            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("GitHub returned HTTP ${resp.code}")
                }
                val raw = resp.body?.string() ?: throw IllegalStateException("Empty response")
                val json = JSONObject(raw)
                val tag = json.optString("tag_name").trim()
                val notes = json.optString("body").trim().ifBlank { "Bug fixes & improvements." }
                val assets = json.optJSONArray("assets") ?: return@use null

                var apkUrl: String? = null
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url").takeIf { it.isNotBlank() }
                        break
                    }
                }
                if (apkUrl.isNullOrBlank()) return@use null

                val buildNumber = parseBuildNumber(tag)
                if (buildNumber > BuildConfig.VERSION_CODE) {
                    OtaUpdateInfo(
                        versionName = tag.ifBlank { "v1.0.$buildNumber" },
                        buildNumber = buildNumber,
                        notes = notes.take(400),
                        apkUrl = apkUrl
                    )
                } else {
                    null
                }
            }
        }
    }

    suspend fun downloadAndInstall(
        context: Context,
        apkUrl: String,
        onProgress: (Float) -> Unit
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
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
                body.byteStream().use { input ->
                    FileOutputStream(apkFile).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (total > 0L) {
                                val pct = (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f)
                                withContext(Dispatchers.Main) { onProgress(pct) }
                            }
                        }
                    }
                }
            }

            withContext(Dispatchers.Main) {
                launchInstaller(context, apkFile)
            }
        }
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
        // Supports "v1.0.27", "v27", "1.0.27"
        val clean = tag.removePrefix("v").removePrefix("V").trim()
        val lastPart = clean.substringAfterLast('.')
        return lastPart.filter { it.isDigit() }.toIntOrNull() ?: 0
    }
}
