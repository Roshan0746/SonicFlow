package com.minimalpulse.music.ui.screens.home

import androidx.compose.animation.AnimatedContent
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.animation.scaleIn
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.clickable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import com.minimalpulse.music.core.prefs.FavoriteArtistEntry
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import com.minimalpulse.music.ui.components.AccountSettingsAvatar
import com.minimalpulse.music.ui.components.tourTarget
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
@OptIn(ExperimentalMaterial3Api::class)
fun HomeScreen(
    tracks: List<Track>,
    playHistory: List<PlayHistoryEntry>,
    suggestions: List<Track> = emptyList(),
    suggestionsTitle: String = "Made for you",
    suggestionsLoading: Boolean = false,
    onRefreshSuggestions: () -> Unit = {},
    quickPicks: List<Track> = emptyList(),
    quickPicksLoading: Boolean = false,
    onRefreshQuickPicks: () -> Unit = {},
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
    userPhotoUrl: String? = null,
    favoriteCount: Int = 0,
    favoriteOfflineCount: Int = 0,
    favoriteArtists: List<FavoriteArtistEntry> = emptyList(),
    onOpenFavorites: () -> Unit = {},
    onOpenArtist: (String, String?) -> Unit = { _, _ -> },
    onEditFavoriteArtists: () -> Unit = {}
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

    val resolvedQuickPicks = remember(quickPicks, suggestions, tracks) {
        if (quickPicks.size >= 6) {
            quickPicks.take(6)
        } else {
            val mfyIds = suggestions.take(12).map { it.id }.toSet()
            val merged = (quickPicks + suggestions.drop(12) + tracks.filter { it.id !in mfyIds } + tracks)
                .distinctBy { it.id }
            merged.take(6)
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 178.dp),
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
                AccountSettingsAvatar(
                    userDisplayName = userDisplayName,
                    photoUrl = userPhotoUrl,
                    onClick = onOpenThemeSettings,
                    size = 40.dp,
                    modifier = Modifier.tourTarget("account_avatar")
                )
            }
        }

        // M3 Expressive 2-Col Hero Bento (Favorites + Offline Ready) + Favorite Artists Row
        item(key = "home_favorites_hub") {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 96.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.30f), RoundedCornerShape(22.dp))
                            .bouncyPress(scale = 0.96f, onClick = onOpenFavorites)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFFFF6B8A).copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Favorite,
                                    contentDescription = "Favorites",
                                    tint = Color(0xFFFF6B8A),
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Column {
                            Text(
                                text = "Favorites",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (favoriteCount == 0) "No songs yet" else "$favoriteCount songs • $favoriteOfflineCount offline",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 96.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
                            .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f), RoundedCornerShape(22.dp))
                            .bouncyPress(scale = 0.96f, onClick = onOpenOfflineTab)
                            .padding(14.dp),
                        verticalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DownloadDone,
                                    contentDescription = "Offline Ready",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Column {
                            Text(
                                text = "Offline Ready",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = "$offlineCount saved on device",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.80f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (favoriteArtists.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Favorite Artists",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .clickable { onEditFavoriteArtists() }
                                    .padding(horizontal = 11.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "Edit",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(favoriteArtists, key = { "fav_artist_${it.name.lowercase()}" }) { artist ->
                                Column(
                                    modifier = Modifier
                                        .width(68.dp)
                                        .bouncyPress(scale = 0.94f, onClick = { onOpenArtist(artist.name, artist.artworkUrl) }),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(60.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (!artist.artworkUrl.isNullOrBlank()) {
                                            AsyncImage(
                                                model = remember(artist.artworkUrl) {
                                                    ImageRequest.Builder(context)
                                                        .data(artist.artworkUrl)
                                                        .crossfade(200)
                                                        .build()
                                                },
                                                contentDescription = artist.name,
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier.matchParentSize()
                                            )
                                        } else {
                                            val initials = artist.name.trim()
                                                .split(Regex("\\s+"))
                                                .take(2)
                                                .mapNotNull { it.firstOrNull()?.uppercaseChar() }
                                                .joinToString("")
                                                .ifBlank { "A" }
                                            Text(
                                                text = initials,
                                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    Text(
                                        text = artist.name,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (suggestions.isNotEmpty()) {
            item(key = "home_suggestions") {
                Column(
                    modifier = Modifier.tourTarget("made_for_you"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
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
                        var showContextSheet by remember { mutableStateOf(false) }
                        val contextLabel = remember {
                            com.minimalpulse.music.core.vibe.TimeAwareTasteBrain.currentPillLabel(context)
                        }
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.78f))
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.34f),
                                    CircleShape
                                )
                                .clickable { showContextSheet = true }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = contextLabel,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1
                            )
                        }
                        if (showContextSheet) {
                            val bucket = com.minimalpulse.music.core.vibe.TimeAwareTasteBrain.currentBucket()
                            val route = com.minimalpulse.music.core.vibe.TimeAwareTasteBrain.detectOutputRoute(context)
                            val anchorLabel = com.minimalpulse.music.core.vibe.VibeEngine.getAnchor()?.pillLabel ?: "Adaptive Flow"
                            ModalBottomSheet(
                                onDismissRequest = { showContextSheet = false },
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "Why these songs",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Time: ${bucket.label}  •  Output: ${route.label}",
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "Current vibe: $anchorLabel",
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 6.dp, bottom = 18.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary)
                                            .clickable {
                                                com.minimalpulse.music.core.vibe.VibeEngine.resetSessionPenalties()
                                                showContextSheet = false
                                                com.minimalpulse.music.ui.components.PixelToastManager.show(
                                                    message = "Vibe reset",
                                                    kind = com.minimalpulse.music.ui.components.PixelToastKind.INFO
                                                )
                                            }
                                            .padding(vertical = 12.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "Reset session vibe",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onPrimary
                                        )
                                    }
                                }
                            }
                        }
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
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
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
                                    Box(
                                        modifier = Modifier
                                            .size(26.dp)
                                            .clip(CircleShape)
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
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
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

        // Duplicate inline Search bar removed (detached Search orb stays in the floating dock)

        // V62: 2-Column Suggestions Quick-Pick Grid (replaces duplicate inline player)
        if (quickPicks.isNotEmpty()) {
            item(key = "home_quick_picks_2col") {
                Column(
                    modifier = Modifier.tourTarget("quick_picks"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Suggestions for you",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        val refreshScope = rememberCoroutineScope()
                        val tapSpin = remember { Animatable(0f) }
                        val loadingSpin = if (quickPicksLoading) {
                            val inf = rememberInfiniteTransition(label = "quickRefreshInf")
                            inf.animateFloat(
                                initialValue = 0f,
                                targetValue = 360f,
                                animationSpec = infiniteRepeatable(
                                    animation = tween(durationMillis = 720, easing = LinearEasing),
                                    repeatMode = RepeatMode.Restart
                                ),
                                label = "quickRefreshAngle"
                            ).value
                        } else {
                            0f
                        }
                        val pillBg by animateColorAsState(
                            targetValue = if (quickPicksLoading) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.88f)
                            },
                            animationSpec = tween(220),
                            label = "quickRefreshBg"
                        )
                        val pillFg by animateColorAsState(
                            targetValue = if (quickPicksLoading) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            animationSpec = tween(220),
                            label = "quickRefreshFg"
                        )
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(pillBg)
                                .border(
                                    width = 1.dp,
                                    color = if (quickPicksLoading) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                                    },
                                    shape = CircleShape
                                )
                                .bouncyPress(
                                    scale = 0.90f,
                                    haptic = HapticFeedbackType.TextHandleMove,
                                    onClick = {
                                        if (!quickPicksLoading) {
                                            refreshScope.launch {
                                                tapSpin.animateTo(
                                                    targetValue = tapSpin.value + 360f,
                                                    animationSpec = spring(
                                                        dampingRatio = 0.62f,
                                                        stiffness = Spring.StiffnessMediumLow
                                                    )
                                                )
                                            }
                                            onRefreshQuickPicks()
                                        }
                                    }
                                )
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh suggestions",
                                tint = pillFg,
                                modifier = Modifier
                                    .size(13.dp)
                                    .graphicsLayer {
                                        rotationZ = tapSpin.value + loadingSpin
                                    }
                            )
                            Text(
                                text = if (quickPicksLoading) "Refreshing" else "Refresh",
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = pillFg,
                                maxLines = 1
                            )
                        }
                    }

                    val picksKey = remember(resolvedQuickPicks) { resolvedQuickPicks.joinToString("|") { it.id } }
                    AnimatedContent(
                        targetState = picksKey to resolvedQuickPicks,
                        transitionSpec = {
                            (fadeIn(tween(240)) + scaleIn(
                                initialScale = 0.97f,
                                animationSpec = spring(
                                    dampingRatio = 0.78f,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            )) togetherWith fadeOut(tween(140))
                        },
                        label = "quickPicksSwap"
                    ) { (_, animatedPicks) ->
                        val rows = remember(animatedPicks) { animatedPicks.chunked(2) }
                        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                        rows.forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(9.dp)
                            ) {
                                pair.forEach { pick ->
                                    val isCurrent = playerState.currentTrack?.id == pick.id
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(60.dp)
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(
                                                if (isCurrent) MaterialTheme.colorScheme.primaryContainer
                                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                                            )
                                            .border(
                                                width = 1.dp,
                                                color = if (isCurrent) {
                                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                                                } else {
                                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f)
                                                },
                                                shape = RoundedCornerShape(16.dp)
                                            )
                                            .bouncyPress(
                                                scale = 0.96f,
                                                haptic = HapticFeedbackType.TextHandleMove,
                                                onClick = { onPlayTrack(pick, quickPicks) }
                                            )
                                            .padding(7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(9.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(46.dp)
                                                .clip(RoundedCornerShape(11.dp))
                                                .background(MaterialTheme.colorScheme.surface),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            if (!pick.artworkUrl.isNullOrBlank()) {
                                                AsyncImage(
                                                    model = remember(pick.artworkUrl) {
                                                        ImageRequest.Builder(context)
                                                            .data(pick.artworkUrl)
                                                            .crossfade(220)
                                                            .build()
                                                    },
                                                    contentDescription = pick.title,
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
                                            Box(
                                                modifier = Modifier
                                                    .size(19.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.Black.copy(alpha = 0.56f))
                                                    .border(
                                                        width = 1.dp,
                                                        color = Color.White.copy(alpha = 0.22f),
                                                        shape = CircleShape
                                                    ),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = if (isCurrent) Icons.Rounded.MusicNote else Icons.Rounded.PlayArrow,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(11.dp)
                                                )
                                            }
                                        }
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Text(
                                                text = pick.title,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (isCurrent) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onSurface
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = pick.artist,
                                                fontSize = 10.sp,
                                                color = if (isCurrent) {
                                                    MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                        }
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
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
                            shape = PixelShapes.Card
                        )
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
                        .border(
                            width = 1.dp,
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.28f),
                            shape = PixelShapes.Card
                        )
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
