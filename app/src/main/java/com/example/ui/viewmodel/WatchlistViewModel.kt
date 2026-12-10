package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.alerts.NetflixAlertNotifier
import com.example.alerts.WatchlistAlertScheduler
import com.example.data.ai.WatchlistRecommendationService
import com.example.data.model.CustomWatchlist
import com.example.data.model.CustomWatchlistKind
import com.example.data.model.RecommendedTitle
import com.example.data.model.RottenTomatoesRating
import com.example.data.model.SharedWatchlistPayload
import com.example.data.model.StreamingTitle
import com.example.data.model.WatchlistItem
import com.example.data.model.WatchlistMediaScope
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

sealed interface WatchlistCollectionSelection {
    data object All : WatchlistCollectionSelection
    data object Movies : WatchlistCollectionSelection
    data object Series : WatchlistCollectionSelection
    data class Custom(val listId: String) : WatchlistCollectionSelection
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

sealed interface NextWatchUiState {
    data object Idle : NextWatchUiState
    data class Loading(val sourceTitleId: String, val sourceTitleName: String) : NextWatchUiState
    data class Success(
        val sourceTitleId: String,
        val sourceTitleName: String,
        val picks: List<RecommendedTitle>
    ) : NextWatchUiState
    data class Error(
        val sourceTitleId: String,
        val sourceTitleName: String,
        val message: String
    ) : NextWatchUiState
}

class WatchlistViewModel(
    private val watchlistDataSource: WatchlistDataSource,
    private val streamingRepository: StreamingRepository,
    private val appContext: Context,
    private val localMigrationSource: LocalWatchlistRepository? = null,
    private val recommendationService: WatchlistRecommendationService = WatchlistRecommendationService(
        streamingRepository = streamingRepository,
        appContext = appContext
    )
) : ViewModel() {

    val storageMode: WatchlistStorageMode = watchlistDataSource.storageMode

    private val _watchlistRatings = MutableStateFlow<Map<String, RottenTomatoesRating>>(emptyMap())
    val watchlistRatings: StateFlow<Map<String, RottenTomatoesRating>> = _watchlistRatings.asStateFlow()

    private val _watchlistRuntimes = MutableStateFlow<Map<String, Int>>(emptyMap())
    val watchlistRuntimes: StateFlow<Map<String, Int>> = _watchlistRuntimes.asStateFlow()

    private val _isEnrichingRuntimes = MutableStateFlow(false)
    val isEnrichingRuntimes: StateFlow<Boolean> = _isEnrichingRuntimes.asStateFlow()

    private val _recommendationsState = MutableStateFlow<RecommendationsUiState>(RecommendationsUiState.Idle)
    val recommendationsState: StateFlow<RecommendationsUiState> = _recommendationsState.asStateFlow()

    private val _nextWatchState = MutableStateFlow<NextWatchUiState>(NextWatchUiState.Idle)
    val nextWatchState: StateFlow<NextWatchUiState> = _nextWatchState.asStateFlow()

    private var ratingsEnrichJob: Job? = null
    private var runtimesEnrichJob: Job? = null
    private val attemptedRuntimeKeys: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private var recommendationsJob: Job? = null
    private var nextWatchJob: Job? = null
    private var lastRecommendedSignature: String? = null
    private var lastNextWatchTitleId: String? = null
    private var recommendationVariationCounter: Int = 0
    private var nextWatchVariationCounter: Int = 0

    val watchlistState: StateFlow<WatchlistUiState> = watchlistDataSource
        .observeWatchlist()
        .onEach { items ->
            val hasActiveAlerts = items.any { it.alertEnabled && !it.watched }
            if (hasActiveAlerts) {
                WatchlistAlertScheduler.schedulePeriodicChecks(appContext)
            }
            enrichWatchlistRottenTomatoes(items)
            enrichWatchlistRuntimes(items)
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

    val customWatchlists: StateFlow<List<CustomWatchlist>> = watchlistDataSource
        .observeCustomWatchlists()
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(WATCHLIST_VM_TAG, "Error observing custom watchlists", firestoreError ?: error)
            emit(emptyList())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    private val _selectedCollection = MutableStateFlow<WatchlistCollectionSelection>(WatchlistCollectionSelection.All)
    val selectedCollection: StateFlow<WatchlistCollectionSelection> = _selectedCollection.asStateFlow()

    private val _selectedFilter = MutableStateFlow(WatchlistFilter.ALL)
    val selectedFilter: StateFlow<WatchlistFilter> = _selectedFilter.asStateFlow()

    private val _isCheckingAlerts = MutableStateFlow(false)
    val isCheckingAlerts: StateFlow<Boolean> = _isCheckingAlerts.asStateFlow()

    private val _checkProgressText = MutableStateFlow<String?>(null)
    val checkProgressText: StateFlow<String?> = _checkProgressText.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _isImportingSharedList = MutableStateFlow(false)
    val isImportingSharedList: StateFlow<Boolean> = _isImportingSharedList.asStateFlow()

    init {
        if (storageMode == WatchlistStorageMode.GOOGLE_CLOUD && localMigrationSource != null) {
            migrateLocalDataToCloud(localMigrationSource)
        }
    }

    private fun migrateLocalDataToCloud(localRepo: LocalWatchlistRepository) {
        viewModelScope.launch {
            try {
                // Migrate custom watchlists first
                val localLists = localRepo.fetchCustomWatchlistsOnce().getOrNull().orEmpty()
                if (localLists.isNotEmpty()) {
                    val cloudLists = watchlistDataSource.fetchCustomWatchlistsOnce().getOrNull().orEmpty()
                    val cloudListIds = cloudLists.map { it.id }.toSet()
                    for (list in localLists) {
                        if (list.id in cloudListIds) {
                            localRepo.deleteCustomWatchlist(list.id)
                            continue
                        }
                        if (watchlistDataSource.createCustomWatchlist(list).isSuccess) {
                            localRepo.deleteCustomWatchlist(list.id)
                        }
                    }
                }

                // Migrate saved titles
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
                        userRating = localItem.userRating,
                        customListIds = localItem.customListIds,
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

    fun selectCollection(selection: WatchlistCollectionSelection) {
        _selectedCollection.value = selection
    }

    fun setFilter(filter: WatchlistFilter) {
        _selectedFilter.value = filter
    }

    fun consumeFeedbackMessage() {
        _feedbackMessage.value = null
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
                    userRating = null,
                    customListIds = emptyList(),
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

    fun saveOrUpdateWatchedAndRating(
        title: StreamingTitle,
        currentAvailableCodes: List<String>,
        hasScanned: Boolean,
        watched: Boolean,
        rating: Double?
    ) {
        val cleanRating = WatchlistItem.normalizeHalfStarRating(rating)
        val existing = findWatchlistItem(title.id)
        viewModelScope.launch {
            if (existing == null) {
                watchlistDataSource.addToWatchlist(
                    title = title,
                    initialAvailableCodes = currentAvailableCodes,
                    alertEnabled = !watched,
                    watched = watched,
                    userRating = cleanRating,
                    customListIds = emptyList(),
                    hasScanned = hasScanned
                ).onSuccess {
                    _feedbackMessage.value = when {
                        cleanRating != null -> "Marked \"${title.title}\" watched • ★ ${WatchlistItem.formatStarRating(cleanRating)}/5"
                        watched -> "Checked off \"${title.title}\" as watched"
                        else -> "Saved \"${title.title}\" to Watchlist"
                    }
                }.onFailure { err ->
                    _feedbackMessage.value = err.localizedMessage ?: "Couldn't save rating."
                }
            } else {
                watchlistDataSource.setUserRating(
                    itemId = existing.id.ifBlank { title.id },
                    rating = cleanRating,
                    markWatched = watched
                ).onSuccess {
                    _feedbackMessage.value = when {
                        cleanRating != null -> "Rated \"${title.title}\" ★ ${WatchlistItem.formatStarRating(cleanRating)}/5"
                        watched -> "Checked off \"${title.title}\" as watched"
                        else -> "Updated \"${title.title}\""
                    }
                }.onFailure { err ->
                    _feedbackMessage.value = err.localizedMessage ?: "Couldn't update rating."
                }
            }
        }
    }

    fun rateItem(item: WatchlistItem, rating: Double?, markWatched: Boolean = true) {
        val cleanRating = WatchlistItem.normalizeHalfStarRating(rating)
        viewModelScope.launch {
            val targetWatched = if (cleanRating != null && markWatched) true else item.watched
            watchlistDataSource.setUserRating(
                itemId = item.id.ifBlank { item.titleId },
                rating = cleanRating,
                markWatched = targetWatched
            ).onSuccess {
                _feedbackMessage.value = if (cleanRating != null) {
                    "Rated \"${item.title}\" ★ ${WatchlistItem.formatStarRating(cleanRating)}/5"
                } else {
                    "Cleared your rating for \"${item.title}\""
                }
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Couldn't save rating."
            }
        }
    }

    fun createGenreWatchlist(
        name: String,
        mediaScope: WatchlistMediaScope,
        genre: String
    ) {
        val cleanGenre = genre.trim()
        val finalName = name.trim().ifBlank { "$cleanGenre ${mediaScope.label}" }
        val newList = CustomWatchlist(
            id = CustomWatchlist.generateListId(finalName),
            name = finalName,
            listKind = CustomWatchlistKind.GENRE.name,
            mediaScope = mediaScope.name,
            genreFilter = cleanGenre.takeIf { it.isNotBlank() },
            minUserRating = null,
            watchedOnly = false
        )
        viewModelScope.launch {
            watchlistDataSource.createCustomWatchlist(newList)
                .onSuccess {
                    _selectedCollection.value = WatchlistCollectionSelection.Custom(newList.id)
                    _feedbackMessage.value = "Created watchlist \"$finalName\""
                }
                .onFailure { err ->
                    _feedbackMessage.value = err.localizedMessage ?: "Couldn't create watchlist."
                }
        }
    }

    fun createRatedWatchedWatchlist(
        name: String,
        mediaScope: WatchlistMediaScope,
        minRating: Double?
    ) {
        val cleanMin = minRating?.takeIf { it > 0.0 }?.let {
            WatchlistItem.normalizeHalfStarRating(it)
        }
        val defaultName = if (cleanMin != null) {
            val formatted = WatchlistItem.formatStarRating(cleanMin)
            val suffix = if (cleanMin >= 5.0) "★" else "★+"
            "Watched $formatted$suffix ${mediaScope.label}"
        } else {
            "All Watched (${mediaScope.label})"
        }
        val finalName = name.trim().ifBlank { defaultName }
        val newList = CustomWatchlist(
            id = CustomWatchlist.generateListId(finalName),
            name = finalName,
            listKind = CustomWatchlistKind.RATED_WATCHED.name,
            mediaScope = mediaScope.name,
            genreFilter = null,
            minUserRating = cleanMin,
            watchedOnly = true
        )
        viewModelScope.launch {
            watchlistDataSource.createCustomWatchlist(newList)
                .onSuccess {
                    _selectedCollection.value = WatchlistCollectionSelection.Custom(newList.id)
                    _feedbackMessage.value = "Created \"$finalName\" watchlist"
                }
                .onFailure { err ->
                    _feedbackMessage.value = err.localizedMessage ?: "Couldn't create watchlist."
                }
        }
    }

    fun deleteCustomWatchlist(list: CustomWatchlist) {
        viewModelScope.launch {
            watchlistDataSource.deleteCustomWatchlist(list.id)
                .onSuccess {
                    val active = _selectedCollection.value
                    if (active is WatchlistCollectionSelection.Custom && active.listId == list.id) {
                        _selectedCollection.value = WatchlistCollectionSelection.All
                    }
                    _feedbackMessage.value = "Deleted watchlist \"${list.name}\""
                }
                .onFailure { err ->
                    _feedbackMessage.value = err.localizedMessage ?: "Couldn't delete watchlist."
                }
        }
    }

    fun importSharedWatchlist(
        customName: String,
        payload: SharedWatchlistPayload,
        onImported: () -> Unit = {}
    ) {
        if (_isImportingSharedList.value) return
        val finalName = customName.trim().ifBlank { payload.listName }.take(80)
        val newList = CustomWatchlist(
            id = CustomWatchlist.generateListId(finalName),
            name = finalName,
            listKind = CustomWatchlistKind.CUSTOM.name,
            mediaScope = WatchlistMediaScope.ALL.name,
            genreFilter = null,
            minUserRating = null,
            watchedOnly = false
        )

        viewModelScope.launch {
            _isImportingSharedList.value = true
            try {
                val createResult = watchlistDataSource.createCustomWatchlist(newList)
                if (createResult.isFailure) {
                    val err = createResult.exceptionOrNull()
                    _feedbackMessage.value = err?.localizedMessage ?: "Couldn't create imported watchlist."
                    return@launch
                }

                val existingItems = watchlistDataSource.fetchWatchlistOnce().getOrNull().orEmpty()
                val existingByDocId = buildMap {
                    existingItems.forEach { item ->
                        if (item.id.isNotBlank()) put(item.id, item)
                        if (item.titleId.isNotBlank()) {
                            put(WatchlistItem.sanitizeDocId(item.titleId), item)
                        }
                    }
                }

                var savedCount = 0
                var addedNewTitles = false
                for (entry in payload.items) {
                    val docId = WatchlistItem.sanitizeDocId(entry.titleId)
                    val existing = existingByDocId[docId]
                    val opResult = if (existing != null) {
                        val mergedLists = (existing.customListIds + newList.id).distinct()
                        watchlistDataSource.setCustomListIds(
                            itemId = existing.id.ifBlank { docId },
                            customListIds = mergedLists
                        )
                    } else {
                        addedNewTitles = true
                        watchlistDataSource.addToWatchlist(
                            title = entry.toStreamingTitle(),
                            initialAvailableCodes = emptyList(),
                            alertEnabled = true,
                            watched = false,
                            userRating = null,
                            customListIds = listOf(newList.id),
                            hasScanned = false
                        )
                    }
                    if (opResult.isSuccess) {
                        savedCount++
                    }
                }

                if (addedNewTitles) {
                    WatchlistAlertScheduler.schedulePeriodicChecks(appContext)
                }

                _selectedCollection.value = WatchlistCollectionSelection.Custom(newList.id)
                _selectedFilter.value = WatchlistFilter.ALL
                val countLabel = if (savedCount == 1) "1 title" else "$savedCount titles"
                _feedbackMessage.value = "Saved \"$finalName\" ($countLabel)"
                onImported()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(WATCHLIST_VM_TAG, "Failed to import shared watchlist '$finalName'", e)
                _feedbackMessage.value = e.localizedMessage ?: "Couldn't import shared watchlist."
            } finally {
                _isImportingSharedList.value = false
            }
        }
    }

    fun toggleItemInCustomList(item: WatchlistItem, listId: String) {
        val currentIds = item.customListIds.toMutableList()
        val added = if (listId in currentIds) {
            currentIds.remove(listId)
            false
        } else {
            currentIds.add(listId)
            true
        }
        viewModelScope.launch {
            watchlistDataSource.setCustomListIds(
                itemId = item.id.ifBlank { item.titleId },
                customListIds = currentIds
            ).onSuccess {
                val listName = customWatchlists.value.firstOrNull { it.id == listId }?.name ?: "list"
                _feedbackMessage.value = if (added) {
                    "Added \"${item.title}\" to $listName"
                } else {
                    "Removed \"${item.title}\" from $listName"
                }
            }.onFailure { err ->
                _feedbackMessage.value = err.localizedMessage ?: "Couldn't update list membership."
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
                val rootCause = generateSequence<Throwable>(e) { it.cause }.lastOrNull()
                Log.e(
                    WATCHLIST_VM_TAG,
                    "Failed to generate watchlist recommendations (root=${rootCause?.javaClass?.simpleName}: ${rootCause?.message})",
                    e
                )
                _recommendationsState.value = RecommendationsUiState.Error(
                    formatAiErrorMessage(e, "Failed to generate recommendations.")
                )
            }
        }
    }

    fun loadNextWatchForTitle(
        completedTitle: StreamingTitle,
        userRating: Double?,
        countryCode: String,
        forceRefresh: Boolean = false
    ) {
        if (!forceRefresh &&
            lastNextWatchTitleId == completedTitle.id &&
            (_nextWatchState.value is NextWatchUiState.Success ||
                _nextWatchState.value is NextWatchUiState.Loading)
        ) {
            return
        }
        nextWatchJob?.cancel()
        if (forceRefresh) {
            nextWatchVariationCounter++
        } else {
            nextWatchVariationCounter = 0
        }
        lastNextWatchTitleId = completedTitle.id

        val allItems = (watchlistState.value as? WatchlistUiState.Success)?.items.orEmpty()
        val excludedIds = allItems.flatMap { listOf(it.titleId, it.id) }.filter { it.isNotBlank() }.toSet()
        val excludedNames = allItems.map { it.title }.toSet()

        nextWatchJob = viewModelScope.launch {
            _nextWatchState.value = NextWatchUiState.Loading(
                sourceTitleId = completedTitle.id,
                sourceTitleName = completedTitle.title
            )
            try {
                val picks = recommendationService.generateNextWatchForCompletedTitle(
                    completedTitle = completedTitle,
                    userRating = userRating,
                    excludedIds = excludedIds,
                    excludedTitleNames = excludedNames,
                    countryCode = countryCode,
                    variationHint = nextWatchVariationCounter
                )
                _nextWatchState.value = NextWatchUiState.Success(
                    sourceTitleId = completedTitle.id,
                    sourceTitleName = completedTitle.title,
                    picks = picks
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(WATCHLIST_VM_TAG, "Next watch generation timed out for ${completedTitle.title}", e)
                _nextWatchState.value = NextWatchUiState.Error(
                    sourceTitleId = completedTitle.id,
                    sourceTitleName = completedTitle.title,
                    message = "Suggestions timed out. Tap Refresh to retry."
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val rootCause = generateSequence<Throwable>(e) { it.cause }.lastOrNull()
                Log.e(
                    WATCHLIST_VM_TAG,
                    "Failed to generate next watch for ${completedTitle.title} (root=${rootCause?.javaClass?.simpleName}: ${rootCause?.message})",
                    e
                )
                _nextWatchState.value = NextWatchUiState.Error(
                    sourceTitleId = completedTitle.id,
                    sourceTitleName = completedTitle.title,
                    message = formatAiErrorMessage(e, "Couldn't load next-watch suggestions.")
                )
            }
        }
    }

    fun clearNextWatch() {
        nextWatchJob?.cancel()
        lastNextWatchTitleId = null
        _nextWatchState.value = NextWatchUiState.Idle
    }

    private fun formatAiErrorMessage(e: Exception, fallback: String): String {
        val topMsg = e.localizedMessage?.trim().orEmpty()
        val rootCause = generateSequence<Throwable>(e) { it.cause }.lastOrNull()
        val rootMsg = rootCause?.localizedMessage?.trim().orEmpty()
        return when {
            topMsg.isNotBlank() && !topMsg.equals("Something unexpected happened.", ignoreCase = true) -> topMsg
            rootMsg.isNotBlank() -> rootMsg
            else -> fallback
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

    private fun enrichWatchlistRuntimes(items: List<WatchlistItem>) {
        if (items.isEmpty()) return
        val prioritized = items.sortedByDescending { it.watched }
        val pending = prioritized.filter { item ->
            val key = item.titleId.ifBlank { item.id }
            key.isNotBlank() &&
                !_watchlistRuntimes.value.containsKey(key) &&
                key !in attemptedRuntimeKeys
        }
        if (pending.isEmpty()) return

        runtimesEnrichJob?.cancel()
        runtimesEnrichJob = viewModelScope.launch {
            _isEnrichingRuntimes.value = true
            try {
                pending.take(40).chunked(4).forEach { chunk ->
                    val resolved = coroutineScope {
                        chunk.map { item ->
                            async {
                                val key = item.titleId.ifBlank { item.id }
                                attemptedRuntimeKeys.add(key)
                                val minutes = streamingRepository.fetchTitleWatchDurationMinutes(
                                    titleId = key,
                                    mediaType = item.resolvedMediaType()
                                )
                                if (minutes != null && minutes > 0) key to minutes else null
                            }
                        }.awaitAll().filterNotNull().toMap()
                    }
                    if (resolved.isNotEmpty()) {
                        _watchlistRuntimes.update { existing -> existing + resolved }
                    }
                }
            } finally {
                _isEnrichingRuntimes.value = false
            }
        }
    }
}
