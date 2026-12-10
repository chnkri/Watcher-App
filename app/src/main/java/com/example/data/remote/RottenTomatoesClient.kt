package com.example.data.remote

import android.util.Log
import com.example.data.model.MediaType
import com.example.data.model.RottenTomatoesRating
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs

private const val RT_TAG = "RottenTomatoesClient"
private const val RT_BASE_URL = "https://www.rottentomatoes.com"

/**
 * Fetches live Rotten Tomatoes critic (Tomatometer) and audience (Popcornmeter) ratings
 * from Rotten Tomatoes public endpoints with concurrency throttling and session caching.
 */
class RottenTomatoesClient(
    private val httpClient: OkHttpClient = defaultOkHttpClient()
) {
    private val cache = ConcurrentHashMap<String, CachedRating>()
    private val requestSemaphore = Semaphore(permits = 4)

    private data class CachedRating(
        val rating: RottenTomatoesRating?,
        val includesDeepScorecard: Boolean
    )

    fun getCachedRating(title: String, releaseYear: Int?, mediaType: MediaType): RottenTomatoesRating? {
        return cache[cacheKey(title, releaseYear, mediaType)]?.rating
    }

    suspend fun fetchRating(
        title: String,
        releaseYear: Int?,
        mediaType: MediaType,
        includeDeepScorecard: Boolean = false
    ): RottenTomatoesRating? = withContext(Dispatchers.IO) {
        val key = cacheKey(title, releaseYear, mediaType)
        val existing = cache[key]
        if (existing != null && (!includeDeepScorecard || existing.includesDeepScorecard)) {
            return@withContext existing.rating
        }

        requestSemaphore.withPermit {
            val doubleCheck = cache[key]
            if (doubleCheck != null && (!includeDeepScorecard || doubleCheck.includesDeepScorecard)) {
                return@withPermit doubleCheck.rating
            }

            try {
                val searchMatch = querySearchEndpoint(
                    title = title,
                    releaseYear = releaseYear,
                    mediaType = mediaType
                )

                var resolved = searchMatch?.rating
                val pageUrl = searchMatch?.url ?: buildCandidateSlugUrl(title, mediaType)

                val needsDeepFetch = pageUrl != null && (
                    resolved == null ||
                        resolved.tomatometerPercent == null ||
                        (includeDeepScorecard && resolved.audiencePercent == null)
                    )

                if (needsDeepFetch && pageUrl != null) {
                    val pageRating = fetchScorecardFromPage(pageUrl)
                    if (pageRating != null && pageRating.hasAnyScore) {
                        resolved = RottenTomatoesRating(
                            tomatometerPercent = pageRating.tomatometerPercent ?: resolved?.tomatometerPercent,
                            audiencePercent = pageRating.audiencePercent ?: resolved?.audiencePercent,
                            isCertifiedFresh = pageRating.isCertifiedFresh || (resolved?.isCertifiedFresh == true),
                            url = pageUrl
                        )
                    }
                }

                val finalRating = resolved?.takeIf { it.hasAnyScore }
                cache[key] = CachedRating(
                    rating = finalRating,
                    includesDeepScorecard = includeDeepScorecard || (finalRating?.audiencePercent != null)
                )
                finalRating
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(RT_TAG, "Failed to fetch Rotten Tomatoes rating for '$title'", e)
                null
            }
        }
    }

    private data class SearchMatch(
        val rating: RottenTomatoesRating?,
        val url: String?
    )

    private fun querySearchEndpoint(
        title: String,
        releaseYear: Int?,
        mediaType: MediaType
    ): SearchMatch? {
        val typeParam = if (mediaType == MediaType.SERIES) "tvSeries" else "movie"
        val url = "$RT_BASE_URL/napi/search/all".toHttpUrl()
            .newBuilder()
            .addQueryParameter("type", typeParam)
            .addQueryParameter("searchQuery", title.trim())
            .build()

        val request = Request.Builder()
            .url(url)
            .get()
            .header("Accept", "application/json")
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Referer", "$RT_BASE_URL/search")
            .build()

        val bodyText = httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            response.body?.string().orEmpty()
        }
        if (bodyText.isBlank()) return null

        val root = runCatching { JSONObject(bodyText) }.getOrNull() ?: return null
        val candidates = extractSearchCandidates(root, mediaType)
        if (candidates.isEmpty()) return null

        val normalizedQuery = normalizeTitle(title)
        val best = candidates.maxByOrNull { item ->
            scoreCandidate(item, normalizedQuery, releaseYear)
        } ?: return null

        if (scoreCandidate(best, normalizedQuery, releaseYear) < 40) {
            return null
        }

        val itemUrl = resolveRtUrl(best.optString("url").ifBlank { best.optString("vanity") })
        val rating = parseSearchItemRating(best, itemUrl)
        return SearchMatch(rating = rating, url = itemUrl)
    }

    private fun extractSearchCandidates(root: JSONObject, mediaType: MediaType): List<JSONObject> {
        val list = mutableListOf<JSONObject>()

        fun appendArray(arr: JSONArray?) {
            if (arr == null) return
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { list.add(it) }
            }
        }

        if (mediaType == MediaType.SERIES) {
            appendArray(root.optJSONObject("tvSeries")?.optJSONArray("items"))
            appendArray(root.optJSONArray("tvShows"))
            appendArray(root.optJSONObject("tv")?.optJSONArray("items"))
        } else {
            appendArray(root.optJSONObject("movie")?.optJSONArray("items"))
            appendArray(root.optJSONArray("movies"))
        }

        if (list.isEmpty()) {
            // Secondary fallback if media classification differs between JustWatch and RT
            appendArray(root.optJSONObject("movie")?.optJSONArray("items"))
            appendArray(root.optJSONObject("tvSeries")?.optJSONArray("items"))
            appendArray(root.optJSONArray("movies"))
            appendArray(root.optJSONArray("tvShows"))
        }

        return list
    }

    private fun scoreCandidate(
        item: JSONObject,
        normalizedQuery: String,
        targetYear: Int?
    ): Int {
        val candidateName = item.optString("name").ifBlank { item.optString("title") }
        val normalizedCandidate = normalizeTitle(candidateName)
        if (normalizedCandidate.isBlank()) return 0

        var score = when {
            normalizedCandidate == normalizedQuery -> 100
            normalizedCandidate.startsWith(normalizedQuery) || normalizedQuery.startsWith(normalizedCandidate) -> 78
            normalizedCandidate.contains(normalizedQuery) || normalizedQuery.contains(normalizedCandidate) -> 62
            else -> tokenOverlapScore(normalizedQuery, normalizedCandidate)
        }

        val candidateYear = extractYear(item)
        if (targetYear != null && candidateYear != null) {
            val diff = abs(targetYear - candidateYear)
            score += when {
                diff == 0 -> 30
                diff == 1 -> 15
                diff <= 2 -> 5
                diff >= 5 -> -35
                else -> -15
            }
        }
        return score
    }

    private fun extractYear(item: JSONObject): Int? {
        val intYear = item.optInt("releaseYear", 0).takeIf { it > 1880 }
            ?: item.optInt("year", 0).takeIf { it > 1880 }
            ?: item.optInt("startYear", 0).takeIf { it > 1880 }
        if (intYear != null) return intYear

        val strYear = item.optString("releaseYear").ifBlank { item.optString("year") }
        return Regex("\\b(19|20)\\d{2}\\b").find(strYear)?.value?.toIntOrNull()
    }

    private fun parseSearchItemRating(item: JSONObject, url: String?): RottenTomatoesRating? {
        val tomatoObj = item.optJSONObject("tomatometerScore")
            ?: item.optJSONObject("criticsScore")
            ?: item.optJSONObject("meterScore")

        val tomatoScore = parsePercent(
            tomatoObj?.opt("score"),
            tomatoObj?.opt("value"),
            tomatoObj?.opt("scorePercent"),
            item.opt("tomatometer"),
            item.opt("meterScore"),
            item.opt("scorePercent")
        )

        val audienceObj = item.optJSONObject("audienceScore")
        val audienceScore = parsePercent(
            audienceObj?.opt("score"),
            audienceObj?.opt("value"),
            audienceObj?.opt("scorePercent")
        )

        val stateStr = listOfNotNull(
            tomatoObj?.optString("state"),
            item.optString("scoreState"),
            item.optString("meterClass")
        ).joinToString(" ").lowercase(Locale.US)

        val certified = tomatoObj?.optBoolean("certified", false) == true ||
            tomatoObj?.optBoolean("certifiedFresh", false) == true ||
            stateStr.contains("certified")

        return if (tomatoScore != null || audienceScore != null) {
            RottenTomatoesRating(
                tomatometerPercent = tomatoScore,
                audiencePercent = audienceScore,
                isCertifiedFresh = certified,
                url = url
            )
        } else {
            null
        }
    }

    private fun fetchScorecardFromPage(pageUrl: String): RottenTomatoesRating? {
        val request = Request.Builder()
            .url(pageUrl)
            .get()
            .header("Accept", "text/html,application/xhtml+xml")
            .header("User-Agent", BROWSER_USER_AGENT)
            .header("Accept-Language", "en-US,en;q=0.9")
            .build()

        val html = httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            response.body?.string().orEmpty()
        }
        if (html.isBlank()) return null

        // 1. Official embedded Rotten Tomatoes scorecard JSON script tag
        MEDIA_SCORECARD_REGEX.find(html)?.groupValues?.getOrNull(1)?.let { jsonStr ->
            runCatching { JSONObject(jsonStr.trim()) }.getOrNull()?.let { scorecard ->
                val critics = scorecard.optJSONObject("criticsScore")
                val audience = scorecard.optJSONObject("audienceScore")
                val criticScore = parsePercent(
                    critics?.opt("scorePercent"),
                    critics?.opt("score"),
                    critics?.opt("value")
                )
                val audienceScore = parsePercent(
                    audience?.opt("scorePercent"),
                    audience?.opt("score"),
                    audience?.opt("value")
                )
                val certified = critics?.optBoolean("certified", false) == true ||
                    critics?.optString("sentiment").equals("certified-fresh", ignoreCase = true) ||
                    critics?.optString("state").orEmpty().contains("certified", ignoreCase = true)

                if (criticScore != null || audienceScore != null) {
                    return RottenTomatoesRating(
                        tomatometerPercent = criticScore,
                        audiencePercent = audienceScore,
                        isCertifiedFresh = certified,
                        url = pageUrl
                    )
                }
            }
        }

        // 2. Fallback: JSON-LD aggregateRating or score-board attributes
        val criticFallback = CRITICS_SCORE_ATTR_REGEX.find(html)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: JSON_LD_RATING_REGEX.find(html)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val audienceFallback = AUDIENCE_SCORE_ATTR_REGEX.find(html)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val certifiedFallback = html.contains("certified-fresh", ignoreCase = true) ||
            html.contains("\"certified\":true", ignoreCase = true)

        return if (criticFallback != null || audienceFallback != null) {
            RottenTomatoesRating(
                tomatometerPercent = criticFallback?.takeIf { it in 0..100 },
                audiencePercent = audienceFallback?.takeIf { it in 0..100 },
                isCertifiedFresh = certifiedFallback,
                url = pageUrl
            )
        } else {
            null
        }
    }

    private fun buildCandidateSlugUrl(title: String, mediaType: MediaType): String? {
        val slug = title.lowercase(Locale.US)
            .replace("&", " and ")
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
        if (slug.isBlank()) return null
        val prefix = if (mediaType == MediaType.SERIES) "tv" else "m"
        return "$RT_BASE_URL/$prefix/$slug"
    }

    private fun resolveRtUrl(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isBlank()) return null
        return when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            trimmed.startsWith("/") -> "$RT_BASE_URL$trimmed"
            else -> "$RT_BASE_URL/$trimmed"
        }
    }

    private fun parsePercent(vararg rawValues: Any?): Int? {
        for (raw in rawValues) {
            if (raw == null || raw == JSONObject.NULL) continue
            when (raw) {
                is Number -> {
                    val value = raw.toInt()
                    if (value in 0..100) return value
                }
                is String -> {
                    val cleaned = raw.trim().removeSuffix("%")
                    val value = cleaned.toIntOrNull()
                    if (value != null && value in 0..100) return value
                }
            }
        }
        return null
    }

    private fun normalizeTitle(raw: String): String =
        raw.lowercase(Locale.US)
            .replace("&", "and")
            .replace(Regex("[^a-z0-9 ]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()

    private fun tokenOverlapScore(a: String, b: String): Int {
        val aTokens = a.split(' ').filter { it.length > 1 }.toSet()
        val bTokens = b.split(' ').filter { it.length > 1 }.toSet()
        if (aTokens.isEmpty() || bTokens.isEmpty()) return 0
        val overlap = aTokens.intersect(bTokens).size
        return ((overlap.toDouble() / maxOf(aTokens.size, bTokens.size)) * 70).toInt()
    }

    private fun cacheKey(title: String, releaseYear: Int?, mediaType: MediaType): String =
        "${mediaType.name}|${normalizeTitle(title)}|${releaseYear ?: 0}"

    companion object {
        private const val BROWSER_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15; SM-S948B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/133.0.0.0 Mobile Safari/537.36"

        private val MEDIA_SCORECARD_REGEX = Regex(
            """<script[^>]*id=["']media-scorecard-json["'][^>]*>(.*?)</script>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        private val CRITICS_SCORE_ATTR_REGEX = Regex(
            """tomatometerscore=["'](\d{1,3})["']""",
            RegexOption.IGNORE_CASE
        )
        private val AUDIENCE_SCORE_ATTR_REGEX = Regex(
            """audiencescore=["'](\d{1,3})["']""",
            RegexOption.IGNORE_CASE
        )
        private val JSON_LD_RATING_REGEX = Regex(
            """"aggregateRating"\s*:\s*\{[^}]*"ratingValue"\s*:\s*"?(\d{1,3})"?""",
            RegexOption.DOT_MATCHES_ALL
        )

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }
}
