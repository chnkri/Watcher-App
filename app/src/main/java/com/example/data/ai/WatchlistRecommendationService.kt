package com.example.data.ai

import android.util.Log
import com.example.data.model.MediaFilter
import com.example.data.model.MediaType
import com.example.data.model.RecommendedTitle
import com.example.data.model.StreamingTitle
import com.example.data.model.WatchlistItem
import com.example.data.repository.StreamingRepository
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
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
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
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
 */
class WatchlistRecommendationService(
    private val streamingRepository: StreamingRepository = StreamingRepository()
) {
    private val systemPrompt = content {
        text(
            "You are an expert film and television curator for Watcher, a global streaming catalog app. " +
                "Recommend real, widely acclaimed movies and TV series tailored specifically to the user's watchlist taste. " +
                "Never recommend any title already present in the user's watchlist. " +
                "Keep every recommendation concrete, accurate in title and release year, and concise."
        )
    }

    private val recommendationSchema = Schema.obj(
        properties = mapOf(
            "tasteSummary" to Schema.string(
                description = "A concise 1-sentence editorial summary of the user's film and TV taste profile."
            ),
            "recommendations" to Schema.array(
                items = Schema.obj(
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
                ),
                description = "Exactly 6 diverse, high-quality recommendations not already on the user's watchlist."
            )
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = recommendationSchema
        maxOutputTokens = 4096
        temperature = 0.7f
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = systemPrompt
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = systemPrompt
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase(Locale.US)
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary recommendation model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary recommendation model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun generateRecommendations(
        watchlist: List<WatchlistItem>,
        countryCode: String,
        variationHint: Int = 0
    ): WatchlistRecommendationBundle {
        require(watchlist.isNotEmpty()) { "Add at least one title to your watchlist for recommendations." }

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

    private fun buildPrompt(watchlist: List<WatchlistItem>, variationHint: Int): String {
        val entries = watchlist.take(20).joinToString("\n") { item ->
            val type = if (item.resolvedMediaType() == MediaType.SERIES) "Series" else "Movie"
            val year = item.releaseYear?.let { " ($it)" }.orEmpty()
            val status = if (item.watched) "watched" else "want to watch"
            val score = item.imdbScore?.let { String.format(Locale.US, ", IMDb %.1f", it) }.orEmpty()
            "- ${item.title}$year [$type, $status$score]"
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
            - Include a thoughtful mix matching the dominant formats (movies/series) and tones in their list.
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
