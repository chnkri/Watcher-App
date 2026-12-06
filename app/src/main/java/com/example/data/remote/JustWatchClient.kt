package com.example.data.remote

import android.util.Log
import com.example.data.model.CountryAvailability
import com.example.data.model.MediaFilter
import com.example.data.model.MediaType
import com.example.data.model.NetflixCountry
import com.example.data.model.NetflixTier
import com.example.data.model.StreamingTitle
import com.example.data.model.VideoQuality
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

private const val TAG = "JustWatchClient"
private const val GRAPHQL_ENDPOINT = "https://apis.justwatch.com/graphql"
private const val IMAGE_BASE_URL = "https://images.justwatch.com"
private const val JUSTWATCH_WEB_BASE = "https://www.justwatch.com"

class JustWatchClient(
    private val httpClient: OkHttpClient = defaultOkHttpClient()
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun searchTitles(
        query: String,
        countryCode: String,
        filter: MediaFilter,
        limit: Int = 24
    ): List<StreamingTitle> = withContext(Dispatchers.IO) {
        val filterObj = JSONObject().apply {
            put("searchQuery", query.trim())
            when (filter) {
                MediaFilter.MOVIES -> put("objectTypes", JSONArray().put("MOVIE"))
                MediaFilter.SERIES -> put("objectTypes", JSONArray().put("SHOW"))
                MediaFilter.ALL -> Unit
            }
        }
        fetchPopularTitles(
            countryCode = countryCode,
            limit = limit,
            filterJson = filterObj
        )
    }

    suspend fun getNetflixLibraryTitles(
        countryCode: String,
        filter: MediaFilter,
        limit: Int = 24
    ): List<StreamingTitle> = withContext(Dispatchers.IO) {
        val filterObj = JSONObject().apply {
            put("packages", JSONArray().put("nfx"))
            when (filter) {
                MediaFilter.MOVIES -> put("objectTypes", JSONArray().put("MOVIE"))
                MediaFilter.SERIES -> put("objectTypes", JSONArray().put("SHOW"))
                MediaFilter.ALL -> Unit
            }
        }
        fetchPopularTitles(
            countryCode = countryCode,
            limit = limit,
            filterJson = filterObj
        )
    }

    private fun fetchPopularTitles(
        countryCode: String,
        limit: Int,
        filterJson: JSONObject
    ): List<StreamingTitle> {
        val variables = JSONObject().apply {
            put("country", countryCode.uppercase())
            put("language", "en")
            put("first", limit)
            put("filter", filterJson)
        }

        val richPayload = JSONObject().apply {
            put("operationName", "GetPopularTitles")
            put("variables", variables)
            put("query", RICH_TITLES_QUERY)
        }

        val response = executeGraphQl(richPayload)
        val parsed = parseTitleEdges(response)
        if (parsed != null) return parsed

        // Fallback to minimal guaranteed fields if optional metadata fields ever drift
        Log.w(TAG, "Rich title query returned no data; retrying with minimal core fields")
        val minimalPayload = JSONObject().apply {
            put("operationName", "GetPopularTitlesMinimal")
            put("variables", variables)
            put("query", MINIMAL_TITLES_QUERY)
        }
        val fallbackResponse = executeGraphQl(minimalPayload)
        return parseTitleEdges(fallbackResponse)
            ?: throw IOException(extractGraphQlError(fallbackResponse) ?: "Unable to load titles from catalog.")
    }

    suspend fun checkNetflixBatch(
        nodeId: String,
        countries: List<NetflixCountry>,
        fallbackPath: String?
    ): List<CountryAvailability> = withContext(Dispatchers.IO) {
        val aliasesBlock = buildString {
            countries.forEach { country ->
                append(
                    """
                    c_${country.code}: offers(country: ${country.code}, platform: WEB) {
                      monetizationType
                      presentationType
                      standardWebURL
                      package {
                        clearName
                        shortName
                      }
                    }
                    """.trimIndent()
                )
                append('\n')
            }
        }

        val query = """
            query GetGlobalNetflixOffers(${'$'}nodeId: ID!) {
              node(id: ${'$'}nodeId) {
                ... on MovieOrShow {
                  $aliasesBlock
                }
              }
            }
        """.trimIndent()

        val payload = JSONObject().apply {
            put("operationName", "GetGlobalNetflixOffers")
            put("variables", JSONObject().put("nodeId", nodeId))
            put("query", query)
        }

        val response = executeGraphQl(payload)
        val nodeObj = response.optJSONObject("data")?.optJSONObject("node")
            ?: throw IOException(extractGraphQlError(response) ?: "Unable to verify regional offers.")

        countries.map { country ->
            val offersArray = nodeObj.optJSONArray("c_${country.code}")
            parseNetflixOfferForCountry(
                country = country,
                offers = offersArray,
                fallbackPath = fallbackPath
            )
        }
    }

    private fun parseNetflixOfferForCountry(
        country: NetflixCountry,
        offers: JSONArray?,
        fallbackPath: String?
    ): CountryAvailability {
        if (offers == null || offers.length() == 0) {
            return CountryAvailability(country = country, isAvailable = false)
        }

        var bestQuality: VideoQuality? = null
        var selectedTier: NetflixTier? = null
        var bestUrl: String? = null

        for (i in 0 until offers.length()) {
            val offer = offers.optJSONObject(i) ?: continue
            val monetization = offer.optString("monetizationType").uppercase()
            if (monetization !in STREAMING_MONETIZATION_TYPES) continue

            val pkg = offer.optJSONObject("package") ?: continue
            val shortName = pkg.optString("shortName").lowercase()
            val clearName = pkg.optString("clearName").lowercase()

            val isNetflix = shortName in NETFLIX_SHORT_NAMES || clearName.contains("netflix")
            if (!isNetflix) continue

            val quality = VideoQuality.fromApi(offer.optString("presentationType"))
            val tier = when {
                shortName == "nfk" || clearName.contains("kids") -> NetflixTier.KIDS
                monetization == "ADS" || clearName.contains("ads") || shortName == "nfa" -> NetflixTier.WITH_ADS
                else -> NetflixTier.STANDARD
            }

            if (bestQuality == null || quality.rank > bestQuality.rank) {
                bestQuality = quality
            }
            // Prefer Standard Netflix over With Ads or Kids when multiple offers exist
            if (selectedTier == null || (selectedTier != NetflixTier.STANDARD && tier == NetflixTier.STANDARD)) {
                selectedTier = tier
            }

            val url = offer.optString("standardWebURL")
            if (url.startsWith("http") && (bestUrl == null || tier == NetflixTier.STANDARD)) {
                bestUrl = url
            }
        }

        if (bestQuality == null) {
            return CountryAvailability(country = country, isAvailable = false)
        }

        val resolvedUrl = bestUrl ?: fallbackPath?.let { path ->
            if (path.startsWith("http")) path else "$JUSTWATCH_WEB_BASE$path"
        }

        return CountryAvailability(
            country = country,
            isAvailable = true,
            bestQuality = bestQuality,
            tier = selectedTier ?: NetflixTier.STANDARD,
            watchUrl = resolvedUrl
        )
    }

    private fun parseTitleEdges(response: JSONObject): List<StreamingTitle>? {
        val edges = response
            .optJSONObject("data")
            ?.optJSONObject("popularTitles")
            ?.optJSONArray("edges")
            ?: return null

        val results = ArrayList<StreamingTitle>(edges.length())
        for (i in 0 until edges.length()) {
            val node = edges.optJSONObject(i)?.optJSONObject("node") ?: continue
            val id = node.optString("id")
            if (id.isBlank()) continue
            val content = node.optJSONObject("content") ?: continue
            val title = content.optString("title")
            if (title.isBlank()) continue

            val releaseYear = content.optInt("originalReleaseYear", 0).takeIf { it > 1800 }
            val runtime = content.optInt("runtime", 0).takeIf { it > 0 }
            val scoringObj = content.optJSONObject("scoring")
            val imdbScore = scoringObj
                ?.takeIf { !it.isNull("imdbScore") }
                ?.optDouble("imdbScore", Double.NaN)
                ?.takeIf { !it.isNaN() && it > 0.0 }
            val imdbVotes = scoringObj
                ?.takeIf { !it.isNull("imdbVotes") }
                ?.optInt("imdbVotes", 0)
                ?.takeIf { it > 0 }

            val genres = mutableListOf<String>()
            val genresArray = content.optJSONArray("genres")
            if (genresArray != null) {
                for (g in 0 until genresArray.length()) {
                    val genreObj = genresArray.optJSONObject(g) ?: continue
                    val label = genreObj.optString("translation").ifBlank {
                        genreObj.optString("shortName").uppercase()
                    }
                    if (label.isNotBlank()) genres.add(label)
                }
            }

            results.add(
                StreamingTitle(
                    id = id,
                    title = title,
                    mediaType = MediaType.fromApi(node.optString("objectType")),
                    releaseYear = releaseYear,
                    posterUrl = buildPosterUrl(content.optString("posterUrl")),
                    shortDescription = content.optString("shortDescription").takeIf { it.isNotBlank() },
                    imdbScore = imdbScore,
                    imdbVotes = imdbVotes,
                    runtimeMinutes = runtime,
                    genres = genres.distinct().take(3),
                    justWatchPath = content.optString("fullPath").takeIf { it.isNotBlank() }
                )
            )
        }
        return results
    }

    private fun buildPosterUrl(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        if (raw.startsWith("http://") || raw.startsWith("https://")) return raw
        val resolved = raw
            .replace("{profile}", "s718")
            .replace("{format}", "jpg")
        val prefixed = if (resolved.startsWith("/")) "$IMAGE_BASE_URL$resolved" else "$IMAGE_BASE_URL/$resolved"
        return if (prefixed.endsWith(".jpg", ignoreCase = true) ||
            prefixed.endsWith(".webp", ignoreCase = true) ||
            prefixed.endsWith(".png", ignoreCase = true)
        ) {
            prefixed
        } else {
            "$prefixed.jpg"
        }
    }

    private fun executeGraphQl(payload: JSONObject): JSONObject {
        val body = payload.toString().toRequestBody(jsonMediaType)
        val request = Request.Builder()
            .url(GRAPHQL_ENDPOINT)
            .post(body)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) StreamAtlas/1.0")
            .build()

        httpClient.newCall(request).execute().use { response ->
            val rawBody = response.body?.string().orEmpty()
            if (!response.isSuccessful && rawBody.isBlank()) {
                throw IOException("Catalog service returned HTTP ${response.code}")
            }
            return try {
                JSONObject(rawBody)
            } catch (e: Exception) {
                throw IOException("Unexpected response from catalog service (HTTP ${response.code})", e)
            }
        }
    }

    private fun extractGraphQlError(response: JSONObject): String? {
        val errors = response.optJSONArray("errors") ?: return null
        if (errors.length() == 0) return null
        return errors.optJSONObject(0)?.optString("message")?.takeIf { it.isNotBlank() }
    }

    companion object {
        private val STREAMING_MONETIZATION_TYPES = setOf("FLATRATE", "ADS", "FREE")
        private val NETFLIX_SHORT_NAMES = setOf("nfx", "nfa", "nfk", "nf")

        private val RICH_TITLES_QUERY = """
            query GetPopularTitles(
              ${'$'}country: Country!,
              ${'$'}language: Language!,
              ${'$'}first: Int!,
              ${'$'}filter: TitleFilter
            ) {
              popularTitles(country: ${'$'}country, first: ${'$'}first, filter: ${'$'}filter) {
                edges {
                  node {
                    id
                    objectType
                    objectId
                    content(country: ${'$'}country, language: ${'$'}language) {
                      title
                      originalReleaseYear
                      shortDescription
                      posterUrl
                      runtime
                      fullPath
                      scoring {
                        imdbScore
                        imdbVotes
                      }
                      genres {
                        shortName
                        translation(language: ${'$'}language)
                      }
                    }
                  }
                }
              }
            }
        """.trimIndent()

        private val MINIMAL_TITLES_QUERY = """
            query GetPopularTitlesMinimal(
              ${'$'}country: Country!,
              ${'$'}language: Language!,
              ${'$'}first: Int!,
              ${'$'}filter: TitleFilter
            ) {
              popularTitles(country: ${'$'}country, first: ${'$'}first, filter: ${'$'}filter) {
                edges {
                  node {
                    id
                    objectType
                    objectId
                    content(country: ${'$'}country, language: ${'$'}language) {
                      title
                      originalReleaseYear
                      shortDescription
                      posterUrl
                      fullPath
                    }
                  }
                }
              }
            }
        """.trimIndent()

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }
}
