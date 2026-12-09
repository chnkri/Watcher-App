package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.alerts.NetflixAlertNotifier
import com.example.alerts.WatchlistAlertScheduler
import com.example.data.ai.WatchlistRecommendationService
import com.example.data.model.RecommendedTitle
import com.example.data.model.RottenTomatoesRating
import com.example.data.model.StreamingTitle
import com.example.data.model.WatchlistItem
import com.example.data.repository.LocalWatchlistRepository
import com.example.data.repository.StreamingRepository
import com.example.data.repository.WatchlistDataSource
import com.example.data.repository.WatchlistStorageMode
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val WATCHLIST_VM_TAG = "WatchlistViewModel"

enum class WatchlistFilter {
    ALL,
    ON_NETFLIX,
    WAITING,
    WATCHED
}

sealed interface WatchlistUiState {
    data object Loading : WatchlistUiState
    data class Success(val items: List<WatchlistItem>) : WatchlistUiState
    data class Error(val message: String) : WatchlistUiState
}

sealed interface RecommendationsUiState {
    data object Idle : RecommendationsUiState
    data object Loading : RecommendationsUiState
    data class Success(
        val tasteSummary: String,
        val recommendations: List<RecommendedTitle>
    ) : RecommendationsUiState
    data class Error(val message: String) : RecommendationsUiState
}

class WatchlistViewModel(
    private val watchlistDataSource: WatchlistDataSource,
    private val streamingRepository: StreamingRepository,
    private val appContext: Context,
    private val localMigrationSource: LocalWatchlistRepository? = null,
    private val recommendationService: WatchlistRecommendationService = WatchlistRecommendationService(streamingRepository)
) : ViewModel() {

    val storageMode: WatchlistStorageMode = watchlistDataSource.storageMode

    private val _watchlistRatings = MutableStateFlow<Map<String, RottenTomatoesRating>>(emptyMap())
    val watchlistRatings: StateFlow<Map<String, RottenTomatoesRating>> = _watchlistRatings.asStateFlow()

    private val _recommendationsState = MutableStateFlow<RecommendationsUiState>(RecommendationsUiState.Idle)
    val recommendationsState: StateFlow<RecommendationsUiState> = _recommendationsState.asStateFlow()

    private var ratingsEnrichJob: Job? = null
    private var recommendationsJob: Job? = null
    private var lastRecommendedSignature: String? = null
    private var recommendationVariationCounter: Int = 0

    val watchlistState: StateFlow<WatchlistUiState> = watchlistDataSource
        .observeWatchlist()
        .onEach { items ->
            val hasActiveAlerts = items.any { it.alertEnabled && !it.watched }
            if (hasActiveAlerts) {
                WatchlistAlertScheduler.schedulePeriodicChecks(appContext)
            }
            enrichWatchlistRottenTomatoes(items)
        }
        .map<List<WatchlistItem>, WatchlistUiState> { WatchlistUiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(WATCHLIST_VM_TAG, "Error observing watchlist", rootError)
            emit(WatchlistUiState.Error(rootError.message ?: "Failed to load watchlist."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = WatchlistUiState.Loading
        )

    private val _selectedFilter = MutableStateFlow(WatchlistFilter.ALL)
    val selectedFilter: StateFlow<WatchlistFilter> = _selectedFilter.asStateFlow()

    private val _isCheckingAlerts = MutableStateFlow(false)
    val isCheckingAlerts: StateFlow<Boolean> = _isCheckingAlerts.asStateFlow()

    private val _checkProgressText = MutableStateFlow<String?>(null)
    val checkProgressText: StateFlow<String?> = _checkProgressText.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    init {
        if (storageMode == WatchlistStorageMode.GOOGLE_CLOUD && localMigrationSource != null) {
            migrateLocalItemsToCloud(localMigrationSource)
        }
    }

    private fun migrateLocalItemsToCloud(localRepo: LocalWatchlistRepository) {
        viewModelScope.launch {
            try {
                val localItems = localRepo.fetchWatchlistOnce().getOrNull().orEmpty()
                if (localItems.isEmpty()) return@launch

                val cloudItems = watchlistDataSource.fetchWatchlistOnce().getOrElse { return@launch }
                val cloudIds = buildSet {
                    cloudItems.forEach { item ->
                        if (item.id.isNotBlank()) add(item.id)
                        if (item.titleId.isNotBlank()) add(WatchlistItem.sanitizeDocId(item.titleId))
                    }
                }

                var migratedCount = 0
                for (localItem in localItems) {
                    val sanitizedId = localItem.id.ifBlank { WatchlistItem.sanitizeDocId(localItem.titleId) }
                    if (sanitizedId in cloudIds) {
                        localRepo.removeFromWatchlist(sanitizedId)
                        continue
                    }

                    val uploadResult = watchlistDataSource.addToWatchlist(
                        title = localItem.toStreamingTitle(),
                        initialAvailableCodes = localItem.availableCountryCodes,
                        alertEnabled = localItem.alertEnabled,
                        watched = localItem.watched,
                        hasScanned = localItem.lastCheckedAt != null
                    )
                    if (uploadResult.isSuccess) {
                        localRepo.removeFromWatchlist(sanitizedId)
                        migratedCount++
                    }
                }

                if (migratedCount > 0) {
                    val suffix = if (migratedCount == 1) "title" else "titles"
                    _feedbackMessage.value = "Synced $migratedCount $suffix from this phone to Google Watchlist"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(WATCHLIST_VM_TAG, "Failed to migrate local phone watchlist to Google Cloud", e)
            }
        }
    }

    fun setFilter(filter: WatchlistFilter) {
        _selectedFilter.value = filter
    }

    fun consumeFeedbackMessage() {
        _feedbackMessage.value = null
    }

    fun isSaved(titleId: String): Boolean {
        val current = (watchlistState.value as? WatchlistUiState.Success)?.items.orEmpty()
        val sanitized = WatchlistItem.sanitizeDocId(titleId)
        return current.any { it.id == sanitized || it.titleId == titleId }
    }

    fun findWatchlistItem(titleId: String): WatchlistItem? {
        val current = (watchlistState.value as? WatchlistUiState.Success)?.items.orEmpty()
        val sanitized = WatchlistItem.sanitizeDocId(titleId)
        return current.firstOrNull { it.id == sanitized || it.titleId == titleId }
    }

    fun toggleWatchlist(
        title: StreamingTitle,
        currentAvailableCodes: List<String> = emptyList(),
        hasScanned: Boolean = false
    ) {
        val existing = findWatchlistItem(title.id)
        viewModelScope.launch {
            if (existing != null) {
                watchlistDataSource.removeFromWatchlist(existing.id.ifBlank { title.id })
                    .onSuccess {
                        _feedbackMessage.value = "Removed \"${title.title}\" from Watchlist"
                    }
                    .onFailure { err ->
                        _feedbackMessage.value = err.localizedMessage ?: "Couldn't remove from Watchlist."
                    }
            } else {
                watchlistDataSource.addToWatchlist(
                    title = title,
                    initialAvailableCodes = currentAvailableCodes,
                    alertEnabled = true,
                    watched = false,
                    hasScanned = hasScanned
                ).onSuccess {
                    WatchlistAlertScheduler.schedulePeriodicChecks(appContext)
                    _feedbackMessage.value = if (storageMode == WatchlistStorageMode.LOCAL_PHONE) {
                        "Saved \"${title.title}\" to this phone's Watchlist"
                    } else {
                        "Added \"${title.title}\" to Watchlist with alerts on"
                    }
                    if (!hasScanned) {
                        checkSingleItemAvailabilityInBackground(title)
                    }
                }.onFailure { err ->
                    _feedbackMessage.value = err.localizedMessage ?: "Couldn't add to Watchlist."
                }
            }
        }
    }

    private fun checkSingleItemAvailabilityInBackground(title: StreamingTitle) {
        viewModelScope.launch {
            try {
                val report = streamingRepository
                    .scanGlobalNetflixAvailability(title, forceRefresh = false)
                    .last()
                val codes = report.availableCountries.map { it.country.code }.sorted()
                watchlistDataSource.recordAvailabilityCheck(
                    itemId = title.id,
                    availableCodes = codes,
                    newlyAvailableCodes = emptyList()
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(WATCHLIST_VM_TAG, "Initial availability snapshot failed for ${title.title}", e)
            }
        }
    }

    fun syncScannedAvailability(titleId: String, availableCodes: List<String>) {
        val existing = findWatchlistItem(titleId) ?: return
        val latest = availableCodes.map { it.uppercase() }.distinct().sorted()
        val previousSet = existing.availableCountryCodes.toSet()
        val newlyFound = if (existing.lastCheckedAt != null) {
            latest.filter { it !in previousSet }
        } else {
            emptyList()
        }
        val combinedNew = (existing.newlyAvailableCountryCodes + newlyFound)
            .filter { it in latest }
            .distinct()

        if (latest == existing.availableCountryCodes.sorted() &&
            combinedNew == existing.newlyAvailableCountryCodes &&
            existing.lastCheckedAt != null
        ) {
            return
        }

        viewModelScope.launch {
            watchlistDataSource.recordAvailabilityCheck(
                itemId = existing.id.ifBlank { titleId },
                availableCodes = latest,
                newlyAvailableCodes = combinedNew
            )
            if (existing.alertEnabled && !existing.watched && newlyFound.isNotEmpty()) {
                NetflixAlertNotifier.notifyTitleAvailable(
                    context = appContext,
                    titleId = existing.titleId,
                    titleName = existing.title,
                    newCountryCodes = newlyFound
                )
            }
        }
    }

    fun toggleAlert(item: WatchlistItem) {
        val target = !item.alertEnabled
        viewModelScope.launch {
            watchlistDataSource.setAlertEnabled(
                itemId = item.id.ifBlank { item.titleId },
                enabled = target
            ).onSuccess {
                if (target) {
                    WatchlistAlertScheduler.schedulePeriodicChecks(appContext)
                }
                _feedbackMessage.value = if (target) {
                    "Streaming alerts turned on for \"${item.title}\""
                } else {
                    "Alerts paused for \"${item.title}\""
                }
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Couldn't update alert setting."
            }
        }
    }

    fun toggleWatched(item: WatchlistItem) {
        val target = !item.watched
        viewModelScope.launch {
            watchlistDataSource.setWatched(
                itemId = item.id.ifBlank { item.titleId },
                watched = target
            ).onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Couldn't update watched status."
            }
        }
    }

    fun removeItem(item: WatchlistItem) {
        viewModelScope.launch {
            watchlistDataSource.removeFromWatchlist(
                itemId = item.id.ifBlank { item.titleId }
            ).onSuccess {
                _feedbackMessage.value = "Removed \"${item.title}\" from Watchlist"
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Couldn't remove title."
            }
        }
    }

    fun dismissNewAlert(item: WatchlistItem) {
        if (item.newlyAvailableCountryCodes.isEmpty()) return
        viewModelScope.launch {
            watchlistDataSource.dismissNewAlert(
                itemId = item.id.ifBlank { item.titleId }
            )
        }
    }

    fun checkAllWatchlistAlertsNow() {
        if (_isCheckingAlerts.value) return
        val items = (watchlistState.value as? WatchlistUiState.Success)?.items.orEmpty()
        val toCheck = items.filter { it.alertEnabled && !it.watched }
        if (toCheck.isEmpty()) {
            _feedbackMessage.value = "No active alert items to check."
            return
        }

        viewModelScope.launch {
            _isCheckingAlerts.value = true
            var newlyAvailableTitles = 0
            try {
                toCheck.forEachIndexed { index, item ->
                    _checkProgressText.value = "Checking ${index + 1}/${toCheck.size}: ${item.title}…"
                    try {
                        val report = streamingRepository
                            .scanGlobalNetflixAvailability(item.toStreamingTitle(), forceRefresh = true)
                            .last()
                        val latestCodes = report.availableCountries.map { it.country.code }.sorted()
                        val previousSet = item.availableCountryCodes.toSet()
                        val newlyFound = latestCodes.filter { it !in previousSet }
                        val combinedNew = (item.newlyAvailableCountryCodes + newlyFound)
                            .filter { it in latestCodes }
                            .distinct()

                        watchlistDataSource.recordAvailabilityCheck(
                            itemId = item.id.ifBlank { item.titleId },
                            availableCodes = latestCodes,
                            newlyAvailableCodes = combinedNew
                        )

                        if (newlyFound.isNotEmpty()) {
                            newlyAvailableTitles++
                            NetflixAlertNotifier.notifyTitleAvailable(
                                context = appContext,
                                titleId = item.titleId,
                                titleName = item.title,
                                newCountryCodes = newlyFound
                            )
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.w(WATCHLIST_VM_TAG, "Manual alert check failed for ${item.title}", e)
                    }
                }

                _feedbackMessage.value = if (newlyAvailableTitles > 0) {
                    "Alert! $newlyAvailableTitles title(s) newly available to stream."
                } else {
                    "Checked ${toCheck.size} title(s) across 36 countries — all up to date."
                }
            } finally {
                _isCheckingAlerts.value = false
                _checkProgressText.value = null
            }
        }
    }

    fun ensureRecommendationsLoaded(countryCode: String) {
        val items = (watchlistState.value as? WatchlistUiState.Success)?.items.orEmpty()
        if (items.isEmpty()) {
            lastRecommendedSignature = null
            _recommendationsState.value = RecommendationsUiState.Idle
            return
        }
        val signature = items.map { it.titleId.ifBlank { it.id } }.sorted().joinToString("|")
        if (signature == lastRecommendedSignature &&
            (_recommendationsState.value is RecommendationsUiState.Success ||
                _recommendationsState.value is RecommendationsUiState.Loading)
        ) {
            return
        }
        generateRecommendationsInternal(
            items = items,
            countryCode = countryCode,
            signature = signature,
            forceRefresh = false
        )
    }

    fun refreshRecommendations(countryCode: String) {
        val items = (watchlistState.value as? WatchlistUiState.Success)?.items.orEmpty()
        if (items.isEmpty()) {
            _recommendationsState.value = RecommendationsUiState.Idle
            return
        }
        val signature = items.map { it.titleId.ifBlank { it.id } }.sorted().joinToString("|")
        generateRecommendationsInternal(
            items = items,
            countryCode = countryCode,
            signature = signature,
            forceRefresh = true
        )
    }

    private fun generateRecommendationsInternal(
        items: List<WatchlistItem>,
        countryCode: String,
        signature: String,
        forceRefresh: Boolean
    ) {
        recommendationsJob?.cancel()
        if (forceRefresh) {
            recommendationVariationCounter++
        }
        lastRecommendedSignature = signature
        recommendationsJob = viewModelScope.launch {
            _recommendationsState.value = RecommendationsUiState.Loading
            try {
                val bundle = recommendationService.generateRecommendations(
                    watchlist = items,
                    countryCode = countryCode,
                    variationHint = recommendationVariationCounter
                )
                _recommendationsState.value = RecommendationsUiState.Success(
                    tasteSummary = bundle.tasteSummary,
                    recommendations = bundle.recommendations
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(WATCHLIST_VM_TAG, "Recommendation generation timed out after fallback", e)
                _recommendationsState.value = RecommendationsUiState.Error(
                    "Recommendations timed out. Please tap Refresh to try again."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(WATCHLIST_VM_TAG, "Failed to generate watchlist recommendations", e)
                _recommendationsState.value = RecommendationsUiState.Error(
                    e.localizedMessage ?: "Failed to generate recommendations."
                )
            }
        }
    }

    private fun enrichWatchlistRottenTomatoes(items: List<WatchlistItem>) {
        if (items.isEmpty()) return
        val pending = items.filter { item ->
            val key = item.titleId.ifBlank { item.id }
            !_watchlistRatings.value.containsKey(key)
        }
        if (pending.isEmpty()) return

        ratingsEnrichJob?.cancel()
        ratingsEnrichJob = viewModelScope.launch {
            pending.take(16).chunked(4).forEach { chunk ->
                val resolved = coroutineScope {
                    chunk.map { item ->
                        async {
                            val key = item.titleId.ifBlank { item.id }
                            val rt = streamingRepository.fetchRottenTomatoesRating(
                                title = item.toStreamingTitle(),
                                includeDeepScorecard = false
                            )
                            if (rt != null) key to rt else null
                        }
                    }.awaitAll().filterNotNull().toMap()
                }
                if (resolved.isNotEmpty()) {
                    _watchlistRatings.update { existing -> existing + resolved }
                }
            }
        }
    }
}
