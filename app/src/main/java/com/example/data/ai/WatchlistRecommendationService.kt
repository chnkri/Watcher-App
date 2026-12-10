package com.example.data.ai

import android.content.Context
import android.util.Log
import com.example.data.model.LibraryServiceFilter
import com.example.data.model.MediaFilter
import com.example.data.model.MediaType
import com.example.data.model.RecommendedTitle
import com.example.data.model.StreamingTitle
import com.example.data.model.WatchlistItem
import com.example.data.repository.StreamingRepository
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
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
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.io.IOException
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
    private val streamingRepository: StreamingRepository = StreamingRepository(),
    private val appContext: Context? = null
) {
    private val systemPrompt = content {
        text(
            "You are an expert film and television curator for Watcher, a global streaming catalog app. " +
                "Recommend real, widely acclaimed movies and TV series tailored specifically to the user's watchlist taste. " +
                "Never recommend any title already present in the user's watchlist. " +
                "Keep every recommendation concrete, accurate in title and release year, and concise."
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
            "matchTag" to Schema.string(description = "Short 2 to 3 word taste label, e.g. 'Mind-Bending Sci-Fi'."),
            "reason" to Schema.string(
                description = "1 concise sentence explaining why this fits specific titles on their watchlist."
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
                description = "Exactly 3 curated next-watch follow-up titles for the completed movie or series."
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

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(recommendationSchema, 6144, ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(recommendationSchema, 6144, ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private val primaryNextWatchModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(nextWatchSchema, 4096, ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackNextWatchModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(nextWatchSchema, 4096, ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private fun isFirebaseInitialized(): Boolean {
        val ctx = appContext ?: return true
        return FirebaseApp.getApps(ctx).isNotEmpty()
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

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel = primaryModel,
        fallback: GenerativeModel = fallbackModel,
        block: suspend (GenerativeModel) -> T
    ): T = aiRequestMutex.withLock {
        try {
            return@withLock withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary recommendation model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val rootCause = generateSequence<Throwable>(e) { it.cause }.lastOrNull()
            if (!isTransientAiFailure(e)) {
                Log.e(
                    TAG,
                    "Primary recommendation model failed (non-transient, root=${rootCause?.javaClass?.simpleName}: ${rootCause?.message})",
                    e
                )
                throw e
            }
            Log.w(
                TAG,
                "Primary recommendation model hit transient error (root=${rootCause?.javaClass?.simpleName}: ${rootCause?.message}); falling back",
                e
            )
        }
        withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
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
        val rawJson = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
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
     * Generates 3 focused "Suggested Next Watch" recommendations tailored specifically
     * to a movie or TV series the user has completed (watched).
     */
    suspend fun generateNextWatchForCompletedTitle(
        completedTitle: StreamingTitle,
        userRating: Double?,
        excludedIds: Set<String>,
        excludedTitleNames: Set<String>,
        countryCode: String,
        variationHint: Int = 0
    ): List<RecommendedTitle> {
        val combinedExcludedIds = excludedIds + completedTitle.id
        val combinedExcludedNames = excludedTitleNames.map { normalizeKey(it) }.toSet() +
            normalizeKey(completedTitle.title)

        if (!isFirebaseInitialized()) {
            Log.i(TAG, "Firebase is not configured; generating live catalog next-watch picks for ${completedTitle.title}.")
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
        val ratingGuidance = when {
            userRating == null -> "They just finished it and want something compelling to watch right after."
            userRating >= 3.5 -> "They rated it ${WatchlistItem.formatStarRating(userRating)}/5 stars — recommend closely aligned masterpieces with matching atmosphere, pacing, or themes."
            else -> "They rated it ${WatchlistItem.formatStarRating(userRating)}/5 stars — recommend stronger, tighter, or more acclaimed alternatives in a similar genre."
        }
        val variationNote = if (variationHint > 0) {
            "\nOffer a fresh alternative trio (variation #$variationHint) different from obvious first picks."
        } else {
            ""
        }

        val prompt = """
            The user just finished watching: "${completedTitle.title}"$yearLabel [$typeLabel, Genres: $genreLabel].
            $ratingGuidance
            Recommend 3 real, widely streamable titles they should watch next (put 3 items in "recommendations").
            - Prioritize the same format ($typeLabel), or include at most 1 standout crossover pick if strongly justified.
            - Do NOT recommend "${completedTitle.title}".
            - Keep each "reason" to 1 crisp sentence explaining why it's the ideal follow-up to "${completedTitle.title}".$variationNote
        """.trimIndent()

        val rawJson = runWithFallback(
            primary = primaryNextWatchModel,
            fallback = fallbackNextWatchModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("Next-watch suggestion service returned an empty response.")
        }

        val parsed = parseStructuredJson(rawJson)
        val filteredSeeds = parsed.second
            .filter { seed -> normalizeKey(seed.title) !in combinedExcludedNames }
            .distinctBy { normalizeKey(it.title) }
            .take(4)

        val hydrated = hydrateRecommendations(
            seeds = filteredSeeds,
            excludedIds = combinedExcludedIds,
            countryCode = countryCode
        ).take(3)

        if (hydrated.isEmpty()) {
            throw IllegalStateException("Couldn't find matching follow-up titles in the catalog. Tap Refresh to try again.")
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
        val primaryGenre = completedTitle.genres.firstNotNullOfOrNull {
            com.example.data.model.DiscoveryGenre.fromNameOrNull(it)
        } ?: com.example.data.model.DiscoveryGenre.ALL

        val primaryPool = runCatching {
            streamingRepository.discoverTitles(
                countryCode = countryCode,
                filter = targetFilter,
                genre = primaryGenre,
                minImdbScore = 7.0,
                serviceFilter = LibraryServiceFilter.ALL
            )
        }.getOrDefault(emptyList())

        val fallbackPool = if (primaryPool.size < 6) {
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

        val sourceGenresLower = completedTitle.genres.map { it.trim().lowercase(Locale.US) }.toSet()
        val candidates = (primaryPool + fallbackPool)
            .distinctBy { it.id }
            .filter { it.id !in excludedIds && normalizeKey(it.title) !in excludedNormalizedNames }
            .sortedByDescending { candidate ->
                val overlap = candidate.genres.count { it.trim().lowercase(Locale.US) in sourceGenresLower }
                overlap * 2.5 + (candidate.imdbScore ?: 6.5) * 0.6
            }

        val offset = if (candidates.size > 3) (variationHint * 2) % (candidates.size - 2) else 0
        val picked = candidates.drop(offset).take(3).ifEmpty { candidates.take(3) }

        if (picked.isEmpty()) {
            throw IllegalStateException("Could not load next-watch suggestions right now. Please tap Refresh.")
        }

        picked.map { candidate ->
            async {
                val rt = runCatching {
                    streamingRepository.fetchRottenTomatoesRating(candidate, includeDeepScorecard = false)
                }.getOrNull()
                val enriched = if (rt != null) candidate.withRottenTomatoes(rt) else candidate
                val sharedGenre = enriched.genres.firstOrNull {
                    it.trim().lowercase(Locale.US) in sourceGenresLower
                } ?: enriched.genres.firstOrNull()
                val tag = sharedGenre ?: if (enriched.mediaType == MediaType.SERIES) "Next Series" else "Next Film"
                val reason = if (sharedGenre != null) {
                    "Top-rated $sharedGenre follow-up after ${completedTitle.title}."
                } else {
                    "Acclaimed follow-up pick after ${completedTitle.title}."
                }
                RecommendedTitle(
                    title = enriched,
                    reason = reason,
                    matchTag = tag
                )
            }
        }.awaitAll()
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
            - Include a thoughtful mix matching the dominant formats (movies/series), genres, and highest-rated favorites in their list.
            - Pay special attention to titles the user rated highly (3.5/5 stars or above) and avoid styles they rated low.
            - Do NOT include any title already listed above.
            - Favor acclaimed, widely streamable titles available across major international streaming catalogs when appropriate.
            - In each "reason", directly connect the pick to specific titles or themes from their watchlist.$diversityNote
        """.trimIndent()
    }

    private fun parseStructuredJson(jsonString: String): Pair<String, List<AiRecommendationSeed>> {
        val root = JSONObject(jsonString)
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
}
