package com.minimalpulse.music.ui.screens.search

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.minimalpulse.music.core.prefs.PlayerSettingsPreferences
import com.minimalpulse.music.data.repository.MusicRepository
import com.minimalpulse.music.domain.model.Track
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class SearchSourceFilter(val label: String) {
    ALL("All"),
    YT("YT"),
    SAAVN("Saavn"),
    AUDIUS("Audius")
}

data class SearchUiState(
    val results: List<Track> = emptyList(),
    val isSearching: Boolean = false,
    val sourceFilter: SearchSourceFilter = SearchSourceFilter.ALL
)

@OptIn(FlowPreview::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val repository: MusicRepository
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    val recentSearches: StateFlow<List<String>> = repository.recentSearches
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            _query
                .debounce(220L)
                .distinctUntilChanged()
                .collectLatest { rawQuery ->
                    val clean = rawQuery.trim()
                    if (clean.isEmpty()) {
                        _uiState.update { it.copy(results = emptyList(), isSearching = false) }
                        return@collectLatest
                    }

                    val offlineOnly = PlayerSettingsPreferences.isOfflineOnlyEnabled(appContext)
                    _uiState.update { it.copy(isSearching = true) }
                    val rawRanked = try {
                        repository.fuzzySearch(clean, includeOnline = !offlineOnly)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Throwable) {
                        emptyList()
                    }
                    val ranked = if (offlineOnly) {
                        rawRanked.filter { it.isLocal || it.isDownloaded }
                    } else {
                        rawRanked
                    }

                    // Ignore stale response if user kept typing while request was in flight
                    if (_query.value.trim() != clean) return@collectLatest

                    // Preserve FuzzySearchEngine relevance order!
                    // Only prefer Local/Saavn over YT/Audius when exact (title, artist) duplicates collide.
                    val dedupedMap = LinkedHashMap<String, Track>()
                    for (track in ranked) {
                        val key = "${track.title.lowercase().trim()}|${track.artist.lowercase().trim()}"
                        val existing = dedupedMap[key]
                        if (existing == null || sourcePriority(track) < sourcePriority(existing)) {
                            dedupedMap[key] = track
                        }
                    }
                    val deduped = dedupedMap.values.distinctBy { it.id }
                    _uiState.update {
                        it.copy(
                            results = deduped,
                            isSearching = false
                        )
                    }
                }
        }
    }

    private fun sourcePriority(track: Track): Int = when {
        track.isLocal -> 0
        track.isDownloaded -> 1
        track.id.startsWith("js:") -> 2
        track.id.startsWith("yt:") -> 3
        track.id.startsWith("aud:") -> 4
        else -> 2
    }

    fun setSourceFilter(filter: SearchSourceFilter) {
        _uiState.update { it.copy(sourceFilter = filter) }
    }

    fun onQueryChange(newQuery: String) {
        _query.value = newQuery
        if (newQuery.isBlank()) {
            _uiState.update { it.copy(results = emptyList(), isSearching = false) }
        }
    }

    fun onSearchSubmitted(query: String) {
        viewModelScope.launch {
            try {
                repository.saveRecentSearch(query)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Non-fatal: never crash search on history DB write
            }
        }
    }

    fun clearQuery() {
        onQueryChange("")
    }

    fun clearRecentSearches() {
        viewModelScope.launch {
            try {
                repository.clearRecentSearches()
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
                // Non-fatal
            }
        }
    }
}
