package com.minimalpulse.music.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.minimalpulse.music.data.remote.YouTubeInnerTubeClient
import com.minimalpulse.music.domain.model.PlayerUiState
import com.minimalpulse.music.domain.model.QueueItem
import com.minimalpulse.music.domain.model.RepeatMode
import com.minimalpulse.music.core.prefs.PlayHistoryEntry
import com.minimalpulse.music.core.prefs.PlayHistoryStore
import com.minimalpulse.music.core.prefs.PlayerSettingsPreferences
import com.minimalpulse.music.core.prefs.QueueStateStore
import com.minimalpulse.music.core.vibe.VibeEngine
import com.minimalpulse.music.domain.model.Track
import com.minimalpulse.music.widget.PixelMiniWidgetProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single source of truth connecting the UI to Media3 ExoPlayer and managing the live Queue
 * plus Sleep Timer with smooth 10-second linear volume fade-out.
 */
@Singleton
class QueueManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controller: MediaController? = null
    private var progressTickerJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var fadeJob: Job? = null
    private var resolvePlayJob: Job? = null
    private var playRequestSeq: Long = 0L

    private val _state = MutableStateFlow(PlayerUiState())
    private val _queueNotice = MutableStateFlow<Pair<Long, String>?>(null)
    val queueNotice: StateFlow<Pair<Long, String>?> = _queueNotice.asStateFlow()

    fun dismissQueueNotice() {
        _queueNotice.value = null
    }

    private fun emitQueueNotice(message: String) {
        _queueNotice.value = System.currentTimeMillis() to message
    }
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    private val _history = MutableStateFlow(PlayHistoryStore.load(context))
    val history: StateFlow<List<PlayHistoryEntry>> = _history.asStateFlow()

    fun reloadHistory() {
        _history.value = PlayHistoryStore.load(context)
    }

    private var lastRecordedTrackId: String? = null
    private var pendingPlayNextQueueId: String?
        get() = PlaybackService.pendingPlayNextQueueId
        set(value) { PlaybackService.pendingPlayNextQueueId = value }

    // FIFO queue IDs for user-queued songs sitting immediately after currentIndex (before the remaining playlist)
    private val priorityQueueIds = mutableListOf<String>()
    private var lastWidgetPushMs: Long = 0L
    private var lastWidgetPct: Int = -1
    private var lastWidgetPlaying: Boolean? = null
    private var lastWidgetTrackId: String? = null
    private var lastQueueSaveMs: Long = 0L
    private val autoSavedIds = mutableSetOf<String>()
    var onAutoOfflineTrigger: ((Track) -> Unit)? = null
    var onResolveStreamUrl: (suspend (Track, Boolean) -> String?)? = null
    var onTrackCompleted: ((Track) -> Unit)? = null
    var onTrackEarlySkipped: ((Track) -> Unit)? = null
    var onRequestAutoplayNext: (suspend (Track, Set<String>) -> Track?)? = null
    private val completedIds = mutableSetOf<String>()
    private val autoplayRequestedForTrackIds = mutableSetOf<String>()

    init {
        connectToService()
    }

    private fun connectToService() {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener(
            {
                runCatching { future.get() }.onSuccess { mediaController ->
                    controller = mediaController
                    mediaController.addListener(playerListener)
                    syncFromPlayer()
                }
            },
            ContextCompat.getMainExecutor(context)
        )
    }

    @Volatile
    private var lastAutoRetriedTrackId: String? = null

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _state.update { it.copy(isPlaying = isPlaying) }
            pushWidgetState(force = true)
            if (isPlaying) {
                lastAutoRetriedTrackId = null
                startProgressTicker()
            } else {
                stopProgressTicker()
                val curPos = controller?.currentPosition?.coerceAtLeast(0L) ?: _state.value.positionMs
                val qTracks = _state.value.queue.map { it.track }
                if (qTracks.isNotEmpty()) {
                    QueueStateStore.save(
                        context = context,
                        tracks = qTracks,
                        currentIndex = _state.value.currentIndex,
                        positionMs = curPos
                    )
                }
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _state.update {
                it.copy(
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    durationMs = controller?.duration?.coerceAtLeast(0L) ?: it.durationMs
                )
            }
            if (playbackState == Player.STATE_ENDED) {
                val curTrack = _state.value.currentTrack
                val curIdx = _state.value.currentIndex
                val qSize = _state.value.queue.size
                val isLastItem = qSize > 0 && !(controller?.hasNextMediaItem() ?: (curIdx < qSize - 1))
                if (curTrack != null && isLastItem && onRequestAutoplayNext != null &&
                    autoplayRequestedForTrackIds.add(curTrack.id)
                ) {
                    val existingIds = _state.value.queue.map { it.track.id }.toSet()
                    scope.launch {
                        val nextAuto = onRequestAutoplayNext?.invoke(curTrack, existingIds)
                        if (nextAuto != null) {
                            playTrack(nextAuto)
                        }
                    }
                }
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (_state.value.sleepEndOfTrack && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                controller?.pause()
                PlaybackService.sleepEndOfTrackArmed = false
                _state.update { it.copy(sleepEndOfTrack = false, sleepRemainingSec = 0) }
                emitQueueNotice("Sleep timer stopped playback")
            }
            syncCurrentIndex()
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _state.update { it.copy(shuffleEnabled = shuffleModeEnabled) }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _state.update { it.copy(repeatMode = repeatMode.toDomainRepeat()) }
        }

        override fun onPlayerError(error: PlaybackException) {
            val causeChain = generateSequence<Throwable>(error) { it.cause }.toList()
            val httpCode = causeChain
                .filterIsInstance<androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException>()
                .firstOrNull()?.responseCode
            val currentTrack = _state.value.currentTrack
            val player = controller
            val isRetryableHttp = httpCode in setOf(403, 408, 410, 416, 429, 500, 502, 503, 504)
            val isRetryableIo = error.errorCode in setOf(
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
                PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
                PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE,
                PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS
            )
            // Auto-refresh stream URL & resume same position on mid-song 5G+ drops / 403 / range errors
            if (
                currentTrack != null &&
                player != null &&
                (isRetryableHttp || isRetryableIo) &&
                lastAutoRetriedTrackId != currentTrack.id
            ) {
                lastAutoRetriedTrackId = currentTrack.id
                retryCurrentTrack()
                return
            }

            _state.update { it.copy(isBuffering = false) }
            val detail = when (httpCode) {
                451 -> "Blocked in region (451)"
                403 -> "Stream rejected (403)"
                null -> "Playback error — tap retry"
                else -> "Stream error (HTTP $httpCode)"
            }
            emitQueueNotice(detail)
        }
    }

    private fun currentTargetVolume(): Float =
        PlayerSettingsPreferences.getEffectiveVolumeMultiplier(context).coerceIn(0.01f, 1f)

    fun setSleepTimerEndOfTrack() {
        sleepTimerJob?.cancel()
        controller?.volume = currentTargetVolume()
        PlaybackService.sleepEndOfTrackArmed = true
        _state.update { it.copy(sleepRemainingSec = 0, sleepEndOfTrack = true) }
        emitQueueNotice("Sleep timer: End of track")
    }

    fun setSleepTimerMinutes(minutes: Int) {
        sleepTimerJob?.cancel()
        val restoreVol = currentTargetVolume()
        controller?.volume = restoreVol
        if (minutes <= 0) {
            PlaybackService.sleepEndOfTrackArmed = false
            _state.update { it.copy(sleepRemainingSec = 0, sleepEndOfTrack = false) }
            return
        }
        var remaining = minutes * 60
        PlaybackService.sleepEndOfTrackArmed = false
        _state.update { it.copy(sleepRemainingSec = remaining, sleepEndOfTrack = false) }
        sleepTimerJob = scope.launch {
            while (remaining > 0) {
                delay(1000L)
                remaining -= 1
                _state.update { it.copy(sleepRemainingSec = remaining) }
                if (remaining in 1..10) {
                    val baseVol = currentTargetVolume()
                    controller?.volume = (baseVol * (remaining / 10f)).coerceIn(0.005f, baseVol)
                }
            }
            controller?.pause()
            controller?.volume = currentTargetVolume()
            _state.update { it.copy(sleepRemainingSec = 0) }
        }
    }

    fun playTrack(track: Track, newQueue: List<Track>? = null) {
        val player = controller ?: return
        pendingPlayNextQueueId = null
        priorityQueueIds.clear()
        val vibeFp = VibeEngine.setAnchor(track)
        if (contextList.isNullOrEmpty() || contextList.size <= 1) {
            com.minimalpulse.music.ui.components.PixelToastManager.show(
                message = vibeFp.pillLabel,
                kind = com.minimalpulse.music.ui.components.PixelToastKind.INFO,
                durationMs = 2000L
            )
        }
        val sourceList = newQueue?.takeIf { it.isNotEmpty() } ?: listOf(track)
        val reqId = ++playRequestSeq
        resolvePlayJob?.cancel()

        val needsResolve = !track.isLocal && !track.isDownloaded && track.streamUrl.startsWith("yt://")
        if (needsResolve && onResolveStreamUrl != null) {
            _state.update { it.copy(isBuffering = true) }
            resolvePlayJob = scope.launch {
                val resolvedUrl = onResolveStreamUrl?.invoke(track, false)
                if (reqId != playRequestSeq) return@launch
                if (resolvedUrl.isNullOrBlank()) {
                    _state.update { it.copy(isBuffering = false) }
                    val err = YouTubeInnerTubeClient.lastResolveError
                    val msg = if (!err.isNullOrBlank()) "YT error: $err" else "Unable to load YT Music stream"
                    com.minimalpulse.music.ui.components.PixelToastManager.show(
                        message = if (msg == "Added to Up Next") "Up Next" else msg,
                        kind = com.minimalpulse.music.ui.components.PixelToastKind.QUEUE
                    )
                    return@launch
                }
                // Keep canonical yt:// inside QueueItem/Track so auto-offline & persistence never store expiring URLs
                startQueuePlayback(player, track, sourceList, overrideStreamUrl = resolvedUrl)
            }
            return
        }

        startQueuePlayback(player, track, sourceList, overrideStreamUrl = null)
    }

    private fun startQueuePlayback(
        player: MediaController,
        track: Track,
        sourceList: List<Track>,
        overrideStreamUrl: String?
    ) {
        val queueItems = sourceList.map { QueueItem(queueId = UUID.randomUUID().toString(), track = it) }
        val startIndex = sourceList.indexOfFirst { it.id == track.id }.coerceAtLeast(0)

        _state.update {
            it.copy(
                queue = queueItems,
                currentIndex = startIndex,
                currentTrack = queueItems[startIndex].track,
                positionMs = 0L,
                durationMs = 0L
            )
        }

        val mediaItems = queueItems.mapIndexed { idx, item ->
            val mediaTrack = if (idx == startIndex && !overrideStreamUrl.isNullOrBlank()) {
                item.track.copy(streamUrl = overrideStreamUrl)
            } else {
                item.track
            }
            mediaTrack.toMediaItem(item.queueId)
        }
        // Always honor the exact order passed by the caller (sorted playlist or pre-shuffled pool)
        if (player.shuffleModeEnabled && sourceList.size > 1) {
            player.shuffleModeEnabled = false
        }
        player.setMediaItems(mediaItems, startIndex, 0L)
        player.prepare()
        player.play()
    }


    fun retryCurrentTrack() {
        val player = controller ?: return
        val snapshot = _state.value
        val curTrack = snapshot.currentTrack ?: return
        val curIdx = snapshot.currentIndex.coerceIn(0, (snapshot.queue.size - 1).coerceAtLeast(0))
        val curItem = snapshot.queue.getOrNull(curIdx) ?: return
        val resumePos = player.currentPosition.coerceAtLeast(0L)
        val reqId = ++playRequestSeq
        resolvePlayJob?.cancel()

        val needsResolve = !curTrack.isLocal && !curTrack.isDownloaded && curTrack.streamUrl.startsWith("yt://")
        _state.update { it.copy(isBuffering = true) }

        if (needsResolve && onResolveStreamUrl != null) {
            resolvePlayJob = scope.launch {
                val freshUrl = onResolveStreamUrl?.invoke(curTrack, true)
                if (reqId != playRequestSeq) return@launch
                if (freshUrl.isNullOrBlank()) {
                    _state.update { it.copy(isBuffering = false) }
                    emitQueueNotice("Stream error — tap retry")
                    return@launch
                }
                val freshMediaItem = curTrack.copy(streamUrl = freshUrl).toMediaItem(curItem.queueId)
                if (curIdx < player.mediaItemCount) {
                    player.replaceMediaItem(curIdx, freshMediaItem)
                } else {
                    player.setMediaItem(freshMediaItem)
                }
                player.seekTo(curIdx, resumePos)
                player.prepare()
                player.play()
            }
            return
        }

        player.seekTo(curIdx, resumePos)
        player.prepare()
        player.play()
    }

    fun playNext(track: Track) {
        val player = controller ?: return
        val currentQueue = _state.value.queue
        if (currentQueue.isEmpty()) {
            playTrack(track)
            return
        }
        val liveCurrentIdx = player.currentMediaItemIndex.takeIf { it in currentQueue.indices }
            ?: _state.value.currentIndex.coerceIn(0, currentQueue.lastIndex)
        val currentItem = currentQueue.getOrNull(liveCurrentIdx)
        if (currentItem?.track?.id == track.id) {
            emitQueueNotice("Already playing")
            return
        }

        val existingIdx = currentQueue.indexOfFirst { it.track.id == track.id }
        val updated = currentQueue.toMutableList()
        val targetItem: QueueItem
        if (existingIdx >= 0 && existingIdx != liveCurrentIdx) {
            targetItem = updated.removeAt(existingIdx)
            val adjustedCurrent = if (existingIdx < liveCurrentIdx) liveCurrentIdx - 1 else liveCurrentIdx
            val insertIndex = (adjustedCurrent + 1).coerceIn(0, updated.size)
            updated.add(insertIndex, targetItem)
            if (existingIdx < player.mediaItemCount) {
                val safeDest = insertIndex.coerceIn(0, (player.mediaItemCount - 1).coerceAtLeast(0))
                player.moveMediaItem(existingIdx, safeDest)
            }
        } else {
            targetItem = QueueItem(queueId = UUID.randomUUID().toString(), track = track)
            val insertIndex = (liveCurrentIdx + 1).coerceIn(0, updated.size)
            updated.add(insertIndex, targetItem)
            player.addMediaItem(insertIndex, track.toMediaItem(targetItem.queueId))
        }

        priorityQueueIds.remove(targetItem.queueId)
        priorityQueueIds.add(0, targetItem.queueId)
        pendingPlayNextQueueId = targetItem.queueId
        _state.update {
            it.copy(
                queue = updated,
                currentIndex = player.currentMediaItemIndex.takeIf { idx -> idx in updated.indices } ?: liveCurrentIdx
            )
        }
        emitQueueNotice("Playing next")
    }

    fun addToQueue(track: Track) {
        val player = controller ?: return
        val currentQueue = _state.value.queue
        if (currentQueue.isEmpty()) {
            playTrack(track)
            return
        }
        val liveCurrentIdx = player.currentMediaItemIndex.takeIf { it in currentQueue.indices }
            ?: _state.value.currentIndex.coerceIn(0, currentQueue.lastIndex)
        if (currentQueue.getOrNull(liveCurrentIdx)?.track?.id == track.id) {
            emitQueueNotice("Already playing")
            return
        }

        // Remove stale priority IDs that are no longer ahead of the current track
        val aheadIds = currentQueue.drop(liveCurrentIdx + 1).map { it.queueId }.toSet()
        priorityQueueIds.retainAll(aheadIds)

        val updated = currentQueue.toMutableList()
        val lastPriorityIdx = priorityQueueIds
            .mapNotNull { pid -> updated.indexOfFirst { it.queueId == pid }.takeIf { it > liveCurrentIdx } }
            .maxOrNull()
        val baseInsertIdx = (lastPriorityIdx?.plus(1) ?: (liveCurrentIdx + 1)).coerceIn(0, updated.size)

        val existingIdx = updated.indexOfFirst { it.track.id == track.id }
        val targetItem: QueueItem
        if (existingIdx >= 0 && existingIdx != liveCurrentIdx) {
            targetItem = updated.removeAt(existingIdx)
            val adjInsert = (if (existingIdx < baseInsertIdx) baseInsertIdx - 1 else baseInsertIdx)
                .coerceIn(0, updated.size)
            updated.add(adjInsert, targetItem)
            if (existingIdx < player.mediaItemCount) {
                val safeDest = adjInsert.coerceIn(0, (player.mediaItemCount - 1).coerceAtLeast(0))
                player.moveMediaItem(existingIdx, safeDest)
            }
        } else {
            targetItem = QueueItem(queueId = UUID.randomUUID().toString(), track = track)
            updated.add(baseInsertIdx, targetItem)
            player.addMediaItem(baseInsertIdx, track.toMediaItem(targetItem.queueId))
        }

        priorityQueueIds.remove(targetItem.queueId)
        priorityQueueIds.add(targetItem.queueId)
        _state.update {
            it.copy(
                queue = updated,
                currentIndex = player.currentMediaItemIndex.takeIf { idx -> idx in updated.indices } ?: liveCurrentIdx
            )
        }
        emitQueueNotice("Added to Up Next")
    }

    fun playQueueIndex(index: Int) {
        val player = controller ?: return
        pendingPlayNextQueueId = null
        val targetId = _state.value.queue.getOrNull(index)?.queueId
        if (targetId != null) {
            priorityQueueIds.remove(targetId)
        }
        val queue = _state.value.queue
        if (index !in queue.indices) return
        player.seekToDefaultPosition(index)
        player.prepare()
        player.play()
        _state.update {
            it.copy(currentIndex = index, currentTrack = queue[index].track)
        }
    }

    fun removeFromQueue(index: Int) {
        val player = controller ?: return
        val currentQueue = _state.value.queue.toMutableList()
        if (index !in currentQueue.indices) return

        val removed = currentQueue.removeAt(index)
        priorityQueueIds.remove(removed.queueId)
        player.removeMediaItem(index)

        val newIndex = if (currentQueue.isEmpty()) -1 else player.currentMediaItemIndex
            .coerceIn(0, currentQueue.lastIndex)
        _state.update {
            it.copy(
                queue = currentQueue,
                currentIndex = newIndex,
                currentTrack = currentQueue.getOrNull(newIndex)?.track
            )
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val player = controller ?: return
        val currentQueue = _state.value.queue.toMutableList()
        if (fromIndex !in currentQueue.indices || toIndex !in currentQueue.indices) return
        if (fromIndex == toIndex) return

        val moved = currentQueue.removeAt(fromIndex)
        currentQueue.add(toIndex, moved)
        player.moveMediaItem(fromIndex, toIndex)
        if (pendingPlayNextQueueId == moved.queueId || fromIndex == _state.value.currentIndex + 1 || toIndex == _state.value.currentIndex + 1) {
            pendingPlayNextQueueId = null
        }

        _state.update {
            it.copy(
                queue = currentQueue,
                currentIndex = player.currentMediaItemIndex
            )
        }
    }

    fun clearQueue(keepCurrent: Boolean = true) {
        val player = controller ?: return
        val snapshotQueue = _state.value.queue.toList()
        val snapshotIdx = _state.value.currentIndex
        val snapshotPosMs = player.currentPosition.coerceAtLeast(0L)
        pendingPlayNextQueueId = null
        priorityQueueIds.clear()
        if (keepCurrent && _state.value.currentTrack != null) {
            val currentIdx = _state.value.currentIndex
            val currentItem = _state.value.queue.getOrNull(currentIdx) ?: return
            for (i in _state.value.queue.lastIndex downTo 0) {
                if (i != currentIdx) player.removeMediaItem(i)
            }
            _state.update { it.copy(queue = listOf(currentItem), currentIndex = 0) }
            if (snapshotQueue.size > 1) {
                com.minimalpulse.music.ui.components.PixelToastManager.show(
                    message = "Cleared",
                    kind = com.minimalpulse.music.ui.components.PixelToastKind.QUEUE,
                    durationMs = 3400L,
                    undoLabel = "Undo",
                    onUndo = { restoreQueueSnapshot(snapshotQueue, snapshotIdx, snapshotPosMs) }
                )
            }
        } else {
            player.clearMediaItems()
            _state.update { PlayerUiState() }
        }
    }

    private fun restoreQueueSnapshot(snapshot: List<QueueItem>, restoreIdx: Int, restorePosMs: Long) {
        val player = controller ?: return
        if (snapshot.isEmpty()) return
        val safeIdx = restoreIdx.coerceIn(0, snapshot.lastIndex)
        val wasPlaying = player.isPlaying
        player.setMediaItems(snapshot.map { it.track.toMediaItem(it.queueId) }, safeIdx, restorePosMs)
        player.prepare()
        if (wasPlaying) player.play()
        _state.update {
            it.copy(
                queue = snapshot,
                currentIndex = safeIdx,
                currentTrack = snapshot[safeIdx].track,
                positionMs = restorePosMs
            )
        }
    }

    fun togglePlayPause() {
        val player = controller ?: return
        fadeJob?.cancel()
        val targetVol = currentTargetVolume()
        if (player.isPlaying) {
            if (player.volume < targetVol * 0.98f) {
                player.pause()
                player.volume = targetVol
                return
            }
            fadeJob = scope.launch {
                for (step in 4 downTo 1) {
                    player.volume = (targetVol * (step / 5f)).coerceIn(0.005f, targetVol)
                    delay(40L)
                }
                player.pause()
                player.volume = targetVol
            }
        } else {
            if (player.playbackState == Player.STATE_IDLE && _state.value.currentTrack != null) {
                retryCurrentTrack()
                return
            }
            player.volume = (targetVol * 0.15f).coerceIn(0.005f, targetVol)
            player.play()
            fadeJob = scope.launch {
                for (step in 2..5) {
                    player.volume = (targetVol * (step / 5f)).coerceIn(0.005f, targetVol)
                    delay(45L)
                }
                player.volume = targetVol
            }
        }
    }

    fun seekTo(positionMs: Long) {
        val player = controller ?: return
        player.seekTo(positionMs.coerceAtLeast(0L))
        _state.update { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun skipNext() {
        val player = controller
        val cur = _state.value.currentTrack
        if (player != null && cur != null && player.currentPosition in 1L..24_999L) {
            VibeEngine.penalizeSkippedArtist(cur)
            onTrackEarlySkipped?.invoke(cur)
        }
        val nextId = pendingPlayNextQueueId
        if (player != null && nextId != null) {
            val targetIdx = _state.value.queue.indexOfFirst { it.queueId == nextId }
            pendingPlayNextQueueId = null
            if (targetIdx in 0 until player.mediaItemCount) {
                player.seekToDefaultPosition(targetIdx)
                player.prepare()
                player.play()
                return
            }
        }
        player?.seekToNextMediaItem()
    }

    fun skipPrevious() {
        val player = controller ?: return
        if (player.currentPosition > 3000L) {
            player.seekTo(0L)
        } else {
            player.seekToPreviousMediaItem()
        }
    }

    fun toggleShuffle() {
        val player = controller ?: return
        player.shuffleModeEnabled = !player.shuffleModeEnabled
    }

    fun cycleRepeatMode() {
        val player = controller ?: return
        player.repeatMode = when (player.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    private fun syncFromPlayer() {
        val player = controller ?: return
        _state.update {
            it.copy(
                isPlaying = player.isPlaying,
                positionMs = player.currentPosition.coerceAtLeast(0L),
                durationMs = player.duration.coerceAtLeast(0L),
                shuffleEnabled = player.shuffleModeEnabled,
                repeatMode = player.repeatMode.toDomainRepeat()
            )
        }
        if (player.mediaItemCount == 0) {
            restoreQueueIfEmpty()
        } else if (_state.value.queue.isEmpty()) {
            val rebuilt = (0 until player.mediaItemCount).map { i ->
                val item = player.getMediaItemAt(i)
                val rawId = item.mediaId.substringBefore("::")
                val qId = item.mediaId.substringAfter("::", java.util.UUID.randomUUID().toString())
                val meta = item.mediaMetadata
                QueueItem(
                    queueId = qId,
                    track = Track(
                        id = rawId,
                        title = meta.title?.toString().orEmpty().ifBlank { "Track" },
                        artist = meta.artist?.toString().orEmpty(),
                        album = meta.albumTitle?.toString().orEmpty(),
                        artworkUrl = meta.artworkUri?.toString(),
                        streamUrl = item.localConfiguration?.uri?.toString().orEmpty()
                    )
                )
            }
            if (rebuilt.isNotEmpty()) {
                val curIdx = player.currentMediaItemIndex.coerceIn(0, rebuilt.lastIndex)
                _state.update {
                    it.copy(
                        queue = rebuilt,
                        currentIndex = curIdx,
                        currentTrack = rebuilt[curIdx].track
                    )
                }
            }
        }
        if (player.isPlaying) startProgressTicker()
        pushWidgetState(force = true)
    }

    private fun syncCurrentIndex() {
        val player = controller ?: return
        val liveCount = player.mediaItemCount
        if (liveCount > 0 && _state.value.queue.size != liveCount) {
            // Re-sync UI queue verbatim from ExoPlayer timeline to guarantee zero drift
            val rebuilt = (0 until liveCount).map { i ->
                val item = player.getMediaItemAt(i)
                val rawId = item.mediaId.substringBefore("::")
                val existing = _state.value.queue.firstOrNull { it.track.id == rawId }
                val qId = item.mediaId.substringAfter("::", existing?.queueId ?: UUID.randomUUID().toString())
                val meta = item.mediaMetadata
                QueueItem(
                    queueId = qId,
                    track = existing?.track ?: Track(
                        id = rawId,
                        title = meta.title?.toString().orEmpty().ifBlank { "Track" },
                        artist = meta.artist?.toString().orEmpty(),
                        album = meta.albumTitle?.toString().orEmpty(),
                        artworkUrl = meta.artworkUri?.toString(),
                        streamUrl = item.localConfiguration?.uri?.toString().orEmpty()
                    )
                )
            }
            val safeIdx = player.currentMediaItemIndex.coerceIn(0, rebuilt.lastIndex)
            _state.update {
                it.copy(
                    queue = rebuilt,
                    currentIndex = safeIdx,
                    currentTrack = rebuilt[safeIdx].track
                )
            }
        }
        val idx = player.currentMediaItemIndex
        val currentQueueItem = _state.value.queue.getOrNull(idx)
        if (currentQueueItem != null) {
            priorityQueueIds.remove(currentQueueItem.queueId)
        }
        if (currentQueueItem?.queueId == pendingPlayNextQueueId) {
            pendingPlayNextQueueId = null
        }
        val track = currentQueueItem?.track
        _state.update {
            val changed = track != null && track.id != it.currentTrack?.id
            it.copy(
                currentIndex = idx,
                currentTrack = track ?: it.currentTrack,
                positionMs = if (changed) 0L else it.positionMs,
                durationMs = if (changed) 0L else player.duration.coerceAtLeast(0L)
            )
        }
        if (track != null && track.id != lastRecordedTrackId) {
            lastRecordedTrackId = track.id
            _history.value = PlayHistoryStore.recordPlay(context, track)
        }
        pushWidgetState(force = true)
    }

    private fun startProgressTicker() {
        progressTickerJob?.cancel()
        progressTickerJob = scope.launch {
            while (true) {
                val player = controller
                if (player != null) {
                    _state.update {
                        it.copy(
                            positionMs = player.currentPosition.coerceAtLeast(0L),
                            durationMs = player.duration.coerceAtLeast(0L),
                            crossfadeProgress = PlaybackService.crossfadeProgress,
                            crossfadeNextTitle = PlaybackService.crossfadeNextTitle,
                            crossfadeNextArtworkUrl = PlaybackService.crossfadeNextArtworkUrl
                        )
                    }
                    pushWidgetState(force = false)
                    val curTrack = _state.value.currentTrack
                    val curPos = player.currentPosition.coerceAtLeast(0L)
                    // Killer feature: Auto-save online song offline after 30s of playback
                    if (curTrack != null && !curTrack.isLocal && !curTrack.isDownloaded &&
                        curPos >= 30_000L && autoSavedIds.add(curTrack.id)
                    ) {
                        onAutoOfflineTrigger?.invoke(curTrack)
                    }
                    val curDur = player.duration.coerceAtLeast(0L)
                    // Taste brain: positive signal when user listens >= 80%
                    if (curTrack != null && curDur >= 20_000L &&
                        curPos >= (curDur * 0.80).toLong() && completedIds.add(curTrack.id)
                    ) {
                        onTrackCompleted?.invoke(curTrack)
                    }
                    // V73 Session Lookahead Buffer: keep 2 upcoming Autoplay tracks ready so 1-2 hr sessions never stop!
                    val remainingMs = if (curDur > 0L) (curDur - curPos).coerceAtLeast(0L) else Long.MAX_VALUE
                    val curIdx = _state.value.currentIndex
                    val upNextCount = (_state.value.queue.size - 1 - curIdx).coerceAtLeast(0)
                    val shouldTopUpLookahead = upNextCount < 2 &&
                        curTrack != null &&
                        !_state.value.sleepEndOfTrack &&
                        onRequestAutoplayNext != null &&
                        autoplayRequestedForTrackIds.add("buf_${curTrack.id}_$upNextCount")
                    if (shouldTopUpLookahead && curTrack != null && (remainingMs in 1_000L..45_000L || upNextCount == 0)) {
                        val existingIds = _state.value.queue.map { it.track.id }.toSet()
                        val seedForNext = _state.value.queue.lastOrNull()?.track ?: curTrack
                        scope.launch {
                            val nextAuto = onRequestAutoplayNext?.invoke(seedForNext, existingIds)
                            if (nextAuto != null) {
                                val alreadyInQueue = _state.value.queue.any { it.track.id == nextAuto.id }
                                if (!alreadyInQueue) {
                                    val qItem = QueueItem(queueId = UUID.randomUUID().toString(), track = nextAuto)
                                    _state.update { st -> st.copy(queue = st.queue + qItem) }
                                    player.addMediaItem(nextAuto.toMediaItem(qItem.queueId))
                                }
                            }
                        }
                    }
                    // Persist queue & exact position every ~5s
                    val nowMs = System.currentTimeMillis()
                    if (nowMs - lastQueueSaveMs >= 5_000L) {
                        lastQueueSaveMs = nowMs
                        QueueStateStore.save(
                            context = context,
                            tracks = _state.value.queue.map { it.track },
                            currentIndex = _state.value.currentIndex,
                            positionMs = curPos
                        )
                    }
                }
                delay(250L)
            }
        }
    }

    private fun stopProgressTicker() {
        progressTickerJob?.cancel()
        progressTickerJob = null
    }

    private fun restoreQueueIfEmpty() {
        val player = controller ?: return
        if (player.mediaItemCount > 0) return
        val saved = QueueStateStore.load(context) ?: return
        val tracks = saved.tracks.map { it.toDomain() }
        if (tracks.isEmpty()) return
        val items = tracks.map { QueueItem(queueId = UUID.randomUUID().toString(), track = it) }
        val startIdx = saved.currentIndex.coerceIn(0, tracks.lastIndex)
        player.setMediaItems(items.map { it.track.toMediaItem(it.queueId) }, startIdx, saved.positionMs)
        player.prepare()
        _state.update {
            it.copy(
                queue = items,
                currentIndex = startIdx,
                currentTrack = tracks[startIdx],
                positionMs = saved.positionMs
            )
        }
    }

    private fun pushWidgetState(force: Boolean) {
        val snapshot = _state.value
        val track = snapshot.currentTrack ?: return
        val pct = (snapshot.progress * 100f).toInt().coerceIn(0, 100)
        val now = System.currentTimeMillis()
        val changed = track.id != lastWidgetTrackId || snapshot.isPlaying != lastWidgetPlaying
        val pctDelta = kotlin.math.abs(pct - lastWidgetPct)
        if (!force && !changed && (now - lastWidgetPushMs < 5000L || pctDelta < 3)) {
            return
        }
        lastWidgetPushMs = now
        lastWidgetPct = pct
        lastWidgetPlaying = snapshot.isPlaying
        lastWidgetTrackId = track.id
        PixelMiniWidgetProvider.updateAllWidgets(
            context = context,
            title = track.title,
            artist = track.artist,
            artworkUrl = track.artworkUrl,
            isPlaying = snapshot.isPlaying,
            progressPercent = pct,
            positionMs = snapshot.positionMs,
            durationMs = snapshot.durationMs.takeIf { it > 0L } ?: track.durationMs,
            isOffline = track.isLocal || track.isDownloaded
        )
    }

    private fun Track.toMediaItem(queueId: String): MediaItem {
        val rawUri = playableUri
        val uri = if (rawUri.startsWith("/")) {
            Uri.fromFile(File(rawUri))
        } else {
            Uri.parse(rawUri)
        }
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setArtworkUri(artworkUrl?.let(Uri::parse))
            .build()

        return MediaItem.Builder()
            .setMediaId("$id::$queueId")
            .setUri(uri)
            .setMediaMetadata(metadata)
            .build()
    }

    private fun Int.toDomainRepeat(): RepeatMode = when (this) {
        Player.REPEAT_MODE_ALL -> RepeatMode.ALL
        Player.REPEAT_MODE_ONE -> RepeatMode.ONE
        else -> RepeatMode.OFF
    }
}
