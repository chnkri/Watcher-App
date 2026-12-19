package com.example.data.remote

import android.util.Log
import com.example.data.model.ContentSafetyFilter
import com.example.data.model.CountryAvailability
import com.example.data.model.DiscoveryGenre
import com.example.data.model.LibraryServiceFilter
import com.example.data.model.MediaFilter
import com.example.data.model.MediaType
import com.example.data.model.NetflixCountry
import com.example.data.model.OfferAccessType
import com.example.data.model.SeasonStreamingInfo
import com.example.data.model.SeriesSeasonReport
import com.example.data.model.StreamingServiceOffer
import com.example.data.model.StreamingTitle
import com.example.data.model.TitleMaturityClassifier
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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

private const val TAG = "JustWatchClient"
private const val GRAPHQL_ENDPOINT = "https://apis.justwatch.com/graphql"
private const val IMAGE_BASE_URL = "https://images.justwatch.com"
private const val JUSTWATCH_WEB_BASE = "https://www.justwatch.com"

data class CatalogTitlesResult(
    val titles: List<StreamingTitle>,
    val hidden18PlusCount: Int = 0
)

class JustWatchClient(
    private val httpClient: OkHttpClient = defaultOkHttpClient()
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    private val countryPackagesCache = ConcurrentHashMap<String, List<Pair<String, String>>>()

    suspend fun searchTitles(
        query: String,
        countryCode: String,
        filter: MediaFilter,
        genre: DiscoveryGenre = DiscoveryGenre.ALL,
        minImdbScore: Double? = null,
        serviceFilter: LibraryServiceFilter = LibraryServiceFilter.ALL,
        contentSafetyFilter: ContentSafetyFilter = ContentSafetyFilter.ALL,
        limit: Int = 24
    ): List<StreamingTitle> = searchTitlesWithStats(
        query = query,
        countryCode = countryCode,
        filter = filter,
        genre = genre,
        minImdbScore = minImdbScore,
        serviceFilter = serviceFilter,
        contentSafetyFilter = contentSafetyFilter,
        limit = limit
    ).titles

    suspend fun searchTitlesWithStats(
        query: String,
        countryCode: String,
        filter: MediaFilter,
        genre: DiscoveryGenre = DiscoveryGenre.ALL,
        minImdbScore: Double? = null,
        serviceFilter: LibraryServiceFilter = LibraryServiceFilter.ALL,
        contentSafetyFilter: ContentSafetyFilter = ContentSafetyFilter.ALL,
        limit: Int = 24
    ): CatalogTitlesResult = withContext(Dispatchers.IO) {
        val normalizedCountry = countryCode.uppercase(Locale.US)
        val hasClientRefinement = minImdbScore != null ||
            genre != DiscoveryGenre.ALL ||
            contentSafetyFilter != ContentSafetyFilter.ALL
        val fetchLimit = when {
            contentSafetyFilter == ContentSafetyFilter.ONLY_18_PLUS -> maxOf(limit, 96)
            hasClientRefinement -> maxOf(limit, 72)
            else -> limit
        }
        val resolvedPackages = if (serviceFilter != LibraryServiceFilter.ALL) {
            resolvePackageCodes(normalizedCountry, serviceFilter)
        } else {
            emptyList()
        }

        val filterObj = buildTitleFilterJson(
            searchQuery = query.trim().takeIf { it.isNotBlank() },
            filter = filter,
            genre = genre,
            minImdbScore = minImdbScore,
            packageCodes = resolvedPackages,
            includeStreamingDefaultMonetization = query.isBlank() && resolvedPackages.isEmpty()
        )

        val (rawResults, serverFilteredByGenre) = fetchPopularTitlesWithFilterFallback(
            countryCode = normalizedCountry,
            limit = fetchLimit,
            filterJson = filterObj
        )
        applyDiscoveryPostFiltersWithStats(
            titles = rawResults,
            genre = genre,
            minImdbScore = minImdbScore,
            contentSafetyFilter = contentSafetyFilter,
            limit = limit,
            sortByImdbWhenFiltered = query.isBlank(),
            serverFilteredByGenre = serverFilteredByGenre
        )
    }

    suspend fun discoverTitles(
        countryCode: String,
        filter: MediaFilter,
        genre: DiscoveryGenre = DiscoveryGenre.ALL,
        minImdbScore: Double? = null,
        serviceFilter: LibraryServiceFilter = LibraryServiceFilter.ALL,
        contentSafetyFilter: ContentSafetyFilter = ContentSafetyFilter.ALL,
        limit: Int = 24
    ): List<StreamingTitle> = discoverTitlesWithStats(
        countryCode = countryCode,
        filter = filter,
        genre = genre,
        minImdbScore = minImdbScore,
        serviceFilter = serviceFilter,
        contentSafetyFilter = contentSafetyFilter,
        limit = limit
    ).titles

    suspend fun discoverTitlesWithStats(
        countryCode: String,
        filter: MediaFilter,
        genre: DiscoveryGenre = DiscoveryGenre.ALL,
        minImdbScore: Double? = null,
        serviceFilter: LibraryServiceFilter = LibraryServiceFilter.ALL,
        contentSafetyFilter: ContentSafetyFilter = ContentSafetyFilter.ALL,
        limit: Int = 24
    ): CatalogTitlesResult = withContext(Dispatchers.IO) {
        val normalizedCountry = countryCode.uppercase(Locale.US)
        val hasRatingFilter = minImdbScore != null
        val hasClientRefinement = hasRatingFilter ||
            genre != DiscoveryGenre.ALL ||
            contentSafetyFilter != ContentSafetyFilter.ALL
        val fetchLimit = when {
            contentSafetyFilter == ContentSafetyFilter.ONLY_18_PLUS -> maxOf(limit, 96)
            hasClientRefinement -> maxOf(limit, 72)
            else -> limit
        }
        val resolvedPackages = if (serviceFilter != LibraryServiceFilter.ALL) {
            resolvePackageCodes(normalizedCountry, serviceFilter)
        } else {
            emptyList()
        }

        val filterObj = buildTitleFilterJson(
            searchQuery = null,
            filter = filter,
            genre = genre,
            minImdbScore = minImdbScore,
            packageCodes = resolvedPackages,
            includeStreamingDefaultMonetization = resolvedPackages.isEmpty()
        )

        val (rawResults, serverFilteredByGenre) = fetchPopularTitlesWithFilterFallback(
            countryCode = normalizedCountry,
            limit = fetchLimit,
            filterJson = filterObj
        )
        applyDiscoveryPostFiltersWithStats(
            titles = rawResults,
            genre = genre,
            minImdbScore = minImdbScore,
            contentSafetyFilter = contentSafetyFilter,
            limit = limit,
            sortByImdbWhenFiltered = hasRatingFilter,
            serverFilteredByGenre = serverFilteredByGenre
        )
    }

    suspend fun getLibraryTitles(
        countryCode: String,
        filter: MediaFilter,
        serviceFilter: LibraryServiceFilter = LibraryServiceFilter.ALL,
        contentSafetyFilter: ContentSafetyFilter = ContentSafetyFilter.ALL,
        limit: Int = 24
    ): List<StreamingTitle> = discoverTitles(
        countryCode = countryCode,
        filter = filter,
        genre = DiscoveryGenre.ALL,
        minImdbScore = null,
        serviceFilter = serviceFilter,
        contentSafetyFilter = contentSafetyFilter,
        limit = limit
    )

    suspend fun fetchTitleWatchDurationMinutes(
        nodeId: String,
        mediaType: MediaType
    ): Int? = withContext(Dispatchers.IO) {
        if (nodeId.isBlank()) return@withContext null
        try {
            val isSeries = mediaType == MediaType.SERIES
            val query = if (isSeries) {
                """
                query GetShowWatchDuration(${'$'}nodeId: ID!) {
                  node(id: ${'$'}nodeId) {
                    ... on Show {
                      content(country: US, language: en) {
                        runtime
                      }
                      seasons {
                        totalEpisodeCount
                      }
                    }
                  }
                }
                """.trimIndent()
            } else {
                """
                query GetMovieRuntime(${'$'}nodeId: ID!) {
                  node(id: ${'$'}nodeId) {
                    ... on Movie {
                      content(country: US, language: en) {
                        runtime
                      }
                    }
                  }
                }
                """.trimIndent()
            }
            val payload = JSONObject().apply {
                put("operationName", if (isSeries) "GetShowWatchDuration" else "GetMovieRuntime")
                put("variables", JSONObject().put("nodeId", nodeId))
                put("query", query)
            }
            val response = executeGraphQl(payload)
            val node = response.optJSONObject("data")?.optJSONObject("node") ?: return@withContext null
            val contentRuntime = node
                .optJSONObject("content")
                ?.optInt("runtime", 0)
                ?.takeIf { it > 0 }

            if (!isSeries) {
                return@withContext contentRuntime?.takeIf { it in 15..600 }
            }

            val episodeRuntime = contentRuntime?.takeIf { it in 10..180 } ?: 45
            val seasonsArray = node.optJSONArray("seasons")
            if (seasonsArray != null && seasonsArray.length() > 0) {
                var totalEpisodes = 0
                for (i in 0 until seasonsArray.length()) {
                    val seasonObj = seasonsArray.optJSONObject(i)
                    val epCount = seasonObj?.optInt("totalEpisodeCount", 0)?.takeIf { it in 1..200 }
                        ?: seasonObj?.optJSONObject("content")?.optInt("episodeCount", 0)?.takeIf { it in 1..200 }
                        ?: 8
                    totalEpisodes += epCount
                }
                if (totalEpisodes > 0) {
                    return@withContext (totalEpisodes * episodeRuntime).coerceIn(20, 60_000)
                }
            }

            if (contentRuntime != null && contentRuntime in 10..180) {
                (contentRuntime * 10).coerceIn(20, 60_000)
            } else {
                null
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Unable to fetch watch duration for $nodeId", e)
            null
        }
    }


    private fun buildTitleFilterJson(
        searchQuery: String?,
        filter: MediaFilter,
        genre: DiscoveryGenre,
        minImdbScore: Double?,
        packageCodes: List<String>,
        includeStreamingDefaultMonetization: Boolean
    ): JSONObject = JSONObject().apply {
        if (!searchQuery.isNullOrBlank()) {
            put("searchQuery", searchQuery)
        }
        if (packageCodes.isNotEmpty()) {
            val packagesArray = JSONArray()
            packageCodes.forEach { packagesArray.put(it) }
            put("packages", packagesArray)
            put("monetizationTypes", JSONArray().put("FLATRATE").put("FREE").put("ADS"))
        } else if (includeStreamingDefaultMonetization) {
            put("monetizationTypes", JSONArray().put("FLATRATE").put("FREE").put("ADS"))
        }
        genre.justWatchCode?.let { code ->
            put("genres", JSONArray().put(code))
        }
        if (minImdbScore != null && minImdbScore > 0.0) {
            put(
                "imdbScore",
                JSONObject().apply {
                    put("min", minImdbScore)
                }
            )
        }
        when (filter) {
            MediaFilter.MOVIES -> put("objectTypes", JSONArray().put("MOVIE"))
            MediaFilter.SERIES -> put("objectTypes", JSONArray().put("SHOW"))
            MediaFilter.ALL -> Unit
        }
    }

    private fun applyDiscoveryPostFiltersWithStats(
        titles: List<StreamingTitle>,
        genre: DiscoveryGenre,
        minImdbScore: Double?,
        contentSafetyFilter: ContentSafetyFilter,
        limit: Int,
        sortByImdbWhenFiltered: Boolean,
        serverFilteredByGenre: Boolean = false
    ): CatalogTitlesResult {
        var result = titles
        if (genre != DiscoveryGenre.ALL) {
            val hasGenreMetadata = result.any { it.genres.isNotEmpty() }
            if (hasGenreMetadata) {
                val matched = result.filter { title ->
                    title.genres.isEmpty() || genre.matchesGenres(title.genres)
                }
                if (matched.isNotEmpty()) {
                    result = matched
                } else if (!serverFilteredByGenre) {
                    result = emptyList()
                }
            }
        }
        if (minImdbScore != null) {
            result = result.filter { title ->
                val score = title.imdbScore ?: return@filter false
                score + 0.001 >= minImdbScore
            }
            if (sortByImdbWhenFiltered) {
                result = result.sortedWith(
                    compareByDescending<StreamingTitle> { it.imdbScore ?: 0.0 }
                        .thenByDescending { it.imdbVotes ?: 0 }
                )
            }
        }
        var hidden18PlusCount = 0
        if (contentSafetyFilter == ContentSafetyFilter.HIDE_18_PLUS) {
            hidden18PlusCount = result.count { TitleMaturityClassifier.is18PlusOrAdult(it) }
            result = result.filterNot { TitleMaturityClassifier.is18PlusOrAdult(it) }
        } else if (contentSafetyFilter == ContentSafetyFilter.ONLY_18_PLUS) {
            result = result.filter { TitleMaturityClassifier.is18PlusOrAdult(it) }
        }
        return CatalogTitlesResult(
            titles = result.take(limit),
            hidden18PlusCount = hidden18PlusCount
        )
    }

    private fun resolvePackageCodes(
        countryCode: String,
        serviceFilter: LibraryServiceFilter
    ): List<String> {
        if (serviceFilter == LibraryServiceFilter.ALL) return emptyList()
        val livePackages = getCountryPackagesCached(countryCode)
        if (livePackages.isNotEmpty()) {
            val matched = livePackages.filter { (shortName, clearName) ->
                val lowerShort = shortName.lowercase(Locale.US)
                val lowerClear = clearName.lowercase(Locale.US)
                lowerShort in serviceFilter.packageCodes ||
                    serviceFilter.matchTerms.any { term -> lowerClear.contains(term) }
            }.map { it.first }.distinct()
            if (matched.isNotEmpty()) {
                return matched
            }
        }
        return serviceFilter.packageCodes
    }

    private fun getCountryPackagesCached(countryCode: String): List<Pair<String, String>> {
        val code = countryCode.uppercase(Locale.US)
        countryPackagesCache[code]?.let { return it }
        return try {
            val payload = JSONObject().apply {
                put("operationName", "GetPackages")
                put(
                    "variables",
                    JSONObject().apply {
                        put("country", code)
                    }
                )
                put("query", COUNTRY_PACKAGES_QUERY)
            }
            val response = executeGraphQl(payload)
            val arr = response.optJSONObject("data")?.optJSONArray("packages")
            if (arr == null || arr.length() == 0) return emptyList()
            val parsed = ArrayList<Pair<String, String>>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val shortName = obj.optString("shortName").trim().lowercase(Locale.US)
                val clearName = obj.optString("clearName").trim()
                if (shortName.isNotBlank() && clearName.isNotBlank()) {
                    parsed.add(shortName to clearName)
                }
            }
            if (parsed.isNotEmpty()) {
                countryPackagesCache[code] = parsed
            }
            parsed
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Unable to resolve live JustWatch packages for $code", e)
            emptyList()
        }
    }

    private fun fetchPopularTitlesWithFilterFallback(
        countryCode: String,
        limit: Int,
        filterJson: JSONObject
    ): Pair<List<StreamingTitle>, Boolean> {
        val requestedGenre = filterJson.has("genres")
        val initial = try {
            fetchPopularTitles(
                countryCode = countryCode,
                limit = limit,
                filterJson = filterJson
            )
        } catch (e: IOException) {
            return retryPopularTitlesAfterFailure(
                countryCode = countryCode,
                limit = limit,
                originalFilter = filterJson,
                originalError = e
            )
        }

        if (initial.isNotEmpty()) {
            return initial to requestedGenre
        }

        // Server returned 200 OK with 0 titles — progressively relax overly restrictive filters.
        val relaxed = JSONObject(filterJson.toString())
        if (relaxed.has("monetizationTypes") && !relaxed.has("packages")) {
            relaxed.remove("monetizationTypes")
            val withoutMonetization = runCatching {
                fetchPopularTitles(countryCode, maxOf(limit, 80), relaxed)
            }.getOrDefault(emptyList())
            if (withoutMonetization.isNotEmpty()) {
                return withoutMonetization to relaxed.has("genres")
            }
        }

        if (relaxed.has("imdbScore")) {
            relaxed.remove("imdbScore")
            val withoutScore = runCatching {
                fetchPopularTitles(countryCode, maxOf(limit, 90), relaxed)
            }.getOrDefault(emptyList())
            if (withoutScore.isNotEmpty()) {
                return withoutScore to relaxed.has("genres")
            }
        }

        if (relaxed.has("genres")) {
            relaxed.remove("genres")
            val withoutGenre = runCatching {
                fetchPopularTitles(countryCode, maxOf(limit, 100), relaxed)
            }.getOrDefault(emptyList())
            if (withoutGenre.isNotEmpty()) {
                return withoutGenre to false
            }
        }

        return emptyList<StreamingTitle>() to false
    }

    private fun retryPopularTitlesAfterFailure(
        countryCode: String,
        limit: Int,
        originalFilter: JSONObject,
        originalError: IOException
    ): Pair<List<StreamingTitle>, Boolean> {
        var currentFilter = JSONObject(originalFilter.toString())
        if (currentFilter.has("imdbScore")) {
            Log.w(TAG, "Popular titles query with imdbScore failed; retrying with client-side rating filter", originalError)
            currentFilter.remove("imdbScore")
            try {
                val res = fetchPopularTitles(
                    countryCode = countryCode,
                    limit = maxOf(limit, 80),
                    filterJson = currentFilter
                )
                if (res.isNotEmpty() || !currentFilter.has("genres")) {
                    return res to currentFilter.has("genres")
                }
            } catch (retryError: IOException) {
                if (!currentFilter.has("genres")) throw retryError
            }
        }
        if (currentFilter.has("genres")) {
            Log.w(TAG, "Popular titles query with genres failed; retrying without genres filter", originalError)
            currentFilter = JSONObject(currentFilter.toString()).apply { remove("genres") }
            val res = fetchPopularTitles(
                countryCode = countryCode,
                limit = maxOf(limit, 100),
                filterJson = currentFilter
            )
            return res to false
        }
        throw originalError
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
        val parsed = parseTitleEdges(response, countryCode)
        if (parsed != null) return parsed

        // Fallback to rich query without package icon/offers if GraphQL schema varies
        Log.w(TAG, "Rich titles+offers query returned no data; retrying without inline offers")
        val richPayload = JSONObject().apply {
            put("operationName", "GetPopularTitlesRich")
            put("variables", variables)
            put("query", RICH_TITLES_QUERY)
        }
        val richResponse = executeGraphQl(richPayload)
        val richParsed = parseTitleEdges(richResponse, countryCode)
        if (richParsed != null) return richParsed

        // Final fallback to minimal guaranteed fields
        Log.w(TAG, "Rich title query returned no data; retrying with minimal core fields")
        val minimalPayload = JSONObject().apply {
            put("operationName", "GetPopularTitlesMinimal")
            put("variables", variables)
            put("query", MINIMAL_TITLES_QUERY)
        }
        val fallbackResponse = executeGraphQl(minimalPayload)
        return parseTitleEdges(fallbackResponse, countryCode)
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

    suspend fun fetchSeriesSeasonAvailability(
        nodeId: String,
        countryCode: String,
        fallbackPath: String?
    ): SeriesSeasonReport = withContext(Dispatchers.IO) {
        val normalizedCountry = countryCode.uppercase(Locale.US)

        // Tier 1: Full season query with totalEpisodeCount on Season, title, and provider icon
        try {
            val primaryResponse = executeShowSeasonsQuery(
                nodeId = nodeId,
                countryCode = normalizedCountry,
                includeIcon = true,
                includeTitle = true,
                includeEpisodeCount = true
            )
            val primarySeasons = parseShowSeasons(primaryResponse, fallbackPath, normalizedCountry)
            if (primarySeasons != null) {
                return@withContext SeriesSeasonReport(
                    titleId = nodeId,
                    countryCode = normalizedCountry,
                    seasons = primarySeasons
                )
            }
            Log.w(
                TAG,
                "Tier 1 show seasons query failed (${extractGraphQlError(primaryResponse) ?: "null seasons"}); trying Tier 2"
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: java.net.SocketTimeoutException) {
            throw e
        } catch (e: java.net.UnknownHostException) {
            throw e
        } catch (e: java.net.ConnectException) {
            throw e
        } catch (e: IOException) {
            Log.w(TAG, "Tier 1 show seasons query threw IOException; trying Tier 2", e)
        }

        // Tier 2: Keep totalEpisodeCount, drop optional icon & season title fields
        try {
            val secondaryResponse = executeShowSeasonsQuery(
                nodeId = nodeId,
                countryCode = normalizedCountry,
                includeIcon = false,
                includeTitle = false,
                includeEpisodeCount = true
            )
            val secondarySeasons = parseShowSeasons(secondaryResponse, fallbackPath, normalizedCountry)
            if (secondarySeasons != null) {
                return@withContext SeriesSeasonReport(
                    titleId = nodeId,
                    countryCode = normalizedCountry,
                    seasons = secondarySeasons
                )
            }
            Log.w(
                TAG,
                "Tier 2 show seasons query failed (${extractGraphQlError(secondaryResponse) ?: "null seasons"}); trying minimal Tier 3"
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: java.net.SocketTimeoutException) {
            throw e
        } catch (e: java.net.UnknownHostException) {
            throw e
        } catch (e: java.net.ConnectException) {
            throw e
        } catch (e: IOException) {
            Log.w(TAG, "Tier 2 show seasons query threw IOException; trying minimal Tier 3", e)
        }

        // Tier 3: Guaranteed minimal core query without episode count or optional fields
        val minimalResponse = executeShowSeasonsQuery(
            nodeId = nodeId,
            countryCode = normalizedCountry,
            includeIcon = false,
            includeTitle = false,
            includeEpisodeCount = false
        )
        val minimalSeasons = parseShowSeasons(minimalResponse, fallbackPath, normalizedCountry)
            ?: throw IOException(extractGraphQlError(minimalResponse) ?: "Season availability unavailable for this series.")

        SeriesSeasonReport(
            titleId = nodeId,
            countryCode = normalizedCountry,
            seasons = minimalSeasons
        )
    }

    private fun executeShowSeasonsQuery(
        nodeId: String,
        countryCode: String,
        includeIcon: Boolean,
        includeTitle: Boolean,
        includeEpisodeCount: Boolean
    ): JSONObject {
        val packageFields = if (includeIcon) {
            "clearName\nshortName\nicon"
        } else {
            "clearName\nshortName"
        }
        val seasonContentFields = if (includeTitle) {
            "seasonNumber\ntitle\noriginalReleaseYear"
        } else {
            "seasonNumber\noriginalReleaseYear"
        }
        val episodeCountLine = if (includeEpisodeCount) "totalEpisodeCount" else ""

        val query = """
            query GetShowSeasons(
              ${'$'}nodeId: ID!,
              ${'$'}country: Country!,
              ${'$'}language: Language!
            ) {
              node(id: ${'$'}nodeId) {
                ... on Show {
                  seasons {
                    id
                    $episodeCountLine
                    content(country: ${'$'}country, language: ${'$'}language) {
                      $seasonContentFields
                    }
                    offers(country: ${'$'}country, platform: WEB) {
                      monetizationType
                      presentationType
                      standardWebURL
                      package {
                        $packageFields
                      }
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val variables = JSONObject().apply {
            put("nodeId", nodeId)
            put("country", countryCode)
            put("language", "en")
        }
        val payload = JSONObject().apply {
            put("operationName", "GetShowSeasons")
            put("variables", variables)
            put("query", query)
        }
        return executeGraphQl(payload)
    }

    internal fun parseShowSeasons(
        response: JSONObject,
        fallbackPath: String?,
        countryCode: String
    ): List<SeasonStreamingInfo>? {
        val seasonsArray = response
            .optJSONObject("data")
            ?.optJSONObject("node")
            ?.optJSONArray("seasons")
            ?: return null

        val parsed = ArrayList<SeasonStreamingInfo>(seasonsArray.length())
        for (i in 0 until seasonsArray.length()) {
            val seasonObj = seasonsArray.optJSONObject(i) ?: continue
            val content = seasonObj.optJSONObject("content")
            val seasonNumber = content?.optInt("seasonNumber", i + 1)?.takeIf { it > 0 } ?: (i + 1)
            val seasonTitle = content?.optNonBlankString("title")
            val releaseYear = content?.optInt("originalReleaseYear", 0)?.takeIf { it > 1900 }
            val episodeCount = seasonObj.optInt("totalEpisodeCount", 0).takeIf { it > 0 }
                ?: seasonObj.optInt("episodeCount", 0).takeIf { it > 0 }
                ?: content?.optInt("episodeCount", 0)?.takeIf { it > 0 }
            val offers = parseOffersArray(seasonObj.optJSONArray("offers"), fallbackPath, countryCode)

            parsed.add(
                SeasonStreamingInfo(
                    seasonNumber = seasonNumber,
                    title = seasonTitle,
                    releaseYear = releaseYear,
                    episodeCount = episodeCount,
                    offers = offers
                )
            )
        }
        return parsed.sortedBy { it.seasonNumber }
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
        val parsedOffers = parseOffersArray(offers, fallbackPath, country.code)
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
        fallbackPath: String?,
        countryCode: String = ""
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

            val rawUrl = offer.optNonBlankString("standardWebURL").orEmpty()
            val resolvedUrl = rawUrl.takeIf { it.startsWith("http") } ?: fallbackUrl
            val iconUrl = buildProviderIconUrl(pkg.optNonBlankString("icon"))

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

        // In India, reflect telecom OTT bundles (Airtel Xstream Play Premium & Tata Play Binge)
        // whenever a title streams on one of their included Indian OTT partner platforms.
        if (countryCode.equals("IN", ignoreCase = true) && byProvider.isNotEmpty()) {
            if (!byProvider.containsKey("airtel_xstream")) {
                val airtelPartner = byProvider.values.firstOrNull { offer ->
                    offer.providerKey in AIRTEL_XSTREAM_PARTNER_KEYS
                }
                if (airtelPartner != null) {
                    byProvider["airtel_xstream"] = StreamingServiceOffer(
                        providerKey = "airtel_xstream",
                        providerName = "Airtel Xstream",
                        providerShortName = "axp",
                        iconUrl = airtelPartner.iconUrl,
                        accessType = OfferAccessType.SUBSCRIPTION,
                        bestQuality = airtelPartner.bestQuality,
                        watchUrl = airtelPartner.watchUrl
                    )
                }
            }
            if (!byProvider.containsKey("tata_play_binge")) {
                val tataPartner = byProvider.values.firstOrNull { offer ->
                    offer.providerKey in TATA_PLAY_BINGE_PARTNER_KEYS
                }
                if (tataPartner != null) {
                    byProvider["tata_play_binge"] = StreamingServiceOffer(
                        providerKey = "tata_play_binge",
                        providerName = "Tata Play Binge",
                        providerShortName = "tpl",
                        iconUrl = tataPartner.iconUrl,
                        accessType = OfferAccessType.SUBSCRIPTION,
                        bestQuality = tataPartner.bestQuality,
                        watchUrl = tataPartner.watchUrl
                    )
                }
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
            shortName == "jhs" || lowerName.contains("jiohotstar") || lowerName.contains("jio hotstar") ->
                "jiohotstar" to "JioHotstar"
            shortName == "jio" || lowerName.contains("jiocinema") || lowerName.contains("jio cinema") ->
                "jiocinema" to "JioCinema"
            shortName == "hsx" || shortName == "hot" || lowerName.contains("hotstar") ->
                "hotstar" to clearName
            shortName in AIRTEL_SHORT_NAMES || lowerName.contains("airtel") || lowerName.contains("xstream") ->
                "airtel_xstream" to "Airtel Xstream"
            shortName in TATA_PLAY_SHORT_NAMES || lowerName.contains("tata play") || lowerName.contains("tata sky") ->
                "tata_play_binge" to "Tata Play Binge"
            shortName == "sny" || lowerName.contains("sonyliv") || lowerName.contains("sony liv") ->
                "sonyliv" to "SonyLIV"
            shortName == "z5" || lowerName.contains("zee5") || lowerName == "zee 5" ->
                "zee5" to "ZEE5"
            shortName == "lgp" || lowerName.contains("lionsgate") ->
                "lionsgate_play" to "Lionsgate Play"
            shortName == "snx" || lowerName.contains("sun nxt") ->
                "sun_nxt" to "Sun NXT"
            shortName == "hoi" || lowerName.contains("hoichoi") ->
                "hoichoi" to "Hoichoi"
            shortName == "aha" || lowerName == "aha" || lowerName.startsWith("aha ") ->
                "aha" to "Aha"
            shortName == "ern" || lowerName.contains("eros now") ->
                "eros_now" to "Eros Now"
            shortName == "shm" || lowerName.contains("shemaroo") ->
                "shemaroome" to "ShemarooMe"
            lowerName.contains("mx player") ->
                "mx_player" to "MX Player"
            lowerName.contains("chaupal") ->
                "chaupal" to "Chaupal"
            lowerName.contains("manorama") ->
                "manoramamax" to "ManoramaMAX"
            lowerName.contains("epic on") ->
                "epicon" to "Epic On"
            lowerName.contains("docubay") ->
                "docubay" to "DocuBay"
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
        "jiohotstar" -> 3
        "hotstar" -> 4
        "jiocinema" -> 5
        "disney_plus" -> 6
        "airtel_xstream" -> 7
        "tata_play_binge" -> 8
        "max" -> 9
        "apple_tv_plus" -> 10
        "sonyliv" -> 11
        "zee5" -> 12
        "lionsgate_play" -> 13
        "hulu" -> 14
        "paramount_plus" -> 15
        "peacock" -> 16
        "crunchyroll" -> 17
        "sun_nxt", "aha", "hoichoi", "mx_player" -> 20
        else -> 50
    }

    private fun parseTitleEdges(response: JSONObject, countryCode: String = ""): List<StreamingTitle>? {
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

            val fullPath = content.optNonBlankString("fullPath")
            val ageCertification = content.optNonBlankString("ageCertification")
            val inlineOffers = parseOffersArray(node.optJSONArray("offers"), fullPath, countryCode)

            results.add(
                StreamingTitle(
                    id = id,
                    title = title,
                    mediaType = MediaType.fromApi(node.optString("objectType")),
                    releaseYear = releaseYear,
                    posterUrl = buildPosterUrl(content.optNonBlankString("posterUrl")),
                    shortDescription = content.optNonBlankString("shortDescription"),
                    imdbScore = imdbScore,
                    imdbVotes = imdbVotes,
                    runtimeMinutes = runtime,
                    genres = genres.distinct().take(3),
                    justWatchPath = fullPath,
                    homeStreamingOffers = inlineOffers,
                    ageCertification = ageCertification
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
        return errors.optJSONObject(0)?.optNonBlankString("message")
    }

    private fun JSONObject.optNonBlankString(key: String): String? {
        if (isNull(key)) return null
        val value = optString(key).trim()
        return value.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
    }

    companion object {
        private val STREAMING_MONETIZATION_TYPES = setOf("FLATRATE", "ADS", "FREE")
        private val NETFLIX_SHORT_NAMES = setOf("nfx", "nfa", "nfk", "nf")
        private val PRIME_SHORT_NAMES = setOf("amp", "prv", "amz")
        private val MAX_SHORT_NAMES = setOf("mxx", "hbm", "hbo")
        private val AIRTEL_SHORT_NAMES = setOf("axp", "axt", "air")
        private val TATA_PLAY_SHORT_NAMES = setOf("tpl", "tpb", "tsb", "tpy")

        private val AIRTEL_XSTREAM_PARTNER_KEYS = setOf(
            "sonyliv", "zee5", "lionsgate_play", "hoichoi", "sun_nxt", "aha",
            "eros_now", "shemaroome", "chaupal", "epicon", "docubay", "manoramamax", "mx_player"
        )
        private val TATA_PLAY_BINGE_PARTNER_KEYS = setOf(
            "jiohotstar", "jiocinema", "hotstar", "sonyliv", "zee5", "lionsgate_play",
            "apple_tv_plus", "sun_nxt", "aha", "hoichoi", "shemaroome", "chaupal", "mx_player"
        )

        private val COUNTRY_PACKAGES_QUERY = """
            query GetPackages(${'$'}country: Country!) {
              packages(country: ${'$'}country, platform: WEB) {
                shortName
                clearName
              }
            }
        """.trimIndent()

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
                      ageCertification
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
                      ageCertification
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

        fun defaultOkHttpClient(): OkHttpClient = NetworkClients.justWatchClient
    }
}
