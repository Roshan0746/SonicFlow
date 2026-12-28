package com.minimalpulse.music.playback

import android.app.Notification
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.bluetooth.BluetoothDevice
import android.os.Build
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DefaultDataSource
import android.net.Uri
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import com.minimalpulse.music.data.remote.YouTubeInnerTubeClient
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import java.io.File
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.minimalpulse.music.MainActivity
import com.minimalpulse.music.R
import com.minimalpulse.music.core.audio.AudioEffectSessionHelper
import com.minimalpulse.music.core.prefs.PlayerSettingsPreferences
import com.minimalpulse.music.widget.PixelMiniWidgetProvider
import dagger.hilt.android.AndroidEntryPoint

/**
 * Foreground Media3 MediaSessionService for uninterrupted background playback
 * (survives Clear All / Recents swipe), dynamic Play/Pause status-bar icons,
 * custom Shuffle & Repeat notification buttons, lock-screen controls,
 * and Poweramp Equalizer session broadcast.
 */
@AndroidEntryPoint
class PlaybackService : MediaSessionService() {

    companion object {
        const val ACTION_TOGGLE_SHUFFLE = "com.minimalpulse.music.action.TOGGLE_SHUFFLE"
        const val ACTION_CYCLE_REPEAT = "com.minimalpulse.music.action.CYCLE_REPEAT"
    }

    private var mediaSession: MediaSession? = null
    private var exoPlayer: ExoPlayer? = null
    private var streamCache: SimpleCache? = null
    private var effectSessionOpened = false

    private val widgetControlReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val player = exoPlayer ?: return
            when (intent?.action) {
                PixelMiniWidgetProvider.SERVICE_PLAY_PAUSE -> {
                    if (player.isPlaying) player.pause() else player.play()
                }
                PixelMiniWidgetProvider.SERVICE_NEXT -> player.seekToNextMediaItem()
                PixelMiniWidgetProvider.SERVICE_PREV -> player.seekToPreviousMediaItem()
            }
        }
    }

    private val btResumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val ctx = context ?: return
            if (!PlayerSettingsPreferences.isBluetoothAutoResumeEnabled(ctx)) return
            val player = exoPlayer ?: return
            if (player.mediaItemCount == 0 || player.isPlaying) return
            val shouldResume = when (intent?.action) {
                BluetoothDevice.ACTION_ACL_CONNECTED -> true
                Intent.ACTION_HEADSET_PLUG -> intent.getIntExtra("state", 0) == 1
                else -> false
            }
            if (shouldResume) {
                player.play()
            }
        }
    }

    private val externalEqReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != AudioEffectSessionHelper.ACTION_TOGGLE_EXTERNAL_EQ) return
            val enabled = intent.getBooleanExtra(AudioEffectSessionHelper.EXTRA_ENABLED, true)
            updateAudioEffectSession(enabled)
        }
    }

    private fun buildCustomLayout(player: Player): ImmutableList<CommandButton> {
        val shuffleIcon = if (player.shuffleModeEnabled) {
            android.R.drawable.ic_menu_rotate
        } else {
            android.R.drawable.ic_menu_sort_by_size
        }
        val repeatLabel = when (player.repeatMode) {
            Player.REPEAT_MODE_ONE -> "Repeat 1"
            Player.REPEAT_MODE_ALL -> "Repeat All"
            else -> "Repeat Off"
        }
        val repeatIcon = if (player.repeatMode == Player.REPEAT_MODE_OFF) {
            android.R.drawable.ic_menu_revert
        } else {
            android.R.drawable.ic_popup_sync
        }

        val shuffleButton = CommandButton.Builder()
            .setDisplayName(if (player.shuffleModeEnabled) "Shuffle On" else "Shuffle Off")
            .setIconResId(shuffleIcon)
            .setSessionCommand(SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY))
            .build()

        val repeatButton = CommandButton.Builder()
            .setDisplayName(repeatLabel)
            .setIconResId(repeatIcon)
            .setSessionCommand(SessionCommand(ACTION_CYCLE_REPEAT, Bundle.EMPTY))
            .build()

        return ImmutableList.of(shuffleButton, repeatButton)
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()

        // Custom MediaNotification.Provider that swaps the status-bar small icon
        // live between Play (ic_stat_playing) and Pause (ic_stat_paused).
        val defaultProvider = DefaultMediaNotificationProvider.Builder(this).build()
        defaultProvider.setSmallIcon(R.drawable.ic_stat_playing)

        setMediaNotificationProvider(object : MediaNotification.Provider {
            override fun createNotification(
                mediaSession: MediaSession,
                customLayout: ImmutableList<CommandButton>,
                actionFactory: MediaNotification.ActionFactory,
                onNotificationChangedCallback: MediaNotification.Provider.Callback
            ): MediaNotification {
                val isPlaying = mediaSession.player.isPlaying
                defaultProvider.setSmallIcon(
                    if (isPlaying) R.drawable.ic_stat_playing else R.drawable.ic_stat_paused
                )
                val base = defaultProvider.createNotification(
                    mediaSession,
                    customLayout,
                    actionFactory,
                    onNotificationChangedCallback
                )
                val updated = Notification.Builder.recoverBuilder(this@PlaybackService, base.notification)
                    .setSmallIcon(
                        if (isPlaying) R.drawable.ic_stat_playing else R.drawable.ic_stat_paused
                    )
                    .setOngoing(true)
                    .setOnlyAlertOnce(true)
                    .build()
                return MediaNotification(base.notificationId, updated)
            }

            override fun handleCustomCommand(
                session: MediaSession,
                action: String,
                extras: Bundle
            ): Boolean = defaultProvider.handleCustomCommand(session, action, extras)
        })

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val cacheDir = File(cacheDir, "exo_stream_cache")
        val localCache = runCatching {
            SimpleCache(
                cacheDir,
                LeastRecentlyUsedCacheEvictor(300L * 1024L * 1024L),
                StandaloneDatabaseProvider(this)
            )
        }.getOrNull()
        streamCache = localCache

        val playerBuilder = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true) // Auto-pause when headphones disconnect
            .setWakeMode(C.WAKE_MODE_NETWORK) // Keep CPU + network awake during screen-off / Clear All

        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(YouTubeInnerTubeClient.DEFAULT_STREAM_USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(15_000)
        val defaultSourceFactory = DefaultDataSource.Factory(this, httpFactory)
        val resolvingFactory = ResolvingDataSource.Factory(defaultSourceFactory) { dataSpec ->
            val rawUri = dataSpec.uri.toString()
            if (rawUri.startsWith("yt://")) {
                val resolved = YouTubeInnerTubeClient.resolveStreamSync(rawUri)
                if (resolved != null) {
                    dataSpec.buildUpon()
                        .setUri(Uri.parse(resolved.url))
                        .setHttpRequestHeaders(mapOf("User-Agent" to resolved.userAgent))
                        .build()
                } else {
                    dataSpec
                }
            } else if (dataSpec.uri.host?.contains("googlevideo.com") == true) {
                val matchedUa = YouTubeInnerTubeClient.getUserAgentForUrl(rawUri)
                    ?: YouTubeInnerTubeClient.lastResolvedUserAgent
                dataSpec.withRequestHeaders(mapOf("User-Agent" to matchedUa))
            } else {
                dataSpec
            }
        }

        if (localCache != null) {
            val cacheFactory = CacheDataSource.Factory()
                .setCache(localCache)
                .setUpstreamDataSourceFactory(resolvingFactory)
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
            playerBuilder.setMediaSourceFactory(DefaultMediaSourceFactory(cacheFactory))
        } else {
            playerBuilder.setMediaSourceFactory(DefaultMediaSourceFactory(resolvingFactory))
        }

        val player = playerBuilder.build()
        exoPlayer = player

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (audioSessionId > 0 && PlayerSettingsPreferences.isExternalEqEnabled(this@PlaybackService)) {
                    AudioEffectSessionHelper.openSession(this@PlaybackService, audioSessionId)
                    effectSessionOpened = true
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying && !effectSessionOpened && PlayerSettingsPreferences.isExternalEqEnabled(this@PlaybackService)) {
                    val sessionId = player.audioSessionId
                    if (sessionId > 0) {
                        AudioEffectSessionHelper.openSession(this@PlaybackService, sessionId)
                        effectSessionOpened = true
                    }
                }
                mediaSession?.let { session ->
                    onUpdateNotification(session, isPlaying)
                }
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                mediaSession?.setCustomLayout(buildCustomLayout(player))
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                mediaSession?.let { session ->
                    onUpdateNotification(session, player.isPlaying)
                }
            }

            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                mediaSession?.let { session ->
                    onUpdateNotification(session, player.isPlaying)
                }
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                mediaSession?.setCustomLayout(buildCustomLayout(player))
            }
        })

        val filter = IntentFilter(AudioEffectSessionHelper.ACTION_TOGGLE_EXTERNAL_EQ)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.registerReceiver(this, externalEqReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(externalEqReceiver, filter)
        }

        val widgetFilter = IntentFilter().apply {
            addAction(PixelMiniWidgetProvider.SERVICE_PLAY_PAUSE)
            addAction(PixelMiniWidgetProvider.SERVICE_NEXT)
            addAction(PixelMiniWidgetProvider.SERVICE_PREV)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.registerReceiver(this, widgetControlReceiver, widgetFilter, ContextCompat.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(widgetControlReceiver, widgetFilter)
        }

        val btFilter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(Intent.ACTION_HEADSET_PLUG)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.registerReceiver(this, btResumeReceiver, btFilter, ContextCompat.RECEIVER_EXPORTED)
        } else {
            registerReceiver(btResumeReceiver, btFilter)
        }

        val sessionActivityIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val callback = object : MediaSession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                    .buildUpon()
                    .add(SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY))
                    .add(SessionCommand(ACTION_CYCLE_REPEAT, Bundle.EMPTY))
                    .build()
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(sessionCommands)
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle
            ): ListenableFuture<SessionResult> {
                when (customCommand.customAction) {
                    ACTION_TOGGLE_SHUFFLE -> {
                        session.player.shuffleModeEnabled = !session.player.shuffleModeEnabled
                        session.setCustomLayout(buildCustomLayout(session.player))
                    }
                    ACTION_CYCLE_REPEAT -> {
                        session.player.repeatMode = when (session.player.repeatMode) {
                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                            else -> Player.REPEAT_MODE_OFF
                        }
                        session.setCustomLayout(buildCustomLayout(session.player))
                    }
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
        }

        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivityIntent)
            .setCallback(callback)
            .setCustomLayout(buildCustomLayout(player))
            .build()

        if (PlayerSettingsPreferences.isExternalEqEnabled(this)) {
            val sessionId = player.audioSessionId
            if (sessionId > 0) {
                AudioEffectSessionHelper.openSession(this, sessionId)
                effectSessionOpened = true
            }
        }
    }

    @OptIn(UnstableApi::class)
    private fun updateAudioEffectSession(enabled: Boolean) {
        val sessionId = exoPlayer?.audioSessionId ?: return
        if (sessionId <= 0) return
        if (enabled && !effectSessionOpened) {
            AudioEffectSessionHelper.openSession(this, sessionId)
            effectSessionOpened = true
        } else if (!enabled && effectSessionOpened) {
            AudioEffectSessionHelper.closeSession(this, sessionId)
            effectSessionOpened = false
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        // Survive "Clear All" from Recents whenever a track is loaded in the queue.
        if (player == null || player.mediaItemCount == 0 || player.playbackState == Player.STATE_ENDED) {
            stopSelf()
        } else {
            mediaSession?.let { session ->
                onUpdateNotification(session, player.isPlaying)
            }
        }
    }

    @OptIn(UnstableApi::class)
    override fun onDestroy() {
        runCatching { unregisterReceiver(externalEqReceiver) }
        runCatching { unregisterReceiver(widgetControlReceiver) }
        runCatching { unregisterReceiver(btResumeReceiver) }
        val sessionId = exoPlayer?.audioSessionId ?: 0
        if (effectSessionOpened && sessionId > 0) {
            AudioEffectSessionHelper.closeSession(this, sessionId)
            effectSessionOpened = false
        }
        mediaSession?.run {
            player.release()
            release()
        }
        exoPlayer = null
        mediaSession = null
        runCatching { streamCache?.release() }
        streamCache = null
        super.onDestroy()
    }
}
