package com.codershubinc.aaxion_desk.feature.mediahub

import com.codershubinc.aaxion_desk.core.external.watchlibrary.MediaHubFilter
import com.codershubinc.aaxion_desk.core.external.watchlibrary.MediaHubSort
import com.codershubinc.aaxion_desk.core.external.watchlibrary.WatchLibraryApi
import com.codershubinc.aaxion_desk.core.external.watchlibrary.WatchLibraryManager
import com.codershubinc.aaxion_desk.core.external.watchlibrary.WatchLibraryMediaEntry
import com.codershubinc.aaxion_desk.core.external.watchlibrary.WatchLibraryResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MediaHubUiState(
    val entries: List<WatchLibraryMediaEntry> = emptyList(),
    val totalCount: Int = 0,
    val currentPage: Int = 1,
    val selectedFilter: MediaHubFilter = MediaHubFilter.ALL,
    val selectedSort: MediaHubSort = MediaHubSort.MODIFIED,
    val selectedStatus: String? = null,
    val selectedGenre: String? = null,
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val errorMessage: String? = null
) {
    val availableStatuses: List<String> get() = WatchLibraryApi.extractAvailableStatuses(entries)
    val availableGenres: List<String> get() = WatchLibraryApi.extractAvailableGenres(entries)
    val filteredEntries: List<WatchLibraryMediaEntry>
        get() = WatchLibraryApi.filterAndSort(
            entries = entries,
            filter = selectedFilter,
            selectedStatus = selectedStatus,
            selectedGenre = selectedGenre,
            query = searchQuery,
            sort = selectedSort
        )
    val canLoadMore: Boolean get() = entries.size < totalCount && !isLoadingMore
}

class MediaHubViewModel(
    private val scope: CoroutineScope,
    private val watchLibraryManager: WatchLibraryManager
) {
    private val _uiState = MutableStateFlow(MediaHubUiState())
    val uiState: StateFlow<MediaHubUiState> = _uiState.asStateFlow()
    private var loadedOnce = false
    private var refreshJob: Job? = null

    fun ensureLoaded() {
        if (loadedOnce) return
        loadedOnce = true
        refresh()
    }

    fun reset() {
        refreshJob?.cancel()
        refreshJob = null
        loadedOnce = false
        _uiState.value = MediaHubUiState()
    }

    fun refresh() {
        refreshJob?.cancel()
        refreshJob = scope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null, currentPage = 1) }
            val sort = _uiState.value.selectedSort
            when (val res = WatchLibraryApi.fetchLibraryPage(
                baseUrl = watchLibraryManager.getBaseUrl(),
                apiKey = watchLibraryManager.getApiKey(),
                page = 1,
                limit = WatchLibraryApi.DEFAULT_PAGE_SIZE,
                sort = sort
            )) {
                is WatchLibraryResult.Success -> {
                    _uiState.update {
                        it.copy(
                            entries = res.data.items,
                            totalCount = res.data.total,
                            currentPage = 1,
                            isLoading = false,
                            errorMessage = null
                        )
                    }
                }
                is WatchLibraryResult.Error -> {
                    _uiState.update { it.copy(isLoading = false, errorMessage = res.message) }
                }
            }
        }
    }

    fun loadMore() {
        val state = _uiState.value
        if (!state.canLoadMore) return
        val nextPage = state.currentPage + 1
        scope.launch {
            _uiState.update { it.copy(isLoadingMore = true) }
            when (val res = WatchLibraryApi.fetchLibraryPage(
                baseUrl = watchLibraryManager.getBaseUrl(),
                apiKey = watchLibraryManager.getApiKey(),
                page = nextPage,
                limit = WatchLibraryApi.DEFAULT_PAGE_SIZE,
                sort = state.selectedSort
            )) {
                is WatchLibraryResult.Success -> {
                    _uiState.update { curr ->
                        val merged = (curr.entries + res.data.items).distinctBy { it.id }
                        curr.copy(
                            entries = merged,
                            totalCount = res.data.total.coerceAtLeast(merged.size),
                            currentPage = nextPage,
                            isLoadingMore = false
                        )
                    }
                }
                is WatchLibraryResult.Error -> {
                    _uiState.update { it.copy(isLoadingMore = false, errorMessage = res.message) }
                }
            }
        }
    }

    fun setFilter(filter: MediaHubFilter) {
        _uiState.update { it.copy(selectedFilter = filter) }
    }

    fun setSort(sort: MediaHubSort) {
        _uiState.update { it.copy(selectedSort = sort) }
        refresh()
    }

    fun setStatus(status: String?) {
        _uiState.update { it.copy(selectedStatus = if (it.selectedStatus == status) null else status) }
    }

    fun setGenre(genre: String?) {
        _uiState.update { it.copy(selectedGenre = if (it.selectedGenre == genre) null else genre) }
    }

    fun setQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun clearFilters() {
        _uiState.update {
            it.copy(
                selectedFilter = MediaHubFilter.ALL,
                selectedStatus = null,
                selectedGenre = null,
                searchQuery = ""
            )
        }
    }
}
