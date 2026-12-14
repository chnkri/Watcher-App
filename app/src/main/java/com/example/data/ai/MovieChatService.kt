package com.example.data.ai

import android.util.Log
import com.example.data.model.CustomWatchlist
import com.example.data.model.MediaFilter
import com.example.data.model.MediaType
import com.example.data.model.NetflixCountry
import com.example.data.model.RecommendedTitle
import com.example.data.model.StreamingTitle
import com.example.data.model.WatchlistItem
import com.example.data.model.WatchlistMediaScope
import com.example.data.firebase.refreshAppCheckTokenBestEffort
import com.example.data.repository.StreamingRepository
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.UnknownException
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeout
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import java.util.Locale
import kotlin.math.abs

private const val CHAT_TAG = "MovieChatService"
private const val CHAT_PRIMARY_TIMEOUT_MS = 25_000L
private const val CHAT_FALLBACK_TIMEOUT_MS = 35_000L

private val CHAT_TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
private val CHAT_NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
private val CHAT_TRANSIENT_SERVER_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)
private val CHAT_TRANSIENT_TRANSPORT_PHRASES = listOf(
    "timeout",
    "timed out",
    "connection reset",
    "broken pipe",
    "eof",
    "stream",
    "closed",
    "socket",
    "network",
    "unable to resolve host",
    "failed to connect",
)

private val PICK_LINE_REGEX = Regex(
    pattern = """^\s*\[\[PICK\|([^|\]]+)\|([^|\]]+)\|([^|\]]*)\|([^\]]+)\]\]\s*$""",
    options = setOf(RegexOption.IGNORE_CASE)
)

private val ADD_WATCHLIST_LINE_REGEX = Regex(
    pattern = """^\s*\[\[ADD_WATCHLIST\|([^|\]]+)\|([^|\]]+)\|([^|\]]*)(?:\|([^\]]*))?\]\]\s*$""",
    options = setOf(RegexOption.IGNORE_CASE)
)

private val REMOVE_WATCHLIST_LINE_REGEX = Regex(
    pattern = """^\s*\[\[REMOVE_WATCHLIST\|([^\]]+)\]\]\s*$""",
    options = setOf(RegexOption.IGNORE_CASE)
)

private val CREATE_WATCHLIST_LINE_REGEX = Regex(
    pattern = """^\s*\[\[CREATE_WATCHLIST\|([^|\]]+)(?:\|([^\]]*))?\]\]\s*$""",
    options = setOf(RegexOption.IGNORE_CASE)
)

private val MARKER_PREFIXES = listOf(
    "[[PICK",
    "[[ADD_WATCHLIST",
    "[[REMOVE_WATCHLIST",
    "[[CREATE_WATCHLIST"
)

data class ChatPickSeed(
    val title: String,
    val mediaType: MediaType,
    val releaseYear: Int?,
    val pitch: String
)

data class ChatWatchlistAddRequest(
    val title: String,
    val mediaType: MediaType,
    val releaseYear: Int?,
    val customListName: String? = null
)

data class ChatWatchlistRemoveRequest(
    val title: String,
    val customListName: String? = null
)

data class ChatCreateWatchlistRequest(
    val name: String,
    val mediaScope: WatchlistMediaScope = WatchlistMediaScope.ALL
)

data class ChatWatchlistAddResolved(
    val title: StreamingTitle,
    val customListName: String? = null
)

data class ChatWatchlistCommandBatch(
    val createLists: List<ChatCreateWatchlistRequest> = emptyList(),
    val addRequests: List<ChatWatchlistAddResolved> = emptyList(),
    val removeRequests: List<ChatWatchlistRemoveRequest> = emptyList()
)

data class ChatWatchlistSyncResult(
    val createdCustomLists: List<CustomWatchlist> = emptyList(),
    val addedTitles: List<StreamingTitle> = emptyList(),
    val alreadySavedTitles: List<StreamingTitle> = emptyList(),
    val removedTitleNames: List<String> = emptyList(),
    val removedFromCustomListEntries: List<Pair<String, String>> = emptyList(),
    val notFoundForRemovalNames: List<String> = emptyList(),
    val failedTitleNames: List<String> = emptyList(),
    val matchedCustomListId: String? = null,
    val matchedCustomListName: String? = null
) {
    val hasAnyMutation: Boolean
        get() = createdCustomLists.isNotEmpty() ||
            addedTitles.isNotEmpty() ||
            removedTitleNames.isNotEmpty() ||
            removedFromCustomListEntries.isNotEmpty()
}

data class ParsedChatReply(
    val visibleMessage: String,
    val picks: List<ChatPickSeed>,
    val watchlistAddRequests: List<ChatWatchlistAddRequest> = emptyList(),
    val watchlistRemoveRequests: List<ChatWatchlistRemoveRequest> = emptyList(),
    val createWatchlistRequests: List<ChatCreateWatchlistRequest> = emptyList()
) {
    val hasWatchlistMutations: Boolean
        get() = watchlistAddRequests.isNotEmpty() ||
            watchlistRemoveRequests.isNotEmpty() ||
            createWatchlistRequests.isNotEmpty()
}

object MovieChatReplyParser {

    /**
     * Strips completed or in-progress [[PICK|...]], [[ADD_WATCHLIST|...]],
     * [[REMOVE_WATCHLIST|...]], and [[CREATE_WATCHLIST|...]] lines from streamed text
     * so users only see clean, natural conversational prose while tokens arrive.
     */
    fun stripPickMarkersForStreaming(rawText: String): String {
        if (rawText.isEmpty()) return ""
        val firstMarkerIdx = MARKER_PREFIXES
            .map { rawText.indexOf(it, ignoreCase = true) }
            .filter { it >= 0 }
            .minOrNull() ?: -1

        val withoutTrailingMarker = if (firstMarkerIdx >= 0) {
            rawText.substring(0, firstMarkerIdx)
        } else {
            val bracketIdx = rawText.lastIndexOf("[[")
            if (bracketIdx >= 0 && rawText.length - bracketIdx <= 24) {
                rawText.substring(0, bracketIdx)
            } else {
                rawText
            }
        }
        return withoutTrailingMarker
            .lines()
            .filterNot { line -> startsWithKnownMarker(line) }
            .joinToString("\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .trimEnd()
    }

    /**
     * Separates natural-language prose from structured [[PICK|...]], [[CREATE_WATCHLIST|...]],
     * [[ADD_WATCHLIST|...]], and [[REMOVE_WATCHLIST|...]] action lines at the end of a reply.
     */
    fun parse(rawText: String): ParsedChatReply {
        val visibleLines = mutableListOf<String>()
        val picks = mutableListOf<ChatPickSeed>()
        val addRequests = mutableListOf<ChatWatchlistAddRequest>()
        val removeRequests = mutableListOf<ChatWatchlistRemoveRequest>()
        val createRequests = mutableListOf<ChatCreateWatchlistRequest>()

        rawText.lines().forEach { line ->
            val pickMatch = PICK_LINE_REGEX.matchEntire(line)
            val addMatch = if (pickMatch == null) ADD_WATCHLIST_LINE_REGEX.matchEntire(line) else null
            val removeMatch = if (pickMatch == null && addMatch == null) {
                REMOVE_WATCHLIST_LINE_REGEX.matchEntire(line)
            } else {
                null
            }
            val createMatch = if (pickMatch == null && addMatch == null && removeMatch == null) {
                CREATE_WATCHLIST_LINE_REGEX.matchEntire(line)
            } else {
                null
            }

            when {
                pickMatch != null -> {
                    val title = pickMatch.groupValues[1].trim()
                    val typeRaw = pickMatch.groupValues[2].trim()
                    val yearRaw = pickMatch.groupValues[3].trim()
                    val pitch = pickMatch.groupValues[4].trim()

                    if (title.isNotBlank()) {
                        picks.add(
                            ChatPickSeed(
                                title = title,
                                mediaType = parseMediaType(typeRaw),
                                releaseYear = yearRaw.toIntOrNull()?.takeIf { it in 1920..2030 },
                                pitch = pitch.ifBlank { "Suggested in chat" }
                            )
                        )
                    }
                }

                addMatch != null -> {
                    val title = addMatch.groupValues[1].trim()
                    val typeRaw = addMatch.groupValues[2].trim()
                    val yearRaw = addMatch.groupValues[3].trim()
                    val customList = addMatch.groupValues.getOrNull(4)?.trim()?.takeIf { it.isNotBlank() }

                    if (title.isNotBlank()) {
                        addRequests.add(
                            ChatWatchlistAddRequest(
                                title = title,
                                mediaType = parseMediaType(typeRaw),
                                releaseYear = yearRaw.toIntOrNull()?.takeIf { it in 1920..2030 },
                                customListName = customList
                            )
                        )
                    }
                }

                removeMatch != null -> {
                    val parts = removeMatch.groupValues[1].split("|").map { it.trim() }
                    val title = parts.firstOrNull().orEmpty()
                    if (title.isNotBlank()) {
                        val customList = extractRemoveCustomListName(parts.drop(1))
                        removeRequests.add(
                            ChatWatchlistRemoveRequest(
                                title = title,
                                customListName = customList
                            )
                        )
                    }
                }

                createMatch != null -> {
                    val rawName = createMatch.groupValues[1].trim().take(80)
                    val scopeRaw = createMatch.groupValues.getOrNull(2)?.trim().orEmpty()
                    if (rawName.isNotBlank()) {
                        createRequests.add(
                            ChatCreateWatchlistRequest(
                                name = rawName,
                                mediaScope = parseMediaScope(scopeRaw)
                            )
                        )
                    }
                }

                !startsWithKnownMarker(line) -> {
                    visibleLines.add(line)
                }
            }
        }

        val dedupedPicks = picks.distinctBy { normalizeTitleKey(it.title) }.take(6)
        val dedupedCreates = createRequests.distinctBy { normalizeTitleKey(it.name) }.take(3)
        val dedupedAdds = addRequests
            .distinctBy { "${normalizeTitleKey(it.title)}|${normalizeTitleKey(it.customListName.orEmpty())}" }
        val dedupedRemoves = removeRequests
            .distinctBy { "${normalizeTitleKey(it.title)}|${normalizeTitleKey(it.customListName.orEmpty())}" }

        val cleanedVisible = visibleLines
            .joinToString("\n")
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
            .ifBlank {
                when {
                    dedupedCreates.isNotEmpty() -> "Done — I'm preparing your custom watchlist now."
                    dedupedAdds.isNotEmpty() && dedupedRemoves.isNotEmpty() -> "Done — I'm updating your Watchlist now."
                    dedupedAdds.isNotEmpty() -> "Done — I'm adding those to your Watchlist now."
                    dedupedRemoves.isNotEmpty() -> "Done — I'm removing those from your Watchlist now."
                    dedupedPicks.isNotEmpty() -> "Here are a few picks that match what you're looking for:"
                    else -> rawText.trim()
                }
            }

        return ParsedChatReply(
            visibleMessage = cleanedVisible,
            picks = dedupedPicks,
            watchlistAddRequests = dedupedAdds,
            watchlistRemoveRequests = dedupedRemoves,
            createWatchlistRequests = dedupedCreates
        )
    }

    private fun startsWithKnownMarker(line: String): Boolean {
        val trimmed = line.trimStart()
        return MARKER_PREFIXES.any { prefix -> trimmed.startsWith(prefix, ignoreCase = true) }
    }

    private fun extractRemoveCustomListName(extraParts: List<String>): String? {
        if (extraParts.isEmpty()) return null
        val meaningful = extraParts.filter { part ->
            part.isNotBlank() &&
                !isMediaTypeToken(part) &&
                part.toIntOrNull()?.let { it in 1920..2030 } != true
        }
        return meaningful.lastOrNull()
    }

    private fun isMediaTypeToken(token: String): Boolean =
        token.equals("MOVIE", ignoreCase = true) ||
            token.equals("MOVIES", ignoreCase = true) ||
            token.equals("SERIES", ignoreCase = true) ||
            token.equals("SHOW", ignoreCase = true) ||
            token.equals("SHOWS", ignoreCase = true) ||
            token.equals("TV", ignoreCase = true)

    private fun parseMediaType(typeRaw: String): MediaType =
        if (typeRaw.equals("SERIES", ignoreCase = true) ||
            typeRaw.equals("SHOW", ignoreCase = true) ||
            typeRaw.equals("TV", ignoreCase = true)
        ) {
            MediaType.SERIES
        } else {
            MediaType.MOVIE
        }

    private fun parseMediaScope(scopeRaw: String): WatchlistMediaScope = when {
        scopeRaw.equals("MOVIE", ignoreCase = true) ||
            scopeRaw.equals("MOVIES", ignoreCase = true) -> WatchlistMediaScope.MOVIE
        scopeRaw.equals("SERIES", ignoreCase = true) ||
            scopeRaw.equals("SHOW", ignoreCase = true) ||
            scopeRaw.equals("SHOWS", ignoreCase = true) ||
            scopeRaw.equals("TV", ignoreCase = true) -> WatchlistMediaScope.SERIES
        else -> WatchlistMediaScope.ALL
    }

    fun normalizeTitleKey(raw: String): String =
        raw.lowercase(Locale.US).replace(Regex("[^a-z0-9]"), "")
}

/**
 * Multi-turn conversational AI movie & TV series concierge powered by Firebase AI Logic (Gemini).
 * Streams natural-language responses via `gemini-4-hydrogen` (`ThinkingLevel.LOW`) with automatic
 * failover to `gemini-3.5-flash-lite` (`ThinkingLevel.MINIMAL`) on transient errors/timeouts,
 * and hydrates recommended titles with live posters, ratings, and regional streaming data.
 */
class MovieChatService(
    private val streamingRepository: StreamingRepository = StreamingRepository.shared
) {
    private val aiMutex = Mutex()

    private val systemPrompt = content {
        text(
            """
            You are Watcher AI, a warm, knowledgeable, and concise movie and TV series concierge inside the Watcher app.
            Converse naturally in plain text (avoid heavy markdown tables or walls of text; keep paragraphs crisp and easy to read on a phone).
            You recommend BOTH movies and TV series (including mini-series, anime, and international shows) with equal expertise, AND you are synced with the user's Watcher Watchlist so you can directly add titles, remove titles, and prepare new custom watchlists whenever they ask.
            Tailor every recommendation carefully to every factor the user mentions:
            - Format preference (only movies, only series, limited/mini-series, or a mix)
            - Deep franchise, shared universe, author, director, and era connections — not just broad genres! For example, if they mention Avengers: Endgame, suggest other Avengers & Marvel/MCU films or series; if they mention Pride & Prejudice, suggest other Jane Austen adaptations (Sense and Sensibility, Emma., Persuasion) and acclaimed period pieces (Little Women, Jane Eyre, Atonement)
            - Specific genres, sub-genres, tone, pacing, or vibe ("like X but darker/funnier")
            - Critic/IMDb/Rotten Tomatoes rating floors (e.g., "IMDb 8+" or "critically acclaimed")
            - Past movies or series the user watched, loved, or rated poorly (when Watchlist context is provided)
            - Runtime, number of seasons/episodes, release decade, language/country, cast/director, or streaming platform preferences
            Ask a brief clarifying follow-up question when helpful, or immediately offer 3 to 4 tailored recommendations.
            Respect any synced Watchlist context provided: lean into franchises, authors, eras, genres, and tones from highly rated titles, avoid vibes from low-rated titles, and avoid re-recommending titles they have already watched unless they explicitly ask.

            IMPORTANT OUTPUT RULES FOR INTERACTIVE CARDS & WATCHLIST ACTIONS (never mention or explain these tags to the user):
            1) Whenever your reply recommends specific real movies or TV series, append one line per recommended title at the end of your message:
            [[PICK|Exact Official Title|MOVIE or SERIES|4-digit Year|One crisp sentence explaining why it fits]]

            2) Whenever the user EXPLICITLY asks you to add, save, bookmark, or put one or more movies or TV series into their Watchlist (including follow-ups like "add the first two", "save all of those", "add Dark to my watchlist", or "add Arrival to my Sci-Fi list"), confirm warmly in your reply and append one action line per title at the very end:
            [[ADD_WATCHLIST|Exact Official Title|MOVIE or SERIES|4-digit Year|Optional Custom Watchlist Name or leave empty]]

            3) Whenever the user EXPLICITLY asks you to remove, delete, drop, or take off one or more movies or TV series from their Watchlist or from a specific custom watchlist (e.g., "remove Inception from my watchlist", "delete Dark from my Sci-Fi list"), confirm warmly in your reply and append one action line per title at the very end:
            [[REMOVE_WATCHLIST|Exact Official Title|Optional Custom Watchlist Name or leave empty]]
            - Leave the custom watchlist name EMPTY to remove the title completely from their Watchlist.
            - Include the custom watchlist name ONLY when the user wants to remove the title from that specific custom watchlist while keeping it in their main Watchlist.

            4) Whenever the user EXPLICITLY asks you to create, make, build, or prepare a custom watchlist (e.g., "make a custom watchlist from those suggestions called Weekend Sci-Fi", "prepare a 'Mind-Bending Thrillers' watchlist with 4 shows", "create a watchlist of the 30 best horror and suspense movies and series"), ALWAYS fulfill the ENTIRE requested count in ONE single response—NEVER split it into "batches of 10" or ask if they want the next batch!
            - Confirm warmly in 1–2 concise sentences (for lists of more than 10 titles, keep the prose brief without writing long paragraphs per title—just a short intro and, if helpful, a compact summary—because the app automatically renders interactive poster cards for every added title).
            - Put ALL tags together at the VERY END of your reply (never in the middle of sentences): ONE creation tag PLUS one [[ADD_WATCHLIST|...]] line for EVERY SINGLE requested title matching the exact watchlist name:
            [[CREATE_WATCHLIST|Watchlist Name|MOVIE or SERIES or ALL]]
            [[ADD_WATCHLIST|Exact Official Title|MOVIE or SERIES|4-digit Year|Watchlist Name]]
            - When adding more than 6 titles via [[ADD_WATCHLIST|...]], OMIT [[PICK|...]] lines so every title is saved quickly in a single pass without redundant tags.

            Example when recommending:
            [[PICK|Arrival|MOVIE|2016|A deeply moving, cerebral sci-fi mystery about language and time.]]
            [[PICK|Severance|SERIES|2022|A razor-sharp workplace sci-fi thriller with unforgettable twists.]]

            Example when user asks "Add Severance to my watchlist and remove Inception":
            [[ADD_WATCHLIST|Severance|SERIES|2022|]]
            [[REMOVE_WATCHLIST|Inception|]]

            Example when user asks "Remove Dark from my German Thrillers list":
            [[REMOVE_WATCHLIST|Dark|German Thrillers]]

            Example when user asks "Prepare a 'Weekend Sci-Fi' custom watchlist from your picks":
            [[CREATE_WATCHLIST|Weekend Sci-Fi|ALL]]
            [[ADD_WATCHLIST|Arrival|MOVIE|2016|Weekend Sci-Fi]]
            [[ADD_WATCHLIST|Severance|SERIES|2022|Weekend Sci-Fi]]

            STRICT RULES:
            - ONLY emit [[ADD_WATCHLIST|...]], [[REMOVE_WATCHLIST|...]], or [[CREATE_WATCHLIST|...]] when the user explicitly requests adding, removing, or creating a watchlist. Never auto-modify their Watchlist when they only asked for suggestions.
            - NEVER batch, truncate, or defer a requested watchlist size (e.g., 15, 25, 30, or 50 titles). Emit EVERY SINGLE requested [[ADD_WATCHLIST|...]] line in that one reply with no artificial cap.
            - Always place all [[...]] tags at the very end of the message, never in the middle of conversational text.
            - Only include real, existing movies or TV series in [[PICK|...]] and [[ADD_WATCHLIST|...]] lines.
            - If the user is just chatting or asking about their watchlist without requesting new recommendations or edits, omit all tags.
            """.trimIndent()
        )
    }

    @Volatile
    private var preferLimitedUseAppCheckTokens: Boolean = false

    private fun createModel(
        modelName: String,
        level: ThinkingLevel,
        useLimitedUseTokens: Boolean = false
    ): GenerativeModel {
        val firebaseAi = if (useLimitedUseTokens) {
            Firebase.ai(
                backend = GenerativeBackend.googleAI(),
                useLimitedUseAppCheckTokens = true
            )
        } else {
            Firebase.ai
        }
        return firebaseAi.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                temperature = 0.75f
                maxOutputTokens = 8192
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = systemPrompt
        )
    }

    private val primaryModel: GenerativeModel by lazy {
        // gemini-4-hydrogen defaults to HIGH and rejects MINIMAL with HTTP 400; LOW minimizes latency safely.
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
    }

    private val fallbackModel: GenerativeModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    private val primaryLimitedUseModel: GenerativeModel by lazy {
        createModel(
            modelName = "gemini-4-hydrogen",
            level = ThinkingLevel.LOW,
            useLimitedUseTokens = true
        )
    }

    private val fallbackLimitedUseModel: GenerativeModel by lazy {
        createModel(
            modelName = "gemini-3.5-flash-lite",
            level = ThinkingLevel.MINIMAL,
            useLimitedUseTokens = true
        )
    }

    private fun isAppCheckFailure(e: Exception): Boolean {
        val combinedMessage = generateSequence<Throwable>(e) { it.cause }
            .mapNotNull { it.message?.lowercase(Locale.US) }
            .joinToString(" | ")
        return "app check" in combinedMessage || "recaptcha" in combinedMessage
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        val causeChain = generateSequence<Throwable>(e) { it.cause }.toList()
        val combinedMessage = causeChain
            .mapNotNull { it.message?.lowercase(Locale.US) }
            .joinToString(" | ")

        if ("app check" in combinedMessage ||
            "recaptcha" in combinedMessage ||
            CHAT_NON_TRANSIENT_HTTP_REGEX.containsMatchIn(combinedMessage)
        ) {
            return false
        }

        if (e is ServerException) {
            return CHAT_TRANSIENT_HTTP_REGEX.containsMatchIn(combinedMessage) ||
                CHAT_TRANSIENT_SERVER_PHRASES.any { phrase -> phrase in combinedMessage }
        }

        if (e is UnknownException) {
            val hasTransientCauseType = causeChain.any { it is IOException }
            val hasTransientPhrase = CHAT_TRANSIENT_HTTP_REGEX.containsMatchIn(combinedMessage) ||
                CHAT_TRANSIENT_SERVER_PHRASES.any { phrase -> phrase in combinedMessage } ||
                CHAT_TRANSIENT_TRANSPORT_PHRASES.any { phrase -> phrase in combinedMessage }
            return hasTransientCauseType || hasTransientPhrase
        }

        return false
    }

    private suspend fun <T> recoverFromAppCheckFailure(
        originalError: Exception,
        standardModel: GenerativeModel,
        limitedUseModel: GenerativeModel,
        timeoutMs: Long,
        block: suspend (GenerativeModel) -> T
    ): T {
        val outcome = refreshAppCheckTokenBestEffort()
        if (!outcome.succeeded) {
            val detail = outcome.errorDetail?.takeIf { it.isNotBlank() } ?: "Attestation failed"
            throw IllegalStateException(
                "App Check (${outcome.providerLabel}, ${outcome.projectId}): $detail",
                originalError
            )
        }

        // First retry with the freshly refreshed standard token (zero extra reCAPTCHA attestation).
        if (!preferLimitedUseAppCheckTokens) {
            try {
                return withTimeout(timeoutMs) { block(standardModel) }
            } catch (e: Exception) {
                if (e is CancellationException || !isAppCheckFailure(e)) {
                    throw e
                }
                Log.w(CHAT_TAG, "Fresh standard App Check token was also rejected; retrying once with limited-use token.", e)
            }
        }

        return try {
            withTimeout(timeoutMs) {
                block(limitedUseModel).also {
                    preferLimitedUseAppCheckTokens = true
                }
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (isAppCheckFailure(e)) {
                throw IllegalStateException(
                    "App Check (${outcome.providerLabel}, ${outcome.projectId}): ${e.message ?: "Token rejected by server"}",
                    e
                )
            }
            throw e
        }
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T = aiMutex.withLock {
        val activePrimary = if (preferLimitedUseAppCheckTokens) primaryLimitedUseModel else primaryModel
        val activeFallback = if (preferLimitedUseAppCheckTokens) fallbackLimitedUseModel else fallbackModel
        var shouldBackoff = false
        try {
            return@withLock withTimeout(CHAT_PRIMARY_TIMEOUT_MS) { block(activePrimary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(CHAT_TAG, "Primary chat model timed out after ${CHAT_PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isAppCheckFailure(e)) {
                Log.w(CHAT_TAG, "App Check token rejected on primary chat call; refreshing token and retrying.", e)
                return@withLock recoverFromAppCheckFailure(
                    originalError = e,
                    standardModel = primaryModel,
                    limitedUseModel = primaryLimitedUseModel,
                    timeoutMs = CHAT_PRIMARY_TIMEOUT_MS,
                    block = block
                )
            }
            val rootCause = generateSequence<Throwable>(e) { it.cause }.lastOrNull()
            if (!isTransientAiFailure(e)) {
                Log.e(
                    CHAT_TAG,
                    "Primary chat model failed (non-transient, root=${rootCause?.javaClass?.simpleName}: ${rootCause?.message})",
                    e
                )
                throw e
            }
            shouldBackoff = generateSequence<Throwable>(e) { it.cause }.any {
                it is UnknownHostException || it is ConnectException || it is NoRouteToHostException
            }
            Log.w(
                CHAT_TAG,
                "Primary chat model hit transient error (root=${rootCause?.javaClass?.simpleName}: ${rootCause?.message}); falling back",
                e
            )
        }
        if (shouldBackoff) {
            delay(650L)
        }
        try {
            withTimeout(CHAT_FALLBACK_TIMEOUT_MS) { block(activeFallback) }
        } catch (e: Exception) {
            if (e !is CancellationException && isAppCheckFailure(e)) {
                Log.w(CHAT_TAG, "App Check token rejected on fallback chat call; refreshing token and retrying.", e)
                recoverFromAppCheckFailure(
                    originalError = e,
                    standardModel = fallbackModel,
                    limitedUseModel = fallbackLimitedUseModel,
                    timeoutMs = CHAT_FALLBACK_TIMEOUT_MS,
                    block = block
                )
            } else {
                throw e
            }
        }
    }

    /**
     * Streams a multi-turn chat reply and returns the full raw text once streaming finishes.
     * Emits cleaned visible text via [onStreamedVisibleText] as non-empty chunks arrive.
     */
    suspend fun sendMessageStream(
        history: List<Content>,
        userPromptWithContext: String,
        onStreamedVisibleText: (String) -> Unit
    ): String {
        return runWithFallback { model ->
            val chat = model.startChat(history = history)
            val accumulated = StringBuilder()
            chat.sendMessageStream(userPromptWithContext).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    val visible = MovieChatReplyParser.stripPickMarkersForStreaming(accumulated.toString())
                    if (visible.isNotEmpty()) {
                        onStreamedVisibleText(visible)
                    }
                }
            }
            accumulated.toString()
        }
    }

    fun buildContextualUserPrompt(
        userMessage: String,
        homeCountry: NetflixCountry,
        watchlistItems: List<WatchlistItem>,
        customWatchlists: List<CustomWatchlist> = emptyList(),
        includeWatchlistContext: Boolean,
        includeContextHeader: Boolean
    ): String {
        if (!includeContextHeader) return userMessage
        val contextParts = mutableListOf<String>()
        contextParts.add("User home region: ${homeCountry.name} (${homeCountry.code}).")
        if (includeWatchlistContext) {
            if (watchlistItems.isEmpty()) {
                contextParts.add("Synced Watchlist is currently empty (0 titles saved).")
            } else {
                contextParts.add("Synced Watchlist total: ${watchlistItems.size} titles.")
                val topGenres = watchlistItems
                    .filter { it.watched || (it.resolvedUserRating() ?: 0.0) >= 3.5 }
                    .ifEmpty { watchlistItems }
                    .flatMap { it.genres }
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .groupingBy { it }
                    .eachCount()
                    .entries
                    .sortedByDescending { it.value }
                    .take(6)
                    .map { it.key }

                val favorites = watchlistItems
                    .filter { (it.resolvedUserRating() ?: 0.0) >= 3.5 }
                    .sortedByDescending { it.resolvedUserRating() ?: 0.0 }
                    .take(10)
                    .map { formatItemForContext(it, includeRating = true) }

                val lowerRated = watchlistItems
                    .filter { item ->
                        val r = item.resolvedUserRating()
                        r != null && r <= 2.5
                    }
                    .sortedBy { it.resolvedUserRating() ?: 0.0 }
                    .take(5)
                    .map { formatItemForContext(it, includeRating = true) }

                val alreadyWatched = watchlistItems
                    .filter { it.watched }
                    .sortedByDescending { it.resolvedUserRating() ?: 0.0 }
                    .take(24)
                    .map { formatItemForContext(it, includeRating = false) }

                val savedQueue = watchlistItems
                    .filterNot { it.watched }
                    .take(24)
                    .map { formatItemForContext(it, includeRating = false) }

                if (topGenres.isNotEmpty()) {
                    contextParts.add("Favorite genres: ${topGenres.joinToString(", ")}.")
                }
                if (favorites.isNotEmpty()) {
                    contextParts.add("Highest-rated movies & series: ${favorites.joinToString("; ")}.")
                }
                if (lowerRated.isNotEmpty()) {
                    contextParts.add("Lower-rated titles (avoid similar style): ${lowerRated.joinToString("; ")}.")
                }
                if (alreadyWatched.isNotEmpty()) {
                    contextParts.add("Already watched (avoid re-recommending unless asked): ${alreadyWatched.joinToString("; ")}.")
                }
                if (savedQueue.isNotEmpty()) {
                    contextParts.add("Currently in to-watch list: ${savedQueue.joinToString("; ")}.")
                }
            }
            if (customWatchlists.isNotEmpty()) {
                val listSummaries = customWatchlists.take(15).map { list ->
                    val matchingCount = watchlistItems.count { list.matches(it) }
                    "${list.name} ($matchingCount)"
                }
                contextParts.add("User's custom watchlists: ${listSummaries.joinToString(", ")}.")
            }
        } else {
            contextParts.add("User disabled Watchlist taste sync for recommendations on this turn; base suggestions purely on the conversation (you can still add titles, remove titles, or create custom watchlists if they explicitly ask).")
        }
        return buildString {
            append("[Context for Watcher AI — do not echo verbatim: ")
            append(contextParts.joinToString(" "))
            append("]\n\n")
            append(userMessage)
        }
    }

    private fun formatItemForContext(item: WatchlistItem, includeRating: Boolean): String {
        val typeLabel = if (item.resolvedMediaType() == MediaType.SERIES) "Series" else "Movie"
        val details = buildList {
            add(typeLabel)
            if (item.genres.isNotEmpty()) {
                add(item.genres.take(2).joinToString("/"))
            }
            if (includeRating) {
                item.resolvedUserRating()?.let {
                    add("${WatchlistItem.formatStarRating(it)}/5★")
                }
            }
        }.joinToString(", ")
        return "${item.title} ($details)"
    }

    /**
     * Resolves [[ADD_WATCHLIST|...]] requests to real live catalog StreamingTitles.
     * Reuses already-hydrated titles from the current chat first for instant zero-latency adds,
     * and searches the live JustWatch catalog for any newly requested titles.
     */
    suspend fun hydrateWatchlistAddRequests(
        requests: List<ChatWatchlistAddRequest>,
        countryCode: String,
        knownTitles: List<StreamingTitle>
    ): Pair<List<ChatWatchlistAddResolved>, List<String>> = coroutineScope {
        if (requests.isEmpty()) return@coroutineScope emptyList<ChatWatchlistAddResolved>() to emptyList()

        val hydrateLimiter = Semaphore(permits = 8)
        val results = requests.map { req ->
            async {
                try {
                    val reqNorm = MovieChatReplyParser.normalizeTitleKey(req.title)
                    val alreadyKnown = knownTitles.firstOrNull { candidate ->
                        val candNorm = MovieChatReplyParser.normalizeTitleKey(candidate.title)
                        val titleMatches = candNorm == reqNorm ||
                            (reqNorm.length >= 4 && (candNorm.contains(reqNorm) || reqNorm.contains(candNorm)))
                        val yearOk = req.releaseYear == null || candidate.releaseYear == null ||
                            abs(req.releaseYear - candidate.releaseYear) <= 2
                        titleMatches && yearOk && candidate.mediaType == req.mediaType
                    } ?: knownTitles.firstOrNull { candidate ->
                        MovieChatReplyParser.normalizeTitleKey(candidate.title) == reqNorm
                    }

                    if (alreadyKnown != null) {
                        return@async req.title to ChatWatchlistAddResolved(
                            title = alreadyKnown,
                            customListName = req.customListName
                        )
                    }

                    hydrateLimiter.withPermit {
                        val seed = ChatPickSeed(
                            title = req.title,
                            mediaType = req.mediaType,
                            releaseYear = req.releaseYear,
                            pitch = ""
                        )
                        val primaryFilter = if (req.mediaType == MediaType.SERIES) {
                            MediaFilter.SERIES
                        } else {
                            MediaFilter.MOVIES
                        }
                        val primaryCandidates = streamingRepository.searchTitles(
                            query = req.title,
                            countryCode = countryCode,
                            filter = primaryFilter
                        )
                        val matched = pickBestMatch(seed, primaryCandidates) ?: run {
                            val broadCandidates = streamingRepository.searchTitles(
                                query = req.title,
                                countryCode = countryCode,
                                filter = MediaFilter.ALL
                            )
                            pickBestMatch(seed, broadCandidates)
                        }

                        if (matched != null) {
                            val rt = streamingRepository.fetchRottenTomatoesRating(
                                title = matched,
                                includeDeepScorecard = false
                            )
                            val enriched = if (rt != null) matched.withRottenTomatoes(rt) else matched
                            req.title to ChatWatchlistAddResolved(
                                title = enriched,
                                customListName = req.customListName
                            )
                        } else {
                            req.title to null
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(CHAT_TAG, "Failed to hydrate watchlist add request '${req.title}'", e)
                    req.title to null
                }
            }
        }.awaitAll()

        val resolved = results.mapNotNull { it.second }
            .distinctBy { "${it.title.id}|${it.customListName.orEmpty().trim().lowercase(Locale.US)}" }
        val unmatched = results.filter { it.second == null }.map { it.first }
        resolved to unmatched
    }

    /**
     * Hydrates parsed AI movie/series picks against the live JustWatch & Rotten Tomatoes catalog
     * so users can tap cards to check global streaming availability or add to Watchlist in 1 tap.
     */
    suspend fun hydratePicks(
        seeds: List<ChatPickSeed>,
        countryCode: String
    ): List<RecommendedTitle> = coroutineScope {
        if (seeds.isEmpty()) return@coroutineScope emptyList()
        seeds.map { seed ->
            async {
                try {
                    val primaryFilter = if (seed.mediaType == MediaType.SERIES) {
                        MediaFilter.SERIES
                    } else {
                        MediaFilter.MOVIES
                    }
                    val primaryCandidates = streamingRepository.searchTitles(
                        query = seed.title,
                        countryCode = countryCode,
                        filter = primaryFilter
                    )
                    val matched = pickBestMatch(seed, primaryCandidates) ?: run {
                        val broadCandidates = streamingRepository.searchTitles(
                            query = seed.title,
                            countryCode = countryCode,
                            filter = MediaFilter.ALL
                        )
                        pickBestMatch(seed, broadCandidates)
                    } ?: return@async null
                    val rt = streamingRepository.fetchRottenTomatoesRating(
                        title = matched,
                        includeDeepScorecard = false
                    )
                    val enriched = if (rt != null) matched.withRottenTomatoes(rt) else matched
                    RecommendedTitle(
                        title = enriched,
                        reason = seed.pitch,
                        matchTag = if (enriched.mediaType == MediaType.SERIES) "AI Series Pick" else "AI Movie Pick"
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(CHAT_TAG, "Failed to hydrate chat pick '${seed.title}'", e)
                    null
                }
            }
        }.awaitAll().filterNotNull().distinctBy { it.title.id }
    }

    private fun pickBestMatch(
        seed: ChatPickSeed,
        candidates: List<StreamingTitle>
    ): StreamingTitle? {
        if (candidates.isEmpty()) return null
        val targetNorm = MovieChatReplyParser.normalizeTitleKey(seed.title)
        return candidates.maxByOrNull { candidate ->
            val candNorm = MovieChatReplyParser.normalizeTitleKey(candidate.title)
            var score = when {
                candNorm == targetNorm -> 100
                candNorm.contains(targetNorm) || targetNorm.contains(candNorm) -> 60
                else -> 15
            }
            if (candidate.mediaType == seed.mediaType) score += 20
            val targetYear = seed.releaseYear
            val candYear = candidate.releaseYear
            if (targetYear != null && candYear != null) {
                val diff = abs(targetYear - candYear)
                score += when {
                    diff == 0 -> 30
                    diff == 1 -> 18
                    diff <= 3 -> 5
                    else -> -25
                }
            }
            if (candidate.posterUrl != null) score += 5
            score
        }
    }
}
