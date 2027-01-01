package com.minimalpulse.music.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.automirrored.rounded.VolumeDown
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import android.content.Intent
import com.minimalpulse.music.core.prefs.PlayerSettingsPreferences
import androidx.compose.foundation.clickable
import androidx.compose.ui.text.style.TextAlign
import com.minimalpulse.music.core.prefs.LyricsOffsetStore
import com.minimalpulse.music.core.util.LyricsClient
import com.minimalpulse.music.core.util.TrackLyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.minimalpulse.music.domain.model.DownloadStatus
import com.minimalpulse.music.domain.model.PlayerUiState
import com.minimalpulse.music.domain.model.Track
import com.minimalpulse.music.ui.theme.PixelShapes
import kotlinx.coroutines.launch
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.haze
import dev.chrisbanes.haze.hazeChild
import kotlin.math.abs

@Composable
fun NowPlayingSheet(
    state: PlayerUiState,
    liveTrack: Track? = state.currentTrack,
    autoSave30sEnabled: Boolean = true,
    onCollapse: () -> Unit,
    onDragDismissProgress: (Float) -> Unit = {},
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipNext: () -> Unit,
    onSkipPrevious: () -> Unit,
    onToggleShuffle: () -> Unit,
    isFavorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
    onOpenQueue: () -> Unit,
    onOpenLyrics: () -> Unit = {},
    onOpenSuggestions: () -> Unit = {},
    onAddToPlaylist: () -> Unit = {},
    onDownloadClick: () -> Unit = {},
    onOpenMenu: () -> Unit = {}
) {
    val track = state.currentTrack ?: return
    val displayTrack = liveTrack ?: track
    val context = LocalContext.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val isDownloading = !displayTrack.isLocal && (
        displayTrack.downloadStatus == DownloadStatus.QUEUED ||
            displayTrack.downloadStatus == DownloadStatus.DOWNLOADING
    )
    val isDownloaded = displayTrack.isDownloaded || displayTrack.downloadStatus == DownloadStatus.DOWNLOADED
    val downloadPct = (displayTrack.downloadProgress * 100f).toInt().coerceIn(0, 100)

    // Interactive drag-to-dismiss state (120Hz Animatable applied strictly in graphicsLayer)
    val sheetOffsetY = remember { Animatable(0f) }
    var sheetHeightPx by remember { mutableFloatStateOf(1800f) }
    val maxCornerPx = with(density) { 28.dp.toPx() }
    val morphShape = remember(maxCornerPx) {
        object : Shape {
            override fun createOutline(
                size: androidx.compose.ui.geometry.Size,
                layoutDirection: LayoutDirection,
                density: Density
            ): Outline {
                val frac = (sheetOffsetY.value / 420f).coerceIn(0f, 1f)
                val r = maxCornerPx * frac
                val cr = CornerRadius(r, r)
                return Outline.Rounded(
                    RoundRect(
                        rect = Rect(Offset.Zero, size),
                        topLeft = cr,
                        topRight = cr
                    )
                )
            }
        }
    }

    BackHandler(enabled = true, onBack = onCollapse)

    val artScaleState = animateFloatAsState(
        targetValue = if (state.isPlaying) 1.0f else 0.93f,
        animationSpec = spring(dampingRatio = 1.0f, stiffness = Spring.StiffnessMediumLow),
        label = "pixelArtScale"
    )
    val swipeOffsetX = remember { Animatable(0f) }
    val durationMs = state.durationMs.coerceAtLeast(1L)
    val progress = (state.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(progress) }

    val prevKick = remember { Animatable(0f) }
    val nextKick = remember { Animatable(0f) }

    val finishSheetDrag: (Float) -> Unit = { velY ->
        val shouldDismiss = sheetOffsetY.value > sheetHeightPx * 0.16f || velY > 900f
        scope.launch {
            if (shouldDismiss) {
                sheetOffsetY.animateTo(
                    targetValue = sheetHeightPx,
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                ) {
                    onDragDismissProgress((value / sheetHeightPx.coerceAtLeast(1f)).coerceIn(0f, 1f))
                }
                onCollapse()
            } else {
                sheetOffsetY.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing)
                ) {
                    onDragDismissProgress((value / sheetHeightPx.coerceAtLeast(1f)).coerceIn(0f, 1f))
                }
                onDragDismissProgress(0f)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { if (it.height > 0) sheetHeightPx = it.height.toFloat() }
            .graphicsLayer {
                val y = sheetOffsetY.value.coerceAtLeast(0f)
                translationY = y
                shape = morphShape
                clip = y > 0.5f
            }
            .background(MaterialTheme.colorScheme.background)
            .pointerInput(Unit) {
                val velocityTracker = VelocityTracker()
                detectVerticalDragGestures(
                    onDragStart = {
                        velocityTracker.resetTracking()
                    },
                    onDragEnd = {
                        finishSheetDrag(velocityTracker.calculateVelocity().y)
                    },
                    onDragCancel = {
                        scope.launch {
                            sheetOffsetY.animateTo(
                                targetValue = 0f,
                                animationSpec = spring(
                                    dampingRatio = 1.0f,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            ) {
                                onDragDismissProgress((value / sheetHeightPx.coerceAtLeast(1f)).coerceIn(0f, 1f))
                            }
                            onDragDismissProgress(0f)
                        }
                    },
                    onVerticalDrag = { change, dragAmount ->
                        val nextY = (sheetOffsetY.value + dragAmount).coerceAtLeast(0f)
                        if (dragAmount > 0f || sheetOffsetY.value > 0f) {
                            change.consume()
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            onDragDismissProgress((nextY / sheetHeightPx.coerceAtLeast(1f)).coerceIn(0f, 1f))
                            scope.launch {
                                sheetOffsetY.snapTo(nextY)
                            }
                        }
                    }
                )
            }
    ) {
        val bgColor = MaterialTheme.colorScheme.background
        val npHazeState = remember { HazeState() }

        // V69 Zero-Jump One-Way 120Hz Crossfade Driver
        // Prevents animateFloatAsState from reversing 1.0 -> 0.0 when track.id switches at end of mix!
        var hdArtworkUrl by remember(track.id) {
            mutableStateOf(
                com.minimalpulse.music.core.util.ArtworkHdResolver.getCachedHdUrl(context, track.id)
                    ?: com.minimalpulse.music.core.util.ArtworkHdResolver.upgradeExistingUrl(track.artworkUrl)
            )
        }
        LaunchedEffect(track.id, track.artworkUrl) {
            val resolved = com.minimalpulse.music.core.util.ArtworkHdResolver.resolveHdArtwork(context, track)
            if (!resolved.isNullOrBlank()) {
                hdArtworkUrl = resolved
            }
        }
        val effectiveArtworkUrl = hdArtworkUrl ?: track.artworkUrl
        var peekLyrics by remember(track.id) {
            mutableStateOf<TrackLyrics?>(LyricsClient.getCached(context, track.id))
        }
        LaunchedEffect(track.id, track.title, track.artist, state.durationMs) {
            if (peekLyrics == null) {
                val fetched = LyricsClient.fetchLyrics(
                    context = context,
                    trackId = track.id,
                    title = track.title,
                    artist = track.artist,
                    durationMs = state.durationMs
                )
                if (fetched != null && fetched.lines.isNotEmpty()) {
                    peekLyrics = fetched
                }
            }
        }
        val peekSyncOffsetMs = remember(track.id) {
            LyricsOffsetStore.getOffsetMs(context, track.id)
        }
        val activeLyricIndex = remember(peekLyrics, state.positionMs, peekSyncOffsetMs) {
            val lyr = peekLyrics
            if (lyr == null || lyr.lines.isEmpty()) -1
            else if (!lyr.isSynced) 0
            else {
                val adj = state.positionMs + peekSyncOffsetMs
                val lines = lyr.lines
                var idx = 0
                for (i in lines.indices) {
                    if (lines[i].timeMs <= adj) idx = i else break
                }
                idx
            }
        }
        val hasPeekLyrics = peekLyrics != null && peekLyrics?.lines?.isNotEmpty() == true && activeLyricIndex >= 0
        val nextArtUrl = state.crossfadeNextArtworkUrl
        val localCtx = androidx.compose.ui.platform.LocalContext.current
        var showFineVol by remember { mutableStateOf(false) }
        var softVolPct by remember {
            mutableFloatStateOf(PlayerSettingsPreferences.getSoftVolumePercent(localCtx).toFloat())
        }
        val applySoftVol: (Float) -> Unit = { raw ->
            val snapped = ((raw / 2f).toInt() * 2).coerceIn(10, 100)
            softVolPct = snapped.toFloat()
            PlayerSettingsPreferences.setSoftVolumePercent(localCtx, snapped)
            localCtx.sendBroadcast(
                Intent(PlayerSettingsPreferences.ACTION_SOFT_VOLUME_CHANGED)
                    .setPackage(localCtx.packageName)
            )
        }
        val isCrossfading = state.crossfadeProgress > 0.005f &&
            !nextArtUrl.isNullOrBlank() &&
            nextArtUrl != track.artworkUrl
        val isMixingTitle = state.crossfadeProgress > 0.015f &&
            !state.crossfadeNextTitle.isNullOrBlank() &&
            state.crossfadeNextTitle != track.title
        val smoothXfState = remember { Animatable(0f) }
        LaunchedEffect(track.id) {
            // Instant mathematically-identical handoff (final mix frame == new track scale 1.0, alpha 1.0)
            smoothXfState.snapTo(0f)
        }
        LaunchedEffect(state.crossfadeProgress, isCrossfading) {
            val target = if (isCrossfading) state.crossfadeProgress.coerceIn(0f, 1f) else 0f
            if (target == 0f || target < smoothXfState.value - 0.15f) {
                smoothXfState.snapTo(target)
            } else {
                smoothXfState.animateTo(
                    targetValue = target,
                    animationSpec = tween(durationMillis = 150, easing = LinearEasing)
                )
            }
        }

        // Full-Bleed Blurred Album Art Backdrop + Smooth Vignette Scrim (Haze source)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .haze(state = npHazeState)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(bgColor),
                contentAlignment = Alignment.Center
            ) {
                if (!effectiveArtworkUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = remember(effectiveArtworkUrl) {
                            ImageRequest.Builder(context)
                                .data(effectiveArtworkUrl)
                                .crossfade(350)
                                .build()
                        },
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = 1.26f
                                scaleY = 1.26f
                                val p = smoothXfState.value
                                val xfE = p * p * (3f - 2f * p)
                                alpha = (1f - xfE * 0.92f).coerceIn(0f, 1f)
                            }
                            .blur(66.dp)
                    )
                }
                if (!state.crossfadeNextArtworkUrl.isNullOrBlank() && state.crossfadeProgress > 0.01f) {
                    AsyncImage(
                        model = remember(state.crossfadeNextArtworkUrl) {
                            ImageRequest.Builder(context)
                                .data(state.crossfadeNextArtworkUrl)
                                .crossfade(250)
                                .build()
                        },
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = 1.26f
                                scaleY = 1.26f
                                val p = smoothXfState.value
                                val xfE = p * p * (3f - 2f * p)
                                alpha = xfE
                            }
                            .blur(66.dp)
                    )
                }
            }

            // Smooth edge-to-edge vignette keeping status bar, art & bottom controls harmonious
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to bgColor.copy(alpha = 0.44f),
                                0.24f to bgColor.copy(alpha = 0.14f),
                                0.58f to bgColor.copy(alpha = 0.52f),
                                0.82f to bgColor.copy(alpha = 0.88f),
                                1.0f to bgColor
                            )
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Subtle drag handle pill over artwork
            Box(
                modifier = Modifier
                    .padding(bottom = 8.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.34f))
            )

            // Top bar with subtle floating frosted glass pills matching M4 dock
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .hazeChild(state = npHazeState) {
                            backgroundColor = bgColor
                            tints = listOf(HazeTint(Color.White.copy(alpha = 0.12f)), HazeTint(bgColor.copy(alpha = 0.48f)))
                            blurRadius = 22.dp
                            noiseFactor = 0.04f
                            fallbackTint = HazeTint(bgColor.copy(alpha = 0.86f))
                        }
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f),
                            shape = CircleShape
                        )
                        .bouncyPress(
                            scale = 0.92f,
                            haptic = HapticFeedbackType.TextHandleMove,
                            onClick = onCollapse
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Collapse",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(22.dp)
                    )
                }
                val npStatus = if (isMixingTitle) {
                    "Mixing → ${state.crossfadeNextTitle}"
                } else if (state.sleepEndOfTrack) {
                    "Sleep • End of track"
                } else if (state.sleepRemainingSec > 0) {
                    "Sleep in ${formatTime(state.sleepRemainingSec * 1000L)}"
                } else if (isDownloading) {
                    if (downloadPct > 0) "Saving offline $downloadPct%…" else "Saving offline…"
                } else if (state.isBuffering) {
                    "Buffering…"
                } else if (isDownloaded) {
                    "Offline • Ready"
                } else {
                    "Pixel Player • Stream"
                }
                val shouldShimmer = state.isBuffering || isDownloading
                val statusDotColor by animateColorAsState(
                    targetValue = when {
                        isMixingTitle -> Color(0xFFFBBF24)
                        isDownloaded -> Color(0xFF4ADE80)
                        shouldShimmer -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.62f)
                    },
                    animationSpec = tween(220),
                    label = "npStatusDotColor"
                )
                Row(
                    modifier = Modifier
                        .height(34.dp)
                        .clip(CircleShape)
                        .hazeChild(state = npHazeState) {
                            backgroundColor = bgColor
                            tints = listOf(HazeTint(Color.White.copy(alpha = 0.12f)), HazeTint(bgColor.copy(alpha = 0.48f)))
                            blurRadius = 22.dp
                            noiseFactor = 0.04f
                            fallbackTint = HazeTint(bgColor.copy(alpha = 0.86f))
                        }
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f),
                            shape = CircleShape
                        )
                        .padding(horizontal = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(statusDotColor)
                    )
                    AnimatedContent(
                        targetState = npStatus to shouldShimmer,
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                        label = "npStatusTransition"
                    ) { (labelText, shimmer) ->
                        if (shimmer) {
                            ShimmerText(
                                text = labelText,
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontSize = 11.5.sp,
                                    lineHeight = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                baseColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f),
                                highlightColor = MaterialTheme.colorScheme.primary,
                                durationMillis = 1800
                            )
                        } else {
                            Text(
                                text = labelText,
                                fontSize = 11.5.sp,
                                lineHeight = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.92f),
                                maxLines = 1
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .hazeChild(state = npHazeState) {
                            backgroundColor = bgColor
                            tints = listOf(HazeTint(Color.White.copy(alpha = 0.12f)), HazeTint(bgColor.copy(alpha = 0.48f)))
                            blurRadius = 22.dp
                            noiseFactor = 0.04f
                            fallbackTint = HazeTint(bgColor.copy(alpha = 0.86f))
                        }
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f),
                            shape = CircleShape
                        )
                        .bouncyPress(
                            scale = 0.92f,
                            haptic = HapticFeedbackType.TextHandleMove,
                            onClick = {
                                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, "Listening to ${track.title} by ${track.artist} on Pixel Player")
                                }
                                context.startActivity(Intent.createChooser(shareIntent, "Share song"))
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Share",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            // Open Full-Bleed Artwork Gesture Zone (Swipe Left/Right to Skip, Down for Suggestions, Up for Queue)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .pointerInput(track.id) {
                        detectHorizontalDragGestures(
                            onDragEnd = {
                                val current = swipeOffsetX.value
                                val threshold = size.width * 0.22f
                                if (current <= -threshold) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    scope.launch {
                                        swipeOffsetX.animateTo(
                                            targetValue = -size.width * 0.65f,
                                            animationSpec = spring(stiffness = Spring.StiffnessMedium)
                                        )
                                        onSkipNext()
                                        swipeOffsetX.snapTo(size.width * 0.35f)
                                        swipeOffsetX.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = Spring.StiffnessMediumLow
                                            )
                                        )
                                    }
                                } else if (current >= threshold) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    scope.launch {
                                        swipeOffsetX.animateTo(
                                            targetValue = size.width * 0.65f,
                                            animationSpec = spring(stiffness = Spring.StiffnessMedium)
                                        )
                                        onSkipPrevious()
                                        swipeOffsetX.snapTo(-size.width * 0.35f)
                                        swipeOffsetX.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = Spring.StiffnessMediumLow
                                            )
                                        )
                                    }
                                } else {
                                    scope.launch {
                                        swipeOffsetX.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = Spring.StiffnessMediumLow
                                            )
                                        )
                                    }
                                }
                            },
                            onDragCancel = {
                                scope.launch {
                                    swipeOffsetX.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow
                                        )
                                    )
                                }
                            },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                scope.launch {
                                    swipeOffsetX.snapTo(swipeOffsetX.value + dragAmount)
                                }
                            }
                        )
                    }
                    .pointerInput(track.id + "_vert") {
                        var vertSum = 0f
                        var draggingSheet = false
                        val artVelocityTracker = VelocityTracker()
                        detectVerticalDragGestures(
                            onDragStart = {
                                vertSum = 0f
                                draggingSheet = false
                                artVelocityTracker.resetTracking()
                            },
                            onDragEnd = {
                                if (draggingSheet || sheetOffsetY.value > 0f) {
                                    finishSheetDrag(artVelocityTracker.calculateVelocity().y)
                                } else if (vertSum < -110f) {
                                    onOpenQueue()
                                }
                                vertSum = 0f
                                draggingSheet = false
                            },
                            onDragCancel = {
                                if (draggingSheet || sheetOffsetY.value > 0f) {
                                    finishSheetDrag(0f)
                                }
                                vertSum = 0f
                                draggingSheet = false
                            },
                            onVerticalDrag = { change, dragAmount ->
                                artVelocityTracker.addPosition(change.uptimeMillis, change.position)
                                if (draggingSheet || dragAmount > 0f || sheetOffsetY.value > 0f) {
                                    draggingSheet = true
                                    change.consume()
                                    val nextY = (sheetOffsetY.value + dragAmount).coerceAtLeast(0f)
                                    onDragDismissProgress((nextY / sheetHeightPx.coerceAtLeast(1f)).coerceIn(0f, 1f))
                                    scope.launch {
                                        sheetOffsetY.snapTo(nextY)
                                    }
                                } else {
                                    change.consume()
                                    vertSum += dragAmount
                                }
                            }
                        )
                    }
            ) {
                val targetCoverFraction = if (hasPeekLyrics) 0.80f else 0.88f
                val animatedCoverFraction by animateFloatAsState(
                    targetValue = targetCoverFraction,
                    animationSpec = spring(dampingRatio = 1.0f, stiffness = Spring.StiffnessMediumLow),
                    label = "npCoverFraction"
                )

                // Clean Floating HD Square Artwork + Live 2-Line Synced Lyric Peek
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .fillMaxWidth()
                        .padding(bottom = 56.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedCoverFraction)
                            .aspectRatio(1f)
                            .graphicsLayer {
                                val ox = swipeOffsetX.value
                                val dragFactor = (abs(ox) / 700f).coerceIn(0f, 1f)
                                val breathe = artScaleState.value * (1f - dragFactor * 0.05f)
                                translationX = ox * 0.36f
                                scaleX = breathe
                                scaleY = breathe
                                alpha = 1f - dragFactor * 0.18f
                            }
                            .shadow(
                                elevation = 24.dp,
                                shape = RoundedCornerShape(28.dp),
                                clip = false
                            )
                            .clip(RoundedCornerShape(28.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .drawBehind {
                                if (isCrossfading) {
                                    val strokeW = 3.dp.toPx()
                                    val pad = strokeW * 1.5f
                                    val r = 30.dp.toPx()
                                    drawRoundRect(
                                        color = Color.White.copy(alpha = (0.14f + smoothXfState.value * 0.55f).coerceIn(0f, 0.7f)),
                                        topLeft = Offset(-pad, -pad),
                                        size = androidx.compose.ui.geometry.Size(size.width + pad * 2f, size.height + pad * 2f),
                                        cornerRadius = CornerRadius(r, r),
                                        style = Stroke(width = strokeW)
                                    )
                                }
                            }
                            .border(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (isCrossfading) 0.28f else 0.14f),
                                shape = RoundedCornerShape(28.dp)
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (!effectiveArtworkUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = remember(effectiveArtworkUrl) {
                                    ImageRequest.Builder(context)
                                        .data(effectiveArtworkUrl)
                                        .crossfade(false)
                                        .build()
                                },
                                contentDescription = track.title,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val p = smoothXfState.value
                                        val e = p * p * (3f - 2f * p)
                                        val s = if (isCrossfading) (1f + e * 0.055f) else 1f
                                        scaleX = s
                                        scaleY = s
                                        alpha = if (isCrossfading) (1f - e) else 1f
                                    }
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                                modifier = Modifier.size(84.dp)
                            )
                        }

                        if (isCrossfading) {
                            AsyncImage(
                                model = remember(state.crossfadeNextArtworkUrl) {
                                    ImageRequest.Builder(context)
                                        .data(state.crossfadeNextArtworkUrl)
                                        .crossfade(false)
                                        .build()
                                },
                                contentDescription = state.crossfadeNextTitle,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val p = smoothXfState.value
                                        val e = p * p * (3f - 2f * p)
                                        val s = 1.08f - e * 0.08f
                                        scaleX = s
                                        scaleY = s
                                        alpha = e
                                    }
                            )

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer {
                                        val p = smoothXfState.value
                                        val bell = kotlin.math.sin(p * kotlin.math.PI).toFloat().coerceIn(0f, 1f)
                                        alpha = bell * 0.22f
                                    }
                                    .background(
                                        Brush.radialGradient(
                                            colors = listOf(
                                                Color.White.copy(alpha = 0.62f),
                                                Color.Transparent
                                            )
                                        )
                                    )
                            )
                        }
                    }

                    // Live 2-Line Synced Lyric Peek (tap to open full lyrics)
                    if (hasPeekLyrics) {
                        val lines = peekLyrics?.lines.orEmpty()
                        val curLine = lines.getOrNull(activeLyricIndex)?.text.orEmpty()
                        val nextLine = lines.getOrNull(activeLyricIndex + 1)?.text.orEmpty()
                        if (curLine.isNotBlank()) {
                            Spacer(modifier = Modifier.height(16.dp))
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        onOpenLyrics()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                AnimatedContent(
                                    targetState = curLine,
                                    transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(160)) },
                                    label = "npLyricPeekCurrent"
                                ) { lineText ->
                                    Text(
                                        text = lineText,
                                        fontSize = 14.sp,
                                        lineHeight = 19.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.94f),
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (nextLine.isNotBlank()) {
                                    Text(
                                        text = nextLine,
                                        fontSize = 12.5.sp,
                                        lineHeight = 17.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.50f),
                                        textAlign = TextAlign.Center,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Symmetrical Glassy 4-Pill Dock (Mix, Queue, Lyrics, Vol%) — uniform 36dp height, zero clipping
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val pillHeight = 36.dp
                    val glassRimBrush = remember {
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.26f),
                                Color.White.copy(alpha = 0.08f)
                            )
                        )
                    }
                    val volActive = softVolPct < 99f || showFineVol
                    val primaryTint = MaterialTheme.colorScheme.primary
                    val onSurfaceTint = MaterialTheme.colorScheme.onSurface
                    val volBgTint by animateColorAsState(
                        targetValue = if (volActive) primaryTint.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.07f),
                        animationSpec = tween(220),
                        label = "npVolPillBg"
                    )
                    val volBorderColor by animateColorAsState(
                        targetValue = if (volActive) primaryTint.copy(alpha = 0.72f) else Color.White.copy(alpha = 0.16f),
                        animationSpec = tween(220),
                        label = "npVolPillBorder"
                    )
                    val volContentTint by animateColorAsState(
                        targetValue = if (volActive) primaryTint else onSurfaceTint,
                        animationSpec = tween(200),
                        label = "npVolPillTint"
                    )
                    val volIconScale by animateFloatAsState(
                        targetValue = if (showFineVol) 1.14f else 1f,
                        animationSpec = spring(dampingRatio = 1.0f, stiffness = Spring.StiffnessMedium),
                        label = "npVolIconScale"
                    )

                    // 1. Mix / Suggestions
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(pillHeight)
                            .clip(CircleShape)
                            .hazeChild(state = npHazeState) {
                                backgroundColor = bgColor
                                tints = listOf(HazeTint(Color.White.copy(alpha = 0.08f)), HazeTint(bgColor.copy(alpha = 0.44f)))
                                blurRadius = 20.dp
                                noiseFactor = 0.04f
                                fallbackTint = HazeTint(bgColor.copy(alpha = 0.86f))
                            }
                            .border(1.dp, glassRimBrush, CircleShape)
                            .bouncyPress(
                                scale = 0.91f,
                                haptic = HapticFeedbackType.TextHandleMove,
                                onClick = onOpenSuggestions
                            )
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = "Mix",
                            tint = onSurfaceTint,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Mix",
                            fontSize = 11.5.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = onSurfaceTint,
                            maxLines = 1
                        )
                    }

                    // 2. Queue
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(pillHeight)
                            .clip(CircleShape)
                            .hazeChild(state = npHazeState) {
                                backgroundColor = bgColor
                                tints = listOf(HazeTint(Color.White.copy(alpha = 0.08f)), HazeTint(bgColor.copy(alpha = 0.44f)))
                                blurRadius = 20.dp
                                noiseFactor = 0.04f
                                fallbackTint = HazeTint(bgColor.copy(alpha = 0.86f))
                            }
                            .border(1.dp, glassRimBrush, CircleShape)
                            .bouncyPress(
                                scale = 0.91f,
                                haptic = HapticFeedbackType.TextHandleMove,
                                onClick = onOpenQueue
                            )
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                            contentDescription = "Queue",
                            tint = onSurfaceTint,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Queue",
                            fontSize = 11.5.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = onSurfaceTint,
                            maxLines = 1
                        )
                    }

                    // 3. Lyrics
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(pillHeight)
                            .clip(CircleShape)
                            .hazeChild(state = npHazeState) {
                                backgroundColor = bgColor
                                tints = listOf(HazeTint(Color.White.copy(alpha = 0.08f)), HazeTint(bgColor.copy(alpha = 0.44f)))
                                blurRadius = 20.dp
                                noiseFactor = 0.04f
                                fallbackTint = HazeTint(bgColor.copy(alpha = 0.86f))
                            }
                            .border(1.dp, glassRimBrush, CircleShape)
                            .bouncyPress(
                                scale = 0.91f,
                                haptic = HapticFeedbackType.TextHandleMove,
                                onClick = onOpenLyrics
                            )
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lyrics,
                            contentDescription = "Lyrics",
                            tint = onSurfaceTint,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Lyrics",
                            fontSize = 11.5.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = onSurfaceTint,
                            maxLines = 1
                        )
                    }

                    // 4. Fine Soft Volume% (animated glow border + spring icon pop)
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .height(pillHeight)
                            .clip(CircleShape)
                            .hazeChild(state = npHazeState) {
                                backgroundColor = bgColor
                                tints = listOf(
                                    HazeTint(volBgTint),
                                    HazeTint(bgColor.copy(alpha = 0.44f))
                                )
                                blurRadius = 20.dp
                                noiseFactor = 0.04f
                                fallbackTint = HazeTint(bgColor.copy(alpha = 0.86f))
                            }
                            .border(
                                width = 1.dp,
                                color = volBorderColor,
                                shape = CircleShape
                            )
                            .bouncyPress(
                                scale = 0.91f,
                                haptic = HapticFeedbackType.TextHandleMove,
                                onClick = { showFineVol = !showFineVol }
                            )
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (softVolPct < 55f) Icons.AutoMirrored.Rounded.VolumeDown else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Volume",
                            tint = volContentTint,
                            modifier = Modifier
                                .size(14.dp)
                                .graphicsLayer {
                                    scaleX = volIconScale
                                    scaleY = volIconScale
                                }
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "${softVolPct.toInt()}%",
                            fontSize = 11.5.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = volContentTint,
                            maxLines = 1
                        )
                    }
                }
            }

            if (showFineVol) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.White.copy(alpha = 0.07f))
                        .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(18.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Remove,
                        contentDescription = "Decrease fine volume",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .bouncyPress(
                                scale = 0.88f,
                                haptic = HapticFeedbackType.TextHandleMove,
                                onClick = { applySoftVol(softVolPct - 2f) }
                            )
                            .padding(4.dp)
                    )
                    Slider(
                        value = softVolPct,
                        onValueChange = { applySoftVol(it) },
                        valueRange = 10f..100f,
                        steps = 44,
                        modifier = Modifier.weight(1f),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                        )
                    )
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Increase fine volume",
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .bouncyPress(
                                scale = 0.88f,
                                haptic = HapticFeedbackType.TextHandleMove,
                                onClick = { applySoftVol(softVolPct + 2f) }
                            )
                            .padding(4.dp)
                    )
                }
            }

            // Track Info + Offline Circle + Add to Playlist
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                if (isMixingTitle) {
                                    val p = smoothXfState.value
                                    val e = p * p * (3f - 2f * p)
                                    alpha = (1f - e * 1.65f).coerceIn(0f, 1f)
                                    translationY = -e * 10.dp.toPx()
                                } else {
                                    alpha = 1f
                                    translationY = 0f
                                }
                            }
                    ) {
                        Text(
                            text = track.title,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .basicMarquee(
                                    iterations = Int.MAX_VALUE,
                                    initialDelayMillis = 1200,
                                    repeatDelayMillis = 2200,
                                    velocity = 36.dp
                                )
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        AnimatedContent(
                            targetState = track.artist,
                            transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(180)) },
                            label = "artistCrossfade"
                        ) { artistText ->
                            Text(
                                text = artistText,
                                fontSize = 15.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .basicMarquee(
                                        iterations = Int.MAX_VALUE,
                                        initialDelayMillis = 1400,
                                        repeatDelayMillis = 2400,
                                        velocity = 32.dp
                                    )
                            )
                        }
                    }
                    if (isMixingTitle) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .graphicsLayer {
                                    val p = smoothXfState.value
                                    val e = p * p * (3f - 2f * p)
                                    val inAlpha = ((e - 0.35f) / 0.65f).coerceIn(0f, 1f)
                                    alpha = inAlpha
                                    translationY = (1f - inAlpha) * 10.dp.toPx()
                                }
                        ) {
                            Text(
                                text = state.crossfadeNextTitle.orEmpty(),
                                fontSize = 24.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.4).sp,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.horizontalFadeEdge(12.dp)
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = "Mixing in • Up next",
                                fontSize = 15.sp,
                                color = Color(0xFFFBBF24).copy(alpha = 0.88f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (!displayTrack.isLocal) {
                    NowPlayingOfflineCircle(
                        downloadStatus = displayTrack.downloadStatus,
                        downloadProgress = displayTrack.downloadProgress,
                        positionMs = state.positionMs,
                        autoSave30sEnabled = autoSave30sEnabled,
                        onClick = onDownloadClick
                    )
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.76f))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.36f), CircleShape)
                        .bouncyPress(
                            scale = 0.92f,
                            haptic = HapticFeedbackType.TextHandleMove,
                            onClick = onAddToPlaylist
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        contentDescription = "Add to playlist",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.76f))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.36f), CircleShape)
                        .bouncyPress(
                            scale = 0.92f,
                            haptic = HapticFeedbackType.TextHandleMove,
                            onClick = onOpenMenu
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "More options",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            // Signature Pixel Wavy Seekbar with thumb morph + floating live scrub time tooltip
            WavySeekbar(
                progress = progress,
                isPlaying = state.isPlaying,
                onSeek = { frac -> onSeekTo((frac * durationMs).toLong()) },
                progressProvider = { progress },
                onScrubbingChange = { scrubbing, frac ->
                    isScrubbing = scrubbing
                    scrubFraction = frac
                },
                tooltipFormatter = { frac -> formatTime((frac * durationMs).toLong()) }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val leftTimeMs = if (isScrubbing) (scrubFraction * durationMs).toLong() else state.positionMs
                val leftTimeColor by animateColorAsState(
                    targetValue = if (isScrubbing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(140),
                    label = "scrubTimeColor"
                )
                Text(
                    text = formatTime(leftTimeMs),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = if (isScrubbing) FontWeight.Bold else FontWeight.SemiBold
                    ),
                    color = leftTimeColor
                )
                Text(
                    text = formatTime(state.durationMs),
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            // V56 Subtle Floating Frosted Glass Control Deck (matches M4 dock)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .hazeChild(state = npHazeState) {
                        backgroundColor = bgColor
                        tints = listOf(HazeTint(Color.White.copy(alpha = 0.05f)), HazeTint(bgColor.copy(alpha = 0.56f)))
                        blurRadius = 22.dp
                        noiseFactor = 0.04f
                        fallbackTint = HazeTint(bgColor.copy(alpha = 0.88f))
                    }
                    .border(
                        width = 1.dp,
                        color = Color.White.copy(alpha = 0.14f),
                        shape = CircleShape
                    )
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val shuffleBg by animateColorAsState(
                    targetValue = if (state.shuffleEnabled) MaterialTheme.colorScheme.primaryContainer
                    else Color.Transparent,
                    animationSpec = tween(200),
                    label = "shuffleBg"
                )
                val shuffleTint by animateColorAsState(
                    targetValue = if (state.shuffleEnabled) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(200),
                    label = "shuffleTint"
                )
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(shuffleBg)
                        .bouncyPress(
                            scale = 0.92f,
                            haptic = HapticFeedbackType.TextHandleMove,
                            onClick = onToggleShuffle
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shuffle,
                        contentDescription = "Shuffle",
                        tint = shuffleTint,
                        modifier = Modifier.size(19.dp)
                    )
                }

                val kickPx = with(density) { 4.dp.toPx() }
                Box(
                    modifier = Modifier
                        .width(50.dp)
                        .height(44.dp)
                        .graphicsLayer { translationX = prevKick.value }
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f))
                        .bouncyPress(
                            scale = 0.92f,
                            haptic = HapticFeedbackType.TextHandleMove,
                            onClick = {
                                scope.launch {
                                    prevKick.snapTo(-kickPx)
                                    prevKick.animateTo(
                                        0f,
                                        spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMedium
                                        )
                                    )
                                }
                                onSkipPrevious()
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous",
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(24.dp)
                    )
                }

                MorphingPlayPauseButton(
                    isPlaying = state.isPlaying,
                    onClick = onTogglePlayPause,
                    playingWidthBonus = 4.dp,
                    size = 54.dp,
                    iconSize = 24.dp,
                    playingCorner = 20.dp
                )

                Box(
                    modifier = Modifier
                        .width(50.dp)
                        .height(44.dp)
                        .graphicsLayer { translationX = nextKick.value }
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f))
                        .bouncyPress(
                            scale = 0.92f,
                            haptic = HapticFeedbackType.TextHandleMove,
                            onClick = {
                                scope.launch {
                                    nextKick.snapTo(kickPx)
                                    nextKick.animateTo(
                                        0f,
                                        spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMedium
                                        )
                                    )
                                }
                                onSkipNext()
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next",
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(24.dp)
                    )
                }

                val likeHeartColor = Color(0xFFFF6B8A)
                val likeBg by animateColorAsState(
                    targetValue = if (isFavorite) likeHeartColor.copy(alpha = 0.20f)
                    else Color.Transparent,
                    animationSpec = tween(200),
                    label = "likeBg"
                )
                val likeTint by animateColorAsState(
                    targetValue = if (isFavorite) likeHeartColor
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    animationSpec = tween(200),
                    label = "likeTint"
                )
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(likeBg)
                        .bouncyPress(
                            scale = 0.90f,
                            haptic = HapticFeedbackType.TextHandleMove,
                            onClick = onToggleFavorite
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(
                        targetState = isFavorite,
                        transitionSpec = {
                            (fadeIn(tween(120)) + scaleIn(
                                initialScale = 0.65f,
                                animationSpec = spring(dampingRatio = 1.0f, stiffness = Spring.StiffnessMedium)
                            )) togetherWith (fadeOut(tween(90)) + scaleOut(targetScale = 0.65f))
                        },
                        label = "likeIconMorph"
                    ) { fav ->
                        Icon(
                            imageVector = if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = if (fav) "Remove from Favorites" else "Add to Favorites",
                            tint = likeTint,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

private fun formatTime(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L)) / 1000L
    val minutes = totalSec / 60L
    val seconds = totalSec % 60L
    return "%d:%02d".format(minutes, seconds)
}

@Composable
private fun NowPlayingOfflineCircle(
    downloadStatus: DownloadStatus,
    downloadProgress: Float,
    positionMs: Long,
    autoSave30sEnabled: Boolean,
    onClick: () -> Unit
) {
    val downloadPct = (downloadProgress * 100f).toInt().coerceIn(0, 100)
    val animatedDownloadProgress by animateFloatAsState(
        targetValue = downloadProgress.coerceIn(0.05f, 1f),
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "npDownloadProgress"
    )
    val autoWaitProgress = (positionMs.toFloat() / 30_000f).coerceIn(0f, 1f)
    val animatedWaitProgress by animateFloatAsState(
        targetValue = autoWaitProgress,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "npAutoWaitProgress"
    )

    val visualState = when (downloadStatus) {
        DownloadStatus.DOWNLOADED -> 2
        DownloadStatus.QUEUED, DownloadStatus.DOWNLOADING -> 1
        DownloadStatus.NOT_DOWNLOADED, DownloadStatus.FAILED -> 0
    }

    // Constant 34.dp outer box prevents any 2dp horizontal jump of the title column
    Box(
        modifier = Modifier
            .size(34.dp)
            .bouncyPress(
                scale = 0.90f,
                haptic = HapticFeedbackType.TextHandleMove,
                showRipple = false,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = visualState,
            transitionSpec = {
                (fadeIn(tween(180)) + scaleIn(
                    initialScale = 0.72f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    )
                )) togetherWith (fadeOut(tween(120)) + scaleOut(targetScale = 0.72f))
            },
            label = "npOfflineBadgeTransition"
        ) { state ->
            when (state) {
                2 -> {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Saved offline",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                1 -> {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)),
                        contentAlignment = Alignment.Center
                    ) {
                        if (downloadPct > 0) {
                            CircularProgressIndicator(
                                progress = { animatedDownloadProgress },
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 2.6.dp,
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                            )
                            Text(
                                text = "$downloadPct",
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
                            )
                        } else {
                            CircularProgressIndicator(
                                modifier = Modifier.size(24.dp),
                                strokeWidth = 2.4.dp,
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)
                            )
                        }
                    }
                }
                else -> {
                    if (!autoSave30sEnabled) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.75f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = "Download offline",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                progress = { animatedWaitProgress },
                                modifier = Modifier.size(28.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f),
                                trackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.16f)
                            )
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = "Auto-saving at 30s (tap to save now)",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
