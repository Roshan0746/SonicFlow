package com.minimalpulse.music.ui.screens.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.minimalpulse.music.core.prefs.PlayHistoryEntry
import com.minimalpulse.music.core.prefs.PlayHistoryStore
import com.minimalpulse.music.domain.model.PlayerUiState
import com.minimalpulse.music.domain.model.Track
import com.minimalpulse.music.ui.components.MorphingPlayPauseButton
import com.minimalpulse.music.ui.components.PermissionBannerCard
import com.minimalpulse.music.ui.components.TrackRowItem
import com.minimalpulse.music.ui.components.WavySeekbar
import com.minimalpulse.music.ui.components.bouncyPress
import com.minimalpulse.music.ui.components.horizontalFadeEdge
import com.minimalpulse.music.ui.theme.PixelShapes

@Composable
fun HomeScreen(
    tracks: List<Track>,
    playHistory: List<PlayHistoryEntry>,
    suggestions: List<Track> = emptyList(),
    suggestionsTitle: String = "Made for you",
    suggestionsLoading: Boolean = false,
    onRefreshSuggestions: () -> Unit = {},
    playerState: PlayerUiState,
    offlineCount: Int,
    needsAudioPermission: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenThemeSettings: () -> Unit,
    onOpenSearch: () -> Unit,
    onSelectMood: ((String) -> Unit)? = null,
    onOpenOfflineTab: () -> Unit,
    onOpenQueue: () -> Unit,
    onExpandPlayer: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onMoreClick: (Track) -> Unit,
    userDisplayName: String? = null
) {
    val context = LocalContext.current
    val activeTrack = playerState.currentTrack ?: tracks.firstOrNull()
    val durationMs = playerState.durationMs.coerceAtLeast(1L)
    val progress = (playerState.positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)

    // Memoize expensive list derivations so 250ms playback ticks never rebuild them
    val liveMap = remember(tracks) { tracks.associateBy { it.id } }
    val mostPlayed = remember(playHistory) {
        playHistory
            .filter { it.playCount >= 1 }
            .sortedByDescending { it.playCount }
            .take(8)
    }
    val jumpList: List<Pair<Track, String?>> = remember(playHistory, liveMap, tracks) {
        if (playHistory.isNotEmpty()) {
            playHistory.take(25).map { entry ->
                entry.toDomain(liveMap) to PlayHistoryStore.formatRelativeTime(entry.lastPlayedAtMs)
            }
        } else {
            tracks.map { it to null }
        }
    }

    val heroArtScaleState = animateFloatAsState(
        targetValue = if (playerState.isPlaying) 1f else 0.94f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "homeHeroArtScale"
    )
    var isHeroScrubbing by remember { mutableStateOf(false) }
    var heroScrubFraction by remember { mutableFloatStateOf(progress) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Pixel Expressive Greeting Header + Settings Avatar
        item(key = "home_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Pixel Player",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = userDisplayName?.trim()?.takeIf { it.isNotEmpty() }?.let { "Hey ${it.split(Regex("\\s+")).first()}" } ?: "Your music",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .bouncyPress(
                            scale = 0.90f,
                            haptic = HapticFeedbackType.TextHandleMove,
                            onClick = onOpenThemeSettings
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = userDisplayName?.trim()?.takeIf { it.isNotEmpty() }?.first()?.uppercaseChar()?.toString() ?: "R",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        if (suggestions.isNotEmpty()) {
            item(key = "home_suggestions") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Column {
                        Text(
                            text = "Made for you",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = suggestionsTitle,
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(suggestions.take(12), key = { "sug_${it.id}" }) { sug ->
                            Column(
                                modifier = Modifier
                                    .width(126.dp)
                                    .animateItem(
                                        fadeInSpec = tween(180),
                                        placementSpec = spring(0.82f, Spring.StiffnessMediumLow),
                                        fadeOutSpec = tween(120)
                                    )
                                    .clip(PixelShapes.CardArt)
                                    .bouncyPress(
                                        scale = 0.96f,
                                        onClick = { onPlayTrack(sug, suggestions) }
                                    ),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(126.dp)
                                        .clip(PixelShapes.CardArt)
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (!sug.artworkUrl.isNullOrBlank()) {
                                        AsyncImage(
                                            model = remember(sug.artworkUrl) {
                                                ImageRequest.Builder(context)
                                                    .data(sug.artworkUrl)
                                                    .crossfade(240)
                                                    .build()
                                            },
                                            contentDescription = sug.title,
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
                                            .align(Alignment.TopStart)
                                            .padding(6.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.78f))
                                            .padding(horizontal = 5.dp, vertical = 2.dp)
                                    ) {
                                        Text(
                                            text = "YT",
                                            fontSize = 8.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(Color.Black.copy(alpha = 0.56f))
                                            .bouncyPress(
                                                scale = 0.88f,
                                                haptic = HapticFeedbackType.TextHandleMove,
                                                onClick = { onMoreClick(sug) }
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.MoreVert,
                                            contentDescription = "More options",
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = sug.title,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = sug.artist,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        item(key = "sug_refresh_card") {
                            Column(
                                modifier = Modifier
                                    .width(126.dp)
                                    .clip(PixelShapes.CardArt)
                                    .bouncyPress(
                                        scale = 0.94f,
                                        haptic = HapticFeedbackType.TextHandleMove,
                                        onClick = { if (!suggestionsLoading) onRefreshSuggestions() }
                                    ),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(126.dp)
                                        .clip(PixelShapes.CardArt)
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (suggestionsLoading) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(22.dp),
                                                strokeWidth = 2.5.dp,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.Refresh,
                                                contentDescription = "Refresh Made for you",
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = if (suggestionsLoading) "Refreshing…" else "Refresh",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                                Text(
                                    text = "New songs",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // V59 Quick Mood / Vibe Chips
        if (onSelectMood != null) {
            item(key = "home_mood_chips") {
                val moods = listOf("Chill", "Late Night", "Workout", "90s Hindi", "Lo-Fi")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(moods.size, key = { moods[it] }) { i ->
                        val mood = moods[i]
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .bouncyPress(
                                    scale = 0.94f,
                                    haptic = HapticFeedbackType.TextHandleMove,
                                    onClick = { onSelectMood(mood) }
                                )
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = mood,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        // Clean Pill Search Shortcut
        item(key = "home_search_pill") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .bouncyPress(
                        scale = 0.975f,
                        onClick = onOpenSearch
                    )
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = "Search",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(21.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = "Search songs, artists, albums",
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Hero M3 Expressive Now Playing Card with Wavy Seekbar + Morphing Play/Pause
        if (activeTrack != null) {
            item(key = "home_hero_player") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(PixelShapes.HeroCard)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .bouncyPress(
                            scale = 0.975f,
                            onClick = onExpandPlayer
                        )
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(62.dp)
                                .graphicsLayer {
                                    val s = heroArtScaleState.value
                                    scaleX = s
                                    scaleY = s
                                }
                                .clip(PixelShapes.HeroArt)
                                .background(MaterialTheme.colorScheme.surface),
                            contentAlignment = Alignment.Center
                        ) {
                            if (!activeTrack.artworkUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = remember(activeTrack.artworkUrl) {
                                        ImageRequest.Builder(context)
                                            .data(activeTrack.artworkUrl)
                                            .crossfade(260)
                                            .build()
                                    },
                                    contentDescription = activeTrack.title,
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
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeTrack.title,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = if (playerState.isPlaying) {
                                    Modifier
                                        .horizontalFadeEdge(10.dp)
                                        .basicMarquee(
                                            iterations = Int.MAX_VALUE,
                                            initialDelayMillis = 1200,
                                            repeatDelayMillis = 2200,
                                            velocity = 34.dp
                                        )
                                } else {
                                    Modifier
                                }
                            )
                            Text(
                                text = activeTrack.artist,
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        MorphingPlayPauseButton(
                            isPlaying = playerState.isPlaying,
                            onClick = {
                                if (playerState.currentTrack == null) {
                                    onPlayTrack(activeTrack, tracks)
                                } else {
                                    onTogglePlayPause()
                                }
                            },
                            size = 54.dp,
                            iconSize = 26.dp,
                            playingCorner = 18.dp
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val shownPosMs = if (isHeroScrubbing) (heroScrubFraction * durationMs).toLong() else playerState.positionMs
                        Text(
                            text = formatMs(shownPosMs),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFeatureSettings = "tnum",
                                fontWeight = if (isHeroScrubbing) FontWeight.Bold else FontWeight.SemiBold
                            ),
                            color = if (isHeroScrubbing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        WavySeekbar(
                            progress = progress,
                            isPlaying = playerState.isPlaying,
                            onSeek = { frac -> onSeekTo((frac * durationMs).toLong()) },
                            progressProvider = { progress },
                            onScrubbingChange = { scrubbing, frac ->
                                isHeroScrubbing = scrubbing
                                heroScrubFraction = frac
                            },
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = formatMs(playerState.durationMs.takeIf { it > 0L } ?: activeTrack.durationMs),
                            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 2-Col M3 Tonal Quick Shortcut Cards (font-scale safe heightIn)
        item(key = "home_shortcuts") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 82.dp)
                        .clip(PixelShapes.Card)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .bouncyPress(
                            scale = 0.96f,
                            haptic = HapticFeedbackType.TextHandleMove,
                            onClick = onOpenOfflineTab
                        )
                        .padding(14.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Downloads",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                    AnimatedContent(
                        targetState = offlineCount,
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                        label = "offlineCountAnim"
                    ) { count ->
                        Text(
                            text = "$count songs",
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum")
                        )
                    }
                }

                val queuedCount = (playerState.queue.size - playerState.currentIndex - 1).coerceAtLeast(0)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 82.dp)
                        .clip(PixelShapes.Card)
                        .background(MaterialTheme.colorScheme.secondaryContainer)
                        .bouncyPress(
                            scale = 0.96f,
                            haptic = HapticFeedbackType.TextHandleMove,
                            onClick = onOpenQueue
                        )
                        .padding(14.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Queue",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                    )
                    AnimatedContent(
                        targetState = queuedCount,
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                        label = "queuedCountAnim"
                    ) { count ->
                        Text(
                            text = "$count queued",
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum")
                        )
                    }
                }
            }
        }

        if (needsAudioPermission) {
            item(key = "home_permission") {
                PermissionBannerCard(
                    onGrantClick = onRequestPermission,
                    onOpenSettingsClick = onOpenSettings
                )
            }
        }

        if (mostPlayed.isNotEmpty()) {
            item(key = "home_most_played_title") {
                Text(
                    text = "Most played",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            item(key = "home_most_played_row") {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(mostPlayed, key = { "mp_${it.track.id}" }) { entry ->
                        val t = remember(entry, liveMap) { entry.toDomain(liveMap) }
                        Column(
                            modifier = Modifier
                                .width(114.dp)
                                .animateItem(
                                    fadeInSpec = tween(180),
                                    placementSpec = spring(0.82f, Spring.StiffnessMediumLow),
                                    fadeOutSpec = tween(120)
                                )
                                .clip(PixelShapes.MediumCard)
                                .background(MaterialTheme.colorScheme.surface)
                                .bouncyPress(
                                    scale = 0.96f,
                                    onClick = { onPlayTrack(t, tracks) }
                                )
                                .padding(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(82.dp)
                                    .clip(PixelShapes.RowArt)
                                    .background(MaterialTheme.colorScheme.surfaceVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!t.artworkUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = remember(t.artworkUrl) {
                                            ImageRequest.Builder(context)
                                                .data(t.artworkUrl)
                                                .crossfade(220)
                                                .build()
                                        },
                                        contentDescription = t.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = t.title,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (entry.playCount == 1) "1 play" else "${entry.playCount} plays",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                }
            }
        }

        item(key = "home_jump_title") {
            Text(
                text = "Jump back in",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(top = 2.dp)
            )
        }

        if (jumpList.isEmpty()) {
            item(key = "home_empty") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(PixelShapes.Card)
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No songs yet. Tap Search or allow storage to scan phone music.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(jumpList, key = { "j_${it.first.id}" }) { (rawTrack, relTime) ->
                val displayTrack = remember(rawTrack, relTime) {
                    if (relTime != null) rawTrack.copy(artist = "${rawTrack.artist}  •  $relTime")
                    else rawTrack
                }
                TrackRowItem(
                    track = displayTrack,
                    isCurrentTrack = rawTrack.id == playerState.currentTrack?.id,
                    onPlayClick = { onPlayTrack(rawTrack, tracks) },
                    onMoreClick = { onMoreClick(rawTrack) },
                    modifier = Modifier.animateItem(
                        fadeInSpec = tween(180),
                        placementSpec = spring(0.82f, Spring.StiffnessMediumLow),
                        fadeOutSpec = tween(120)
                    )
                )
            }
        }
    }
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L)) / 1000L
    val m = totalSec / 60L
    val s = totalSec % 60L
    return "%d:%02d".format(m, s)
}
