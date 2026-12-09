package com.example.data.remote

import android.util.Log
import com.example.data.model.CountryAvailability
import com.example.data.model.LibraryServiceFilter
import com.example.data.model.MediaFilter
import com.example.data.model.MediaType
import com.example.data.model.NetflixCountry
import com.example.data.model.OfferAccessType
import com.example.data.model.StreamingServiceOffer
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
import java.util.Locale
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

    suspend fun getLibraryTitles(
        countryCode: String,
        filter: MediaFilter,
        serviceFilter: LibraryServiceFilter = LibraryServiceFilter.ALL,
        limit: Int = 24
    ): List<StreamingTitle> = withContext(Dispatchers.IO) {
        val filterObj = JSONObject().apply {
            if (serviceFilter.packageCodes.isNotEmpty()) {
                val packagesArray = JSONArray()
                serviceFilter.packageCodes.forEach { packagesArray.put(it) }
                put("packages", packagesArray)
            } else {
                // Default to streaming-included titles (subscriptions / free / ad-supported)
                put(
                    "monetizationTypes",
                    JSONArray().put("FLATRATE").put("FREE").put("ADS")
                )
            }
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
            put("country", countryCode.uppercase(Locale.US))
            put("language", "en")
            put("first", limit)
            put("filter", filterJson)
        }

        val richWithOffersPayload = JSONObject().apply {
            put("operationName", "GetPopularTitles")
            put("variables", variables)
            put("query", RICH_TITLES_WITH_OFFERS_QUERY)
        }

        val response = executeGraphQl(richWithOffersPayload)
        val parsed = parseTitleEdges(response)
        if (parsed != null) return parsed

        // Fallback to rich query without package icon/offers if GraphQL schema varies
        Log.w(TAG, "Rich titles+offers query returned no data; retrying without inline offers")
        val richPayload = JSONObject().apply {
            put("operationName", "GetPopularTitlesRich")
            put("variables", variables)
            put("query", RICH_TITLES_QUERY)
        }
        val richResponse = executeGraphQl(richPayload)
        val richParsed = parseTitleEdges(richResponse)
        if (richParsed != null) return richParsed

        // Final fallback to minimal guaranteed fields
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

    suspend fun checkGlobalStreamingBatch(
        nodeId: String,
        countries: List<NetflixCountry>,
        fallbackPath: String?
    ): List<CountryAvailability> = withContext(Dispatchers.IO) {
        val response = executeBatchOffersQuery(
            nodeId = nodeId,
            countries = countries,
            includeIcon = true
        )
        val nodeObj = response.optJSONObject("data")?.optJSONObject("node")
            ?: run {
                // Retry without `icon` field in case the schema rejects it
                Log.w(TAG, "Batch offers query with icon returned null node; retrying without icon")
                val fallback = executeBatchOffersQuery(
                    nodeId = nodeId,
                    countries = countries,
                    includeIcon = false
                )
                fallback.optJSONObject("data")?.optJSONObject("node")
                    ?: throw IOException(extractGraphQlError(fallback) ?: "Unable to verify regional streaming offers.")
            }

        countries.map { country ->
            val offersArray = nodeObj.optJSONArray("c_${country.code}")
            parseStreamingOffersForCountry(
                country = country,
                offers = offersArray,
                fallbackPath = fallbackPath
            )
        }
    }

    private fun executeBatchOffersQuery(
        nodeId: String,
        countries: List<NetflixCountry>,
        includeIcon: Boolean
    ): JSONObject {
        val packageFields = if (includeIcon) {
            """
            clearName
            shortName
            icon
            """.trimIndent()
        } else {
            """
            clearName
            shortName
            """.trimIndent()
        }

        val aliasesBlock = buildString {
            countries.forEach { country ->
                append(
                    """
                    c_${country.code}: offers(country: ${country.code}, platform: WEB) {
                      monetizationType
                      presentationType
                      standardWebURL
                      package {
                        $packageFields
                      }
                    }
                    """.trimIndent()
                )
                append('\n')
            }
        }

        val query = """
            query GetGlobalStreamingOffers(${'$'}nodeId: ID!) {
              node(id: ${'$'}nodeId) {
                ... on MovieOrShow {
                  $aliasesBlock
                }
              }
            }
        """.trimIndent()

        val payload = JSONObject().apply {
            put("operationName", "GetGlobalStreamingOffers")
            put("variables", JSONObject().put("nodeId", nodeId))
            put("query", query)
        }
        return executeGraphQl(payload)
    }

    private fun parseStreamingOffersForCountry(
        country: NetflixCountry,
        offers: JSONArray?,
        fallbackPath: String?
    ): CountryAvailability {
        val parsedOffers = parseOffersArray(offers, fallbackPath)
        if (parsedOffers.isEmpty()) {
            return CountryAvailability(country = country, isAvailable = false)
        }
        return CountryAvailability(
            country = country,
            isAvailable = true,
            offers = parsedOffers,
            bestQuality = parsedOffers.maxByOrNull { it.bestQuality.rank }?.bestQuality,
            watchUrl = parsedOffers.firstOrNull { !it.watchUrl.isNullOrBlank() }?.watchUrl
        )
    }

    private fun parseOffersArray(
        offers: JSONArray?,
        fallbackPath: String?
    ): List<StreamingServiceOffer> {
        if (offers == null || offers.length() == 0) return emptyList()

        val fallbackUrl = fallbackPath?.let { path ->
            if (path.startsWith("http")) path else "$JUSTWATCH_WEB_BASE$path"
        }

        val byProvider = linkedMapOf<String, StreamingServiceOffer>()

        for (i in 0 until offers.length()) {
            val offer = offers.optJSONObject(i) ?: continue
            val monetization = offer.optString("monetizationType").uppercase(Locale.US)
            if (monetization !in STREAMING_MONETIZATION_TYPES) continue

            val pkg = offer.optJSONObject("package") ?: continue
            val rawShortName = pkg.optString("shortName").trim().lowercase(Locale.US)
            val rawClearName = pkg.optString("clearName").trim()
            if (rawClearName.isBlank() && rawShortName.isBlank()) continue

            val (providerKey, displayName) = canonicalizeProvider(
                shortName = rawShortName,
                clearName = rawClearName.ifBlank { rawShortName.uppercase(Locale.US) }
            )

            val quality = VideoQuality.fromApi(offer.optString("presentationType"))
            val accessType = if (monetization == "FLATRATE" && !rawClearName.contains("with ads", ignoreCase = true)) {
                OfferAccessType.SUBSCRIPTION
            } else {
                OfferAccessType.FREE_WITH_ADS
            }

            val rawUrl = offer.optString("standardWebURL")
            val resolvedUrl = rawUrl.takeIf { it.startsWith("http") } ?: fallbackUrl
            val iconUrl = buildProviderIconUrl(pkg.optString("icon"))

            val existing = byProvider[providerKey]
            if (existing == null) {
                byProvider[providerKey] = StreamingServiceOffer(
                    providerKey = providerKey,
                    providerName = displayName,
                    providerShortName = rawShortName.ifBlank { providerKey },
                    iconUrl = iconUrl,
                    accessType = accessType,
                    bestQuality = quality,
                    watchUrl = resolvedUrl
                )
            } else {
                val mergedQuality = if (quality.rank > existing.bestQuality.rank) quality else existing.bestQuality
                val mergedAccess = if (accessType.priority > existing.accessType.priority) {
                    accessType
                } else {
                    existing.accessType
                }
                val mergedUrl = when {
                    accessType == OfferAccessType.SUBSCRIPTION && rawUrl.startsWith("http") -> rawUrl
                    existing.watchUrl.isNullOrBlank() -> resolvedUrl
                    else -> existing.watchUrl
                }
                val mergedIcon = existing.iconUrl ?: iconUrl
                byProvider[providerKey] = existing.copy(
                    bestQuality = mergedQuality,
                    accessType = mergedAccess,
                    watchUrl = mergedUrl,
                    iconUrl = mergedIcon
                )
            }
        }

        return byProvider.values.sortedWith(
            compareByDescending<StreamingServiceOffer> { it.accessType.priority }
                .thenBy { providerPopularityRank(it.providerKey) }
                .thenByDescending { it.bestQuality.rank }
                .thenBy { it.providerName.lowercase(Locale.US) }
        )
    }

    private fun canonicalizeProvider(shortName: String, clearName: String): Pair<String, String> {
        val lowerName = clearName.lowercase(Locale.US)
        return when {
            shortName in NETFLIX_SHORT_NAMES || lowerName.startsWith("netflix") ->
                "netflix" to "Netflix"
            shortName in PRIME_SHORT_NAMES || lowerName.contains("amazon prime video") || lowerName == "prime video" ->
                "prime_video" to "Prime Video"
            shortName == "dnp" || lowerName == "disney plus" || lowerName == "disney+" ->
                "disney_plus" to "Disney+"
            shortName == "hsx" || lowerName.contains("hotstar") ->
                "hotstar" to clearName
            shortName == "atp" || lowerName == "apple tv plus" || lowerName == "apple tv+" ->
                "apple_tv_plus" to "Apple TV+"
            shortName in MAX_SHORT_NAMES || lowerName == "max" || lowerName == "hbo max" ->
                "max" to "Max"
            shortName == "hlu" || lowerName == "hulu" ->
                "hulu" to "Hulu"
            shortName == "pmp" || lowerName.startsWith("paramount plus") || lowerName.startsWith("paramount+") ->
                "paramount_plus" to "Paramount+"
            shortName == "pcp" || shortName == "pct" || lowerName.startsWith("peacock") ->
                "peacock" to "Peacock"
            shortName == "cru" || lowerName.contains("crunchyroll") ->
                "crunchyroll" to "Crunchyroll"
            else -> {
                val normalized = lowerName
                    .replace(" with ads", "")
                    .replace(" basic with ads", "")
                    .replace(" standard with ads", "")
                    .replace(Regex("[^a-z0-9]+"), "_")
                    .trim('_')
                    .ifBlank { shortName }
                val cleanDisplay = clearName
                    .replace(" Standard with Ads", "", ignoreCase = true)
                    .replace(" Basic with Ads", "", ignoreCase = true)
                    .replace(" with Ads", "", ignoreCase = true)
                    .trim()
                    .ifBlank { clearName }
                normalized to cleanDisplay
            }
        }
    }

    private fun providerPopularityRank(providerKey: String): Int = when (providerKey) {
        "netflix" -> 1
        "prime_video" -> 2
        "disney_plus" -> 3
        "hotstar" -> 4
        "max" -> 5
        "apple_tv_plus" -> 6
        "hulu" -> 7
        "paramount_plus" -> 8
        "peacock" -> 9
        "crunchyroll" -> 10
        else -> 50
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
                        genreObj.optString("shortName").uppercase(Locale.US)
                    }
                    if (label.isNotBlank()) genres.add(label)
                }
            }

            val fullPath = content.optString("fullPath").takeIf { it.isNotBlank() }
            val inlineOffers = parseOffersArray(node.optJSONArray("offers"), fullPath)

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
                    justWatchPath = fullPath,
                    homeStreamingOffers = inlineOffers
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

    private fun buildProviderIconUrl(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        if (raw.startsWith("http://") || raw.startsWith("https://")) return raw
        val resolved = raw
            .replace("{profile}", "s100")
            .replace("{format}", "png")
        val prefixed = if (resolved.startsWith("/")) "$IMAGE_BASE_URL$resolved" else "$IMAGE_BASE_URL/$resolved"
        return if (prefixed.endsWith(".png", ignoreCase = true) ||
            prefixed.endsWith(".webp", ignoreCase = true) ||
            prefixed.endsWith(".jpg", ignoreCase = true)
        ) {
            prefixed
        } else {
            "$prefixed.png"
        }
    }

    private fun executeGraphQl(payload: JSONObject): JSONObject {
        val body = payload.toString().toRequestBody(jsonMediaType)
        val request = Request.Builder()
            .url(GRAPHQL_ENDPOINT)
            .post(body)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) Watcher/1.0")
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
        private val PRIME_SHORT_NAMES = setOf("amp", "prv", "amz")
        private val MAX_SHORT_NAMES = setOf("mxx", "hbm", "hbo")

        private val RICH_TITLES_WITH_OFFERS_QUERY = """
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
                    offers(country: ${'$'}country, platform: WEB) {
                      monetizationType
                      presentationType
                      standardWebURL
                      package {
                        clearName
                        shortName
                        icon
                      }
                    }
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

        private val RICH_TITLES_QUERY = """
            query GetPopularTitlesRich(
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
