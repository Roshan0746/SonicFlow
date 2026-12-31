package com.minimalpulse.music.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Whatshot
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.minimalpulse.music.core.prefs.PlayHistoryEntry
import com.minimalpulse.music.core.prefs.PlayHistoryStore
import com.minimalpulse.music.domain.model.Track
import com.minimalpulse.music.ui.theme.PixelShapes

enum class SmartPlaylistKind(val title: String, val subtitle: String) {
    MOST_PLAYED("Most Played", "Your top repeats"),
    RECENTLY_ADDED("Recently Added", "Fresh offline picks"),
    FORGOTTEN_GEMS("Forgotten Gems", "Unplayed 30+ days")
}

data class SmartPlaylistUi(
    val kind: SmartPlaylistKind,
    val tracks: List<Track>
)

private const val THIRTY_DAYS_MS = 30L * 24L * 60L * 60L * 1000L

fun buildSmartPlaylists(
    history: List<PlayHistoryEntry>,
    allTracks: List<Track>
): List<SmartPlaylistUi> {
    val liveMap = allTracks.associateBy { it.id }
    val mostPlayed = history
        .sortedByDescending { it.playCount }
        .take(25)
        .map { it.toDomain(liveMap) }

    val recentlyAdded = allTracks
        .filter { it.isDownloaded || it.isLocal }
        .take(30)

    val cutoff = System.currentTimeMillis() - THIRTY_DAYS_MS
    val recentIds = history.filter { it.lastPlayedAtMs >= cutoff }.map { it.track.id }.toSet()
    val forgottenGems = allTracks
        .filter { (it.isDownloaded || it.isLocal) && it.id !in recentIds }
        .take(25)

    return listOf(
        SmartPlaylistUi(SmartPlaylistKind.MOST_PLAYED, mostPlayed),
        SmartPlaylistUi(SmartPlaylistKind.RECENTLY_ADDED, recentlyAdded),
        SmartPlaylistUi(SmartPlaylistKind.FORGOTTEN_GEMS, forgottenGems)
    ).filter { it.tracks.isNotEmpty() }
}

/**
 * Horizontal strip of auto-generated local Smart Playlists (no Room migrations needed).
 */
@Composable
fun SmartPlaylistsRow(
    allTracks: List<Track>,
    onPlayList: (List<Track>) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val history = remember(allTracks.size) { PlayHistoryStore.load(context) }
    val smartLists = remember(history, allTracks) { buildSmartPlaylists(history, allTracks) }
    if (smartLists.isEmpty()) return

    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = "SMART MIXES",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            smartLists.take(3).forEach { item ->
                val icon: ImageVector = when (item.kind) {
                    SmartPlaylistKind.MOST_PLAYED -> Icons.Rounded.Whatshot
                    SmartPlaylistKind.RECENTLY_ADDED -> Icons.Rounded.AutoAwesome
                    SmartPlaylistKind.FORGOTTEN_GEMS -> Icons.Rounded.History
                }
                val shortLabel = when (item.kind) {
                    SmartPlaylistKind.MOST_PLAYED -> "Most Played"
                    SmartPlaylistKind.RECENTLY_ADDED -> "Recent"
                    SmartPlaylistKind.FORGOTTEN_GEMS -> "Forgotten"
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(PixelShapes.MediumCard)
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable { onPlayList(item.tracks) }
                        .padding(horizontal = 10.dp, vertical = 11.dp),
                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = shortLabel,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Play $shortLabel",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = shortLabel,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${item.tracks.size} songs",
                            fontSize = 10.5.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

/**
 * Collapsible 100% local Offline Listening Wrapped Card (Total plays, Top 5 artists, Top 5 songs).
 */
@Composable
fun OfflineListeningStatsCard(
    allTracks: List<Track>,
    onPlayTrack: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val history = remember(allTracks.size) { PlayHistoryStore.load(context) }
    if (history.isEmpty()) return

    var expanded by remember { mutableStateOf(false) }
    val liveMap = remember(allTracks) { allTracks.associateBy { it.id } }
    val totalPlays = remember(history) { history.sumOf { it.playCount } }
    val topArtists = remember(history) {
        history
            .groupBy { it.track.artist.split(",", "&").firstOrNull()?.trim().orEmpty().ifBlank { "Unknown" } }
            .mapValues { (_, list) -> list.sumOf { it.playCount } }
            .entries
            .sortedByDescending { it.value }
            .take(5)
    }
    val topSongs = remember(history, liveMap) {
        history
            .sortedByDescending { it.playCount }
            .take(5)
            .map { it.toDomain(liveMap) to it.playCount }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(PixelShapes.MediumCard)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Insights,
                    contentDescription = "Listening Stats",
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Listening Stats",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "$totalPlays plays • ${history.size} songs • Top: ${topArtists.firstOrNull()?.key ?: "—"}",
                    fontSize = 11.5.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = if (expanded) "Collapse" else "Expand",
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "TOP ARTISTS",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.7.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    topArtists.forEachIndexed { idx, (artist, count) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${idx + 1}. $artist",
                                fontSize = 12.5.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "$count plays",
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "TOP SONGS",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.7.sp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    topSongs.forEachIndexed { idx, (track, count) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onPlayTrack(track) }
                                .padding(vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${idx + 1}. ${track.title}",
                                fontSize = 12.5.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "$count×",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}
