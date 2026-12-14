package com.example.data.ai

import android.content.Context
import android.util.Log
import com.example.data.model.LibraryServiceFilter
import com.example.data.model.MediaFilter
import com.example.data.model.MediaType
import com.example.data.model.RecommendedTitle
import com.example.data.model.StreamingTitle
import com.example.data.model.WatchlistItem
import com.example.data.firebase.refreshAppCheckTokenBestEffort
import com.example.data.repository.StreamingRepository
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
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
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import java.util.Locale
import kotlin.math.abs

private const val TAG = "WatchlistRecsService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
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
private val TRANSIENT_TRANSPORT_ERROR_PHRASES = listOf(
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

data class WatchlistRecommendationBundle(
    val tasteSummary: String,
    val recommendations: List<RecommendedTitle>
)

private data class AiRecommendationSeed(
    val title: String,
    val mediaType: MediaType,
    val releaseYear: Int?,
    val reason: String,
    val matchTag: String
)

/**
 * Generates personalized movie and series recommendations from the user's Watchlist
 * via Firebase AI Logic (Gemini) with structured JSON output and automatic failover,
 * then hydrates every recommendation with live catalog metadata, IMDb, and Rotten Tomatoes ratings.
 *
 * When running in a standalone APK compiled without Firebase (`google-services.json` absent),
 * uses live streaming catalog genre & format matching from JustWatch so recommendations stay functional.
 */
class WatchlistRecommendationService(
    private val streamingRepository: StreamingRepository = StreamingRepository.shared,
    private val appContext: Context? = null
) {
    private val systemPrompt = content {
        text(
            "You are an expert film and television curator for Watcher, a global streaming catalog app. " +
                "Recommend real, widely acclaimed movies and TV series with deep cinematic, franchise, and literary awareness — never just generic genre matching. " +
                "Whenever a title belongs to a franchise, sequel/prequel chain, spin-off family, or shared cinematic universe (for example Avengers: Endgame -> other Avengers & Marvel/MCU films; Dune -> Dune: Part Two; Breaking Bad -> Better Call Saul), prioritize key related entries from that world first. " +
                "Whenever a title is an adaptation of a notable author, iconic director, or specific historical/period era (for example Pride & Prejudice -> other Jane Austen adaptations like Sense and Sensibility, Emma., Persuasion, plus acclaimed period pieces like Little Women, Jane Eyre, or Atonement), prioritize same-author adaptations and closely matched period pieces first. " +
                "Keep every recommendation concrete, accurate in official title and release year, and concise."
        )
    }

    private val aiRequestMutex = Mutex()

    private val recommendationItemSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Exact official English title of the movie or series."),
            "mediaType" to Schema.enumeration(
                values = listOf("MOVIE", "SERIES"),
                description = "Whether the title is a MOVIE or a SERIES."
            ),
            "releaseYear" to Schema.integer(description = "Original release year (4-digit integer)."),
            "matchTag" to Schema.string(
                description = "Short 2 to 3 word connection label, e.g. 'Same Universe', 'Marvel / MCU', 'Jane Austen', 'Period Piece', 'Same Franchise', or 'Same Director'."
            ),
            "reason" to Schema.string(
                description = "1 concise sentence explaining the direct franchise, universe, author, director, era, or thematic connection."
            )
        )
    )

    private val recommendationSchema = Schema.obj(
        properties = mapOf(
            "tasteSummary" to Schema.string(
                description = "A concise 1-sentence editorial summary of the user's film and TV taste profile."
            ),
            "recommendations" to Schema.array(
                items = recommendationItemSchema,
                description = "Exactly 6 diverse, high-quality recommendations not already on the user's watchlist."
            )
        )
    )

    private val nextWatchSchema = Schema.obj(
        properties = mapOf(
            "recommendations" to Schema.array(
                items = recommendationItemSchema,
                description = "Exactly 6 curated related and next-watch titles including franchise/universe installments, same-author/director works, and era/thematic companions."
            )
        )
    )

    private fun buildConfig(
        schema: Schema,
        maxTokens: Int,
        level: ThinkingLevel
    ) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = schema
        maxOutputTokens = maxTokens
        temperature = 0.7f
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    @Volatile
    private var preferLimitedUseAppCheckTokens: Boolean = false

    private fun createModel(
        modelName: String,
        schema: Schema,
        maxTokens: Int,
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
            generationConfig = buildConfig(schema, maxTokens, level),
            systemInstruction = systemPrompt
        )
    }

    private val primaryModel: GenerativeModel by lazy {
        createModel("gemini-4-hydrogen", recommendationSchema, 6144, ThinkingLevel.LOW)
    }

    private val fallbackModel: GenerativeModel by lazy {
        createModel("gemini-3.5-flash-lite", recommendationSchema, 6144, ThinkingLevel.MINIMAL)
    }

    private val primaryLimitedUseModel: GenerativeModel by lazy {
        createModel("gemini-4-hydrogen", recommendationSchema, 6144, ThinkingLevel.LOW, useLimitedUseTokens = true)
    }

    private val fallbackLimitedUseModel: GenerativeModel by lazy {
        createModel("gemini-3.5-flash-lite", recommendationSchema, 6144, ThinkingLevel.MINIMAL, useLimitedUseTokens = true)
    }

    private val primaryNextWatchModel: GenerativeModel by lazy {
        createModel("gemini-4-hydrogen", nextWatchSchema, 5120, ThinkingLevel.LOW)
    }

    private val fallbackNextWatchModel: GenerativeModel by lazy {
        createModel("gemini-3.5-flash-lite", nextWatchSchema, 5120, ThinkingLevel.MINIMAL)
    }

    private val primaryNextWatchLimitedUseModel: GenerativeModel by lazy {
        createModel("gemini-4-hydrogen", nextWatchSchema, 5120, ThinkingLevel.LOW, useLimitedUseTokens = true)
    }

    private val fallbackNextWatchLimitedUseModel: GenerativeModel by lazy {
        createModel("gemini-3.5-flash-lite", nextWatchSchema, 5120, ThinkingLevel.MINIMAL, useLimitedUseTokens = true)
    }

    private fun isFirebaseInitialized(): Boolean {
        val ctx = appContext ?: return true
        return FirebaseApp.getApps(ctx).isNotEmpty()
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

        // Never fall back on App Check / attestation or HTTP 400/401/403 errors.
        if ("app check" in combinedMessage ||
            "recaptcha" in combinedMessage ||
            NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(combinedMessage)
        ) {
            return false
        }

        if (e is ServerException) {
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(combinedMessage) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in combinedMessage }
        }

        if (e is UnknownException) {
            val hasTransientCauseType = causeChain.any { it is IOException }
            val hasTransientPhrase = TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(combinedMessage) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in combinedMessage } ||
                TRANSIENT_TRANSPORT_ERROR_PHRASES.any { phrase -> phrase in combinedMessage }
            return hasTransientCauseType || hasTransientPhrase
        }

        return false
    }

    private fun isNetworkUnreachableError(e: Throwable): Boolean {
        val causeChain = generateSequence<Throwable>(e) { it.cause }.toList()
        val combinedMessage = causeChain
            .mapNotNull { it.message?.lowercase(Locale.US) }
            .joinToString(" | ")
        if ("app check" in combinedMessage ||
            "recaptcha" in combinedMessage ||
            NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(combinedMessage)
        ) {
            return false
        }
        return causeChain.any {
            it is UnknownHostException ||
                it is ConnectException ||
                it is NoRouteToHostException
        } || "unable to resolve host" in combinedMessage ||
            "no address associated with hostname" in combinedMessage ||
            "failed to connect" in combinedMessage ||
            "network is unreachable" in combinedMessage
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

        if (!preferLimitedUseAppCheckTokens) {
            try {
                return withTimeout(timeoutMs) { block(standardModel) }
            } catch (e: Exception) {
                if (e is CancellationException || !isAppCheckFailure(e)) {
                    throw e
                }
                Log.w(TAG, "Fresh standard App Check token was also rejected; retrying once with limited-use token.", e)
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
        primary: GenerativeModel = primaryModel,
        fallback: GenerativeModel = fallbackModel,
        primaryLimited: GenerativeModel = primaryLimitedUseModel,
        fallbackLimited: GenerativeModel = fallbackLimitedUseModel,
        block: suspend (GenerativeModel) -> T
    ): T = aiRequestMutex.withLock {
        val activePrimary = if (preferLimitedUseAppCheckTokens) primaryLimited else primary
        val activeFallback = if (preferLimitedUseAppCheckTokens) fallbackLimited else fallback
        var shouldBackoff = false
        try {
            return@withLock withTimeout(PRIMARY_TIMEOUT_MS) { block(activePrimary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary recommendation model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isAppCheckFailure(e)) {
                Log.w(TAG, "App Check token rejected on primary recommendation call; refreshing token and retrying.", e)
                return@withLock recoverFromAppCheckFailure(
                    originalError = e,
                    standardModel = primary,
                    limitedUseModel = primaryLimited,
                    timeoutMs = PRIMARY_TIMEOUT_MS,
                    block = block
                )
            }
            val rootCause = generateSequence<Throwable>(e) { it.cause }.lastOrNull()
            if (!isTransientAiFailure(e)) {
                Log.e(
                    TAG,
                    "Primary recommendation model failed (non-transient, root=${rootCause?.javaClass?.simpleName}: ${rootCause?.message})",
                    e
                )
                throw e
            }
            shouldBackoff = isNetworkUnreachableError(e)
            Log.w(
                TAG,
                "Primary recommendation model hit transient error (root=${rootCause?.javaClass?.simpleName}: ${rootCause?.message}); falling back",
                e
            )
        }
        if (shouldBackoff) {
            delay(650L)
        }
        try {
            withTimeout(FALLBACK_TIMEOUT_MS) { block(activeFallback) }
        } catch (e: Exception) {
            if (e !is CancellationException && isAppCheckFailure(e)) {
                Log.w(TAG, "App Check token rejected on fallback recommendation call; refreshing token and retrying.", e)
                recoverFromAppCheckFailure(
                    originalError = e,
                    standardModel = fallback,
                    limitedUseModel = fallbackLimited,
                    timeoutMs = FALLBACK_TIMEOUT_MS,
                    block = block
                )
            } else {
                throw e
            }
        }
    }

    suspend fun generateRecommendations(
        watchlist: List<WatchlistItem>,
        countryCode: String,
        variationHint: Int = 0
    ): WatchlistRecommendationBundle {
        require(watchlist.isNotEmpty()) { "Add at least one title to your watchlist for recommendations." }

        if (!isFirebaseInitialized()) {
            Log.i(TAG, "Firebase is not configured in this APK build; generating live catalog recommendations.")
            return generateLiveCatalogRecommendations(
                watchlist = watchlist,
                countryCode = countryCode,
                variationHint = variationHint
            )
        }

        val prompt = buildPrompt(watchlist, variationHint)
        val rawJson = try {
            runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isNetworkUnreachableError(e)) {
                Log.w(TAG, "Firebase AI host unreachable; falling back to live streaming catalog recommendations.", e)
                return generateLiveCatalogRecommendations(
                    watchlist = watchlist,
                    countryCode = countryCode,
                    variationHint = variationHint
                )
            }
            throw e
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("Recommendation service returned an empty response.")
        }

        val parsed = parseStructuredJson(rawJson)
        val excludedTitles = watchlist.map { normalizeKey(it.title) }.toSet()
        val excludedIds = watchlist.map { it.titleId }.toSet()

        val filteredSeeds = parsed.second
            .filter { seed -> normalizeKey(seed.title) !in excludedTitles }
            .distinctBy { normalizeKey(it.title) }
            .take(6)

        val hydrated = hydrateRecommendations(
            seeds = filteredSeeds,
            excludedIds = excludedIds,
            countryCode = countryCode
        )

        if (hydrated.isEmpty()) {
            throw IllegalStateException("Couldn't match recommended titles in the streaming catalog. Please try again.")
        }

        return WatchlistRecommendationBundle(
            tasteSummary = parsed.first,
            recommendations = hydrated
        )
    }

    /**
     * Generates up to 6 focused related & next-watch recommendations tailored specifically
     * to a movie or TV series — prioritizing other parts of the same franchise/cinematic universe,
     * same author/creator/director adaptations, and closely aligned historical eras or period pieces
     * rather than generic genre-only matching.
     */
    suspend fun generateNextWatchForCompletedTitle(
        completedTitle: StreamingTitle,
        userRating: Double?,
        excludedIds: Set<String>,
        excludedTitleNames: Set<String>,
        countryCode: String,
        variationHint: Int = 0,
        isWatched: Boolean = true
    ): List<RecommendedTitle> {
        val combinedExcludedIds = excludedIds + completedTitle.id
        val combinedExcludedNames = excludedTitleNames.map { normalizeKey(it) }.toSet() +
            normalizeKey(completedTitle.title)

        if (!isFirebaseInitialized()) {
            Log.i(TAG, "Firebase is not configured; generating live catalog related picks for ${completedTitle.title}.")
            return generateLiveCatalogNextWatch(
                completedTitle = completedTitle,
                excludedIds = combinedExcludedIds,
                excludedNormalizedNames = combinedExcludedNames,
                countryCode = countryCode,
                variationHint = variationHint
            )
        }

        val typeLabel = if (completedTitle.mediaType == MediaType.SERIES) "TV series" else "movie"
        val yearLabel = completedTitle.releaseYear?.let { " ($it)" }.orEmpty()
        val genreLabel = completedTitle.genres.take(3).joinToString(", ").ifBlank { "General" }
        val contextLine = if (isWatched) {
            "The user just finished watching: \"${completedTitle.title}\"$yearLabel [$typeLabel, Genres: $genreLabel]."
        } else {
            "The user clicked on and is exploring: \"${completedTitle.title}\"$yearLabel [$typeLabel, Genres: $genreLabel]."
        }
        val ratingGuidance = when {
            !isWatched -> "Surface the most essential companion movies/series from the same franchise, shared cinematic universe, author/creator, or era."
            userRating == null -> "They just finished it and want the best connected titles from the same franchise/universe, author/creator, or era to watch next."
            userRating >= 3.5 -> "They rated it ${WatchlistItem.formatStarRating(userRating)}/5 stars — prioritize other installments in the same franchise/universe, works by the same author/director, and masterpieces sharing its exact era, atmosphere, and tone."
            else -> "They rated it ${WatchlistItem.formatStarRating(userRating)}/5 stars — include key related franchise/universe or same-era works that are tighter, sharper, or more acclaimed."
        }
        val variationNote = if (variationHint > 0) {
            "\nOffer a fresh alternative set of 6 related picks (variation #$variationHint) exploring deeper cuts from the same franchise, author, director, or era."
        } else {
            ""
        }

        val prompt = """
            $contextLine
            $ratingGuidance
            Recommend 6 real, widely streamable titles they should watch next (put 6 items in "recommendations").
            STRICT PRIORITY ORDER (do NOT rely only on broad genre tags):
            1. SAME FRANCHISE / SERIES / SHARED UNIVERSE FIRST: If "${completedTitle.title}" is part of a movie series, TV universe, sequel/prequel chain, spin-off, or shared cinematic universe (e.g., Avengers: Endgame -> Avengers: Infinity War, Captain America: Civil War, Thor: Ragnarok, Guardians of the Galaxy, Iron Man, Loki), lead with 3 to 4 of the best other installments or spin-offs in that same franchise/universe!
            2. SAME AUTHOR, CREATOR, DIRECTOR, OR HISTORICAL/LITERARY ERA: If "${completedTitle.title}" is based on a famous author, director, or specific historical period (e.g., Pride & Prejudice -> Sense and Sensibility, Emma., Persuasion, Little Women, Jane Eyre, Atonement), lead with other adaptations of the same author and iconic period pieces from the same literary era!
            3. REMAINING SLOTS: Fill any remaining slots with deeply aligned tonal/thematic companions (same director, screenwriter, cast vibe, or sub-genre) — never generic unrelated genre filler.
            - Include crossover movie/series spin-offs when they belong to the same franchise or universe.
            - Do NOT recommend "${completedTitle.title}" itself.
            - Use clear "matchTag" labels such as "Same Universe", "Same Franchise", "Sequel / Prequel", "Spin-Off", "Jane Austen", "Period Piece", "Same Director", or "Same Creator".
            - Keep each "reason" to 1 crisp sentence explaining its specific connection to "${completedTitle.title}".$variationNote
        """.trimIndent()

        val rawJson = try {
            runWithFallback(
                primary = primaryNextWatchModel,
                fallback = fallbackNextWatchModel,
                primaryLimited = primaryNextWatchLimitedUseModel,
                fallbackLimited = fallbackNextWatchLimitedUseModel
            ) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (isNetworkUnreachableError(e)) {
                Log.w(TAG, "Firebase AI host unreachable; falling back to live catalog related picks for ${completedTitle.title}.", e)
                return generateLiveCatalogNextWatch(
                    completedTitle = completedTitle,
                    excludedIds = combinedExcludedIds,
                    excludedNormalizedNames = combinedExcludedNames,
                    countryCode = countryCode,
                    variationHint = variationHint
                )
            }
            throw e
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("Next-watch suggestion service returned an empty response.")
        }

        val parsed = parseStructuredJson(rawJson)
        val filteredSeeds = parsed.second
            .filter { seed -> normalizeKey(seed.title) !in combinedExcludedNames }
            .distinctBy { normalizeKey(it.title) }
            .take(7)

        val hydrated = hydrateRecommendations(
            seeds = filteredSeeds,
            excludedIds = combinedExcludedIds,
            countryCode = countryCode
        ).take(6)

        if (hydrated.isEmpty()) {
            throw IllegalStateException("Couldn't find matching related titles in the catalog. Tap Refresh to try again.")
        }

        return hydrated
    }

    private suspend fun generateLiveCatalogNextWatch(
        completedTitle: StreamingTitle,
        excludedIds: Set<String>,
        excludedNormalizedNames: Set<String>,
        countryCode: String,
        variationHint: Int
    ): List<RecommendedTitle> = coroutineScope {
        val targetFilter = if (completedTitle.mediaType == MediaType.SERIES) {
            MediaFilter.SERIES
        } else {
            MediaFilter.MOVIES
        }
        val franchiseQueries = extractRelatedCatalogQueries(completedTitle.title)
        val franchisePoolDeferred = franchiseQueries.map { q ->
            async {
                runCatching {
                    streamingRepository.searchTitles(
                        query = q.query,
                        countryCode = countryCode,
                        filter = MediaFilter.ALL
                    ).map { it to q }
                }.getOrDefault(emptyList())
            }
        }

        val primaryGenre = completedTitle.genres.firstNotNullOfOrNull {
            com.example.data.model.DiscoveryGenre.fromNameOrNull(it)
        } ?: com.example.data.model.DiscoveryGenre.ALL

        val primaryPoolDeferred = async {
            runCatching {
                streamingRepository.discoverTitles(
                    countryCode = countryCode,
                    filter = targetFilter,
                    genre = primaryGenre,
                    minImdbScore = 7.0,
                    serviceFilter = LibraryServiceFilter.ALL
                )
            }.getOrDefault(emptyList())
        }

        val franchiseMatches = franchisePoolDeferred.awaitAll()
            .flatten()
            .filter { (cand, _) ->
                cand.id !in excludedIds && normalizeKey(cand.title) !in excludedNormalizedNames
            }
            .distinctBy { it.first.id }
            .sortedByDescending { (cand, _) -> cand.imdbScore ?: 6.5 }

        val primaryPool = primaryPoolDeferred.await()
        val fallbackPool = if (franchiseMatches.size + primaryPool.size < 8) {
            runCatching {
                streamingRepository.discoverTitles(
                    countryCode = countryCode,
                    filter = targetFilter,
                    genre = com.example.data.model.DiscoveryGenre.ALL,
                    minImdbScore = null,
                    serviceFilter = LibraryServiceFilter.ALL
                )
            }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val franchiseIds = franchiseMatches.map { it.first.id }.toSet()
        val sourceGenresLower = completedTitle.genres.map { it.trim().lowercase(Locale.US) }.toSet()
        val genreCandidates = (primaryPool + fallbackPool)
            .distinctBy { it.id }
            .filter {
                it.id !in excludedIds &&
                    it.id !in franchiseIds &&
                    normalizeKey(it.title) !in excludedNormalizedNames
            }
            .sortedByDescending { candidate ->
                val overlap = candidate.genres.count { it.trim().lowercase(Locale.US) in sourceGenresLower }
                overlap * 2.5 + (candidate.imdbScore ?: 6.5) * 0.6
            }

        val pickedFranchise = franchiseMatches.take(4)
        val remainingSlots = (6 - pickedFranchise.size).coerceAtLeast(0)
        val offset = if (genreCandidates.size > remainingSlots && remainingSlots > 0) {
            (variationHint * 2) % (genreCandidates.size - remainingSlots + 1)
        } else {
            0
        }
        val pickedGenre = genreCandidates.drop(offset).take(remainingSlots)

        if (pickedFranchise.isEmpty() && pickedGenre.isEmpty()) {
            throw IllegalStateException("Could not load related suggestions right now. Please tap Refresh.")
        }

        val franchiseHydrated = pickedFranchise.map { (candidate, hint) ->
            async {
                val rt = runCatching {
                    streamingRepository.fetchRottenTomatoesRating(candidate, includeDeepScorecard = false)
                }.getOrNull()
                val enriched = if (rt != null) candidate.withRottenTomatoes(rt) else candidate
                RecommendedTitle(
                    title = enriched,
                    reason = hint.reasonTemplate.format(completedTitle.title),
                    matchTag = hint.matchTag
                )
            }
        }

        val genreHydrated = pickedGenre.map { candidate ->
            async {
                val rt = runCatching {
                    streamingRepository.fetchRottenTomatoesRating(candidate, includeDeepScorecard = false)
                }.getOrNull()
                val enriched = if (rt != null) candidate.withRottenTomatoes(rt) else candidate
                val sharedGenre = enriched.genres.firstOrNull {
                    it.trim().lowercase(Locale.US) in sourceGenresLower
                } ?: enriched.genres.firstOrNull()
                val tag = sharedGenre ?: if (enriched.mediaType == MediaType.SERIES) "Related Series" else "Related Film"
                val reason = if (sharedGenre != null) {
                    "Top-rated $sharedGenre companion to ${completedTitle.title}."
                } else {
                    "Acclaimed companion pick for ${completedTitle.title}."
                }
                RecommendedTitle(
                    title = enriched,
                    reason = reason,
                    matchTag = tag
                )
            }
        }

        (franchiseHydrated + genreHydrated).awaitAll()
    }

    /**
     * Live catalog-driven recommendations used ONLY when the APK was built without Firebase
     * (`google-services.json` absent). Queries live JustWatch catalog libraries matching the
     * user's watchlist genres, formats, and highest-rated picks.
     */
    private suspend fun generateLiveCatalogRecommendations(
        watchlist: List<WatchlistItem>,
        countryCode: String,
        variationHint: Int
    ): WatchlistRecommendationBundle = coroutineScope {
        val excludedIds = watchlist.flatMap { listOf(it.titleId, it.id) }.filter { it.isNotBlank() }.toSet()
        val excludedNames = watchlist.map { normalizeKey(it.title) }.toSet()

        val genreWeights = mutableMapOf<String, Double>()
        watchlist.forEach { item ->
            val weight = when (val r = item.resolvedUserRating()) {
                null -> 1.0
                else -> if (r >= 3.5) 2.5 else if (r >= 2.0) 1.0 else 0.3
            }
            item.genres.forEach { g ->
                val clean = g.trim()
                if (clean.isNotBlank()) {
                    genreWeights[clean.lowercase(Locale.US)] = (genreWeights[clean.lowercase(Locale.US)] ?: 0.0) + weight
                }
            }
        }
        val topGenreKeys = genreWeights.entries
            .sortedByDescending { it.value }
            .take(4)
            .map { it.key }
        val topGenreDisplay = watchlist
            .flatMap { it.genres }
            .filter { it.trim().lowercase(Locale.US) in topGenreKeys }
            .distinctBy { it.lowercase(Locale.US) }
            .take(3)

        val movieCount = watchlist.count { it.resolvedMediaType() == MediaType.MOVIE }
        val seriesCount = watchlist.count { it.resolvedMediaType() == MediaType.SERIES }
        val preferredFilter = when {
            movieCount > 0 && seriesCount == 0 -> MediaFilter.MOVIES
            seriesCount > 0 && movieCount == 0 -> MediaFilter.SERIES
            else -> MediaFilter.ALL
        }

        val poolsDeferred = listOf(
            async {
                runCatching {
                    streamingRepository.getCountryLibrary(countryCode, preferredFilter, LibraryServiceFilter.ALL)
                }.getOrDefault(emptyList())
            },
            async {
                runCatching {
                    val altFilter = if (preferredFilter == MediaFilter.MOVIES) MediaFilter.MOVIES else MediaFilter.SERIES
                    streamingRepository.getCountryLibrary("US", altFilter, LibraryServiceFilter.ALL)
                }.getOrDefault(emptyList())
            }
        )

        val candidates = poolsDeferred.awaitAll()
            .flatten()
            .distinctBy { it.id }
            .filter { candidate ->
                candidate.id !in excludedIds &&
                    normalizeKey(candidate.title) !in excludedNames
            }

        val scored = candidates.map { candidate ->
            val matchedGenres = candidate.genres.filter { it.trim().lowercase(Locale.US) in genreWeights }
            val genreScore = matchedGenres.sumOf { genreWeights[it.trim().lowercase(Locale.US)] ?: 0.0 }
            val imdbBonus = (candidate.imdbScore ?: 6.5) * 0.45
            val formatBonus = when {
                preferredFilter == MediaFilter.MOVIES && candidate.mediaType == MediaType.MOVIE -> 1.2
                preferredFilter == MediaFilter.SERIES && candidate.mediaType == MediaType.SERIES -> 1.2
                else -> 0.4
            }
            Triple(candidate, matchedGenres, genreScore + imdbBonus + formatBonus)
        }.sortedByDescending { it.third }

        val offset = if (scored.size > 6) (variationHint * 3) % (scored.size - 5) else 0
        val picked = scored.drop(offset).take(6).ifEmpty { scored.take(6) }

        if (picked.isEmpty()) {
            throw IllegalStateException("Could not load catalog suggestions right now. Please tap Refresh.")
        }

        val hydrated = picked.map { (candidate, matchedGenres, _) ->
            async {
                val rt = runCatching {
                    streamingRepository.fetchRottenTomatoesRating(candidate, includeDeepScorecard = false)
                }.getOrNull()
                val enriched = if (rt != null) candidate.withRottenTomatoes(rt) else candidate
                val tag = matchedGenres.firstOrNull()
                    ?: enriched.genres.firstOrNull()
                    ?: if (enriched.mediaType == MediaType.SERIES) "Acclaimed Series" else "Acclaimed Film"
                val reason = if (matchedGenres.isNotEmpty()) {
                    "Matches your interest in ${matchedGenres.take(2).joinToString(" & ")} titles."
                } else {
                    "Top-rated ${if (enriched.mediaType == MediaType.SERIES) "series" else "movie"} streaming in your region."
                }
                RecommendedTitle(
                    title = enriched,
                    reason = reason,
                    matchTag = tag
                )
            }
        }.awaitAll()

        val summary = if (topGenreDisplay.isNotEmpty()) {
            "Live catalog picks tailored to your ${topGenreDisplay.joinToString(", ")} watchlist."
        } else {
            "Live streaming catalog picks matched to your watchlist."
        }

        WatchlistRecommendationBundle(
            tasteSummary = summary,
            recommendations = hydrated
        )
    }

    private fun buildPrompt(watchlist: List<WatchlistItem>, variationHint: Int): String {
        val entries = watchlist.take(20).joinToString("\n") { item ->
            val type = if (item.resolvedMediaType() == MediaType.SERIES) "Series" else "Movie"
            val year = item.releaseYear?.let { " ($it)" }.orEmpty()
            val status = if (item.watched) "watched" else "want to watch"
            val myRating = item.resolvedUserRating()?.let {
                ", user rated ${WatchlistItem.formatStarRating(it)}/5 stars"
            }.orEmpty()
            val genres = if (item.genres.isNotEmpty()) ", genres: ${item.genres.take(3).joinToString("/")}" else ""
            val score = item.imdbScore?.let { String.format(Locale.US, ", IMDb %.1f", it) }.orEmpty()
            "- ${item.title}$year [$type, $status$myRating$genres$score]"
        }
        val diversityNote = if (variationHint > 0) {
            "\nProvide a fresh set of lesser-repeated gems and acclaimed picks (variation #$variationHint) while staying true to this taste."
        } else {
            ""
        }
        return """
            Here is the user's current Watcher Watchlist:
            $entries

            Recommend 6 movies or TV series they will love next.
            - Do NOT rely solely on broad genre tags: actively include unseen sequels, prequels, spin-offs, shared cinematic universe entries (e.g., other Marvel/MCU titles if they have an Avengers film), same-author adaptations and matching period pieces (e.g., other Jane Austen & Regency dramas if they have Pride & Prejudice), and works from the same acclaimed directors or showrunners.
            - Include a thoughtful mix matching the dominant formats (movies/series), franchises/eras, and highest-rated favorites in their list.
            - Pay special attention to titles the user rated highly (3.5/5 stars or above) and avoid styles they rated low.
            - Do NOT include any title already listed above.
            - Favor acclaimed, widely streamable titles available across major international streaming catalogs when appropriate.
            - Use clear "matchTag" labels (e.g., "Same Universe", "Same Franchise", "Jane Austen", "Period Piece", "Same Director", or "Series Match") and in each "reason", directly connect the pick to specific titles, franchises, authors, or eras in their watchlist.$diversityNote
        """.trimIndent()
    }

    private fun parseStructuredJson(jsonString: String): Pair<String, List<AiRecommendationSeed>> {
        val cleaned = jsonString
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val root = JSONObject(cleaned)
        val tasteSummary = root.optString("tasteSummary")
            .trim()
            .ifBlank { "Curated picks matched to the genres, tone, and storytelling in your watchlist." }
        val recsArray = root.optJSONArray("recommendations")
            ?: throw IllegalStateException("Missing recommendations list in response.")

        val seeds = mutableListOf<AiRecommendationSeed>()
        for (i in 0 until recsArray.length()) {
            val obj = recsArray.optJSONObject(i) ?: continue
            val title = obj.optString("title").trim()
            if (title.isBlank()) continue
            val mediaType = if (obj.optString("mediaType").equals("SERIES", ignoreCase = true)) {
                MediaType.SERIES
            } else {
                MediaType.MOVIE
            }
            val year = obj.optInt("releaseYear", 0).takeIf { it in 1920..2030 }
            val matchTag = obj.optString("matchTag").trim().ifBlank {
                if (mediaType == MediaType.SERIES) "Series Match" else "Film Match"
            }
            val reason = obj.optString("reason").trim()
                .ifBlank { "Aligned with the tone and themes of your saved watchlist." }

            seeds.add(
                AiRecommendationSeed(
                    title = title,
                    mediaType = mediaType,
                    releaseYear = year,
                    reason = reason,
                    matchTag = matchTag
                )
            )
        }
        return tasteSummary to seeds
    }

    private suspend fun hydrateRecommendations(
        seeds: List<AiRecommendationSeed>,
        excludedIds: Set<String>,
        countryCode: String
    ): List<RecommendedTitle> = coroutineScope {
        seeds.map { seed ->
            async {
                try {
                    val filter = if (seed.mediaType == MediaType.SERIES) {
                        MediaFilter.SERIES
                    } else {
                        MediaFilter.MOVIES
                    }
                    val candidates = streamingRepository.searchTitles(
                        query = seed.title,
                        countryCode = countryCode,
                        filter = filter
                    )
                    val matched = pickBestCatalogMatch(seed, candidates)
                        ?: return@async null
                    if (matched.id in excludedIds) return@async null

                    val rt = streamingRepository.fetchRottenTomatoesRating(
                        title = matched,
                        includeDeepScorecard = false
                    )
                    val enriched = if (rt != null) matched.withRottenTomatoes(rt) else matched
                    RecommendedTitle(
                        title = enriched,
                        reason = seed.reason,
                        matchTag = seed.matchTag
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to hydrate recommendation '${seed.title}'", e)
                    null
                }
            }
        }.awaitAll().filterNotNull().distinctBy { it.title.id }
    }

    private fun pickBestCatalogMatch(
        seed: AiRecommendationSeed,
        candidates: List<StreamingTitle>
    ): StreamingTitle? {
        if (candidates.isEmpty()) return null
        val targetNorm = normalizeKey(seed.title)
        return candidates.maxByOrNull { candidate ->
            var score = when {
                normalizeKey(candidate.title) == targetNorm -> 100
                normalizeKey(candidate.title).contains(targetNorm) || targetNorm.contains(normalizeKey(candidate.title)) -> 60
                else -> 20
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

    private fun normalizeKey(raw: String): String =
        raw.lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]"), "")

    internal data class RelatedQueryHint(
        val query: String,
        val matchTag: String,
        val reasonTemplate: String
    )

    companion object {
        private val TRAILING_INSTALLMENT_REGEX = Regex(
            pattern = """\s+(?:part\s+\w+|chapter\s+\w+|vol\.?\s*\d+|volume\s+\d+|episode\s+\w+|\d+|ii|iii|iv|v|vi|vii|viii|ix|x)$""",
            options = setOf(RegexOption.IGNORE_CASE)
        )

        internal fun extractRelatedCatalogQueries(rawTitle: String): List<RelatedQueryHint> {
            val trimmed = rawTitle.trim()
            if (trimmed.isBlank()) return emptyList()
            val lower = trimmed.lowercase(Locale.US)
            val hints = mutableListOf<RelatedQueryHint>()

            // 1. Literary / Author & Period Piece clusters
            if (lower.contains("pride") && lower.contains("prejudice") ||
                lower.contains("sense and sensibility") ||
                lower.contains("mansfield park") ||
                lower.contains("northanger abbey") ||
                lower.contains("persuasion") ||
                lower == "emma" ||
                lower == "emma."
            ) {
                hints.add(RelatedQueryHint("Sense and Sensibility", "Jane Austen", "Classic Jane Austen period companion to %s."))
                hints.add(RelatedQueryHint("Emma", "Jane Austen", "Witty Jane Austen Regency adaptation like %s."))
                hints.add(RelatedQueryHint("Persuasion", "Jane Austen", "Romantic Jane Austen period drama alongside %s."))
                hints.add(RelatedQueryHint("Little Women", "Period Piece", "Beloved literary period drama sharing the heart of %s."))
                hints.add(RelatedQueryHint("Jane Eyre", "Period Piece", "Sweeping classic period romance companion to %s."))
            }

            // 2. Shared Cinematic Universes (Marvel / MCU, DC, Star Wars, Middle-earth, Wizarding World, etc.)
            if (lower.contains("avengers") ||
                lower.contains("iron man") ||
                lower.contains("thor") ||
                lower.contains("captain america") ||
                lower.contains("guardians of the galaxy") ||
                lower.contains("black panther") ||
                lower.contains("doctor strange") ||
                lower.contains("ant-man") ||
                lower.contains("shang-chi") ||
                lower.contains("black widow") ||
                lower.contains("deadpool") ||
                lower.contains("spider-man") ||
                lower.contains("loki") ||
                lower.contains("wandavision")
            ) {
                hints.add(RelatedQueryHint("Avengers", "Marvel / MCU", "Essential Avengers chapter in the same Marvel universe as %s."))
                hints.add(RelatedQueryHint("Captain America", "Same Universe", "Connected Marvel Cinematic Universe story tied to %s."))
                hints.add(RelatedQueryHint("Thor", "Same Universe", "Key Marvel hero installment from the same universe as %s."))
                hints.add(RelatedQueryHint("Guardians of the Galaxy", "Same Universe", "Shared-universe Marvel adventure connected to %s."))
            } else if (lower.contains("batman") || lower.contains("dark knight") || lower.contains("superman") || lower.contains("justice league") || lower.contains("joker")) {
                hints.add(RelatedQueryHint("Batman", "DC Universe", "Connected Gotham & DC chapter alongside %s."))
                hints.add(RelatedQueryHint("The Dark Knight", "Same Franchise", "Landmark companion in the same DC world as %s."))
            } else if (lower.contains("star wars") || lower.contains("mandalorian") || lower.contains("andor") || lower.contains("obi-wan") || lower.contains("ahsoka") || lower.contains("rogue one")) {
                hints.add(RelatedQueryHint("Star Wars", "Same Universe", "Essential chapter from the Star Wars galaxy alongside %s."))
            } else if (lower.contains("lord of the rings") || lower.contains("the hobbit") || lower.contains("rings of power")) {
                hints.add(RelatedQueryHint("The Lord of the Rings", "Middle-earth", "Same Middle-earth saga as %s."))
                hints.add(RelatedQueryHint("The Hobbit", "Middle-earth", "Prequel adventure set in the same world as %s."))
            } else if (lower.contains("harry potter") || lower.contains("fantastic beasts")) {
                hints.add(RelatedQueryHint("Harry Potter", "Wizarding World", "Another installment in the Wizarding World of %s."))
            } else if (lower.contains("breaking bad") || lower.contains("better call saul") || lower.contains("el camino")) {
                hints.add(RelatedQueryHint("Better Call Saul", "Same Universe", "Acclaimed spin-off in the same universe as %s."))
                hints.add(RelatedQueryHint("Breaking Bad", "Same Universe", "Core series in the same universe as %s."))
                hints.add(RelatedQueryHint("El Camino", "Same Universe", "Direct continuation of the world of %s."))
            } else if (lower.contains("game of thrones") || lower.contains("house of the dragon")) {
                hints.add(RelatedQueryHint("House of the Dragon", "Westeros", "Prequel series set in the same Westeros world as %s."))
                hints.add(RelatedQueryHint("Game of Thrones", "Westeros", "Original epic in the same universe as %s."))
            }

            // 3. Generic Franchise Root extraction: "Title: Subtitle", "Title - Subtitle", "Title Part 2", "Title 2"
            val colonPrefix = trimmed.substringBefore(":").trim()
            if (colonPrefix.length >= 3 && colonPrefix.length < trimmed.length) {
                hints.add(RelatedQueryHint(colonPrefix, "Same Franchise", "Another installment in the %s franchise."))
            }
            val dashPrefix = trimmed.substringBefore(" - ").trim()
            if (dashPrefix.length >= 3 && dashPrefix.length < trimmed.length && !dashPrefix.equals(colonPrefix, ignoreCase = true)) {
                hints.add(RelatedQueryHint(dashPrefix, "Same Franchise", "Another chapter in the %s series."))
            }
            val strippedSuffix = TRAILING_INSTALLMENT_REGEX.replace(trimmed, "").trim()
            if (strippedSuffix.length >= 3 &&
                !strippedSuffix.equals(trimmed, ignoreCase = true) &&
                !strippedSuffix.equals(colonPrefix, ignoreCase = true)
            ) {
                hints.add(RelatedQueryHint(strippedSuffix, "Same Franchise", "Other part of the %s series."))
            }

            return hints.distinctBy { it.query.lowercase(Locale.US) }.take(4)
        }
    }
}
