package com.minimalpulse.music.ui.screens.search

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.minimalpulse.music.domain.model.Track
import com.minimalpulse.music.ui.components.AccountSettingsAvatar
import com.minimalpulse.music.ui.components.SearchShimmerList
import com.minimalpulse.music.ui.components.TrackRowItem
import com.minimalpulse.music.ui.components.bouncyPress
import kotlinx.coroutines.delay

private enum class SearchViewState {
    IDLE,
    LOADING,
    EMPTY,
    RESULTS
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    currentTrackId: String?,
    liveTracks: List<Track>,
    onPlayTrack: (Track, List<Track>) -> Unit,
    onMoreClick: (Track) -> Unit,
    userDisplayName: String? = null,
    userPhotoUrl: String? = null,
    onOpenThemeSettings: () -> Unit = {},
    viewModel: SearchViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
    val initialQuery = remember { viewModel.query.value }

    // Local synchronous TextFieldValue prevents Compose cursor-jump glitches while typing fast
    var fieldValue by remember {
        mutableStateOf(TextFieldValue(text = initialQuery, selection = TextRange(initialQuery.length)))
    }

    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    // Wait for directional tab transition to nearly settle before popping IME keyboard
    LaunchedEffect(Unit) {
        delay(180L)
        runCatching { focusRequester.requestFocus() }
        keyboardController?.show()
    }

    // Back gesture clears active search query before leaving Search tab
    BackHandler(enabled = fieldValue.text.isNotEmpty()) {
        fieldValue = TextFieldValue("")
        viewModel.clearQuery()
    }

    val liveMap = remember(liveTracks) { liveTracks.associateBy { it.id } }
    val filteredResults = remember(state.results, state.sourceFilter) {
        state.results.filter { t ->
            when (state.sourceFilter) {
                SearchSourceFilter.ALL -> true
                SearchSourceFilter.YT -> t.id.startsWith("yt:")
                SearchSourceFilter.SAAVN -> t.id.startsWith("js:") || (!t.isLocal && !t.id.startsWith("yt:") && !t.id.startsWith("aud:"))
                SearchSourceFilter.AUDIUS -> t.id.startsWith("aud:")
            }
        }.distinctBy { it.id }
    }

    val viewState = when {
        fieldValue.text.isBlank() -> SearchViewState.IDLE
        state.isSearching && state.results.isEmpty() -> SearchViewState.LOADING
        filteredResults.isEmpty() && !state.isSearching -> SearchViewState.EMPTY
        else -> SearchViewState.RESULTS
    }

    val trailingMode = when {
        state.isSearching -> 1
        fieldValue.text.isNotEmpty() -> 2
        else -> 0
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = 12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Search",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            AccountSettingsAvatar(
                userDisplayName = userDisplayName,
                photoUrl = userPhotoUrl,
                onClick = onOpenThemeSettings,
                size = 40.dp
            )
        }

        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = fieldValue,
            onValueChange = { updated ->
                fieldValue = updated
                viewModel.onQueryChange(updated.text)
            },
            placeholder = {
                Text(
                    text = "Search songs, artists, albums",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            trailingIcon = {
                AnimatedContent(
                    targetState = trailingMode,
                    transitionSpec = {
                        (fadeIn(tween(130)) + scaleIn(
                            initialScale = 0.72f,
                            animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMedium)
                        )) togetherWith (fadeOut(tween(100)) + scaleOut(targetScale = 0.72f))
                    },
                    label = "searchTrailingIcon"
                ) { mode ->
                    when (mode) {
                        1 -> Box(
                            modifier = Modifier.size(40.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        2 -> IconButton(onClick = {
                            fieldValue = TextFieldValue("")
                            viewModel.clearQuery()
                            runCatching { focusRequester.requestFocus() }
                            keyboardController?.show()
                        }) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        else -> Spacer(Modifier.size(40.dp))
                    }
                }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    viewModel.onSearchSubmitted(fieldValue.text)
                    keyboardController?.hide()
                }
            ),
            shape = CircleShape,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .focusRequester(focusRequester)
        )

        if (fieldValue.text.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(SearchSourceFilter.entries, key = { it.name }) { filter ->
                    val selected = state.sourceFilter == filter
                    val pillBg by animateColorAsState(
                        targetValue = if (selected) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant,
                        animationSpec = tween(160),
                        label = "searchFilterBg"
                    )
                    val pillText by animateColorAsState(
                        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        animationSpec = tween(160),
                        label = "searchFilterText"
                    )
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(pillBg)
                            .bouncyPress(
                                scale = 0.94f,
                                haptic = HapticFeedbackType.TextHandleMove,
                                onClick = { viewModel.setSourceFilter(filter) }
                            )
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = filter.label,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = pillText
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        AnimatedContent(
            targetState = viewState,
            transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
            label = "searchContentTransition"
        ) { target ->
            when (target) {
                SearchViewState.IDLE -> {
                    val context = LocalContext.current
                    val jumpBackTracks = remember(liveTracks) {
                        val spamPattern = Regex("""(pagalworld|pagalwor|djmaza|songs\.pk|wapking|mp3khan|jatt\.fm)""", RegexOption.IGNORE_CASE)
                        val rawFilePattern = Regex("""^\d{1,3}[._\s-]|_+""")
                        val seenTitles = mutableSetOf<String>()
                        liveTracks
                            .filter { track ->
                                !track.artworkUrl.isNullOrBlank() &&
                                    !rawFilePattern.containsMatchIn(track.title.trim()) &&
                                    !spamPattern.containsMatchIn(track.title) &&
                                    !spamPattern.containsMatchIn(track.artist)
                            }
                            .filter { track ->
                                val normKey = track.title.lowercase().replace(Regex("[^a-z0-9]"), "")
                                normKey.isNotEmpty() && seenTitles.add(normKey)
                            }
                            .take(10)
                    }
                    val moodTiles = remember {
                        listOf(
                            Triple("Bollywood 2000s", "Nostalgic hits", listOf(Color(0xFF5F2D21), Color(0xFF2A120D))),
                            Triple("Late Night Lo-Fi", "Chill & warm", listOf(Color(0xFF2A3552), Color(0xFF131929))),
                            Triple("Workout Boost", "High energy", listOf(Color(0xFF5C3A18), Color(0xFF26180A))),
                            Triple("Acoustic", "Soft & unplugged", listOf(Color(0xFF28473B), Color(0xFF11201A))),
                            Triple("Party Hits", "Dancefloor mix", listOf(Color(0xFF5A2444), Color(0xFF240E1C))),
                            Triple("90s Classics", "Golden melodies", listOf(Color(0xFF473F28), Color(0xFF1E1A10)))
                        )
                    }
                    val trendingTerms = remember {
                        listOf("Kun Faya Kun", "Raabta", "Tum Se Hi", "Ilahi", "Pee Loon")
                    }

                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 152.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        if (recentSearches.isNotEmpty()) {
                            item(key = "idle_recent") {
                                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Recent",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onBackground
                                        )
                                        TextButton(onClick = viewModel::clearRecentSearches) {
                                            Text("Clear", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        recentSearches.take(6).forEach { term ->
                                            val matchedTrack = liveTracks.firstOrNull {
                                                it.title.contains(term, ignoreCase = true) ||
                                                    it.artist.contains(term, ignoreCase = true)
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(16.dp))
                                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.52f))
                                                    .bouncyPress(
                                                        scale = 0.97f,
                                                        onClick = {
                                                            fieldValue = TextFieldValue(
                                                                text = term,
                                                                selection = TextRange(term.length)
                                                            )
                                                            viewModel.onQueryChange(term)
                                                        }
                                                    )
                                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(11.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(MaterialTheme.colorScheme.secondaryContainer),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (!matchedTrack?.artworkUrl.isNullOrBlank()) {
                                                        AsyncImage(
                                                            model = ImageRequest.Builder(context)
                                                                .data(matchedTrack?.artworkUrl)
                                                                .crossfade(180)
                                                                .build(),
                                                            contentDescription = term,
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier.fillMaxSize()
                                                        )
                                                    } else {
                                                        Icon(
                                                            imageVector = Icons.Rounded.History,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = matchedTrack?.title ?: term,
                                                        fontSize = 13.5.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = if (matchedTrack != null) {
                                                            "${matchedTrack.artist} • Tap to search"
                                                        } else {
                                                            "Recent search"
                                                        },
                                                        fontSize = 11.sp,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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

                        if (jumpBackTracks.isNotEmpty()) {
                            item(key = "idle_jump_back") {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        text = "Jump back in",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        items(jumpBackTracks, key = { "jb_" + it.id }) { track ->
                                            Column(
                                                modifier = Modifier
                                                    .width(106.dp)
                                                    .bouncyPress(
                                                        scale = 0.94f,
                                                        haptic = HapticFeedbackType.TextHandleMove,
                                                        onClick = {
                                                            keyboardController?.hide()
                                                            onPlayTrack(track, jumpBackTracks)
                                                        }
                                                    )
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(106.dp)
                                                        .clip(RoundedCornerShape(16.dp))
                                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (!track.artworkUrl.isNullOrBlank()) {
                                                        AsyncImage(
                                                            model = ImageRequest.Builder(context)
                                                                .data(track.artworkUrl)
                                                                .crossfade(200)
                                                                .build(),
                                                            contentDescription = track.title,
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier.fillMaxSize()
                                                        )
                                                    } else {
                                                        Icon(
                                                            imageVector = Icons.Rounded.MusicNote,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.primary,
                                                            modifier = Modifier.size(30.dp)
                                                        )
                                                    }
                                                }
                                                Spacer(Modifier.height(6.dp))
                                                Text(
                                                    text = track.title,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = track.artist,
                                                    fontSize = 10.5.sp,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "idle_moods") {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Browse moods & eras",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                moodTiles.chunked(2).forEach { pair ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        pair.forEach { (title, sub, colors) ->
                                            Column(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(72.dp)
                                                    .clip(RoundedCornerShape(18.dp))
                                                    .background(Brush.linearGradient(colors))
                                                    .bouncyPress(
                                                        scale = 0.95f,
                                                        haptic = HapticFeedbackType.TextHandleMove,
                                                        onClick = {
                                                            fieldValue = TextFieldValue(
                                                                text = title,
                                                                selection = TextRange(title.length)
                                                            )
                                                            viewModel.onQueryChange(title)
                                                            viewModel.onSearchSubmitted(title)
                                                        }
                                                    )
                                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                                verticalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    text = title,
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color.White,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = sub,
                                                    fontSize = 10.5.sp,
                                                    color = Color.White.copy(alpha = 0.78f),
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "idle_trending") {
                            Column(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Trending searches",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    trendingTerms.forEach { term ->
                                        Box(
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                                .bouncyPress(
                                                    scale = 0.95f,
                                                    onClick = {
                                                        fieldValue = TextFieldValue(
                                                            text = term,
                                                            selection = TextRange(term.length)
                                                        )
                                                        viewModel.onQueryChange(term)
                                                        viewModel.onSearchSubmitted(term)
                                                    }
                                                )
                                                .padding(horizontal = 13.dp, vertical = 7.dp)
                                        ) {
                                            Text(
                                                text = "↗ $term",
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
                }
                SearchViewState.LOADING -> {
                    SearchShimmerList(count = 7)
                }
                SearchViewState.EMPTY -> {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 56.dp, start = 24.dp, end = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = "No songs found",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                SearchViewState.RESULTS -> {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 140.dp)
                    ) {
                        items(items = filteredResults, key = { it.id }) { rawTrack ->
                            val track = liveMap[rawTrack.id] ?: rawTrack
                            TrackRowItem(
                                track = track,
                                isCurrentTrack = track.id == currentTrackId,
                                onPlayClick = {
                                    keyboardController?.hide()
                                    viewModel.onSearchSubmitted(fieldValue.text)
                                    onPlayTrack(track, filteredResults)
                                },
                                onMoreClick = { onMoreClick(track) },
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
        }
    }
}
