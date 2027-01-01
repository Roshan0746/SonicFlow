package com.minimalpulse.music.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.minimalpulse.music.domain.model.QueueItem
import com.minimalpulse.music.domain.model.RepeatMode
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import com.minimalpulse.music.domain.model.Track
import com.minimalpulse.music.ui.theme.PixelShapes
import kotlin.math.abs

private data class IndexedQueueEntry(
    val originalIndex: Int,
    val item: QueueItem
)

/**
 * Systematic Pixel M3 Expressive Queue sheet with locked 120Hz local-state drag-to-reorder:
 * - Zero ExoPlayer IPC during drag (commits once on release for zero jank)
 * - Measures real rendered row height via onSizeChanged
 * - Pinned "Now Playing" hero card & always-on smart deduplication (±8s, artist-order tolerant)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueBottomSheet(
    queue: List<QueueItem>,
    currentIndex: Int,
    isPlaying: Boolean = true,
    repeatMode: RepeatMode = RepeatMode.OFF,
    onCycleRepeat: () -> Unit = {},
    onDismiss: () -> Unit,
    onSelectIndex: (Int) -> Unit,
    onMoveItem: (Int, Int) -> Unit,
    onRemoveIndex: (Int) -> Unit,
    onClearQueue: () -> Unit
) {
    val listState = rememberLazyListState()
    val haptics = LocalHapticFeedback.current
    val context = LocalContext.current
    val fallbackRowHeightPx = with(LocalDensity.current) { 74.dp.toPx() }
    var measuredRowHeightPx by remember { mutableFloatStateOf(fallbackRowHeightPx) }

    val currentEntry = queue.getOrNull(currentIndex)

    // Industry-grade playback-order UP NEXT list:
    // Shows queue[currentIndex + 1 .. lastIndex] FIRST so item #1 matches Next (>>|).
    // When Repeat All is active, wraps around to queue[0 until currentIndex] at the bottom.
    val computedUpNext = remember(queue, currentIndex, repeatMode) {
        val safeCurrent = if (currentIndex in queue.indices) currentIndex else -1
        val orderedIndices = buildList {
            if (safeCurrent >= 0) {
                for (i in (safeCurrent + 1)..queue.lastIndex) add(i)
                if (repeatMode == RepeatMode.ALL) {
                    for (i in 0 until safeCurrent) add(i)
                }
            } else {
                for (i in queue.indices) add(i)
            }
        }
        val accepted = mutableListOf<Track>()
        currentEntry?.let { accepted.add(it.track) }
        buildList {
            orderedIndices.forEach { idx ->
                val item = queue[idx]
                val key = dedupKey(item.track)
                val isDup = accepted.any { existing ->
                    dedupKey(existing) == key && (
                        existing.durationMs <= 0L || item.track.durationMs <= 0L ||
                            abs(existing.durationMs - item.track.durationMs) <= 8_000L
                    )
                }
                if (!isDup) {
                    accepted.add(item.track)
                    add(IndexedQueueEntry(originalIndex = idx, item = item))
                }
            }
        }
    }

    // Local list mutated strictly during drag at 120Hz without hitting ExoPlayer IPC per frame
    val localEntries = remember { mutableStateListOf<IndexedQueueEntry>() }
    var draggingQueueId by remember { mutableStateOf<String?>(null) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var dragStartOriginalIndex by remember { mutableIntStateOf(-1) }
    var dragTargetOriginalIndex by remember { mutableIntStateOf(-1) }

    LaunchedEffect(computedUpNext, draggingQueueId) {
        if (draggingQueueId == null) {
            localEntries.clear()
            localEntries.addAll(computedUpNext)
        }
    }

    InWindowBottomSheet(
        onDismiss = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(top = 10.dp, bottom = 16.dp)
        ) {
            // Clean Header: Queue title + count + Repeat & Clear controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Queue",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${localEntries.size} songs up next",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val repeatActive = repeatMode != RepeatMode.OFF
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(
                                if (repeatActive) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surfaceVariant
                            )
                            .bouncyPress(
                                scale = 0.92f,
                                haptic = HapticFeedbackType.TextHandleMove,
                                onClick = onCycleRepeat
                            )
                            .padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            contentDescription = "Repeat",
                            tint = if (repeatActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = when (repeatMode) {
                                RepeatMode.OFF -> "Off"
                                RepeatMode.ALL -> "All"
                                RepeatMode.ONE -> "1"
                            },
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (repeatActive) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (queue.size > 1) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .bouncyPress(
                                    scale = 0.92f,
                                    haptic = HapticFeedbackType.TextHandleMove,
                                    onClick = onClearQueue
                                )
                                .padding(horizontal = 14.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = "Clear",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Pinned Now Playing Hero Card
            if (currentEntry != null) {
                Text(
                    text = "NOW PLAYING",
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.9.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, bottom = 8.dp)
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(PixelShapes.Card)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(PixelShapes.CardArt)
                            .background(MaterialTheme.colorScheme.surface),
                        contentAlignment = Alignment.Center
                    ) {
                        val art = currentEntry.track.artworkUrl
                        if (!art.isNullOrBlank()) {
                            AsyncImage(
                                model = remember(art) {
                                    ImageRequest.Builder(context)
                                        .data(art)
                                        .crossfade(220)
                                        .build()
                                },
                                contentDescription = currentEntry.track.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = 0.36f)),
                            contentAlignment = Alignment.Center
                        ) {
                            ExpressiveEqBars(
                                isPlaying = isPlaying,
                                color = Color.White,
                                barWidth = 3.dp,
                                barSpacing = 2.5.dp,
                                maxHeight = 16.dp
                            )
                        }
                    }

                    Spacer(Modifier.width(12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentEntry.track.title,
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = currentEntry.track.artist,
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = sourceLabel(currentEntry.track),
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.Black.copy(alpha = 0.14f))
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                            if (currentEntry.track.durationMs > 0L) {
                                Text(
                                    text = formatQueueDuration(currentEntry.track.durationMs),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
            }

            // Up Next Section with Locked 120Hz Local-State Drag-to-Reorder
            if (localEntries.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(PixelShapes.MediumCard)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(vertical = 28.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (currentEntry == null) "Your queue is empty" else "No more songs in queue",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 4.dp, end = 4.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "UP NEXT • ${localEntries.size} SONGS",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.9.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Drag ≡ to sort",
                        fontSize = 10.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                    )
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(PixelShapes.Card)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(vertical = 4.dp)
                ) {
                    itemsIndexed(
                        items = localEntries,
                        key = { _, entry -> entry.item.queueId }, contentType = { _, _ -> "queueTrack" }
                    ) { _, entry ->
                        val track = entry.item.track
                        val isDragging = draggingQueueId == entry.item.queueId
                        val liftScaleState = animateFloatAsState(
                            targetValue = if (isDragging) 1.03f else 1f,
                            animationSpec = spring(dampingRatio = 1.0f, stiffness = Spring.StiffnessMedium),
                            label = "queueDragScale"
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .onSizeChanged { size ->
                                    if (size.height > 0 && !isDragging) {
                                        measuredRowHeightPx = size.height.toFloat()
                                    }
                                }
                                .zIndex(if (isDragging) 2f else 0f)
                                .then(
                                    if (isDragging) Modifier
                                    else Modifier.animateItem(
                                        fadeInSpec = tween(180),
                                        placementSpec = spring(0.82f, Spring.StiffnessMediumLow),
                                        fadeOutSpec = tween(120)
                                    )
                                )
                                .graphicsLayer {
                                    translationY = if (isDragging) dragOffsetY else 0f
                                    val s = liftScaleState.value
                                    scaleX = s
                                    scaleY = s
                                }
                                .then(
                                    if (isDragging) {
                                        Modifier
                                            .shadow(10.dp, PixelShapes.DragRow)
                                            .clip(PixelShapes.DragRow)
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                    } else {
                                        Modifier
                                    }
                                )
                                .clickable { onSelectIndex(entry.originalIndex) }
                                .padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .pointerInput(entry.item.queueId) {
                                        detectDragGestures(
                                            onDragStart = {
                                                draggingQueueId = entry.item.queueId
                                                dragOffsetY = 0f
                                                dragStartOriginalIndex = entry.originalIndex
                                                dragTargetOriginalIndex = entry.originalIndex
                                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                            },
                                            onDragEnd = {
                                                val fromIdx = dragStartOriginalIndex
                                                val toIdx = dragTargetOriginalIndex
                                                draggingQueueId = null
                                                dragOffsetY = 0f
                                                dragStartOriginalIndex = -1
                                                dragTargetOriginalIndex = -1
                                                if (fromIdx >= 0 && toIdx >= 0 && fromIdx != toIdx) {
                                                    onMoveItem(fromIdx, toIdx)
                                                }
                                            },
                                            onDragCancel = {
                                                draggingQueueId = null
                                                dragOffsetY = 0f
                                                dragStartOriginalIndex = -1
                                                dragTargetOriginalIndex = -1
                                            },
                                            onDrag = { change, dragAmount ->
                                                change.consume()
                                                val rowH = measuredRowHeightPx.coerceAtLeast(48f)
                                                dragOffsetY += dragAmount.y
                                                val pos = localEntries.indexOfFirst { it.item.queueId == entry.item.queueId }
                                                if (pos < 0) return@detectDragGestures

                                                if (dragOffsetY > rowH * 0.55f && pos < localEntries.lastIndex) {
                                                    val nextEntry = localEntries[pos + 1]
                                                    dragTargetOriginalIndex = nextEntry.originalIndex
                                                    val moved = localEntries.removeAt(pos)
                                                    localEntries.add(pos + 1, moved)
                                                    dragOffsetY -= rowH
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                } else if (dragOffsetY < -rowH * 0.55f && pos > 0) {
                                                    val prevEntry = localEntries[pos - 1]
                                                    dragTargetOriginalIndex = prevEntry.originalIndex
                                                    val moved = localEntries.removeAt(pos)
                                                    localEntries.add(pos - 1, moved)
                                                    dragOffsetY += rowH
                                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                }
                                            }
                                        )
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DragHandle,
                                    contentDescription = "Drag to reorder",
                                    tint = if (isDragging) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(PixelShapes.RowArt)
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                val art = track.artworkUrl
                                if (!art.isNullOrBlank()) {
                                    AsyncImage(
                                        model = remember(art) {
                                            ImageRequest.Builder(context)
                                                .data(art)
                                                .crossfade(200)
                                                .build()
                                        },
                                        contentDescription = track.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            Spacer(Modifier.width(10.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = track.artist,
                                    fontSize = 11.5.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(2.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = sourceLabel(track),
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                    if (track.durationMs > 0L) {
                                        Text(
                                            text = formatQueueDuration(track.durationMs),
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f)
                                        )
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .bouncyPress(
                                        scale = 0.88f,
                                        haptic = HapticFeedbackType.TextHandleMove,
                                        onClick = { onRemoveIndex(entry.originalIndex) }
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Remove from queue",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(17.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun sourceLabel(track: Track): String = when {
    track.isLocal -> "Local"
    track.isDownloaded -> "Offline"
    track.id.startsWith("yt") -> "YT Music"
    track.id.startsWith("aud:") -> "Audius"
    else -> "JioSaavn"
}

private val VERSION_KEEP_WORDS = listOf(
    "remix", "slowed", "reverb", "lofi", "unplugged", "live",
    "acoustic", "reprise", "coke studio", "instrumental", "mashup"
)

private fun dedupKey(track: Track): String {
    val rawTitle = track.title.lowercase()
    val keptVersion = VERSION_KEEP_WORDS.filter { rawTitle.contains(it) }.joinToString("+")
    val cleanTitle = rawTitle
        .replace(Regex("\\([^)]*\\)"), "")
        .replace(Regex("\\[[^]]*]"), "")
        .replace(Regex("[^a-z0-9 ]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
    return "$cleanTitle|$keptVersion"
}

private fun formatQueueDuration(ms: Long): String {
    val sec = (ms.coerceAtLeast(0L)) / 1000L
    return "%d:%02d".format(sec / 60L, sec % 60L)
}
