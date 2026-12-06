package com.example.data.model

enum class MediaType(val apiValue: String) {
    MOVIE("MOVIE"),
    SERIES("SHOW");

    companion object {
        fun fromApi(raw: String?): MediaType =
            if (raw.equals("SHOW", ignoreCase = true) || raw.equals("TV", ignoreCase = true)) {
                SERIES
            } else {
                MOVIE
            }
    }
}

enum class MediaFilter {
    ALL,
    MOVIES,
    SERIES
}

enum class VideoQuality(val label: String, val rank: Int) {
    UHD_4K("4K UHD", 3),
    HD("HD", 2),
    SD("SD", 1);

    companion object {
        fun fromApi(raw: String?): VideoQuality {
            val normalized = raw.orEmpty().uppercase()
            return when {
                normalized.contains("4K") || normalized.contains("UHD") -> UHD_4K
                normalized.contains("HD") || normalized.contains("BLURAY") -> HD
                else -> SD
            }
        }
    }
}

enum class NetflixTier {
    STANDARD,
    WITH_ADS,
    KIDS
}

data class RottenTomatoesRating(
    val tomatometerPercent: Int?,
    val audiencePercent: Int? = null,
    val isCertifiedFresh: Boolean = false,
    val url: String? = null
) {
    val hasAnyScore: Boolean
        get() = tomatometerPercent != null || audiencePercent != null

    val isFresh: Boolean
        get() = (tomatometerPercent ?: 0) >= 60
}

data class StreamingTitle(
    val id: String,
    val title: String,
    val mediaType: MediaType,
    val releaseYear: Int?,
    val posterUrl: String?,
    val shortDescription: String?,
    val imdbScore: Double?,
    val imdbVotes: Int? = null,
    val rottenTomatoesScore: Int? = null,
    val rottenTomatoesAudienceScore: Int? = null,
    val rottenTomatoesCertifiedFresh: Boolean = false,
    val rottenTomatoesUrl: String? = null,
    val runtimeMinutes: Int?,
    val genres: List<String>,
    val justWatchPath: String?
) {
    fun withRottenTomatoes(rating: RottenTomatoesRating): StreamingTitle = copy(
        rottenTomatoesScore = rating.tomatometerPercent ?: rottenTomatoesScore,
        rottenTomatoesAudienceScore = rating.audiencePercent ?: rottenTomatoesAudienceScore,
        rottenTomatoesCertifiedFresh = rating.isCertifiedFresh || rottenTomatoesCertifiedFresh,
        rottenTomatoesUrl = rating.url ?: rottenTomatoesUrl
    )
}

data class RecommendedTitle(
    val title: StreamingTitle,
    val reason: String,
    val matchTag: String
)

data class CountryAvailability(
    val country: NetflixCountry,
    val isAvailable: Boolean,
    val bestQuality: VideoQuality? = null,
    val tier: NetflixTier? = null,
    val watchUrl: String? = null
)

data class GlobalAvailabilityReport(
    val titleId: String,
    val countries: List<CountryAvailability>,
    val totalScanned: Int,
    val totalTarget: Int,
    val isComplete: Boolean
) {
    val availableCountries: List<CountryAvailability>
        get() = countries.filter { it.isAvailable }

    val unavailableCountries: List<CountryAvailability>
        get() = countries.filter { !it.isAvailable }

    fun countByRegion(region: WorldRegion): Int =
        availableCountries.count { it.country.region == region }
}
