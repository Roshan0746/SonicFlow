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
import androidx.media3.common.PlaybackParameters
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
import com.minimalpulse.music.core.sync.AutoMixClient
import com.minimalpulse.music.core.sync.AutoMixPlan
import com.minimalpulse.music.widget.PixelMiniWidgetProvider
import com.minimalpulse.music.core.prefs.DownloadOrigin
import com.minimalpulse.music.data.download.OfflineDownloadManager
import com.minimalpulse.music.data.local.dao.MusicDao
import com.minimalpulse.music.domain.model.DownloadStatus
import com.minimalpulse.music.domain.model.Track
import com.minimalpulse.music.domain.model.TrackSource
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Foreground Media3 MediaSessionService for uninterrupted background playback
 * (survives Clear All / Recents swipe), dynamic Play/Pause status-bar icons,
 * custom Shuffle & Repeat notification buttons, lock-screen controls,
 * and Poweramp Equalizer session broadcast.
 */
@AndroidEntryPoint
class PlaybackService : MediaSessionService() {

    companion object {
        @Volatile
        var isRunning: Boolean = false
        @Volatile
        var sleepEndOfTrackArmed: Boolean = false
        @Volatile
        var pendingPlayNextQueueId: String? = null

        fun findPendingPlayNextIndex(player: Player): Int {
            val targetId = pendingPlayNextQueueId ?: return -1
            val suffix = "::$targetId"
            for (i in 0 until player.mediaItemCount) {
                if (player.getMediaItemAt(i).mediaId.endsWith(suffix)) return i
            }
            return -1
        }
        @Volatile
        var crossfadeProgress: Float = 0f
        @Volatile
        var crossfadeNextTitle: String? = null
        @Volatile
        var crossfadeNextArtworkUrl: String? = null
        @Volatile
        var activeAutomixLabel: String? = null
        const val ACTION_DOWNLOAD_OFFLINE = "com.minimalpulse.music.action.DOWNLOAD_OFFLINE"
    }

    @Inject
    lateinit var musicDao: MusicDao

    @Inject
    lateinit var downloadManager: OfflineDownloadManager

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    @Volatile
    private var downloadStatusMap: Map<String, String> = emptyMap()

    @Volatile
    private var optimisticDownloadingIds: Set<String> = emptySet()

    private var mediaSession: MediaSession? = null
    private var exoPlayer: ExoPlayer? = null
    private var crossfadePlayer: ExoPlayer? = null
    private var crossfadeJob: Job? = null
    private var mixPlanFetchJob: Job? = null
    private var preparedNextMediaId: String? = null
    private var activeMixPlan: AutoMixPlan? = null
    private var mixPlanAppliedStart: Boolean = false
    private var isCrossfading: Boolean = false
    @Volatile
    private var isHandingOffCrossfade: Boolean = false
    private var streamCache: SimpleCache? = null
    private var effectSessionOpened = false
    private lateinit var sharedAudioAttributes: AudioAttributes
    private var mainPlayerListener: Player.Listener? = null
    @Volatile
    private var softVolumeGain: Float = 1f
    @Volatile
    private var activeTrackGain: Float = 1f

    private val widgetControlReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val player = exoPlayer ?: return
            when (intent?.action) {
                PixelMiniWidgetProvider.SERVICE_PLAY_PAUSE -> {
                    if (player.mediaItemCount == 0) return
                    val willPlay = !player.playWhenReady
                    if (willPlay) player.play() else player.pause()
                    com.minimalpulse.music.widget.PixelWidgetHub.setPlayingState(this@PlaybackService, willPlay)
                }
                PixelMiniWidgetProvider.SERVICE_NEXT -> {
                    if (player.mediaItemCount > 0) player.seekToNextMediaItem()
                }
                PixelMiniWidgetProvider.SERVICE_PREV -> {
                    if (player.mediaItemCount > 0) player.seekToPreviousMediaItem()
                }
                com.minimalpulse.music.widget.PixelWidgetHub.SERVICE_SHUFFLE -> {
                    player.shuffleModeEnabled = !player.shuffleModeEnabled
                }
                com.minimalpulse.music.widget.PixelWidgetHub.SERVICE_SAVE -> {
                    enqueueCurrentTrackDownload(player)
                }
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

    private val softVolumeReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != PlayerSettingsPreferences.ACTION_SOFT_VOLUME_CHANGED) return
            val ctx = context ?: this@PlaybackService
            softVolumeGain = PlayerSettingsPreferences.getEffectiveVolumeMultiplier(ctx)
            if (!isCrossfading && !isHandingOffCrossfade) {
                exoPlayer?.volume = (activeTrackGain * softVolumeGain).coerceIn(0f, 1f)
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

    private fun currentTrackId(player: Player): String? {
        val raw = player.currentMediaItem?.mediaId ?: return null
        return raw.substringBefore("::").takeIf { it.isNotBlank() }
    }

    private fun buildCustomLayout(player: Player): ImmutableList<CommandButton> {
        val trackId = currentTrackId(player)
        val status = if (trackId != null) downloadStatusMap[trackId] else null
        val isOptimistic = trackId != null && trackId in optimisticDownloadingIds

        val (iconRes, label) = when {
            status == DownloadStatus.DOWNLOADED.name -> R.drawable.ic_notif_downloaded to "Saved offline"
            status == DownloadStatus.DOWNLOADING.name ||
                status == DownloadStatus.QUEUED.name ||
                isOptimistic -> R.drawable.ic_notif_downloading to "Downloading..."
            else -> R.drawable.ic_notif_download to "Save offline"
        }

        val downloadButton = CommandButton.Builder()
            .setDisplayName(label)
            .setIconResId(iconRes)
            .setSessionCommand(SessionCommand(ACTION_DOWNLOAD_OFFLINE, Bundle.EMPTY))
            .build()

        return ImmutableList.of(downloadButton)
    }

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        com.minimalpulse.music.core.network.NetworkProfileStore.init(this)
        isRunning = true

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
                    .setOngoing(isPlaying)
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
        sharedAudioAttributes = audioAttributes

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

        val streamOkHttp = okhttp3.OkHttpClient.Builder()
            .retryOnConnectionFailure(true)
            .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .build()
        val httpFactory = androidx.media3.datasource.okhttp.OkHttpDataSource.Factory(streamOkHttp)
            .setUserAgent(YouTubeInnerTubeClient.DEFAULT_STREAM_USER_AGENT)
        val defaultSourceFactory = DefaultDataSource.Factory(this, httpFactory)
        val resolvingFactory = ResolvingDataSource.Factory(defaultSourceFactory) { dataSpec ->
            val rawUri = dataSpec.uri.toString()
            if (rawUri.startsWith("yt://")) {
                val resolved = YouTubeInnerTubeClient.resolveStreamSync(rawUri)
                if (resolved != null) {
                    dataSpec.buildUpon()
                        .setUri(Uri.parse(resolved.url))
                        .setHttpRequestHeaders(dataSpec.httpRequestHeaders + ("User-Agent" to resolved.userAgent))
                        .build()
                } else {
                    throw java.io.IOException("Failed to resolve stream for $rawUri")
                }
            } else if (dataSpec.uri.host?.contains("googlevideo.com") == true) {
                val matchedUa = YouTubeInnerTubeClient.getUserAgentForUrl(rawUri)
                    ?: YouTubeInnerTubeClient.lastResolvedUserAgent
                dataSpec.withRequestHeaders(dataSpec.httpRequestHeaders + ("User-Agent" to matchedUa))
            } else {
                dataSpec
            }
        }

        val sharedMediaSourceFactory = if (localCache != null) {
            val cacheFactory = CacheDataSource.Factory()
                .setCache(localCache)
                .setUpstreamDataSourceFactory(resolvingFactory)
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
            DefaultMediaSourceFactory(cacheFactory)
        } else {
            DefaultMediaSourceFactory(resolvingFactory)
        }
        playerBuilder.setMediaSourceFactory(sharedMediaSourceFactory)

        softVolumeGain = PlayerSettingsPreferences.getEffectiveVolumeMultiplier(this)
        val player = playerBuilder.build()
        player.volume = softVolumeGain.coerceIn(0f, 1f)
        exoPlayer = player

        // Symmetrical secondary player for true zero-hiccup Ping-Pong Dual-Player AutoMix swap
        val xfPlayer = ExoPlayer.Builder(this)
            .setAudioAttributes(audioAttributes, false)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setMediaSourceFactory(sharedMediaSourceFactory)
            .build()
        xfPlayer.volume = 0f
        crossfadePlayer = xfPlayer
        startCrossfadeMonitor()

        val listener = object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (audioSessionId > 0 && PlayerSettingsPreferences.isExternalEqEnabled(this@PlaybackService)) {
                    AudioEffectSessionHelper.openSession(this@PlaybackService, audioSessionId)
                    effectSessionOpened = true
                }
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                val active = exoPlayer ?: return
                if (isPlaying && !effectSessionOpened && PlayerSettingsPreferences.isExternalEqEnabled(this@PlaybackService)) {
                    val sessionId = active.audioSessionId
                    if (sessionId > 0) {
                        AudioEffectSessionHelper.openSession(this@PlaybackService, sessionId)
                        effectSessionOpened = true
                    }
                }
                mediaSession?.let { session ->
                    onUpdateNotification(session, isPlaying)
                }
                if (isPlaying) {
                    startCrossfadeMonitor()
                } else if (!isHandingOffCrossfade) {
                    cancelCrossfade(restoreVolume = true)
                }
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                val active = exoPlayer ?: return
                mediaSession?.setCustomLayout(buildCustomLayout(active))
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val active = exoPlayer ?: return
                val pendingId = pendingPlayNextQueueId
                if (pendingId != null && mediaItem != null) {
                    if (mediaItem.mediaId.endsWith("::$pendingId")) {
                        pendingPlayNextQueueId = null
                    } else if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO && !sleepEndOfTrackArmed) {
                        val targetIdx = findPendingPlayNextIndex(active)
                        pendingPlayNextQueueId = null
                        if (targetIdx in 0 until active.mediaItemCount && targetIdx != active.currentMediaItemIndex) {
                            active.seekToDefaultPosition(targetIdx)
                            active.prepare()
                            active.play()
                            return
                        }
                    }
                }
                if (mediaItem != null) {
                    com.minimalpulse.music.core.sync.CloudSyncClient.sendHeartbeatAsync(applicationContext)
                }
                if (!isHandingOffCrossfade) {
                    resetCrossfadeState(restoreVolume = true)
                }
                if (active.isPlaying) startCrossfadeMonitor()
                mediaSession?.let { session ->
                    session.setCustomLayout(buildCustomLayout(active))
                    onUpdateNotification(session, active.isPlaying)
                }
            }

            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                val active = exoPlayer ?: return
                mediaSession?.let { session ->
                    onUpdateNotification(session, active.isPlaying)
                }
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                val active = exoPlayer ?: return
                mediaSession?.setCustomLayout(buildCustomLayout(active))
            }

            override fun onPlayerError(error: androidx.media3.common.PlaybackException) {
                val isIoErr = error.errorCode in setOf(
                    androidx.media3.common.PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
                    androidx.media3.common.PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                    androidx.media3.common.PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
                    androidx.media3.common.PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
                    androidx.media3.common.PlaybackException.ERROR_CODE_IO_UNSPECIFIED
                )
                if (!isIoErr) return
                val active = exoPlayer ?: return
                val trackId = currentTrackId(active) ?: return
                if (trackId.startsWith("yt:")) {
                    YouTubeInnerTubeClient.invalidateStreamCache(trackId)
                }
            }
        }
        mainPlayerListener = listener
        player.addListener(listener)

        val softVolFilter = IntentFilter(PlayerSettingsPreferences.ACTION_SOFT_VOLUME_CHANGED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.registerReceiver(this, softVolumeReceiver, softVolFilter, ContextCompat.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(softVolumeReceiver, softVolFilter)
        }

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
            addAction(com.minimalpulse.music.widget.PixelWidgetHub.SERVICE_SHUFFLE)
            addAction(com.minimalpulse.music.widget.PixelWidgetHub.SERVICE_SAVE)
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
                    .add(SessionCommand(ACTION_DOWNLOAD_OFFLINE, Bundle.EMPTY))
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
                if (customCommand.customAction == ACTION_DOWNLOAD_OFFLINE) {
                    val item = session.player.currentMediaItem
                    val trackId = item?.mediaId?.substringBefore("::")?.takeIf { it.isNotBlank() }
                    val status = if (trackId != null) downloadStatusMap[trackId] else null
                    if (
                        item != null &&
                        trackId != null &&
                        status != DownloadStatus.DOWNLOADED.name &&
                        status != DownloadStatus.DOWNLOADING.name &&
                        status != DownloadStatus.QUEUED.name
                    ) {
                        // Flip notification icon to downloading circle immediately
                        optimisticDownloadingIds = optimisticDownloadingIds + trackId
                        session.setCustomLayout(buildCustomLayout(session.player))

                        val meta = item.mediaMetadata
                        val track = Track(
                            id = trackId,
                            title = meta.title?.toString().orEmpty().ifBlank { "Track" },
                            artist = meta.artist?.toString().orEmpty(),
                            album = meta.albumTitle?.toString().orEmpty(),
                            artworkUrl = meta.artworkUri?.toString(),
                            streamUrl = item.localConfiguration?.uri?.toString().orEmpty(),
                            source = TrackSource.ONLINE
                        )
                        serviceScope.launch(Dispatchers.IO) {
                            runCatching {
                                downloadManager.enqueueDownload(track, DownloadOrigin.PINNED)
                            }.onFailure {
                                optimisticDownloadingIds = optimisticDownloadingIds - trackId
                                launch(Dispatchers.Main.immediate) {
                                    mediaSession?.setCustomLayout(buildCustomLayout(session.player))
                                }
                            }
                        }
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

        // Live-sync offline download status (arrow -> downloading circle -> tick) in notification shade
        serviceScope.launch {
            musicDao.observeAllTracks().collectLatest { entities ->
                val map = HashMap<String, String>(entities.size)
                entities.forEach { map[it.id] = it.downloadStatus }
                downloadStatusMap = map
                // Clear optimistic flag once Room reflects real state
                optimisticDownloadingIds = optimisticDownloadingIds.filter { id ->
                    val s = map[id]
                    s == null || s == DownloadStatus.NOT_DOWNLOADED.name
                }.toSet()
                mediaSession?.let { session ->
                    session.setCustomLayout(buildCustomLayout(session.player))
                }
            }
        }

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


    private fun enqueueCurrentTrackDownload(player: Player) {
        val item = player.currentMediaItem ?: return
        val trackId = item.mediaId.substringBefore("::").takeIf { it.isNotBlank() } ?: return
        val status = downloadStatusMap[trackId]
        if (
            status == DownloadStatus.DOWNLOADED.name ||
            status == DownloadStatus.DOWNLOADING.name ||
            status == DownloadStatus.QUEUED.name
        ) {
            return
        }
        optimisticDownloadingIds = optimisticDownloadingIds + trackId
        mediaSession?.setCustomLayout(buildCustomLayout(player))

        val meta = item.mediaMetadata
        val track = Track(
            id = trackId,
            title = meta.title?.toString().orEmpty().ifBlank { "Song" },
            artist = meta.artist?.toString().orEmpty(),
            album = meta.albumTitle?.toString().orEmpty(),
            artworkUrl = meta.artworkUri?.toString(),
            streamUrl = item.localConfiguration?.uri?.toString().orEmpty(),
            source = TrackSource.ONLINE
        )
        serviceScope.launch(Dispatchers.IO) {
            runCatching {
                downloadManager.enqueueDownload(track, DownloadOrigin.PINNED)
            }.onFailure {
                optimisticDownloadingIds = optimisticDownloadingIds - trackId
                launch(Dispatchers.Main.immediate) {
                    mediaSession?.setCustomLayout(buildCustomLayout(player))
                }
            }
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

    private fun resetCrossfadeState(restoreVolume: Boolean) {
        mixPlanFetchJob?.cancel()
        mixPlanFetchJob = null
        isCrossfading = false
        preparedNextMediaId = null
        activeMixPlan = null
        mixPlanAppliedStart = false
        crossfadeProgress = 0f
        crossfadeNextTitle = null
        crossfadeNextArtworkUrl = null
        activeAutomixLabel = null
        crossfadePlayer?.let { xf ->
            runCatching {
                xf.pause()
                xf.stop()
                xf.clearMediaItems()
                xf.playbackParameters = PlaybackParameters.DEFAULT
                xf.volume = 0f
            }
        }
        if (restoreVolume) {
            exoPlayer?.volume = (activeTrackGain * softVolumeGain).coerceIn(0f, 1f)
        }
    }

    private fun cancelCrossfade(restoreVolume: Boolean) {
        mixPlanFetchJob?.cancel()
        mixPlanFetchJob = null
        crossfadeJob?.cancel()
        crossfadeJob = null
        resetCrossfadeState(restoreVolume)
    }

    private fun startCrossfadeMonitor() {
        if (crossfadeJob?.isActive == true) return
        crossfadeJob = serviceScope.launch {
            while (true) {
                val player = exoPlayer
                val xf = crossfadePlayer
                if (player == null || xf == null || !player.isPlaying) {
                    delay(150L)
                    continue
                }
                val gaplessOn = PlayerSettingsPreferences.isGaplessEnabled(this@PlaybackService)
                val xfSec = PlayerSettingsPreferences.getCrossfadeSec(this@PlaybackService)
                val automixMode = PlayerSettingsPreferences.getAutomixMode(this@PlaybackService)
                val xfMs = when (automixMode) {
                    "FAST" -> minOf(xfSec, 3) * 1000L
                    "SMOOTH" -> maxOf(xfSec, 7).coerceAtMost(12) * 1000L
                    else -> xfSec * 1000L
                }
                val duration = player.duration
                val pos = player.currentPosition
                val remaining = if (duration > 0L) (duration - pos).coerceAtLeast(0L) else Long.MAX_VALUE
                val canCrossfade = gaplessOn &&
                    xfSec > 0 &&
                    !sleepEndOfTrackArmed &&
                    player.repeatMode != Player.REPEAT_MODE_ONE &&
                    player.hasNextMediaItem() &&
                    duration > xfMs * 2L + 3_000L

                if (!canCrossfade) {
                    if (isCrossfading || preparedNextMediaId != null) resetCrossfadeState(restoreVolume = true)
                    delay(200L)
                    continue
                }

                val forcedNextIdx = findPendingPlayNextIndex(player)
                val nextIdx = if (forcedNextIdx >= 0) forcedNextIdx else player.nextMediaItemIndex
                val nextItem = if (nextIdx in 0 until player.mediaItemCount) player.getMediaItemAt(nextIdx) else null
                if (nextItem == null) {
                    delay(200L)
                    continue
                }

                // Phase 1: Pre-buffer next item + asynchronously query AWS EC2 AutoMix Brain
                if (remaining <= xfMs + 10_000L && preparedNextMediaId != nextItem.mediaId) {
                    resetCrossfadeState(restoreVolume = true)
                    runCatching {
                        xf.volume = 0f
                        xf.setMediaItem(nextItem)
                        xf.prepare()
                        xf.playWhenReady = false
                        preparedNextMediaId = nextItem.mediaId
                    }
                    val curId = player.currentMediaItem?.mediaId.orEmpty()
                    val nextId = nextItem.mediaId
                    // Instant 0ms offline disk cache hit (works in flight mode on road trips!)
                    activeMixPlan = AutoMixClient.buildLocalPlan(this@PlaybackService, curId, nextId, xfSec, automixMode)
                    val curUri = player.currentMediaItem?.localConfiguration?.uri?.toString()
                    val nextUri = nextItem.localConfiguration?.uri?.toString()
                    mixPlanFetchJob?.cancel()
                    mixPlanFetchJob = serviceScope.launch {
                        AutoMixClient.analyzeIfNeeded(this@PlaybackService, curId, curUri, duration)
                        AutoMixClient.analyzeIfNeeded(this@PlaybackService, nextId, nextUri, 0L)
                        val plan = AutoMixClient.fetchMixPlan(this@PlaybackService, curId, nextId, xfSec)
                        if (!isCrossfading && !isHandingOffCrossfade && preparedNextMediaId == nextId && plan != null) {
                            activeMixPlan = plan
                            // Pre-seek xf while parked BEFORE crossfade starts (zero stutter at fade-in!)
                            if (!mixPlanAppliedStart && plan.nextStartMs > 0L) {
                                mixPlanAppliedStart = true
                                runCatching { crossfadePlayer?.seekTo(plan.nextStartMs) }
                            }
                        }
                    }
                }

                if (xf.playerError != null) {
                    resetCrossfadeState(restoreVolume = true)
                    delay(200L)
                    continue
                }

                // Phase 2: Smart AutoMix equal-power crossfade (silence trim + loudness match + adaptive duration)
                val xfReady = xf.playbackState == Player.STATE_READY && xf.playerError == null
                val mixPlan = activeMixPlan
                val effectiveXfMs = mixPlan?.fadeDurationMs?.coerceIn(2_000L, xfMs) ?: xfMs
                val outroEndMs = if (mixPlan != null && mixPlan.outroCueMs in (effectiveXfMs + 10_000L)..duration) {
                    mixPlan.outroCueMs
                } else duration
                val effectiveRemaining = (outroEndMs - pos).coerceAtLeast(0L)

                if (effectiveRemaining <= effectiveXfMs && preparedNextMediaId == nextItem.mediaId && xfReady) {
                    val startRatio = mixPlan?.startSpeedRatio ?: 1f
                    if (!isCrossfading) {
                        isCrossfading = true
                        if (!mixPlanAppliedStart && mixPlan != null && mixPlan.nextStartMs > 0L) {
                            mixPlanAppliedStart = true
                            runCatching { xf.seekTo(mixPlan.nextStartMs) }
                        }
                        runCatching {
                            xf.playbackParameters = if (startRatio != 1f) PlaybackParameters(startRatio) else PlaybackParameters.DEFAULT
                        }
                        runCatching { xf.play() }
                    }
                    val t = ((effectiveXfMs - effectiveRemaining).toFloat() / effectiveXfMs.toFloat()).coerceIn(0f, 1f)
                    val angle = t * (Math.PI / 2.0)
                    val gOut = mixPlan?.gainOut ?: 1f
                    val gIn = mixPlan?.gainIn ?: 1f
                    val masterSoft = softVolumeGain.coerceIn(0.018f, 1f)
                    // Smooth BPM tempo glide back to 1.0x across the crossfade (pitch-safe!)
                    if (startRatio != 1f) {
                        val curSpeed = (startRatio + (1f - startRatio) * t).coerceIn(0.88f, 1.12f)
                        runCatching { xf.playbackParameters = PlaybackParameters(curSpeed) }
                    }
                    player.volume = (cos(angle).toFloat() * gOut * masterSoft).coerceIn(0f, 1f)
                    xf.volume = (sin(angle).toFloat() * gIn * masterSoft).coerceIn(0f, 1f)
                    crossfadeProgress = t
                    crossfadeNextTitle = nextItem.mediaMetadata.title?.toString()?.takeIf { it.isNotBlank() }
                    crossfadeNextArtworkUrl = nextItem.mediaMetadata.artworkUri?.toString()
                    activeAutomixLabel = when (automixMode) {
                        "FAST" -> "Fast 3s"
                        "SMOOTH" -> "Smooth 7s"
                        else -> if (mixPlan?.vocalSafe == true) "Vocal-Safe" else "Auto"
                    }

                    if (t >= 0.98f || effectiveRemaining <= 140L) {
                        // V88 True Ping-Pong Dual-Player Swap:
                        // Never seek or restart Song 2! Let xf keep singing uninterrupted on its live
                        // AudioTrack while we copy the surrounding queue onto xf and promote xf to
                        // be the active MediaSession player. Zero seek, zero decoder flush, zero Bluetooth hiccup.
                        val targetG = gIn.coerceIn(0.68f, 1.0f)
                        isHandingOffCrossfade = true
                        try {
                            mixPlanFetchJob?.cancel()
                            mixPlanFetchJob = null
                            isCrossfading = false
                            preparedNextMediaId = null
                            activeMixPlan = null
                            mixPlanAppliedStart = false
                            val pendingId = pendingPlayNextQueueId
                            if (pendingId != null && nextItem.mediaId.endsWith("::$pendingId")) {
                                pendingPlayNextQueueId = null
                            }
                            crossfadeProgress = 0f
                            crossfadeNextTitle = null
                            crossfadeNextArtworkUrl = null
                            activeAutomixLabel = null
                            runCatching {
                                // 1. Finish fading outgoing Song 1 cleanly to silence while Song 2 stays untouched
                                player.volume = 0f
                                activeTrackGain = targetG.coerceIn(0.25f, 1f)
                                xf.playbackParameters = PlaybackParameters.DEFAULT
                                xf.volume = (activeTrackGain * softVolumeGain).coerceIn(0f, 1f)

                                // 2. Snapshot full queue around nextIdx and attach to xf WITHOUT interrupting index 0
                                val totalCount = player.mediaItemCount
                                val beforeItems = ArrayList<MediaItem>(nextIdx.coerceAtLeast(0))
                                for (i in 0 until nextIdx) {
                                    beforeItems.add(player.getMediaItemAt(i))
                                }
                                val afterCount = (totalCount - nextIdx - 1).coerceAtLeast(0)
                                val afterItems = ArrayList<MediaItem>(afterCount)
                                for (i in (nextIdx + 1) until totalCount) {
                                    afterItems.add(player.getMediaItemAt(i))
                                }
                                val prevShuffle = player.shuffleModeEnabled
                                val prevRepeat = player.repeatMode
                                val oldSessionId = player.audioSessionId

                                if (beforeItems.isNotEmpty()) {
                                    xf.addMediaItems(0, beforeItems)
                                }
                                if (afterItems.isNotEmpty()) {
                                    xf.addMediaItems(afterItems)
                                }
                                xf.shuffleModeEnabled = prevShuffle
                                xf.repeatMode = prevRepeat

                                // 3. Transfer listener & audio focus ownership BEFORE pausing old player
                                val listener = mainPlayerListener
                                if (listener != null) {
                                    player.removeListener(listener)
                                    xf.addListener(listener)
                                }
                                player.setAudioAttributes(sharedAudioAttributes, false)
                                xf.setAudioAttributes(sharedAudioAttributes, true)

                                // 4. Atomic Ping-Pong promotion (MediaSession + active refs)
                                exoPlayer = xf
                                crossfadePlayer = player
                                mediaSession?.let { session ->
                                    session.setPlayer(xf)
                                    session.setCustomLayout(buildCustomLayout(xf))
                                    onUpdateNotification(session, xf.isPlaying)
                                }

                                // 5. Re-bind external EQ (Poweramp) to new active audioSessionId if changed
                                if (PlayerSettingsPreferences.isExternalEqEnabled(this@PlaybackService)) {
                                    val newSessionId = xf.audioSessionId
                                    if (newSessionId > 0 && newSessionId != oldSessionId) {
                                        if (oldSessionId > 0) {
                                            AudioEffectSessionHelper.closeSession(this@PlaybackService, oldSessionId)
                                        }
                                        AudioEffectSessionHelper.openSession(this@PlaybackService, newSessionId)
                                        effectSessionOpened = true
                                    }
                                }

                                // 6. Quietly park old player as standby crossfade deck
                                player.pause()
                                player.stop()
                                player.clearMediaItems()
                                player.playbackParameters = PlaybackParameters.DEFAULT
                                player.volume = 0f
                            }
                        } finally {
                            isHandingOffCrossfade = false
                        }
                        delay(200L)
                        continue
                    }
                    delay(50L)
                } else {
                    if (isCrossfading) {
                        // User scrubbed back out of crossfade zone — keep monitor alive!
                        resetCrossfadeState(restoreVolume = true)
                    }
                    delay(150L)
                }
            }
        }
    }

    @OptIn(UnstableApi::class)
    override fun onDestroy() {
        isRunning = false
        sleepEndOfTrackArmed = false
        runCatching { com.minimalpulse.music.widget.PixelWidgetHub.setPlayingState(this, false) }
        serviceScope.cancel()
        runCatching { unregisterReceiver(softVolumeReceiver) }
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
        cancelCrossfade(restoreVolume = false)
        runCatching { crossfadePlayer?.release() }
        crossfadePlayer = null
        exoPlayer = null
        mediaSession = null
        runCatching { streamCache?.release() }
        streamCache = null
        super.onDestroy()
    }
}
