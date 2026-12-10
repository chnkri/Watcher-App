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

enum class LibraryServiceFilter(
    val label: String,
    val packageCodes: List<String>,
    val matchTerms: List<String> = emptyList(),
    val isIndiaFocused: Boolean = false
) {
    ALL("All Apps", emptyList()),
    NETFLIX("Netflix", listOf("nfx"), listOf("netflix")),
    PRIME_VIDEO("Prime Video", listOf("amp", "prv"), listOf("prime video", "amazon prime")),
    JIO_HOTSTAR(
        label = "JioHotstar / Jio",
        packageCodes = listOf("jhs", "hsx", "jio", "hot"),
        matchTerms = listOf("jiohotstar", "jiocinema", "jio cinema", "hotstar"),
        isIndiaFocused = true
    ),
    AIRTEL_XSTREAM(
        label = "Airtel Xstream",
        packageCodes = listOf("axp", "axt", "sny", "lgp", "hoi", "snx", "z5", "aha", "ern", "shm"),
        matchTerms = listOf(
            "airtel", "xstream", "sonyliv", "sony liv", "lionsgate", "hoichoi",
            "sun nxt", "zee5", "aha", "eros", "shemaroo", "chaupal", "epic on",
            "docubay", "manorama", "mx player"
        ),
        isIndiaFocused = true
    ),
    TATA_PLAY_BINGE(
        label = "Tata Play Binge",
        packageCodes = listOf("tpl", "tpb", "jhs", "hsx", "sny", "z5", "lgp", "atp", "snx", "aha", "hoi"),
        matchTerms = listOf(
            "tata play", "tata sky", "binge", "jiohotstar", "jiocinema", "hotstar",
            "sonyliv", "sony liv", "zee5", "lionsgate", "apple tv", "sun nxt",
            "aha", "hoichoi", "shemaroo", "chaupal", "mx player"
        ),
        isIndiaFocused = true
    ),
    DISNEY_PLUS("Disney+", listOf("dnp", "hsx"), listOf("disney plus", "disney+")),
    APPLE_TV("Apple TV+", listOf("atp"), listOf("apple tv")),
    MAX("Max", listOf("mxx", "hbm"), listOf("max", "hbo max")),
    HULU("Hulu", listOf("hlu"), listOf("hulu")),
    PARAMOUNT("Paramount+", listOf("pmp"), listOf("paramount")),
    CRUNCHYROLL("Crunchyroll", listOf("cru"), listOf("crunchyroll"));

    companion object {
        fun orderedForCountry(countryCode: String): List<LibraryServiceFilter> {
            val isIndia = countryCode.equals("IN", ignoreCase = true)
            return if (isIndia) {
                listOf(
                    ALL,
                    JIO_HOTSTAR,
                    AIRTEL_XSTREAM,
                    TATA_PLAY_BINGE,
                    NETFLIX,
                    PRIME_VIDEO,
                    APPLE_TV,
                    CRUNCHYROLL,
                    DISNEY_PLUS,
                    MAX,
                    PARAMOUNT,
                    HULU
                )
            } else {
                entries.filterNot { it.isIndiaFocused } + entries.filter { it.isIndiaFocused }
            }
        }
    }
}

enum class DiscoveryGenre(
    val label: String,
    val justWatchCode: String?,
    val matchKeywords: List<String> = emptyList()
) {
    ALL("All Genres", null),
    ACTION("Action", "act", listOf("action", "adventure")),
    SCI_FI("Sci-Fi", "scf", listOf("sci-fi", "science fiction", "sci fi")),
    THRILLER("Thriller", "trl", listOf("thriller", "suspense")),
    DRAMA("Drama", "drm", listOf("drama")),
    COMEDY("Comedy", "cmy", listOf("comedy")),
    CRIME("Crime", "crm", listOf("crime")),
    HORROR("Horror", "hrr", listOf("horror")),
    ROMANCE("Romance", "rma", listOf("romance")),
    FANTASY("Fantasy", "fnt", listOf("fantasy")),
    ANIMATION("Animation", "ani", listOf("animation", "anime")),
    MYSTERY("Mystery", "mys", listOf("mystery")),
    DOCUMENTARY("Documentary", "doc", listOf("documentary"));

    fun matchesGenres(genres: List<String>): Boolean {
        if (this == ALL) return true
        if (genres.isEmpty()) return false
        return genres.any { raw ->
            val lower = raw.lowercase()
            matchKeywords.any { kw -> lower.contains(kw) }
        }
    }

    companion object {
        fun fromNameOrNull(raw: String?): DiscoveryGenre? {
            if (raw.isNullOrBlank()) return null
            val lower = raw.trim().lowercase()
            return entries.firstOrNull { genre ->
                genre != ALL && (
                    genre.label.equals(lower, ignoreCase = true) ||
                        genre.matchKeywords.any { kw -> lower.contains(kw) }
                    )
            }
        }
    }
}

enum class WatchlistSortMode(val label: String) {
    DEFAULT("Recent"),
    MY_RATING("My Rating ★"),
    IMDB_RATING("IMDb Rating"),
    GENRE("Genre A–Z");

    companion object {
        fun fromStored(raw: String?): WatchlistSortMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DEFAULT
    }
}

data class AppDisplayPreferences(
    val showDiscoveryFilters: Boolean = true,
    val showWatchlistAutoSort: Boolean = true,
    val showWatchlistRecommendations: Boolean = true,
    val showNextWatchSuggestions: Boolean = true,
    val showSeriesSeasons: Boolean = true,
    val showCriticRatings: Boolean = true
) {
    val isMinimalMode: Boolean
        get() = !showDiscoveryFilters &&
            !showWatchlistAutoSort &&
            !showWatchlistRecommendations &&
            !showNextWatchSuggestions &&
            !showSeriesSeasons &&
            !showCriticRatings

    val isDetailedMode: Boolean
        get() = showDiscoveryFilters &&
            showWatchlistAutoSort &&
            showWatchlistRecommendations &&
            showNextWatchSuggestions &&
            showSeriesSeasons &&
            showCriticRatings

    companion object {
        val MINIMAL = AppDisplayPreferences(
            showDiscoveryFilters = false,
            showWatchlistAutoSort = false,
            showWatchlistRecommendations = false,
            showNextWatchSuggestions = false,
            showSeriesSeasons = false,
            showCriticRatings = false
        )

        val DETAILED = AppDisplayPreferences(
            showDiscoveryFilters = true,
            showWatchlistAutoSort = true,
            showWatchlistRecommendations = true,
            showNextWatchSuggestions = true,
            showSeriesSeasons = true,
            showCriticRatings = true
        )
    }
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

data class SeasonStreamingInfo(
    val seasonNumber: Int,
    val title: String? = null,
    val releaseYear: Int? = null,
    val episodeCount: Int? = null,
    val offers: List<StreamingServiceOffer> = emptyList()
) {
    val isAvailable: Boolean
        get() = offers.isNotEmpty()
}

data class ProviderSeasonSummary(
    val providerKey: String,
    val providerName: String,
    val iconUrl: String? = null,
    val seasonNumbers: List<Int>,
    val watchUrl: String? = null
) {
    val formattedRange: String
        get() = formatSeasonRanges(seasonNumbers)
}

data class SeriesSeasonReport(
    val titleId: String,
    val countryCode: String,
    val seasons: List<SeasonStreamingInfo>
) {
    val providerSummaries: List<ProviderSeasonSummary>
        get() {
            val seasonsByProvider = linkedMapOf<String, MutableSet<Int>>()
            val names = hashMapOf<String, String>()
            val icons = hashMapOf<String, String?>()
            val watchUrls = hashMapOf<String, String?>()

            seasons.forEach { season ->
                season.offers.forEach { offer ->
                    seasonsByProvider.getOrPut(offer.providerKey) { linkedSetOf() }
                        .add(season.seasonNumber)
                    if (!names.containsKey(offer.providerKey)) {
                        names[offer.providerKey] = offer.providerName
                    }
                    if (icons[offer.providerKey].isNullOrBlank() && !offer.iconUrl.isNullOrBlank()) {
                        icons[offer.providerKey] = offer.iconUrl
                    }
                    if (watchUrls[offer.providerKey].isNullOrBlank() && !offer.watchUrl.isNullOrBlank()) {
                        watchUrls[offer.providerKey] = offer.watchUrl
                    }
                }
            }

            return seasonsByProvider.entries
                .map { (key, seasonNums) ->
                    ProviderSeasonSummary(
                        providerKey = key,
                        providerName = names[key] ?: key,
                        iconUrl = icons[key],
                        seasonNumbers = seasonNums.sorted(),
                        watchUrl = watchUrls[key]
                    )
                }
                .sortedWith(
                    compareByDescending<ProviderSeasonSummary> { it.seasonNumbers.size }
                        .thenBy { it.providerName.lowercase() }
                )
        }
}

fun formatSeasonRanges(numbers: List<Int>): String {
    val sorted = numbers.distinct().sorted()
    if (sorted.isEmpty()) return ""
    if (sorted.size == 1) return "S${sorted.first()}"
    val ranges = mutableListOf<String>()
    var start = sorted.first()
    var prev = start
    for (i in 1 until sorted.size) {
        val current = sorted[i]
        if (current == prev + 1) {
            prev = current
        } else {
            ranges.add(if (start == prev) "S$start" else "S$start–S$prev")
            start = current
            prev = current
        }
    }
    ranges.add(if (start == prev) "S$start" else "S$start–S$prev")
    return ranges.joinToString(", ")
}

