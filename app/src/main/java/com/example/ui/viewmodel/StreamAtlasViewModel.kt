package com.example.ui.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.UserPreferencesRepository
import com.example.data.model.AppDisplayPreferences
import com.example.data.model.ContentSafetyFilter
import com.example.data.model.DiscoveryGenre
import com.example.data.model.GlobalAvailabilityReport
import com.example.data.model.LibraryServiceFilter
import com.example.data.model.MediaFilter
import com.example.data.model.MediaType
import com.example.data.model.NetflixCountry
import com.example.data.model.NetflixCountryCatalog
import com.example.data.model.SeasonStreamingInfo
import com.example.data.model.SeriesSeasonReport
import com.example.data.model.StreamingTitle
import com.example.data.model.WatchlistSortMode
import com.example.data.model.WorldRegion
import com.example.data.remote.CatalogTitlesResult
import com.example.data.repository.StreamingRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "StreamAtlasViewModel"

sealed interface TitlesUiState {
    data object Loading : TitlesUiState
    data class Success(val titles: List<StreamingTitle>) : TitlesUiState
    data class Error(val message: String) : TitlesUiState
}

sealed interface AvailabilityUiState {
    data object Idle : AvailabilityUiState
    data class Scanning(val report: GlobalAvailabilityReport) : AvailabilityUiState
    data class Loaded(val report: GlobalAvailabilityReport) : AvailabilityUiState
    data class Error(val message: String) : AvailabilityUiState
}

data class SearchTabState(
    val query: String = "",
    val mediaFilter: MediaFilter = MediaFilter.ALL,
    val selectedGenre: DiscoveryGenre = DiscoveryGenre.ALL,
    val detectedGenre: DiscoveryGenre? = null,
    val minImdbScore: Double? = null,
    val selectedService: LibraryServiceFilter = LibraryServiceFilter.ALL,
    val contentSafetyFilter: ContentSafetyFilter = ContentSafetyFilter.DEFAULT,
    val hidden18PlusCount: Int = 0,
    val isSearchActive: Boolean = false,
    val trendingState: TitlesUiState = TitlesUiState.Loading,
    val searchState: TitlesUiState = TitlesUiState.Success(emptyList())
) {
    val hasActiveDiscoveryFilters: Boolean
        get() = selectedGenre != DiscoveryGenre.ALL ||
            minImdbScore != null ||
            selectedService != LibraryServiceFilter.ALL
}

sealed interface SeasonsUiState {
    data object Idle : SeasonsUiState
    data object Loading : SeasonsUiState
    data class Loaded(val report: SeriesSeasonReport) : SeasonsUiState
    data class Error(val message: String) : SeasonsUiState
}

data class TitleDetailState(
    val title: StreamingTitle? = null,
    val availabilityState: AvailabilityUiState = AvailabilityUiState.Idle,
    val seasonsState: SeasonsUiState = SeasonsUiState.Idle,
    val lastKnownSeasons: List<SeasonStreamingInfo> = emptyList(),
    val selectedSeasonCountryCode: String = "US",
    val isLoadingRottenTomatoes: Boolean = false,
    val selectedProviderKey: String? = null,
    val selectedRegion: WorldRegion = WorldRegion.ALL,
    val countrySearchQuery: String = "",
    val showAvailableCountriesSection: Boolean = true,
    val showUnavailableSection: Boolean = false
)

class StreamAtlasViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = StreamingRepository.shared
    private val preferences = UserPreferencesRepository(application.applicationContext)

    val homeCountry: StateFlow<NetflixCountry> = preferences.homeCountryCode
        .map { code -> NetflixCountryCatalog.findByCode(code) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = NetflixCountryCatalog.findByCode("US")
        )

    val recentSearches: StateFlow<List<String>> = preferences.recentSearches
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val useLocalWatchlist: StateFlow<Boolean> = preferences.useLocalWatchlist
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = false
        )

    val watchlistSortMode: StateFlow<WatchlistSortMode> = preferences.watchlistSortMode
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = WatchlistSortMode.DEFAULT
        )

    val displayPreferences: StateFlow<AppDisplayPreferences> = preferences.displayPreferences
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = AppDisplayPreferences.DETAILED
        )

    private val _searchTabState = MutableStateFlow(SearchTabState())
    val searchTabState: StateFlow<SearchTabState> = _searchTabState.asStateFlow()

    private val _detailState = MutableStateFlow(TitleDetailState())
    val detailState: StateFlow<TitleDetailState> = _detailState.asStateFlow()

    private var searchJob: Job? = null
    private var trendingJob: Job? = null
    private var availabilityJob: Job? = null
    private var seasonsJob: Job? = null
    private var detailRatingJob: Job? = null
    private var searchRtJob: Job? = null
    private var trendingRtJob: Job? = null
    private var hasUserManuallyPickedSeasonCountry: Boolean = false

    init {
        viewModelScope.launch {
            val savedCode = preferences.homeCountryCode.first()
            val savedDisplay = preferences.displayPreferences.first()
            val initialCountry = NetflixCountryCatalog.findByCode(savedCode)
            _searchTabState.update { it.copy(contentSafetyFilter = savedDisplay.contentSafetyFilter) }
            loadTrendingStreaming(initialCountry.code, MediaFilter.ALL)
        }
    }

    fun onQueryChanged(newQuery: String) {
        _searchTabState.update {
            it.copy(
                query = newQuery,
                isSearchActive = newQuery.isNotBlank()
            )
        }
        searchJob?.cancel()
        if (newQuery.isBlank()) {
            _searchTabState.update {
                it.copy(
                    detectedGenre = null,
                    searchState = TitlesUiState.Success(emptyList())
                )
            }
            return
        }
        searchJob = viewModelScope.launch {
            delay(380L)
            executeSearch(newQuery, saveRecent = false)
        }
    }

    fun onSearchSubmitted(queryOverride: String? = null) {
        val targetQuery = (queryOverride ?: _searchTabState.value.query).trim()
        if (targetQuery.isBlank()) return
        searchJob?.cancel()
        _searchTabState.update {
            it.copy(query = targetQuery, isSearchActive = true)
        }
        searchJob = viewModelScope.launch {
            executeSearch(targetQuery, saveRecent = true)
        }
    }

    fun onClearSearch() {
        searchJob?.cancel()
        _searchTabState.update {
            it.copy(
                query = "",
                detectedGenre = null,
                isSearchActive = false,
                searchState = TitlesUiState.Success(emptyList())
            )
        }
        loadTrendingOrDiscover(homeCountry.value.code)
    }

    fun onSearchMediaFilterChanged(filter: MediaFilter) {
        val current = _searchTabState.value
        if (current.mediaFilter == filter) return
        _searchTabState.update { it.copy(mediaFilter = filter) }
        refreshSearchOrDiscover()
    }

    fun onSearchGenreChanged(genre: DiscoveryGenre) {
        val current = _searchTabState.value
        if (current.selectedGenre == genre && current.detectedGenre == null) return
        // If the user previously typed a genre tag and now picks a genre chip directly,
        // switch cleanly to discovery browsing for that selected genre.
        val clearAutoGenreQuery = current.detectedGenre != null && current.isSearchActive
        _searchTabState.update {
            it.copy(
                selectedGenre = genre,
                detectedGenre = if (clearAutoGenreQuery) null else it.detectedGenre,
                query = if (clearAutoGenreQuery) "" else it.query,
                isSearchActive = if (clearAutoGenreQuery) false else it.isSearchActive
            )
        }
        refreshSearchOrDiscover()
    }

    fun onSearchMinRatingChanged(minImdbScore: Double?) {
        val current = _searchTabState.value
        if (current.minImdbScore == minImdbScore) return
        _searchTabState.update { it.copy(minImdbScore = minImdbScore) }
        refreshSearchOrDiscover()
    }

    fun onSearchServiceChanged(service: LibraryServiceFilter) {
        val current = _searchTabState.value
        if (current.selectedService == service) return
        _searchTabState.update { it.copy(selectedService = service) }
        refreshSearchOrDiscover()
    }

    fun onSearchContentSafetyChanged(filter: ContentSafetyFilter) {
        val current = _searchTabState.value
        val latestDisplay = displayPreferences.value
        if (current.contentSafetyFilter == filter && latestDisplay.contentSafetyFilter == filter) return
        _searchTabState.update { it.copy(contentSafetyFilter = filter) }
        viewModelScope.launch {
            preferences.setDisplayPreferences(latestDisplay.copy(contentSafetyFilter = filter))
        }
        refreshSearchOrDiscover()
    }

    fun onClearDiscoveryFilters() {
        val current = _searchTabState.value
        if (!current.hasActiveDiscoveryFilters) return
        _searchTabState.update {
            it.copy(
                selectedGenre = DiscoveryGenre.ALL,
                minImdbScore = null,
                selectedService = LibraryServiceFilter.ALL
            )
        }
        refreshSearchOrDiscover()
    }

    private fun refreshSearchOrDiscover() {
        val current = _searchTabState.value
        if (current.isSearchActive && current.query.isNotBlank()) {
            searchJob?.cancel()
            searchJob = viewModelScope.launch {
                executeSearch(current.query, saveRecent = false)
            }
        } else {
            loadTrendingOrDiscover(homeCountry.value.code)
        }
    }

    fun retrySearchOrTrending() {
        val current = _searchTabState.value
        if (current.isSearchActive && current.query.isNotBlank()) {
            onSearchSubmitted(current.query)
        } else {
            loadTrendingOrDiscover(homeCountry.value.code)
        }
    }

    fun clearRecentSearches() {
        viewModelScope.launch {
            preferences.clearRecentSearches()
        }
    }

    fun setHomeCountry(country: NetflixCountry) {
        viewModelScope.launch {
            preferences.setHomeCountryCode(country.code)
            val current = _searchTabState.value
            if (current.isSearchActive && current.query.isNotBlank()) {
                searchJob?.cancel()
                searchJob = viewModelScope.launch {
                    executeSearch(
                        query = current.query,
                        saveRecent = false,
                        countryCodeOverride = country.code
                    )
                }
            } else {
                loadTrendingOrDiscover(country.code)
            }
        }
    }

    fun setUseLocalWatchlist(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setUseLocalWatchlist(enabled)
        }
    }

    fun setWatchlistSortMode(mode: WatchlistSortMode) {
        viewModelScope.launch {
            preferences.setWatchlistSortMode(mode)
        }
    }

    fun updateDisplayPreferences(updated: AppDisplayPreferences) {
        val safetyChanged = updated.contentSafetyFilter != _searchTabState.value.contentSafetyFilter
        if (safetyChanged) {
            _searchTabState.update { it.copy(contentSafetyFilter = updated.contentSafetyFilter) }
        }
        viewModelScope.launch {
            preferences.setDisplayPreferences(updated)
            com.example.widget.WatchlistWidgetStore.saveColorTheme(getApplication(), updated.colorTheme)
            com.example.widget.WatchlistWidgetProvider.notifyAllWidgets(getApplication())
        }
        if (safetyChanged) {
            refreshSearchOrDiscover()
        }
    }

    fun applyMinimalMode() {
        val current = displayPreferences.value
        updateDisplayPreferences(
            AppDisplayPreferences.MINIMAL.copy(
                liquidGlassIntensity = current.liquidGlassIntensity,
                colorTheme = current.colorTheme,
                contentSafetyFilter = current.contentSafetyFilter
            )
        )
    }

    fun applyDetailedMode() {
        val current = displayPreferences.value
        updateDisplayPreferences(
            AppDisplayPreferences.DETAILED.copy(
                liquidGlassIntensity = current.liquidGlassIntensity,
                colorTheme = current.colorTheme,
                contentSafetyFilter = current.contentSafetyFilter
            )
        )
    }

    private suspend fun executeSearch(
        query: String,
        saveRecent: Boolean,
        countryCodeOverride: String = homeCountry.value.code
    ) {
        val current = _searchTabState.value
        val genreMatch = DiscoveryGenre.parseSearchQuery(query)
        _searchTabState.update {
            it.copy(
                detectedGenre = genreMatch?.genre,
                searchState = TitlesUiState.Loading
            )
        }
        if (saveRecent) {
            preferences.addRecentSearch(query)
        }
        try {
            val catalogResult: CatalogTitlesResult = if (genreMatch != null) {
                val effectiveFilter = genreMatch.mediaFilterOverride ?: current.mediaFilter
                val discovered = repository.discoverTitlesWithStats(
                    countryCode = countryCodeOverride,
                    filter = effectiveFilter,
                    genre = genreMatch.genre,
                    minImdbScore = current.minImdbScore,
                    serviceFilter = current.selectedService,
                    contentSafetyFilter = current.contentSafetyFilter
                )
                if (discovered.titles.isNotEmpty() || discovered.hidden18PlusCount > 0) {
                    discovered
                } else {
                    repository.searchTitlesWithStats(
                        query = query,
                        countryCode = countryCodeOverride,
                        filter = effectiveFilter,
                        genre = genreMatch.genre,
                        minImdbScore = current.minImdbScore,
                        serviceFilter = current.selectedService,
                        contentSafetyFilter = current.contentSafetyFilter
                    )
                }
            } else {
                repository.searchTitlesWithStats(
                    query = query,
                    countryCode = countryCodeOverride,
                    filter = current.mediaFilter,
                    genre = current.selectedGenre,
                    minImdbScore = current.minImdbScore,
                    serviceFilter = current.selectedService,
                    contentSafetyFilter = current.contentSafetyFilter
                )
            }
            _searchTabState.update {
                it.copy(
                    searchState = TitlesUiState.Success(catalogResult.titles),
                    hidden18PlusCount = catalogResult.hidden18PlusCount
                )
            }
            enrichSearchRatings(catalogResult.titles)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Title search failed for '$query'", e)
            _searchTabState.update {
                it.copy(
                    searchState = TitlesUiState.Error(
                        e.localizedMessage ?: "Couldn't reach catalog service. Check your connection."
                    )
                )
            }
        }
    }

    private fun loadTrendingStreaming(countryCode: String, filter: MediaFilter) {
        _searchTabState.update { it.copy(mediaFilter = filter) }
        loadTrendingOrDiscover(countryCode)
    }

    private fun loadTrendingOrDiscover(countryCode: String) {
        val current = _searchTabState.value
        trendingJob?.cancel()
        trendingRtJob?.cancel()
        trendingJob = viewModelScope.launch {
            _searchTabState.update { it.copy(trendingState = TitlesUiState.Loading) }
            try {
                val catalogResult = repository.discoverTitlesWithStats(
                    countryCode = countryCode,
                    filter = current.mediaFilter,
                    genre = current.selectedGenre,
                    minImdbScore = current.minImdbScore,
                    serviceFilter = current.selectedService,
                    contentSafetyFilter = current.contentSafetyFilter
                )
                _searchTabState.update {
                    it.copy(
                        trendingState = TitlesUiState.Success(catalogResult.titles),
                        hidden18PlusCount = catalogResult.hidden18PlusCount
                    )
                }
                enrichTrendingRatings(catalogResult.titles)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to load trending/discovery titles for $countryCode", e)
                _searchTabState.update {
                    it.copy(
                        trendingState = TitlesUiState.Error(
                            e.localizedMessage ?: "Couldn't load streaming titles."
                        )
                    )
                }
            }
        }
    }

    fun openTitleDetail(title: StreamingTitle, forceRefresh: Boolean = false) {
        if (_searchTabState.value.query.isNotBlank()) {
            viewModelScope.launch { preferences.addRecentSearch(_searchTabState.value.query) }
        }
        val hydrated = repository.applyCachedRottenTomatoes(title)
        val initialSeasonCountry = homeCountry.value.code
        hasUserManuallyPickedSeasonCountry = false
        _detailState.value = TitleDetailState(
            title = hydrated,
            availabilityState = AvailabilityUiState.Idle,
            seasonsState = if (hydrated.mediaType == MediaType.SERIES) SeasonsUiState.Loading else SeasonsUiState.Idle,
            lastKnownSeasons = emptyList(),
            selectedSeasonCountryCode = initialSeasonCountry,
            isLoadingRottenTomatoes = hydrated.rottenTomatoesScore == null || hydrated.rottenTomatoesAudienceScore == null,
            selectedProviderKey = null,
            selectedRegion = WorldRegion.ALL,
            countrySearchQuery = "",
            showUnavailableSection = false
        )
        scanTitleAvailability(hydrated, forceRefresh = forceRefresh)
        fetchDetailRottenTomatoes(hydrated)
        if (hydrated.mediaType == MediaType.SERIES) {
            fetchSeriesSeasons(hydrated, initialSeasonCountry, forceRefresh = forceRefresh)
        } else {
            seasonsJob?.cancel()
        }
    }

    fun retryAvailabilityScan() {
        val title = _detailState.value.title ?: return
        scanTitleAvailability(title, forceRefresh = true)
        fetchDetailRottenTomatoes(title)
        if (title.mediaType == MediaType.SERIES) {
            fetchSeriesSeasons(title, _detailState.value.selectedSeasonCountryCode, forceRefresh = true)
        }
    }

    fun onDetailSeasonCountrySelected(countryCode: String) {
        val title = _detailState.value.title ?: return
        if (title.mediaType != MediaType.SERIES) return
        val normalized = countryCode.uppercase()
        hasUserManuallyPickedSeasonCountry = true
        if (_detailState.value.selectedSeasonCountryCode.equals(normalized, ignoreCase = true) &&
            _detailState.value.seasonsState is SeasonsUiState.Loaded
        ) {
            return
        }
        _detailState.update { it.copy(selectedSeasonCountryCode = normalized) }
        fetchSeriesSeasons(title, normalized, forceRefresh = false)
    }

    fun retrySeasonAvailability() {
        val title = _detailState.value.title ?: return
        if (title.mediaType != MediaType.SERIES) return
        fetchSeriesSeasons(title, _detailState.value.selectedSeasonCountryCode, forceRefresh = true)
    }

    private fun fetchSeriesSeasons(
        title: StreamingTitle,
        countryCode: String,
        forceRefresh: Boolean
    ) {
        seasonsJob?.cancel()
        seasonsJob = viewModelScope.launch {
            _detailState.update { it.copy(seasonsState = SeasonsUiState.Loading) }
            try {
                val report = repository.getSeriesSeasonAvailability(
                    title = title,
                    countryCode = countryCode,
                    forceRefresh = forceRefresh
                )
                _detailState.update { current ->
                    if (current.title?.id != title.id) return@update current
                    current.copy(
                        seasonsState = SeasonsUiState.Loaded(report),
                        lastKnownSeasons = if (report.seasons.isNotEmpty()) {
                            report.seasons
                        } else {
                            current.lastKnownSeasons
                        }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Season availability lookup failed for ${title.title} ($countryCode)", e)
                _detailState.update { current ->
                    if (current.title?.id != title.id) return@update current
                    current.copy(
                        seasonsState = SeasonsUiState.Error(
                            e.localizedMessage ?: "Couldn't load season breakdown."
                        )
                    )
                }
            }
        }
    }

    fun onDetailProviderSelected(providerKey: String?) {
        _detailState.update {
            it.copy(
                selectedProviderKey = if (it.selectedProviderKey == providerKey) null else providerKey
            )
        }
    }

    fun onDetailRegionSelected(region: WorldRegion) {
        _detailState.update { it.copy(selectedRegion = region) }
    }

    fun onDetailCountrySearchChanged(query: String) {
        _detailState.update { it.copy(countrySearchQuery = query) }
    }

    fun toggleAvailableCountriesSection() {
        _detailState.update { it.copy(showAvailableCountriesSection = !it.showAvailableCountriesSection) }
    }

    fun toggleUnavailableSection() {
        _detailState.update { it.copy(showUnavailableSection = !it.showUnavailableSection) }
    }

    private fun scanTitleAvailability(title: StreamingTitle, forceRefresh: Boolean) {
        availabilityJob?.cancel()
        availabilityJob = viewModelScope.launch {
            try {
                repository.scanGlobalStreamingAvailability(title, forceRefresh).collect { report ->
                    _detailState.update { current ->
                        if (current.title?.id != title.id) return@update current
                        current.copy(
                            availabilityState = if (report.isComplete) {
                                AvailabilityUiState.Loaded(report)
                            } else {
                                AvailabilityUiState.Scanning(report)
                            }
                        )
                    }
                    // If this is a series not streaming in the user's home country and they haven't
                    // manually picked another country yet, auto-switch Seasons to the top available country
                    if (report.isComplete &&
                        title.mediaType == MediaType.SERIES &&
                        !hasUserManuallyPickedSeasonCountry
                    ) {
                        val currentDetail = _detailState.value
                        if (currentDetail.title?.id == title.id) {
                            val selectedCode = currentDetail.selectedSeasonCountryCode
                            val available = report.availableCountries
                            val isStreamingInSelected = available.any {
                                it.country.code.equals(selectedCode, ignoreCase = true)
                            }
                            if (!isStreamingInSelected && available.isNotEmpty()) {
                                val bestCountryCode = available
                                    .sortedWith(
                                        compareByDescending<com.example.data.model.CountryAvailability> { it.offers.size }
                                            .thenByDescending { it.country.code == "US" }
                                            .thenBy { it.country.name }
                                    )
                                    .first()
                                    .country
                                    .code
                                _detailState.update { it.copy(selectedSeasonCountryCode = bestCountryCode) }
                                fetchSeriesSeasons(title, bestCountryCode, forceRefresh = false)
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Global streaming scan failed for ${title.id}", e)
                _detailState.update { current ->
                    if (current.title?.id != title.id) return@update current
                    current.copy(
                        availabilityState = AvailabilityUiState.Error(
                            e.localizedMessage ?: "Failed to check regional streaming availability."
                        )
                    )
                }
            }
        }
    }

    private fun fetchDetailRottenTomatoes(title: StreamingTitle) {
        detailRatingJob?.cancel()
        detailRatingJob = viewModelScope.launch {
            _detailState.update { it.copy(isLoadingRottenTomatoes = true) }
            try {
                val rt = repository.fetchRottenTomatoesRating(
                    title = title,
                    includeDeepScorecard = true
                )
                _detailState.update { current ->
                    if (current.title?.id != title.id) return@update current
                    val updatedTitle = if (rt != null) current.title.withRottenTomatoes(rt) else current.title
                    current.copy(
                        title = updatedTitle,
                        isLoadingRottenTomatoes = false
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Rotten Tomatoes detail fetch failed for ${title.title}", e)
                _detailState.update { current ->
                    if (current.title?.id != title.id) return@update current
                    current.copy(isLoadingRottenTomatoes = false)
                }
            }
        }
    }

    private fun enrichSearchRatings(titles: List<StreamingTitle>) {
        searchRtJob?.cancel()
        searchRtJob = viewModelScope.launch {
            enrichBatchRatings(titles.take(10)) { updatedMap ->
                _searchTabState.update { state ->
                    val currentSuccess = state.searchState as? TitlesUiState.Success ?: return@update state
                    val merged = currentSuccess.titles.map { item -> updatedMap[item.id] ?: item }
                    state.copy(searchState = TitlesUiState.Success(merged))
                }
            }
        }
    }

    private fun enrichTrendingRatings(titles: List<StreamingTitle>) {
        trendingRtJob?.cancel()
        trendingRtJob = viewModelScope.launch {
            enrichBatchRatings(titles.take(10)) { updatedMap ->
                _searchTabState.update { state ->
                    val currentSuccess = state.trendingState as? TitlesUiState.Success ?: return@update state
                    val merged = currentSuccess.titles.map { item -> updatedMap[item.id] ?: item }
                    state.copy(trendingState = TitlesUiState.Success(merged))
                }
            }
        }
    }

    private suspend fun enrichBatchRatings(
        titles: List<StreamingTitle>,
        onBatchUpdated: (Map<String, StreamingTitle>) -> Unit
    ) {
        val pending = titles.filter { it.rottenTomatoesScore == null }
        if (pending.isEmpty()) return

        pending.chunked(4).forEach { chunk ->
            val updated = coroutineScope {
                chunk.map { item ->
                    async {
                        val rt = repository.fetchRottenTomatoesRating(item, includeDeepScorecard = false)
                        if (rt != null) item.id to item.withRottenTomatoes(rt) else null
                    }
                }.awaitAll().filterNotNull().toMap()
            }
            if (updated.isNotEmpty()) {
                onBatchUpdated(updated)
            }
        }
    }
}
