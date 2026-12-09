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

enum class OfferAccessType(val label: String, val priority: Int) {
    SUBSCRIPTION("Included", 2),
    FREE_WITH_ADS("Free / Ads", 1)
}

enum class LibraryServiceFilter(val label: String, val packageCodes: List<String>) {
    ALL("All Apps", emptyList()),
    NETFLIX("Netflix", listOf("nfx")),
    PRIME_VIDEO("Prime Video", listOf("amp", "prv")),
    DISNEY_PLUS("Disney+", listOf("dnp", "hsx")),
    APPLE_TV("Apple TV+", listOf("atp")),
    MAX("Max", listOf("mxx", "hbm")),
    HULU("Hulu", listOf("hlu")),
    PARAMOUNT("Paramount+", listOf("pmp")),
    CRUNCHYROLL("Crunchyroll", listOf("cru"))
}

data class StreamingServiceOffer(
    val providerKey: String,
    val providerName: String,
    val providerShortName: String,
    val iconUrl: String? = null,
    val accessType: OfferAccessType = OfferAccessType.SUBSCRIPTION,
    val bestQuality: VideoQuality = VideoQuality.HD,
    val watchUrl: String? = null
)

data class StreamingProviderSummary(
    val providerKey: String,
    val providerName: String,
    val iconUrl: String? = null,
    val countryCount: Int
)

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
    val justWatchPath: String?,
    val homeStreamingOffers: List<StreamingServiceOffer> = emptyList()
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
    val offers: List<StreamingServiceOffer> = emptyList(),
    val bestQuality: VideoQuality? = offers.maxByOrNull { it.bestQuality.rank }?.bestQuality,
    val watchUrl: String? = offers.firstOrNull { !it.watchUrl.isNullOrBlank() }?.watchUrl
) {
    fun filteredByProvider(providerKey: String?): CountryAvailability {
        if (providerKey == null) return this
        val matching = offers.filter { it.providerKey == providerKey }
        return copy(
            isAvailable = matching.isNotEmpty(),
            offers = matching,
            bestQuality = matching.maxByOrNull { it.bestQuality.rank }?.bestQuality,
            watchUrl = matching.firstOrNull { !it.watchUrl.isNullOrBlank() }?.watchUrl
        )
    }
}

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

    val allProviders: List<StreamingProviderSummary>
        get() {
            val counts = linkedMapOf<String, Int>()
            val names = hashMapOf<String, String>()
            val icons = hashMapOf<String, String?>()

            availableCountries.forEach { countryAvail ->
                val seenInCountry = hashSetOf<String>()
                countryAvail.offers.forEach { offer ->
                    if (seenInCountry.add(offer.providerKey)) {
                        counts[offer.providerKey] = (counts[offer.providerKey] ?: 0) + 1
                        if (!names.containsKey(offer.providerKey)) {
                            names[offer.providerKey] = offer.providerName
                        }
                        if (icons[offer.providerKey].isNullOrBlank() && !offer.iconUrl.isNullOrBlank()) {
                            icons[offer.providerKey] = offer.iconUrl
                        }
                    }
                }
            }

            return counts.entries
                .map { (key, count) ->
                    StreamingProviderSummary(
                        providerKey = key,
                        providerName = names[key] ?: key,
                        iconUrl = icons[key],
                        countryCount = count
                    )
                }
                .sortedWith(
                    compareByDescending<StreamingProviderSummary> { it.countryCount }
                        .thenBy { it.providerName.lowercase() }
                )
        }

    fun availableCountriesForProvider(providerKey: String?): List<CountryAvailability> {
        if (providerKey == null) return availableCountries
        return countries
            .map { it.filteredByProvider(providerKey) }
            .filter { it.isAvailable }
    }

    fun unavailableCountriesForProvider(providerKey: String?): List<CountryAvailability> {
        if (providerKey == null) return unavailableCountries
        return countries
            .map { it.filteredByProvider(providerKey) }
            .filter { !it.isAvailable }
    }

    fun countByRegion(region: WorldRegion, providerKey: String? = null): Int =
        availableCountriesForProvider(providerKey).count { it.country.region == region }
}
