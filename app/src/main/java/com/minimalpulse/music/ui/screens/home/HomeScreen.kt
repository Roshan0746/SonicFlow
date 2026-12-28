package com.minimalpulse.music.ui.screens.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.minimalpulse.music.core.prefs.UserPlaylist
import com.minimalpulse.music.domain.model.PlayerUiState
import com.minimalpulse.music.domain.model.Track
import com.minimalpulse.music.ui.components.EchooInsets
import com.minimalpulse.music.ui.components.PermissionBannerCard
import com.minimalpulse.music.ui.components.TrackRowItem
import com.minimalpulse.music.ui.components.bouncyPress
import com.minimalpulse.music.ui.theme.LocalAmbientColors
import com.minimalpulse.music.ui.theme.PixelShapes

enum class HomeFilterPill(val label: String) {
    ALL("All"),
    PLAYLISTS("Playlists"),
    OFFLINE("Offline"),
    MADE_FOR_YOU("Made for you"),
    SUGGESTIONS("Suggestions")
}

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
    onOpenOfflineTab: () -> Unit,
    onOpenQueue: () -> Unit,
    onExpandPlayer: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onMoreClick: (Track) -> Unit,
    userDisplayName: String? = null,
    playlists: List<UserPlaylist> = emptyList(),
    offlineTracks: List<Track> = emptyList()
) {
    val context = LocalContext.current
    val ambient = LocalAmbientColors.current
    var selectedPill by remember { mutableStateOf(HomeFilterPill.ALL) }

    val liveMap = remember(tracks) { tracks.associateBy { it.id } }
    val mostPlayed = remember(playHistory) {
        playHistory
            .filter { it.playCount >= 1 }
            .sortedByDescending { it.playCount }
            .take(10)
    }
    val greetingTitle = remember(userDisplayName) {
        val clean = userDisplayName?.trim().orEmpty()
        if (clean.isEmpty()) "Your music"
        else "Hey ${clean.split(Regex("\\s+")).first()}"
    }
    val avatarChar = remember(userDisplayName) {
        val clean = userDisplayName?.trim().orEmpty()
        if (clean.isEmpty()) "G" else clean.first().uppercaseChar().toString()
    }
    val resolvedOfflineTracks = remember(offlineTracks, tracks) {
        if (offlineTracks.isNotEmpty()) offlineTracks
        else tracks.filter { it.isDownloaded || it.isLocal }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 10.dp,
            bottom = EchooInsets.LIST_BOTTOM_WITH_MINI_DP.dp
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // ECHOO Header: Greeting + Search circle + Profile Avatar
        item(key = "echoo_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "PIXEL PLAYER",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.4.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = greetingTitle,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(ambient.glassSurface)
                            .border(1.dp, ambient.glassBorder, CircleShape)
                            .bouncyPress(
                                scale = 0.90f,
                                haptic = HapticFeedbackType.TextHandleMove,
                                onClick = onOpenSearch
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Search",
                            tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(ambient.accent)
                            .bouncyPress(
                                scale = 0.90f,
                                haptic = HapticFeedbackType.TextHandleMove,
                                onClick = onOpenThemeSettings
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = avatarChar,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = ambient.onAccent
                        )
                    }
                }
            }
        }

        // Top 5 Horizontal Filter Pills (Zero new backend calls)
        item(key = "echoo_filter_pills") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(end = 4.dp)
            ) {
                items(HomeFilterPill.entries, key = { it.name }) { pill ->
                    val active = selectedPill == pill
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (active) ambient.accent else ambient.glassSurface)
                            .border(
                                width = 1.dp,
                                color = if (active) ambient.accent else ambient.glassBorder,
                                shape = CircleShape
                            )
                            .bouncyPress(
                                scale = 0.94f,
                                haptic = HapticFeedbackType.TextHandleMove,
                                onClick = { selectedPill = pill }
                            )
                            .padding(horizontal = 15.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = pill.label,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (active) ambient.onAccent else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        if (needsAudioPermission) {
            item(key = "permission_banner") {
                PermissionBannerCard(
                    onRequest = onRequestPermission,
                    onOpenSettings = onOpenSettings
                )
            }
        }

        // Dynamic Body per Selected Filter Pill
        when (selectedPill) {
            HomeFilterPill.ALL -> {
                item(key = "hero_mood_banner") {
                    val moodBrush = Brush.linearGradient(
                        listOf(
                            ambient.accent.copy(alpha = 0.86f),
                            ambient.accent.copy(alpha = 0.42f),
                            Color(0xFF1A1926)
                        )
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(26.dp))
                            .background(moodBrush)
                            .border(1.dp, ambient.glassBorder, RoundedCornerShape(26.dp))
                            .bouncyPress(
                                scale = 0.985f,
                                onClick = {
                                    val target = playerState.currentTrack ?: suggestions.firstOrNull() ?: tracks.firstOrNull()
                                    if (target != null) {
                                        if (playerState.currentTrack != null) onExpandPlayer()
                                        else onPlayTrack(target, if (suggestions.isNotEmpty()) suggestions else tracks)
                                    }
                                }
                            )
                            .padding(18.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "For you",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                            Text(
                                text = if (playerState.currentTrack != null) {
                                    playerState.currentTrack.title
                                } else {
                                    "Music for Your Mood"
                                },
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (playerState.currentTrack != null) {
                                    playerState.currentTrack.artist
                                } else {
                                    suggestionsTitle
                                },
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.82f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(Color.Black.copy(alpha = 0.62f))
                                    .padding(horizontal = 14.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (playerState.currentTrack != null) "Open Player" else "Play Mix",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                // Compact Offline Vault + Up Next Bento
                item(key = "quick_bento") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(22.dp))
                                .background(ambient.glassSurface)
                                .border(1.dp, ambient.glassBorder, RoundedCornerShape(22.dp))
                                .bouncyPress(scale = 0.96f, onClick = { selectedPill = HomeFilterPill.OFFLINE })
                                .padding(14.dp)
                        ) {
                            Text(
                                text = "Offline Vault",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "$offlineCount tracks",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(22.dp))
                                .background(ambient.glassSurface)
                                .border(1.dp, ambient.glassBorder, RoundedCornerShape(22.dp))
                                .bouncyPress(scale = 0.96f, onClick = onOpenQueue)
                                .padding(14.dp)
                        ) {
                            Text(
                                text = "Up Next Queue",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "${playerState.queue.size} queued",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                if (suggestions.isNotEmpty()) {
                    item(key = "all_mfy_row") {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Made for you",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = "See all",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ambient.accent,
                                    modifier = Modifier.bouncyPress(scale = 0.92f) {
                                        selectedPill = HomeFilterPill.MADE_FOR_YOU
                                    }
                                )
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                items(suggestions.take(10), key = { "mfy_${it.id}" }) { sug ->
                                    SuggestionCardTile(
                                        track = sug,
                                        onClick = { onPlayTrack(sug, suggestions) },
                                        onMoreClick = { onMoreClick(sug) }
                                    )
                                }
                                item(key = "mfy_refresh_tile") {
                                    Column(
                                        modifier = Modifier
                                            .width(108.dp)
                                            .height(126.dp)
                                            .clip(PixelShapes.CardArt)
                                            .background(ambient.glassSurface)
                                            .border(1.dp, ambient.glassBorder, PixelShapes.CardArt)
                                            .bouncyPress(
                                                scale = 0.95f,
                                                haptic = HapticFeedbackType.TextHandleMove,
                                                onClick = { if (!suggestionsLoading) onRefreshSuggestions() }
                                            ),
                                        verticalArrangement = Arrangement.Center,
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        if (suggestionsLoading) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(22.dp),
                                                strokeWidth = 2.2.dp,
                                                color = ambient.accent
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.Refresh,
                                                contentDescription = "Refresh",
                                                tint = ambient.accent,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Text(
                                            text = "New songs",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "most_played_header") {
                    Text(
                        text = if (mostPlayed.isNotEmpty()) "Most played" else "Quick picks",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                val rows: List<Track> = if (mostPlayed.isNotEmpty()) {
                    mostPlayed.map { it.toDomain(liveMap) }
                } else {
                    tracks.take(12)
                }
                items(rows, key = { "all_row_${it.id}" }) { track ->
                    TrackRowItem(
                        track = track,
                        isPlaying = playerState.currentTrack?.id == track.id && playerState.isPlaying,
                        onClick = { onPlayTrack(track, rows) },
                        onMoreClick = { onMoreClick(track) }
                    )
                }
            }

            HomeFilterPill.PLAYLISTS -> {
                item(key = "playlists_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Your Playlists (${playlists.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Manage in Library",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ambient.accent,
                            modifier = Modifier.bouncyPress(scale = 0.94f, onClick = onOpenOfflineTab)
                        )
                    }
                }
                if (playlists.isEmpty()) {
                    item(key = "playlists_empty") {
                        EmptyPillHint("No playlists yet — create or import one in Library.")
                    }
                } else {
                    items(playlists, key = { "home_pl_${it.id}" }) { pl ->
                        val plTracks = pl.trackIds.mapNotNull { liveMap[it] }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(ambient.glassSurface)
                                .border(1.dp, ambient.glassBorder, RoundedCornerShape(20.dp))
                                .bouncyPress(
                                    scale = 0.98f,
                                    onClick = {
                                        val first = plTracks.firstOrNull()
                                        if (first != null) onPlayTrack(first, plTracks)
                                        else onOpenOfflineTab()
                                    }
                                )
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = pl.name,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${pl.trackIds.size} songs",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(ambient.accent),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Play playlist",
                                    tint = ambient.onAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            HomeFilterPill.OFFLINE -> {
                item(key = "offline_hero") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(ambient.glassSurface)
                            .border(1.dp, ambient.glassBorder, RoundedCornerShape(24.dp))
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "OFFLINE VAULT",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.1.sp,
                                color = ambient.accent
                            )
                            Text(
                                text = "${resolvedOfflineTracks.size} ready offline",
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (resolvedOfflineTracks.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(ambient.accent)
                                    .bouncyPress(scale = 0.94f) {
                                        onPlayTrack(resolvedOfflineTracks.first(), resolvedOfflineTracks)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 9.dp)
                            ) {
                                Text(
                                    text = "Play All",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ambient.onAccent
                                )
                            }
                        }
                    }
                }
                if (resolvedOfflineTracks.isEmpty()) {
                    item(key = "offline_empty") {
                        EmptyPillHint("No offline songs yet — download tracks to play anywhere.")
                    }
                } else {
                    items(resolvedOfflineTracks, key = { "home_off_${it.id}" }) { track ->
                        TrackRowItem(
                            track = track,
                            isPlaying = playerState.currentTrack?.id == track.id && playerState.isPlaying,
                            onClick = { onPlayTrack(track, resolvedOfflineTracks) },
                            onMoreClick = { onMoreClick(track) }
                        )
                    }
                }
            }

            HomeFilterPill.MADE_FOR_YOU -> {
                item(key = "mfy_tab_header") {
                    Column {
                        Text(
                            text = "Made for you",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "$suggestionsTitle • Locked until manual refresh",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (suggestions.isEmpty()) {
                    item(key = "mfy_empty") {
                        EmptyPillHint("Play a song or tap Refresh below to load personalized picks.")
                    }
                } else {
                    items(suggestions.chunked(2), key = { row -> "grid_${row.joinToString("_") { it.id }}" }) { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            pair.forEach { sug ->
                                Box(modifier = Modifier.weight(1f)) {
                                    SuggestionCardTile(
                                        track = sug,
                                        fullWidth = true,
                                        onClick = { onPlayTrack(sug, suggestions) },
                                        onMoreClick = { onMoreClick(sug) }
                                    )
                                }
                            }
                            if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
                item(key = "mfy_manual_refresh_btn") {
                    ManualRefreshPillButton(
                        label = "Load Fresh Made For You",
                        loading = suggestionsLoading,
                        onClick = onRefreshSuggestions
                    )
                }
            }

            HomeFilterPill.SUGGESTIONS -> {
                item(key = "sug_tab_header") {
                    Column {
                        Text(
                            text = "Suggestions",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Stays locked while you play • Tap ⋮ to save or open album",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (suggestions.isEmpty()) {
                    item(key = "sug_empty") {
                        EmptyPillHint("No suggestions yet — tap Refresh below.")
                    }
                } else {
                    items(suggestions, key = { "home_sug_${it.id}" }) { track ->
                        TrackRowItem(
                            track = track,
                            isPlaying = playerState.currentTrack?.id == track.id && playerState.isPlaying,
                            onClick = { onPlayTrack(track, suggestions) },
                            onMoreClick = { onMoreClick(track) }
                        )
                    }
                }
                item(key = "sug_manual_refresh_btn") {
                    ManualRefreshPillButton(
                        label = "Load Fresh Suggestions",
                        loading = suggestionsLoading,
                        onClick = onRefreshSuggestions
                    )
                }
            }
        }
    }
}

@Composable
private fun SuggestionCardTile(
    track: Track,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
    fullWidth: Boolean = false
) {
    val context = LocalContext.current
    val ambient = LocalAmbientColors.current
    val widthMod = if (fullWidth) Modifier.fillMaxWidth() else Modifier.width(128.dp)
    val artMod = if (fullWidth) {
        Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
    } else {
        Modifier.size(128.dp)
    }

    Column(
        modifier = widthMod
            .clip(PixelShapes.CardArt)
            .bouncyPress(scale = 0.96f, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = artMod
                .clip(PixelShapes.CardArt)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            if (!track.artworkUrl.isNullOrBlank()) {
                AsyncImage(
                    model = remember(track.artworkUrl) {
                        ImageRequest.Builder(context)
                            .data(track.artworkUrl)
                            .crossfade(240)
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
                    tint = ambient.accent
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.58f))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) {
                Text(
                    text = if (track.isDownloaded) "OFF" else "YT",
                    fontSize = 8.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.52f))
                    .bouncyPress(
                        scale = 0.88f,
                        haptic = HapticFeedbackType.TextHandleMove,
                        onClick = onMoreClick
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
            text = track.title,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = track.artist,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ManualRefreshPillButton(
    label: String,
    loading: Boolean,
    onClick: () -> Unit
) {
    val ambient = LocalAmbientColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(ambient.glassSurface)
            .border(1.dp, ambient.glassBorder, CircleShape)
            .bouncyPress(
                scale = 0.97f,
                haptic = HapticFeedbackType.TextHandleMove,
                onClick = { if (!loading) onClick() }
            )
            .padding(vertical = 13.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = ambient.accent
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = null,
                tint = ambient.accent,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun EmptyPillHint(message: String) {
    val ambient = LocalAmbientColors.current
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(ambient.glassSurface)
            .border(1.dp, ambient.glassBorder, RoundedCornerShape(22.dp))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
