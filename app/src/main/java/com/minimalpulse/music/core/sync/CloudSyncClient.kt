package com.minimalpulse.music.core.sync

import android.content.Context
import com.minimalpulse.music.core.backup.PixelBackupPayload
import com.minimalpulse.music.core.prefs.PlayHistoryStore
import com.minimalpulse.music.core.prefs.PlayerSettingsPreferences
import com.minimalpulse.music.core.prefs.PlaylistStore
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
    val lastSyncedMs: Long
)

data class SyncResult(
    val ok: Boolean,
    val message: String,
    val isNewUser: Boolean = false,
    val playlistsCount: Int = 0,
    val historyCount: Int = 0
)

/**
 * Lightweight 2-user / multi-device cloud sync talking to FastAPI SQLite sync_router.py.
 * Reuses PixelBackupPayload so playlists & play history sync identically across devices.
 */
object CloudSyncClient {
    private const val PREFS_NAME = "pixel_player_cloud_sync"
    private const val KEY_USERNAME = "username"
    private const val KEY_TOKEN = "token"
    private const val KEY_LAST_SYNC = "last_sync_ms"

    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun getSession(context: Context): CloudSyncSession? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val user = prefs.getString(KEY_USERNAME, null)?.takeIf { it.isNotBlank() } ?: return null
        val token = prefs.getString(KEY_TOKEN, null)?.takeIf { it.isNotBlank() } ?: return null
        val last = prefs.getLong(KEY_LAST_SYNC, 0L)
        return CloudSyncSession(username = user, token = token, lastSyncedMs = last)
    }

    fun logout(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
    }

    private fun saveSession(context: Context, username: String, token: String, lastSyncedMs: Long) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_USERNAME, username)
            .putString(KEY_TOKEN, token)
            .putLong(KEY_LAST_SYNC, lastSyncedMs)
            .apply()
    }

    private fun updateLastSync(context: Context, ts: Long) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putLong(KEY_LAST_SYNC, ts)
            .apply()
    }

    private fun baseUrl(context: Context): String {
        return PlayerSettingsPreferences.getBackendUrl(context).trimEnd('/')
    }

    suspend fun signInOrRegister(
        context: Context,
        okHttpClient: OkHttpClient,
        username: String,
        pin: String
    ): SyncResult = withContext(Dispatchers.IO) {
        val cleanUser = username.trim().lowercase()
        val cleanPin = pin.trim()
        if (cleanUser.length < 2 || cleanPin.length < 4) {
            return@withContext SyncResult(false, "Username (2+ chars) & PIN (4+ chars) required")
        }

        runCatching {
            val bodyJson = JSONObject()
                .put("username", cleanUser)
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
                val resolvedUser = parsed.optString("username", cleanUser)
                val isNew = parsed.optBoolean("is_new", false)
                if (token.isBlank()) return@use SyncResult(false, "Invalid server response")
                saveSession(context, resolvedUser, token, 0L)
                SyncResult(
                    ok = true,
                    message = if (isNew) "Account created: $resolvedUser" else "Signed in as $resolvedUser",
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
                tasteProfile = TasteProfileStore.load(context)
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
                SyncResult(
                    ok = true,
                    message = "Synced ${payload.playlists.size} playlist(s)",
                    playlistsCount = payload.playlists.size,
                    historyCount = payload.history.size
                )
            }
        }.getOrElse { e ->
            SyncResult(false, "Sync failed: ${e.message ?: "network error"}")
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
                if (payloadJson.isBlank() || payloadJson == "null") {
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
                updateLastSync(context, if (updatedAt > 0L) updatedAt else System.currentTimeMillis())

                SyncResult(
                    ok = true,
                    message = "Restored ${payload.playlists.size} playlist(s)",
                    playlistsCount = payload.playlists.size,
                    historyCount = payload.history.size
                )
            }
        }.getOrElse { e ->
            SyncResult(false, "Restore failed: ${e.message ?: "network error"}")
        }
    }
}
