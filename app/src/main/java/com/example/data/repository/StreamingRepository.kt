package com.example.data.repository

import android.util.Log
import com.example.data.model.ContentSafetyFilter
import com.example.data.model.CountryAvailability
import com.example.data.model.GlobalAvailabilityReport
import com.example.data.model.LibraryServiceFilter
import com.example.data.model.MediaFilter
import com.example.data.model.NetflixCountryCatalog
import com.example.data.model.RottenTomatoesRating
import com.example.data.model.SeriesSeasonReport
import com.example.data.model.StreamingTitle
import com.example.data.remote.CatalogTitlesResult
import com.example.data.remote.JustWatchClient
import com.example.data.remote.RottenTomatoesClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "StreamingRepository"

class StreamingRepository(
    private val client: JustWatchClient = sharedJustWatchClient,
    private val rottenTomatoesClient: RottenTomatoesClient = sharedRottenTomatoesClient
) {
    private val availabilityCache = ConcurrentHashMap<String, GlobalAvailabilityReport>()
    private val seasonAvailabilityCache = ConcurrentHashMap<String, SeriesSeasonReport>()
    private val watchDurationCache = ConcurrentHashMap<String, Int>()

    suspend fun fetchTitleWatchDurationMinutes(
        titleId: String,
        mediaType: com.example.data.model.MediaType
    ): Int? {
        if (titleId.isBlank()) return null
        val key = "${titleId}_${mediaType.name}"
        watchDurationCache[key]?.let { return it }
        val duration = client.fetchTitleWatchDurationMinutes(
            nodeId = titleId,
            mediaType = mediaType
        )
        if (duration != null && duration > 0) {
            watchDurationCache[key] = duration
        }
        return duration
    }

    suspend fun getSeriesSeasonAvailability(
        title: StreamingTitle,
        countryCode: String,
        forceRefresh: Boolean = false
    ): SeriesSeasonReport {
        val key = "${title.id}_${countryCode.uppercase()}"
        if (!forceRefresh) {
            seasonAvailabilityCache[key]?.let { return it }
        }
        val report = client.fetchSeriesSeasonAvailability(
            nodeId = title.id,
            countryCode = countryCode,
            fallbackPath = title.justWatchPath
        )
        seasonAvailabilityCache[key] = report
        return report
    }

    suspend fun searchTitles(
        query: String,
        countryCode: String,
        filter: MediaFilter,
        genre: com.example.data.model.DiscoveryGenre = com.example.data.model.DiscoveryGenre.ALL,
        minImdbScore: Double? = null,
        serviceFilter: LibraryServiceFilter = LibraryServiceFilter.ALL,
        contentSafetyFilter: ContentSafetyFilter = ContentSafetyFilter.ALL
    ): List<StreamingTitle> = searchTitlesWithStats(
        query = query,
        countryCode = countryCode,
        filter = filter,
        genre = genre,
        minImdbScore = minImdbScore,
        serviceFilter = serviceFilter,
        contentSafetyFilter = contentSafetyFilter
    ).titles

    suspend fun searchTitlesWithStats(
        query: String,
        countryCode: String,
        filter: MediaFilter,
        genre: com.example.data.model.DiscoveryGenre = com.example.data.model.DiscoveryGenre.ALL,
        minImdbScore: Double? = null,
        serviceFilter: LibraryServiceFilter = LibraryServiceFilter.ALL,
        contentSafetyFilter: ContentSafetyFilter = ContentSafetyFilter.ALL
    ): CatalogTitlesResult {
        val result = client.searchTitlesWithStats(
            query = query,
            countryCode = countryCode,
            filter = filter,
            genre = genre,
            minImdbScore = minImdbScore,
            serviceFilter = serviceFilter,
            contentSafetyFilter = contentSafetyFilter
        )
        return result.copy(titles = result.titles.map { applyCachedRottenTomatoes(it) })
    }

    suspend fun discoverTitles(
        countryCode: String,
        filter: MediaFilter,
        genre: com.example.data.model.DiscoveryGenre = com.example.data.model.DiscoveryGenre.ALL,
        minImdbScore: Double? = null,
        serviceFilter: LibraryServiceFilter = LibraryServiceFilter.ALL,
        contentSafetyFilter: ContentSafetyFilter = ContentSafetyFilter.ALL
    ): List<StreamingTitle> = discoverTitlesWithStats(
        countryCode = countryCode,
        filter = filter,
        genre = genre,
        minImdbScore = minImdbScore,
        serviceFilter = serviceFilter,
        contentSafetyFilter = contentSafetyFilter
    ).titles

    suspend fun discoverTitlesWithStats(
        countryCode: String,
        filter: MediaFilter,
        genre: com.example.data.model.DiscoveryGenre = com.example.data.model.DiscoveryGenre.ALL,
        minImdbScore: Double? = null,
        serviceFilter: LibraryServiceFilter = LibraryServiceFilter.ALL,
        contentSafetyFilter: ContentSafetyFilter = ContentSafetyFilter.ALL
    ): CatalogTitlesResult {
        val result = client.discoverTitlesWithStats(
            countryCode = countryCode,
            filter = filter,
            genre = genre,
            minImdbScore = minImdbScore,
            serviceFilter = serviceFilter,
            contentSafetyFilter = contentSafetyFilter
        )
        return result.copy(titles = result.titles.map { applyCachedRottenTomatoes(it) })
    }

    suspend fun getCountryLibrary(
        countryCode: String,
        filter: MediaFilter,
        serviceFilter: LibraryServiceFilter = LibraryServiceFilter.ALL,
        contentSafetyFilter: ContentSafetyFilter = ContentSafetyFilter.ALL
    ): List<StreamingTitle> {
        return client.getLibraryTitles(
            countryCode = countryCode,
            filter = filter,
            serviceFilter = serviceFilter,
            contentSafetyFilter = contentSafetyFilter
        ).map { applyCachedRottenTomatoes(it) }
    }

    fun applyCachedRottenTomatoes(title: StreamingTitle): StreamingTitle {
        val cached = rottenTomatoesClient.getCachedRating(
            title = title.title,
            releaseYear = title.releaseYear,
            mediaType = title.mediaType
        ) ?: return title
        return title.withRottenTomatoes(cached)
    }

    suspend fun fetchRottenTomatoesRating(
        title: StreamingTitle,
        includeDeepScorecard: Boolean = false
    ): RottenTomatoesRating? {
        return rottenTomatoesClient.fetchRating(
            title = title.title,
            releaseYear = title.releaseYear,
            mediaType = title.mediaType,
            includeDeepScorecard = includeDeepScorecard
        )
    }

    fun scanGlobalStreamingAvailability(
        title: StreamingTitle,
        forceRefresh: Boolean = false
    ): Flow<GlobalAvailabilityReport> = flow {
        if (!forceRefresh) {
            availabilityCache[title.id]?.let { cached ->
                emit(cached)
                return@flow
            }
        }

        val allCountries = NetflixCountryCatalog.allCountries
        val batches = allCountries.chunked(12)
        val accumulated = mutableListOf<CountryAvailability>()

        emit(
            GlobalAvailabilityReport(
                titleId = title.id,
                countries = emptyList(),
                totalScanned = 0,
                totalTarget = allCountries.size,
                isComplete = false
            )
        )

        var failureCount = 0
        var lastError: Throwable? = null

        coroutineScope {
            val deferredBatches = batches.map { batch ->
                async {
                    try {
                        batch to Result.success(
                            client.checkGlobalStreamingBatch(
                                nodeId = title.id,
                                countries = batch,
                                fallbackPath = title.justWatchPath
                            )
                        )
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        Log.w(TAG, "Batch availability check failed for ${batch.map { it.code }}", e)
                        batch to Result.failure(e)
                    }
                }
            }

            for (deferred in deferredBatches) {
                val (_, result) = deferred.await()
                result.onSuccess { batchResults ->
                    accumulated.addAll(batchResults)
                    emit(
                        GlobalAvailabilityReport(
                            titleId = title.id,
                            countries = accumulated.toList(),
                            totalScanned = accumulated.size,
                            totalTarget = allCountries.size,
                            isComplete = false
                        )
                    )
                }.onFailure { err ->
                    failureCount++
                    lastError = err
                }
            }
        }

        val terminalError = lastError
        if (accumulated.isEmpty() && terminalError != null) {
            throw terminalError
        }

        val finalReport = GlobalAvailabilityReport(
            titleId = title.id,
            countries = accumulated.toList(),
            totalScanned = accumulated.size,
            totalTarget = allCountries.size,
            isComplete = true
        )

        if (failureCount == 0) {
            availabilityCache[title.id] = finalReport
        }

        emit(finalReport)
    }

    /** Backwards-compatible alias for watchlist background checks and callers. */
    fun scanGlobalNetflixAvailability(
        title: StreamingTitle,
        forceRefresh: Boolean = false
    ): Flow<GlobalAvailabilityReport> = scanGlobalStreamingAvailability(title, forceRefresh)

    companion object {
        val sharedJustWatchClient: JustWatchClient by lazy { JustWatchClient() }
        val sharedRottenTomatoesClient: RottenTomatoesClient by lazy { RottenTomatoesClient() }
        val shared: StreamingRepository by lazy { StreamingRepository() }
    }
}
