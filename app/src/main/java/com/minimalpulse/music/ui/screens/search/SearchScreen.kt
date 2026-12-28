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
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.minimalpulse.music.domain.model.Track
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
        }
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
        Text(
            text = "Search",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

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
                    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                        if (recentSearches.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Recent",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(onClick = viewModel::clearRecentSearches) {
                                    Text("Clear", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                recentSearches.forEach { term ->
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(20.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .bouncyPress(
                                                scale = 0.95f,
                                                onClick = {
                                                    fieldValue = TextFieldValue(
                                                        text = term,
                                                        selection = TextRange(term.length)
                                                    )
                                                    viewModel.onQueryChange(term)
                                                }
                                            )
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.History,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = term,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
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
                            text = "No matching tracks found",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                SearchViewState.RESULTS -> {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 176.dp)
                    ) {
                        items(items = filteredResults, key = { it.id }) { rawTrack ->
                            val track = liveMap[rawTrack.id] ?: rawTrack
                            TrackRowItem(
                                track = track,
                                isCurrentTrack = track.id == currentTrackId,
                                onPlayClick = {
                                    keyboardController?.hide()
                                    viewModel.onSearchSubmitted(fieldValue.text)
                                    onPlayTrack(track, state.results)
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
