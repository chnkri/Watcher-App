package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.alerts.NetflixAlertNotifier
import com.example.alerts.WatchlistAlertScheduler
import com.example.data.ai.ChatWatchlistAddResolved
import com.example.data.ai.ChatWatchlistCommandBatch
import com.example.data.ai.ChatWatchlistSyncResult
import com.example.data.ai.MovieChatReplyParser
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
import com.example.widget.WatchlistWidgetProvider
import com.example.widget.WatchlistWidgetStore
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
import kotlinx.coroutines.flow.flatMapLatest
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

    private val _recommendationsState = MutableStateFlow<RecommendationsUiState>(RecommendationsUiState.Idle)
    val recommendationsState: StateFlow<RecommendationsUiState> = _recommendationsState.asStateFlow()

    private val _nextWatchState = MutableStateFlow<NextWatchUiState>(NextWatchUiState.Idle)
    val nextWatchState: StateFlow<NextWatchUiState> = _nextWatchState.asStateFlow()

    private var ratingsEnrichJob: Job? = null
    private val attemptedRatingKeys: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private var recommendationsJob: Job? = null
    private var nextWatchJob: Job? = null
    private var lastRecommendedSignature: String? = null
    private var lastNextWatchTitleId: String? = null
    private var recommendationVariationCounter: Int = 0
    private var nextWatchVariationCounter: Int = 0

    private val _retryTrigger = MutableStateFlow(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val watchlistState: StateFlow<WatchlistUiState> = _retryTrigger
        .flatMapLatest {
            watchlistDataSource
                .observeWatchlist()
                .onEach { items ->
                    val hasActiveAlerts = items.any { it.alertEnabled && !it.watched }
                    if (hasActiveAlerts) {
                        WatchlistAlertScheduler.schedulePeriodicChecks(appContext)
                    } else {
                        WatchlistAlertScheduler.cancelPeriodicChecks(appContext)
                    }
                    enrichWatchlistRottenTomatoes(items)
                    WatchlistWidgetStore.saveWatchlistItems(appContext, items)
                    WatchlistWidgetProvider.notifyAllWidgets(appContext)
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
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = WatchlistUiState.Loading
        )

    @OptIn(ExperimentalCoroutinesApi::class)
    val customWatchlists: StateFlow<List<CustomWatchlist>> = _retryTrigger
        .flatMapLatest {
            watchlistDataSource
                .observeCustomWatchlists()
                .onEach { lists ->
                    WatchlistWidgetStore.saveCustomWatchlists(appContext, lists)
                    WatchlistWidgetProvider.notifyAllWidgets(appContext)
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(WATCHLIST_VM_TAG, "Error observing custom watchlists", firestoreError ?: error)
                    emit(emptyList())
                }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000L),
            initialValue = emptyList()
        )

    fun retryLoadWatchlist() {
        _retryTrigger.update { it + 1 }
    }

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

    /**
     * Adds one or more movies/series directly to the user's synced Watchlist (Room or Firestore)
     * in response to an explicit Watcher AI chat command, optionally assigning them to a matching
     * custom watchlist by name.
     */
    suspend fun addTitlesFromAiChat(
        requests: List<ChatWatchlistAddResolved>
    ): ChatWatchlistSyncResult = executeAiWatchlistCommands(
        ChatWatchlistCommandBatch(addRequests = requests)
    )

    /**
     * Executes a batch of Watcher AI watchlist actions — creating custom watchlists, adding titles
     * to the Watchlist or custom watchlists, and removing titles from the Watchlist or specific
     * custom watchlists — atomically against the active local (Room) or cloud (Firestore) backend.
     */
    suspend fun executeAiWatchlistCommands(
        batch: ChatWatchlistCommandBatch
    ): ChatWatchlistSyncResult {
        if (batch.createLists.isEmpty() && batch.addRequests.isEmpty() && batch.removeRequests.isEmpty()) {
            return ChatWatchlistSyncResult()
        }

        val freshLists = watchlistDataSource.fetchCustomWatchlistsOnce().getOrNull()
            ?: customWatchlists.value
        val freshItems = watchlistDataSource.fetchWatchlistOnce().getOrNull()
            ?: (watchlistState.value as? WatchlistUiState.Success)?.items.orEmpty()

        val workingLists = freshLists.toMutableList()
        val workingItemsByDocId = LinkedHashMap<String, WatchlistItem>().apply {
            freshItems.forEach { item ->
                val key = item.id.ifBlank { WatchlistItem.sanitizeDocId(item.titleId) }
                if (key.isNotBlank()) put(key, item)
            }
        }

        val createdLists = mutableListOf<CustomWatchlist>()
        val added = mutableListOf<StreamingTitle>()
        val alreadySaved = mutableListOf<StreamingTitle>()
        val removedTitles = mutableListOf<String>()
        val removedFromCustomListEntries = mutableListOf<Pair<String, String>>()
        val notFoundForRemoval = mutableListOf<String>()
        val failed = mutableListOf<String>()
        var primaryCustomListId: String? = null
        var primaryCustomListLabel: String? = null

        fun findCustomList(query: String, preferAssignable: Boolean = false): CustomWatchlist? {
            val trimmed = query.trim()
            if (trimmed.isBlank()) return null
            val ordered = if (preferAssignable) {
                workingLists.sortedBy { if (it.resolvedKind() == CustomWatchlistKind.RATED_WATCHED) 1 else 0 }
            } else {
                workingLists
            }
            return ordered.firstOrNull { it.name.equals(trimmed, ignoreCase = true) }
                ?: ordered.firstOrNull {
                    it.name.contains(trimmed, ignoreCase = true) ||
                        trimmed.contains(it.name, ignoreCase = true)
                }
        }

        suspend fun ensureCustomList(
            rawName: String,
            scope: WatchlistMediaScope = WatchlistMediaScope.ALL
        ): CustomWatchlist? {
            val cleanName = rawName.trim().take(80)
            if (cleanName.isBlank()) return null
            val existing = workingLists.firstOrNull {
                it.name.equals(cleanName, ignoreCase = true) &&
                    it.resolvedKind() != CustomWatchlistKind.RATED_WATCHED
            }
            if (existing != null) return existing

            val newList = CustomWatchlist(
                id = CustomWatchlist.generateListId(cleanName),
                name = cleanName,
                listKind = CustomWatchlistKind.CUSTOM.name,
                mediaScope = scope.name,
                genreFilter = null,
                minUserRating = null,
                watchedOnly = false
            )
            return watchlistDataSource.createCustomWatchlist(newList)
                .onSuccess {
                    workingLists.add(newList)
                    createdLists.add(newList)
                }
                .onFailure { err ->
                    Log.w(WATCHLIST_VM_TAG, "AI chat failed to create custom watchlist '$cleanName'", err)
                    failed.add("Watchlist '$cleanName'")
                }
                .map { newList }
                .getOrNull()
        }

        // 1. Create any requested custom watchlists first so added titles attach to them immediately.
        for (createReq in batch.createLists) {
            val resolvedList = ensureCustomList(
                rawName = createReq.name,
                scope = createReq.mediaScope
            )
            if (resolvedList != null && primaryCustomListId == null) {
                primaryCustomListId = resolvedList.id
                primaryCustomListLabel = resolvedList.name
            }
        }

        // 2. Process additions to Watchlist and/or custom watchlists.
        var immediateBackgroundScans = 0
        for (request in batch.addRequests) {
            val title = request.title
            val docId = WatchlistItem.sanitizeDocId(title.id)
            val requestedListName = request.customListName?.trim()?.takeIf { it.isNotBlank() }
            val matchedCandidate = requestedListName?.let { listName ->
                findCustomList(listName, preferAssignable = true)
                    ?: ensureCustomList(listName, WatchlistMediaScope.ALL)
            }
            if (matchedCandidate != null && matchedCandidate.resolvedKind() == CustomWatchlistKind.RATED_WATCHED) {
                failed.add("${title.title} (${matchedCandidate.name} auto-matches rated watched titles)")
                continue
            }
            val matchedCustomList = matchedCandidate
            if (matchedCustomList != null && primaryCustomListId == null) {
                primaryCustomListId = matchedCustomList.id
                primaryCustomListLabel = matchedCustomList.name
            }

            val existing = workingItemsByDocId[docId]
                ?: workingItemsByDocId.values.firstOrNull { it.titleId == title.id }

            if (existing != null) {
                if (matchedCustomList != null && matchedCustomList.id !in existing.customListIds) {
                    val updatedListIds = (existing.customListIds + matchedCustomList.id).distinct()
                    val existingDocId = existing.id.ifBlank { docId }
                    watchlistDataSource.setCustomListIds(
                        itemId = existingDocId,
                        customListIds = updatedListIds
                    ).onSuccess {
                        workingItemsByDocId[existingDocId] = existing.copy(customListIds = updatedListIds)
                        if (added.none { it.id == title.id }) {
                            added.add(title)
                        }
                    }.onFailure { err ->
                        Log.w(WATCHLIST_VM_TAG, "AI chat failed to attach '${title.title}' to '${matchedCustomList.name}'", err)
                        failed.add(title.title)
                    }
                } else {
                    if (alreadySaved.none { it.id == title.id } && added.none { it.id == title.id }) {
                        alreadySaved.add(title)
                    }
                }
            } else {
                val customIds = if (matchedCustomList != null) listOf(matchedCustomList.id) else emptyList()
                watchlistDataSource.addToWatchlist(
                    title = title,
                    initialAvailableCodes = emptyList(),
                    alertEnabled = true,
                    watched = false,
                    userRating = null,
                    customListIds = customIds,
                    hasScanned = false
                ).onSuccess {
                    workingItemsByDocId[docId] = WatchlistItem(
                        id = docId,
                        titleId = title.id,
                        title = title.title,
                        mediaType = title.mediaType.name,
                        releaseYear = title.releaseYear?.toLong(),
                        posterUrl = title.posterUrl,
                        shortDescription = title.shortDescription,
                        imdbScore = title.imdbScore,
                        justWatchPath = title.justWatchPath,
                        genres = title.genres,
                        alertEnabled = true,
                        watched = false,
                        customListIds = customIds
                    )
                    if (added.none { it.id == title.id }) {
                        added.add(title)
                    }
                    WatchlistAlertScheduler.schedulePeriodicChecks(appContext)
                    if (immediateBackgroundScans < 5) {
                        immediateBackgroundScans++
                        checkSingleItemAvailabilityInBackground(title)
                    }
                }.onFailure { err ->
                    Log.w(WATCHLIST_VM_TAG, "AI chat failed to save '${title.title}' to Watchlist", err)
                    failed.add(title.title)
                }
            }
        }

        // 3. Process removals from Watchlist or from a specific custom watchlist.
        for (removeReq in batch.removeRequests) {
            val reqNorm = MovieChatReplyParser.normalizeTitleKey(removeReq.title)
            val targetEntry = workingItemsByDocId.entries.firstOrNull { (_, item) ->
                MovieChatReplyParser.normalizeTitleKey(item.title) == reqNorm
            } ?: workingItemsByDocId.entries.firstOrNull { (_, item) ->
                val itemNorm = MovieChatReplyParser.normalizeTitleKey(item.title)
                reqNorm.length >= 3 && (itemNorm.contains(reqNorm) || reqNorm.contains(itemNorm))
            }

            if (targetEntry == null) {
                notFoundForRemoval.add(removeReq.title)
                continue
            }

            val targetKey = targetEntry.key
            val targetItem = targetEntry.value
            val requestedListName = removeReq.customListName?.trim()?.takeIf { it.isNotBlank() }

            if (requestedListName != null) {
                val targetList = findCustomList(requestedListName)
                if (targetList == null) {
                    notFoundForRemoval.add("${targetItem.title} (list \"$requestedListName\" not found)")
                    continue
                }
                if (targetList.id in targetItem.customListIds) {
                    val updatedListIds = targetItem.customListIds.filterNot { it == targetList.id }
                    val itemDocId = targetItem.id.ifBlank { targetKey }
                    watchlistDataSource.setCustomListIds(
                        itemId = itemDocId,
                        customListIds = updatedListIds
                    ).onSuccess {
                        workingItemsByDocId[targetKey] = targetItem.copy(customListIds = updatedListIds)
                        removedFromCustomListEntries.add(targetItem.title to targetList.name)
                    }.onFailure { err ->
                        Log.w(WATCHLIST_VM_TAG, "AI chat failed to remove '${targetItem.title}' from '${targetList.name}'", err)
                        failed.add(targetItem.title)
                    }
                } else if (targetList.resolvedKind() != CustomWatchlistKind.CUSTOM) {
                    failed.add("${targetItem.title} (${targetList.name} auto-matches by filter)")
                } else {
                    notFoundForRemoval.add("${targetItem.title} (not in ${targetList.name})")
                }
            } else {
                val itemDocId = targetItem.id.ifBlank { targetKey }
                watchlistDataSource.removeFromWatchlist(itemDocId)
                    .onSuccess {
                        workingItemsByDocId.remove(targetKey)
                        removedTitles.add(targetItem.title)
                    }
                    .onFailure { err ->
                        Log.w(WATCHLIST_VM_TAG, "AI chat failed to remove '${targetItem.title}' from Watchlist", err)
                        failed.add(targetItem.title)
                    }
            }
        }

        // 4. Emit a concise snackbar summarizing what Watcher AI changed.
        val snackbarParts = mutableListOf<String>()
        if (createdLists.isNotEmpty()) {
            val listNames = createdLists.joinToString(", ") { "\"${it.name}\"" }
            snackbarParts.add("Created $listNames")
        }
        if (added.isNotEmpty()) {
            val targetSuffix = primaryCustomListLabel?.let { " ($it)" }.orEmpty()
            snackbarParts.add(
                if (added.size == 1) "Added \"${added.first().title}\"$targetSuffix"
                else "Added ${added.size} titles$targetSuffix"
            )
        }
        if (removedTitles.isNotEmpty()) {
            snackbarParts.add(
                if (removedTitles.size == 1) "Removed \"${removedTitles.first()}\""
                else "Removed ${removedTitles.size} titles"
            )
        }
        if (removedFromCustomListEntries.isNotEmpty()) {
            snackbarParts.add(
                if (removedFromCustomListEntries.size == 1) {
                    val (t, l) = removedFromCustomListEntries.first()
                    "Removed \"$t\" from $l"
                } else {
                    "Removed ${removedFromCustomListEntries.size} from custom list"
                }
            )
        }
        if (snackbarParts.isNotEmpty()) {
            _feedbackMessage.value = "Watcher AI: ${snackbarParts.joinToString(" • ")}"
        }

        return ChatWatchlistSyncResult(
            createdCustomLists = createdLists,
            addedTitles = added,
            alreadySavedTitles = alreadySaved,
            removedTitleNames = removedTitles,
            removedFromCustomListEntries = removedFromCustomListEntries,
            notFoundForRemovalNames = notFoundForRemoval,
            failedTitleNames = failed,
            matchedCustomListId = primaryCustomListId,
            matchedCustomListName = primaryCustomListLabel
        )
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
                    WatchlistWidgetStore.updateItemWatched(
                        context = appContext,
                        itemId = existing.id.ifBlank { title.id },
                        titleId = title.id,
                        watched = watched
                    )
                    WatchlistWidgetProvider.notifyAllWidgets(appContext)
                    _feedbackMessage.value = when {
                        cleanRating != null && watched -> "Moved \"${title.title}\" to Already Watched • ★ ${WatchlistItem.formatStarRating(cleanRating)}/5"
                        cleanRating != null -> "Rated \"${title.title}\" ★ ${WatchlistItem.formatStarRating(cleanRating)}/5"
                        watched -> "Moved \"${title.title}\" to Already Watched"
                        else -> "Moved \"${title.title}\" back to To Watch"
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
                WatchlistWidgetStore.updateItemWatched(
                    context = appContext,
                    itemId = item.id,
                    titleId = item.titleId,
                    watched = targetWatched
                )
                WatchlistWidgetProvider.notifyAllWidgets(appContext)
                _feedbackMessage.value = if (cleanRating != null) {
                    if (targetWatched && !item.watched) {
                        "Moved \"${item.title}\" to Already Watched • ★ ${WatchlistItem.formatStarRating(cleanRating)}/5"
                    } else {
                        "Rated \"${item.title}\" ★ ${WatchlistItem.formatStarRating(cleanRating)}/5"
                    }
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
                    // Clean up orphaned list references from saved titles so customListIds never grows stale.
                    val items = watchlistDataSource.fetchWatchlistOnce().getOrNull()
                        ?: (watchlistState.value as? WatchlistUiState.Success)?.items.orEmpty()
                    items.filter { list.id in it.customListIds }.forEach { item ->
                        val cleaned = item.customListIds.filterNot { it == list.id }
                        watchlistDataSource.setCustomListIds(
                            itemId = item.id.ifBlank { item.titleId },
                            customListIds = cleaned
                        )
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
        // Optimistically update all home screen widgets so the item immediately moves to/from Already Watched.
        WatchlistWidgetStore.updateItemWatched(
            context = appContext,
            itemId = item.id,
            titleId = item.titleId,
            watched = target
        )
        WatchlistWidgetProvider.notifyAllWidgets(appContext)
        viewModelScope.launch {
            watchlistDataSource.setWatched(
                itemId = item.id.ifBlank { item.titleId },
                watched = target
            ).onSuccess {
                _feedbackMessage.value = if (target) {
                    "Moved \"${item.title}\" to Already Watched"
                } else {
                    "Moved \"${item.title}\" back to To Watch"
                }
            }.onFailure { err ->
                // Revert widget snapshot on storage failure.
                WatchlistWidgetStore.updateItemWatched(
                    context = appContext,
                    itemId = item.id,
                    titleId = item.titleId,
                    watched = item.watched
                )
                WatchlistWidgetProvider.notifyAllWidgets(appContext)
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
                if (isConnectivityError(e)) {
                    Log.w(
                        WATCHLIST_VM_TAG,
                        "Recommendations unavailable due to network connectivity (root=${rootCause?.javaClass?.simpleName}: ${rootCause?.message})"
                    )
                } else {
                    Log.e(
                        WATCHLIST_VM_TAG,
                        "Failed to generate watchlist recommendations (root=${rootCause?.javaClass?.simpleName}: ${rootCause?.message})",
                        e
                    )
                }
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
        forceRefresh: Boolean = false,
        isWatched: Boolean = true,
        excludeWatchlist: Boolean = true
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

        val allItems = if (excludeWatchlist) {
            (watchlistState.value as? WatchlistUiState.Success)?.items.orEmpty()
        } else {
            emptyList()
        }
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
                    variationHint = nextWatchVariationCounter,
                    isWatched = isWatched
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
                if (isConnectivityError(e)) {
                    Log.w(
                        WATCHLIST_VM_TAG,
                        "Similar titles unavailable for ${completedTitle.title} due to network connectivity (root=${rootCause?.javaClass?.simpleName}: ${rootCause?.message})"
                    )
                } else {
                    Log.e(
                        WATCHLIST_VM_TAG,
                        "Failed to generate next watch for ${completedTitle.title} (root=${rootCause?.javaClass?.simpleName}: ${rootCause?.message})",
                        e
                    )
                }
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

    private fun isConnectivityError(e: Throwable): Boolean {
        val causeChain = generateSequence<Throwable>(e) { it.cause }.toList()
        val combinedLower = causeChain.mapNotNull { it.message?.lowercase() }.joinToString(" | ")
        if ("app check" in combinedLower || "recaptcha" in combinedLower) return false
        return causeChain.any {
            it is java.net.UnknownHostException ||
                it is java.net.ConnectException ||
                it is java.net.NoRouteToHostException
        } || "unable to resolve host" in combinedLower ||
            "no address associated with hostname" in combinedLower ||
            "network is unreachable" in combinedLower
    }

    private fun formatAiErrorMessage(e: Exception, fallback: String): String {
        if (isConnectivityError(e)) {
            return "Unable to reach the catalog right now. Check your internet connection and tap Refresh."
        }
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
            key.isNotBlank() &&
                !_watchlistRatings.value.containsKey(key) &&
                key !in attemptedRatingKeys
        }
        if (pending.isEmpty()) return

        ratingsEnrichJob?.cancel()
        ratingsEnrichJob = viewModelScope.launch {
            pending.take(12).chunked(4).forEach { chunk ->
                val resolved = coroutineScope {
                    chunk.map { item ->
                        async {
                            val key = item.titleId.ifBlank { item.id }
                            attemptedRatingKeys.add(key)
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
