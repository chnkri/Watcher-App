package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.ChatWatchlistCommandBatch
import com.example.data.ai.ChatWatchlistSyncResult
import com.example.data.ai.MovieChatReplyParser
import com.example.data.ai.MovieChatService
import com.example.data.model.CustomWatchlist
import com.example.data.model.NetflixCountry
import com.example.data.model.RecommendedTitle
import com.example.data.model.WatchlistItem
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.content
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

private const val CHAT_VM_TAG = "MovieChatViewModel"

data class MovieChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val isStreaming: Boolean = false,
    val isHydratingPicks: Boolean = false,
    val isSyncingWatchlist: Boolean = false,
    val watchlistActionSummary: String? = null,
    val createdCustomListId: String? = null,
    val createdCustomListName: String? = null,
    val suggestedTitles: List<RecommendedTitle> = emptyList()
)

data class MovieChatUiState(
    val messages: List<MovieChatMessage> = emptyList(),
    val isSending: Boolean = false,
    val useWatchlistContext: Boolean = true,
    val errorMessage: String? = null,
    val lastFailedPrompt: String? = null
)

class MovieChatViewModel @JvmOverloads constructor(
    private val chatService: MovieChatService = MovieChatService()
) : ViewModel() {

    private val idCounter = AtomicLong(1L)
    private val conversationHistory = mutableListOf<Content>()
    private var lastSentContextSignature: String? = null
    private var activeSendJob: Job? = null

    private val _uiState = MutableStateFlow(MovieChatUiState())
    val uiState: StateFlow<MovieChatUiState> = _uiState.asStateFlow()

    fun toggleWatchlistContext() {
        _uiState.update { it.copy(useWatchlistContext = !it.useWatchlistContext) }
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun cancelActiveRequest() {
        activeSendJob?.cancel()
        activeSendJob = null
        _uiState.update { current ->
            current.copy(
                isSending = false,
                messages = current.messages
                    .filterNot { !it.isUser && it.isStreaming && it.text.isBlank() }
                    .map { msg ->
                        if (msg.isStreaming || msg.isHydratingPicks || msg.isSyncingWatchlist) {
                            msg.copy(
                                isStreaming = false,
                                isHydratingPicks = false,
                                isSyncingWatchlist = false
                            )
                        } else {
                            msg
                        }
                    }
            )
        }
    }

    fun clearConversation() {
        activeSendJob?.cancel()
        activeSendJob = null
        conversationHistory.clear()
        lastSentContextSignature = null
        _uiState.update { current ->
            MovieChatUiState(useWatchlistContext = current.useWatchlistContext)
        }
    }

    fun sendMessage(
        rawMessage: String,
        watchlistItems: List<WatchlistItem>,
        customWatchlists: List<CustomWatchlist> = emptyList(),
        homeCountry: NetflixCountry,
        isFirebaseReady: Boolean,
        onExecuteWatchlistCommands: (suspend (ChatWatchlistCommandBatch) -> ChatWatchlistSyncResult)? = null
    ) {
        val message = rawMessage.trim()
        if (message.isBlank() || _uiState.value.isSending) return

        if (!isFirebaseReady) {
            _uiState.update {
                it.copy(
                    errorMessage = "Firebase AI isn't bundled in this APK yet. Add app/google-services.json as the GOOGLE_SERVICES_JSON GitHub secret and rebuild to enable live Watcher AI."
                )
            }
            return
        }

        val userMsgId = "u_${idCounter.getAndIncrement()}"
        val assistantMsgId = "a_${idCounter.getAndIncrement()}"
        val includeWatchlist = _uiState.value.useWatchlistContext
        val contextSignature = buildString {
            append(homeCountry.code).append('|').append(includeWatchlist).append('|')
            if (includeWatchlist) {
                watchlistItems.sortedBy { it.id }.forEach { item ->
                    append(item.titleId.ifBlank { item.id })
                        .append(':')
                        .append(item.watched)
                        .append(':')
                        .append(item.resolvedUserRating())
                        .append(':')
                        .append(item.customListIds.sorted().joinToString(";"))
                        .append(',')
                }
                append('|')
                customWatchlists.sortedBy { it.id }.forEach { list ->
                    append(list.id).append(':').append(list.name).append(',')
                }
            }
        }
        val shouldIncludeContext = conversationHistory.isEmpty() ||
            contextSignature != lastSentContextSignature

        val promptForModel = chatService.buildContextualUserPrompt(
            userMessage = message,
            homeCountry = homeCountry,
            watchlistItems = watchlistItems,
            customWatchlists = customWatchlists,
            includeWatchlistContext = includeWatchlist,
            includeContextHeader = shouldIncludeContext
        )

        _uiState.update { current ->
            current.copy(
                messages = current.messages +
                    MovieChatMessage(id = userMsgId, isUser = true, text = message) +
                    MovieChatMessage(
                        id = assistantMsgId,
                        isUser = false,
                        text = "",
                        isStreaming = true
                    ),
                isSending = true,
                errorMessage = null,
                lastFailedPrompt = null
            )
        }

        val historySnapshot = conversationHistory.toList()
        activeSendJob?.cancel()
        activeSendJob = viewModelScope.launch {
            try {
                val fullRawReply = chatService.sendMessageStream(
                    history = historySnapshot,
                    userPromptWithContext = promptForModel,
                    onStreamedVisibleText = { partialVisible ->
                        updateAssistantMessage(assistantMsgId) { msg ->
                            msg.copy(text = partialVisible, isStreaming = true)
                        }
                    }
                )

                if (fullRawReply.isBlank()) {
                    removeMessage(assistantMsgId)
                    _uiState.update {
                        it.copy(
                            isSending = false,
                            errorMessage = "Watcher AI returned an empty response. Please try again.",
                            lastFailedPrompt = message
                        )
                    }
                    return@launch
                }

                val parsed = MovieChatReplyParser.parse(fullRawReply)

                // Preserve clean multi-turn history across subsequent turns and model failovers
                conversationHistory.add(content("user") { text(promptForModel) })
                conversationHistory.add(content("model") { text(fullRawReply) })
                lastSentContextSignature = contextSignature

                val hasPicks = parsed.picks.isNotEmpty()
                val hasWatchlistActions = parsed.hasWatchlistMutations && onExecuteWatchlistCommands != null
                updateAssistantMessage(assistantMsgId) { msg ->
                    msg.copy(
                        text = parsed.visibleMessage,
                        isStreaming = false,
                        isHydratingPicks = hasPicks,
                        isSyncingWatchlist = hasWatchlistActions
                    )
                }
                if (!hasWatchlistActions) {
                    _uiState.update { it.copy(isSending = false) }
                }

                val hydratedPicks = if (hasPicks) {
                    val picks = chatService.hydratePicks(
                        seeds = parsed.picks,
                        countryCode = homeCountry.code
                    )
                    updateAssistantMessage(assistantMsgId) { msg ->
                        msg.copy(
                            isHydratingPicks = false,
                            suggestedTitles = picks
                        )
                    }
                    picks
                } else {
                    emptyList()
                }

                if (parsed.hasWatchlistMutations && onExecuteWatchlistCommands != null) {
                    val knownTitles = buildList {
                        addAll(hydratedPicks.map { it.title })
                        _uiState.value.messages.asReversed().forEach { msg ->
                            addAll(msg.suggestedTitles.map { it.title })
                        }
                    }.distinctBy { it.id }

                    val (resolvedAdds, unmatchedNames) = if (parsed.watchlistAddRequests.isNotEmpty()) {
                        chatService.hydrateWatchlistAddRequests(
                            requests = parsed.watchlistAddRequests,
                            countryCode = homeCountry.code,
                            knownTitles = knownTitles
                        )
                    } else {
                        emptyList<com.example.data.ai.ChatWatchlistAddResolved>() to emptyList()
                    }

                    val batch = ChatWatchlistCommandBatch(
                        createLists = parsed.createWatchlistRequests,
                        addRequests = resolvedAdds,
                        removeRequests = parsed.watchlistRemoveRequests
                    )

                    val syncResult = if (
                        batch.createLists.isNotEmpty() ||
                        batch.addRequests.isNotEmpty() ||
                        batch.removeRequests.isNotEmpty()
                    ) {
                        onExecuteWatchlistCommands(batch)
                    } else {
                        ChatWatchlistSyncResult(failedTitleNames = unmatchedNames)
                    }

                    val combinedFailed = (syncResult.failedTitleNames + unmatchedNames).distinct()
                    val finalResult = syncResult.copy(failedTitleNames = combinedFailed)
                    val summary = buildWatchlistActionSummary(result = finalResult)

                    // Force fresh context sync on the next turn so AI sees all adds, removals, and new lists
                    if (finalResult.hasAnyMutation) {
                        lastSentContextSignature = null
                    }

                    val newlyAddedCards = (finalResult.addedTitles + finalResult.alreadySavedTitles)
                        .distinctBy { it.id }
                        .map { addedTitle ->
                            RecommendedTitle(
                                title = addedTitle,
                                reason = finalResult.matchedCustomListName?.let { "Saved to $it" }
                                    ?: "Added to your Watchlist",
                                matchTag = "In Watchlist"
                            )
                        }

                    val primaryCreatedList = finalResult.createdCustomLists.firstOrNull()
                    val openableListId = primaryCreatedList?.id ?: finalResult.matchedCustomListId
                    val openableListName = primaryCreatedList?.name ?: finalResult.matchedCustomListName
                    updateAssistantMessage(assistantMsgId) { msg ->
                        val mergedCards = (msg.suggestedTitles + newlyAddedCards)
                            .distinctBy { it.title.id }
                        msg.copy(
                            isSyncingWatchlist = false,
                            watchlistActionSummary = summary,
                            createdCustomListId = openableListId,
                            createdCustomListName = openableListName,
                            suggestedTitles = mergedCards
                        )
                    }
                    _uiState.update { it.copy(isSending = false) }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(CHAT_VM_TAG, "AI movie chat timed out after fallback attempt", e)
                removeMessage(assistantMsgId)
                _uiState.update {
                    it.copy(
                        isSending = false,
                        errorMessage = "Watcher AI took too long to reply. Please tap Retry.",
                        lastFailedPrompt = message
                    )
                }
            } catch (e: CancellationException) {
                _uiState.update { current ->
                    current.copy(
                        isSending = false,
                        messages = current.messages
                            .filterNot { it.id == assistantMsgId && it.text.isBlank() }
                            .map { msg ->
                                if (msg.id == assistantMsgId) {
                                    msg.copy(
                                        isStreaming = false,
                                        isHydratingPicks = false,
                                        isSyncingWatchlist = false
                                    )
                                } else {
                                    msg
                                }
                            }
                    )
                }
                throw e
            } catch (e: Exception) {
                val rootCause = generateSequence<Throwable>(e) { it.cause }.lastOrNull()
                Log.e(
                    CHAT_VM_TAG,
                    "AI movie chat failed (root=${rootCause?.javaClass?.simpleName}: ${rootCause?.message})",
                    e
                )
                removeMessage(assistantMsgId)
                val friendlyError = formatAiError(e)
                _uiState.update {
                    it.copy(
                        isSending = false,
                        errorMessage = friendlyError,
                        lastFailedPrompt = message
                    )
                }
            }
        }
    }

    fun retryLastFailedMessage(
        watchlistItems: List<WatchlistItem>,
        customWatchlists: List<CustomWatchlist> = emptyList(),
        homeCountry: NetflixCountry,
        isFirebaseReady: Boolean,
        onExecuteWatchlistCommands: (suspend (ChatWatchlistCommandBatch) -> ChatWatchlistSyncResult)? = null
    ) {
        val retryPrompt = _uiState.value.lastFailedPrompt ?: return
        // Remove the trailing failed user bubble before re-sending so it isn't duplicated
        _uiState.update { current ->
            val trimmed = if (current.messages.lastOrNull()?.isUser == true &&
                current.messages.lastOrNull()?.text == retryPrompt
            ) {
                current.messages.dropLast(1)
            } else {
                current.messages
            }
            current.copy(messages = trimmed, errorMessage = null, lastFailedPrompt = null)
        }
        sendMessage(
            rawMessage = retryPrompt,
            watchlistItems = watchlistItems,
            customWatchlists = customWatchlists,
            homeCountry = homeCountry,
            isFirebaseReady = isFirebaseReady,
            onExecuteWatchlistCommands = onExecuteWatchlistCommands
        )
    }

    private fun buildWatchlistActionSummary(result: ChatWatchlistSyncResult): String? {
        val parts = mutableListOf<String>()
        if (result.createdCustomLists.isNotEmpty()) {
            val names = result.createdCustomLists.joinToString(", ") { "\"${it.name}\"" }
            parts.add("Created custom watchlist: $names")
        }
        if (result.addedTitles.isNotEmpty()) {
            val listSuffix = result.matchedCustomListName?.let { " ($it)" }.orEmpty()
            val names = formatCompactTitleList(result.addedTitles.map { it.title })
            val countPrefix = if (result.addedTitles.size > 5) "${result.addedTitles.size} titles " else ""
            parts.add("Added ${countPrefix}to Watchlist$listSuffix: $names")
        }
        if (result.removedTitleNames.isNotEmpty()) {
            val names = formatCompactTitleList(result.removedTitleNames)
            val countPrefix = if (result.removedTitleNames.size > 5) "${result.removedTitleNames.size} titles " else ""
            parts.add("Removed ${countPrefix}from Watchlist: $names")
        }
        if (result.removedFromCustomListEntries.isNotEmpty()) {
            val grouped = result.removedFromCustomListEntries.groupBy({ it.second }, { it.first })
            grouped.forEach { (listName, titles) ->
                parts.add("Removed from $listName: ${formatCompactTitleList(titles)}")
            }
        }
        if (result.alreadySavedTitles.isNotEmpty()) {
            val names = formatCompactTitleList(result.alreadySavedTitles.map { it.title })
            parts.add("Already in Watchlist: $names")
        }
        if (result.notFoundForRemovalNames.isNotEmpty()) {
            val names = formatCompactTitleList(result.notFoundForRemovalNames)
            parts.add("Not in Watchlist: $names")
        }
        if (result.failedTitleNames.isNotEmpty()) {
            val names = formatCompactTitleList(result.failedTitleNames)
            parts.add("Couldn't update: $names")
        }
        return parts.joinToString(" • ").takeIf { it.isNotBlank() }
    }

    private fun formatCompactTitleList(titles: List<String>, maxInline: Int = 5): String {
        if (titles.size <= maxInline) return titles.joinToString(", ")
        return "${titles.take(maxInline).joinToString(", ")} +${titles.size - maxInline} more"
    }

    private fun updateAssistantMessage(
        messageId: String,
        transform: (MovieChatMessage) -> MovieChatMessage
    ) {
        _uiState.update { current ->
            current.copy(
                messages = current.messages.map { msg ->
                    if (msg.id == messageId) transform(msg) else msg
                }
            )
        }
    }

    private fun removeMessage(messageId: String) {
        _uiState.update { current ->
            current.copy(messages = current.messages.filterNot { it.id == messageId })
        }
    }

    private fun formatAiError(e: Exception): String {
        val causeChain = generateSequence<Throwable>(e) { it.cause }.toList()
        val combinedLower = causeChain.mapNotNull { it.message?.lowercase() }.joinToString(" | ")
        val isNetworkError = causeChain.any {
            it is java.net.UnknownHostException ||
                it is java.net.ConnectException ||
                it is java.net.NoRouteToHostException
        } || "unable to resolve host" in combinedLower || "no address associated with hostname" in combinedLower
        if (isNetworkError && "app check" !in combinedLower) {
            return "Unable to reach Watcher AI right now. Check your internet connection and tap Retry."
        }
        val topMsg = e.localizedMessage?.trim().orEmpty()
        val rootMsg = causeChain
            .lastOrNull()
            ?.localizedMessage
            ?.trim()
            .orEmpty()
        return when {
            topMsg.isNotBlank() && !topMsg.equals("Something unexpected happened.", ignoreCase = true) -> topMsg
            rootMsg.isNotBlank() -> rootMsg
            else -> "Couldn't reach Watcher AI right now. Please try again."
        }
    }
}
