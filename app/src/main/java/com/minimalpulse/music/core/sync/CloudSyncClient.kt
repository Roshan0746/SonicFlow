package com.minimalpulse.music.core.sync

import android.content.Context
import com.minimalpulse.music.BuildConfig
import com.minimalpulse.music.core.backup.PixelBackupPayload
import com.minimalpulse.music.core.prefs.PlayHistoryStore
import com.minimalpulse.music.core.prefs.PlayerSettingsPreferences
import com.minimalpulse.music.core.prefs.PlaylistStore
import com.minimalpulse.music.core.prefs.SavedOfflineStore
import com.minimalpulse.music.core.prefs.TasteProfileStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

data class CloudSyncSession(
    val username: String,
    val token: String,
    val lastSyncedMs: Long,
    val displayName: String = username,
    val phone: String = "",
    val email: String = "",
    val photoUrl: String? = null
)

data class SyncResult(
    val ok: Boolean,
    val message: String,
    val isNewUser: Boolean = false,
    val playlistsCount: Int = 0,
    val historyCount: Int = 0,
    val offlineCount: Int = 0
)

/**
 * Lightweight multi-device cloud sync talking to FastAPI SQLite sync_router.py.
 * Supports Phone Number + Name + 4-digit PIN (backwards-compatible with legacy sessions).
 */
object CloudSyncClient {
    private const val PREFS_NAME = "pixel_player_cloud_sync"
    private const val KEY_SYNC_PENDING = "sync_pending_dirty"

    fun markPending(context: Context, pending: Boolean = true) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_SYNC_PENDING, pending).apply()
    }

    fun isPending(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_SYNC_PENDING, false)
    }
    private const val KEY_USERNAME = "username"
    private const val KEY_DISPLAY_NAME = "display_name"
    private const val KEY_PHONE = "phone"
    private const val KEY_EMAIL = "email"
    private const val KEY_TOKEN = "token"
    private const val KEY_LAST_SYNC = "last_sync_ms"
    private const val KEY_PHOTO_URL = "photo_url"

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun getSession(context: Context): CloudSyncSession? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val user = prefs.getString(KEY_USERNAME, null)?.takeIf { it.isNotBlank() } ?: return null
        val token = prefs.getString(KEY_TOKEN, null)?.takeIf { it.isNotBlank() } ?: return null
        val displayName = prefs.getString(KEY_DISPLAY_NAME, null)?.takeIf { it.isNotBlank() } ?: user
        val phone = prefs.getString(KEY_PHONE, null).orEmpty()
        val email = prefs.getString(KEY_EMAIL, null).orEmpty()
        val photoUrl = prefs.getString(KEY_PHOTO_URL, null)?.takeIf { it.isNotBlank() }
        val last = prefs.getLong(KEY_LAST_SYNC, 0L)
        return CloudSyncSession(
            username = user,
            token = token,
            lastSyncedMs = last,
            displayName = displayName,
            phone = phone,
            email = email,
            photoUrl = photoUrl
        )
    }

    fun logout(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
    }

    private fun saveSession(
        context: Context,
        username: String,
        displayName: String,
        phone: String,
        token: String,
        lastSyncedMs: Long,
        email: String = "",
        photoUrl: String? = null
    ) {
        val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_USERNAME, username)
            .putString(KEY_DISPLAY_NAME, displayName)
            .putString(KEY_PHONE, phone)
            .putString(KEY_EMAIL, email)
            .putString(KEY_TOKEN, token)
            .putLong(KEY_LAST_SYNC, lastSyncedMs)
        if (!photoUrl.isNullOrBlank()) {
            editor.putString(KEY_PHOTO_URL, photoUrl)
        } else {
            editor.remove(KEY_PHOTO_URL)
        }
        editor.apply()
    }

    fun isBetaOwner(context: Context): Boolean {
        val email = getSession(context)?.email?.trim().orEmpty()
        return email.isNotBlank() && email.equals(BuildConfig.BETA_OWNER_EMAIL, ignoreCase = true)
    }

    suspend fun signInWithGoogle(
        context: Context,
        okHttpClient: OkHttpClient,
        idToken: String,
        email: String,
        displayName: String,
        photoUrl: String? = null
    ): SyncResult = withContext(Dispatchers.IO) {
        val cleanEmail = email.trim().lowercase()
        val cleanName = displayName.trim().ifBlank { cleanEmail.substringBefore("@") }
        val bodyJson = JSONObject()
            .put("id_token", idToken)
            .put("email", cleanEmail)
            .put("name", cleanName)
            .toString()
        val req = Request.Builder()
            .url("${baseUrl(context)}/sync/google-login")
            .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
            .build()
        try {
            okHttpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    val obj = JSONObject(raw)
                    val token = obj.optString("token").ifBlank { "google_local" }
                    val user = obj.optString("username").ifBlank { cleanEmail }
                    val nameOut = obj.optString("display_name").ifBlank { cleanName }
                    val isNew = obj.optBoolean("is_new_user", false)
                    saveSession(context, user, nameOut, "", token, System.currentTimeMillis(), cleanEmail, photoUrl)
                    return@withContext SyncResult(
                        ok = true,
                        message = "Signed in as $nameOut",
                        isNewUser = isNew
                    )
                }
                if (resp.code == 404) {
                    saveSession(context, cleanEmail, cleanName, "", "google_pending_backend", System.currentTimeMillis(), cleanEmail, photoUrl)
                    return@withContext SyncResult(
                        ok = true,
                        message = "Signed in as $cleanName (cloud sync endpoint pending update)",
                        isNewUser = false
                    )
                }
                val err = runCatching { JSONObject(raw).optString("detail") }.getOrNull().orEmpty()
                SyncResult(ok = false, message = err.ifBlank { "Google sign-in failed (${resp.code})" })
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: org.json.JSONException) {
            SyncResult(ok = false, message = "Invalid server response")
        } catch (e: java.io.IOException) {
            saveSession(context, cleanEmail, cleanName, "", "google_offline_session", System.currentTimeMillis(), cleanEmail, photoUrl)
            SyncResult(ok = true, message = "Signed in offline as $cleanName (sync pending)")
        }
    }

    private fun updateLastSync(context: Context, ts: Long, displayName: String? = null, phone: String? = null) {
        val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putLong(KEY_LAST_SYNC, ts)
        if (!displayName.isNullOrBlank()) editor.putString(KEY_DISPLAY_NAME, displayName)
        if (!phone.isNullOrBlank()) editor.putString(KEY_PHONE, phone)
        editor.apply()
    }

    private fun baseUrl(context: Context): String {
        return PlayerSettingsPreferences.getBackendUrl(context).trimEnd('/')
    }

    suspend fun signInOrRegister(
        context: Context,
        okHttpClient: OkHttpClient,
        phone: String,
        name: String,
        pin: String
    ): SyncResult = withContext(Dispatchers.IO) {
        val rawDigits = phone.filter { it.isDigit() }
        val cleanPhone = if (rawDigits.length == 12 && rawDigits.startsWith("91")) {
            rawDigits.substring(2)
        } else {
            rawDigits
        }
        val cleanName = name.trim()
        val cleanPin = pin.trim()
        if (cleanPhone.length < 10) {
            return@withContext SyncResult(false, "Enter a valid 10-digit phone number")
        }
        if (cleanPin.length < 4) {
            return@withContext SyncResult(false, "4-digit PIN is required")
        }

        runCatching {
            val bodyJson = JSONObject()
                .put("phone", cleanPhone)
                .put("name", cleanName)
                .put("pin", cleanPin)
                .toString()
            val req = Request.Builder()
                .url("${baseUrl(context)}/sync/auth")
                .post(bodyJson.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            okHttpClient.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    val detail = runCatching { JSONObject(raw).optString("detail") }.getOrNull()
                    return@use SyncResult(false, detail?.takeIf { it.isNotBlank() } ?: "Login failed (${res.code})")
                }
                val parsed = JSONObject(raw)
                val token = parsed.optString("token")
                val resolvedUser = parsed.optString("username", "phone_$cleanPhone")
                val resolvedName = parsed.optString("display_name", "")
                    .takeIf { it.isNotBlank() }
                    ?: cleanName.takeIf { it.isNotBlank() }
                    ?: cleanPhone
                val resolvedPhone = parsed.optString("phone", cleanPhone)
                val isNew = parsed.optBoolean("is_new", false)
                if (token.isBlank()) return@use SyncResult(false, "Invalid server response")
                saveSession(context, resolvedUser, resolvedName, resolvedPhone, token, 0L)
                SyncResult(
                    ok = true,
                    message = if (isNew) "Account created: $resolvedName" else "Welcome back, $resolvedName",
                    isNewUser = isNew
                )
            }
        }.getOrElse { e ->
            SyncResult(false, "Server unreachable: ${e.message ?: "network error"}")
        }
    }

    suspend fun pushData(
        context: Context,
        okHttpClient: OkHttpClient
    ): SyncResult = withContext(Dispatchers.IO) {
        val session = getSession(context) ?: return@withContext SyncResult(false, "Not signed in")
        if (session.token == "google_pending_backend" || session.token == "google_offline_session") {
            return@withContext SyncResult(false, "Waiting for cloud sync backend")
        }
        runCatching {
            val payload = PixelBackupPayload(
                playlists = PlaylistStore.load(context).map { pl ->
                    pl.copy(tracks = pl.tracks.map { t ->
                        t.copy(
                            localPath = null,
                            streamUrl = if (t.id.startsWith("yt:")) "yt://${t.id.removePrefix("yt:")}" else t.streamUrl
                        )
                    })
                },
                history = PlayHistoryStore.load(context),
                tasteProfile = TasteProfileStore.load(context),
                savedOfflineTracks = SavedOfflineStore.load(context)
            )
            val encodedPayload = json.encodeToString(payload)
            val nowMs = System.currentTimeMillis()
            val reqJson = JSONObject()
                .put("payload_json", encodedPayload)
                .put("updated_at_ms", nowMs)
                .toString()
            val req = Request.Builder()
                .url("${baseUrl(context)}/sync/push")
                .header("Authorization", "Bearer ${session.token}")
                .post(reqJson.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            okHttpClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    return@use SyncResult(false, "Sync upload failed (${res.code})")
                }
                updateLastSync(context, nowMs)
                markPending(context, false)
                SyncResult(
                    ok = true,
                    message = "Synced ${payload.playlists.size} playlist(s) & ${payload.savedOfflineTracks.size} saved song(s)",
                    playlistsCount = payload.playlists.size,
                    historyCount = payload.history.size,
                    offlineCount = payload.savedOfflineTracks.size
                )
            }
        }.getOrElse { e ->
            markPending(context, true)
            SyncResult(false, "Sync pending (offline): ${e.message ?: "network error"}")
        }
    }

    suspend fun pullData(
        context: Context,
        okHttpClient: OkHttpClient
    ): SyncResult = withContext(Dispatchers.IO) {
        val session = getSession(context) ?: return@withContext SyncResult(false, "Not signed in")
        runCatching {
            val req = Request.Builder()
                .url("${baseUrl(context)}/sync/pull")
                .header("Authorization", "Bearer ${session.token}")
                .get()
                .build()

            okHttpClient.newCall(req).execute().use { res ->
                val raw = res.body?.string().orEmpty()
                if (res.code == 401) {
                    logout(context)
                    return@use SyncResult(false, "Session expired — please sign in again")
                }
                if (!res.isSuccessful) {
                    return@use SyncResult(false, "Sync download failed (${res.code})")
                }
                val parsed = JSONObject(raw)
                val payloadJson = parsed.optString("payload_json", "")
                val updatedAt = parsed.optLong("updated_at_ms", 0L)
                val remoteName = parsed.optString("display_name", "").takeIf { it.isNotBlank() }
                val remotePhone = parsed.optString("phone", "").takeIf { it.isNotBlank() }
                if (payloadJson.isBlank() || payloadJson == "null") {
                    if (remoteName != null || remotePhone != null) {
                        updateLastSync(context, session.lastSyncedMs, remoteName, remotePhone)
                    }
                    return@use SyncResult(true, "No cloud backup yet", playlistsCount = 0, historyCount = 0)
                }

                val payload = json.decodeFromString<PixelBackupPayload>(payloadJson)
                if (payload.playlists.isNotEmpty()) {
                    PlaylistStore.save(context, payload.playlists)
                }
                if (payload.history.isNotEmpty()) {
                    val histPrefs = context.getSharedPreferences("pixel_player_history", Context.MODE_PRIVATE)
                    histPrefs.edit().putString("history_json", json.encodeToString(payload.history)).apply()
                }
                payload.tasteProfile?.let { TasteProfileStore.mergeRemote(context, it) }
                if (payload.savedOfflineTracks.isNotEmpty()) {
                    SavedOfflineStore.mergeRemote(context, payload.savedOfflineTracks)
                }
                updateLastSync(
                    context,
                    if (updatedAt > 0L) updatedAt else System.currentTimeMillis(),
                    remoteName,
                    remotePhone
                )

                SyncResult(
                    ok = true,
                    message = "Restored ${payload.playlists.size} playlist(s)",
                    playlistsCount = payload.playlists.size,
                    historyCount = payload.history.size,
                    offlineCount = payload.savedOfflineTracks.size
                )
            }
        }.getOrElse { e ->
            SyncResult(false, "Restore failed: ${e.message ?: "network error"}")
        }
    }

    private val lastHeartbeatElapsed = java.util.concurrent.atomic.AtomicLong(0L)

    private val heartbeatExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { r ->
        Thread(r, "pp-heartbeat").apply { isDaemon = true }
    }

    private val heartbeatHttp: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(6, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(6, java.util.concurrent.TimeUnit.SECONDS)
            .callTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
            .build()
    }

    /** Lightweight background ping so Admin Console sees live activity without spamming. */
    fun sendHeartbeatAsync(context: Context) {
        val now = android.os.SystemClock.elapsedRealtime()
        val prev = lastHeartbeatElapsed.get()
        if (prev != 0L && now - prev < 45_000L) return
        if (!lastHeartbeatElapsed.compareAndSet(prev, now)) return
        val appCtx = context.applicationContext
        heartbeatExecutor.execute {
            val session = getSession(appCtx) ?: return@execute
            if (session.token == "google_pending_backend" || session.token == "google_offline_session") {
                return@execute
            }
            runCatching {
                val body = JSONObject()
                    .put("username", session.username)
                    .put("token", session.token)
                    .put("appVersion", BuildConfig.VERSION_NAME)
                    .put("deviceModel", "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}".trim())
                    .put("androidVersion", android.os.Build.VERSION.RELEASE ?: "")
                    .put("softVolumePct", PlayerSettingsPreferences.getSoftVolumePercent(appCtx))
                    .put("offlineCount", SavedOfflineStore.load(appCtx).size)
                    .put("playlistsCount", PlaylistStore.load(appCtx).size)
                    .toString()
                val req = Request.Builder()
                    .url("${baseUrl(appCtx)}/admin/api/heartbeat")
                    .post(body.toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .build()
                heartbeatHttp.newCall(req).execute().use { _ -> }
            }
        }
    }
}
