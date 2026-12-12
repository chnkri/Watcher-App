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

data class GenreQueryMatch(
    val genre: DiscoveryGenre,
    val mediaFilterOverride: MediaFilter? = null
)

enum class DiscoveryGenre(
    val label: String,
    val justWatchCode: String?,
    val matchKeywords: List<String> = emptyList(),
    val searchAliases: List<String> = emptyList()
) {
    ALL("All Genres", null),
    ACTION(
        label = "Action",
        justWatchCode = "act",
        matchKeywords = listOf("action", "adventure", "act"),
        searchAliases = listOf("action", "adventure", "action adventure", "action & adventure")
    ),
    SCI_FI(
        label = "Sci-Fi",
        justWatchCode = "scf",
        matchKeywords = listOf("sci-fi", "science fiction", "science-fiction", "scifi", "sci fi", "scf"),
        searchAliases = listOf("sci-fi", "scifi", "sci fi", "science fiction", "science-fiction")
    ),
    THRILLER(
        label = "Thriller",
        justWatchCode = "trl",
        matchKeywords = listOf("thriller", "suspense", "mystery", "trl"),
        searchAliases = listOf("thriller", "thrillers", "suspense", "mystery thriller", "psychological thriller")
    ),
    DRAMA(
        label = "Drama",
        justWatchCode = "drm",
        matchKeywords = listOf("drama", "drm"),
        searchAliases = listOf("drama", "dramas")
    ),
    COMEDY(
        label = "Comedy",
        justWatchCode = "cmy",
        matchKeywords = listOf("comedy", "cmy"),
        searchAliases = listOf("comedy", "comedies", "funny", "romcom", "rom-com", "romantic comedy")
    ),
    CRIME(
        label = "Crime",
        justWatchCode = "crm",
        matchKeywords = listOf("crime", "crm"),
        searchAliases = listOf("crime", "detective", "gangster", "heist")
    ),
    HORROR(
        label = "Horror",
        justWatchCode = "hrr",
        matchKeywords = listOf("horror", "hrr"),
        searchAliases = listOf("horror", "scary", "slasher", "supernatural horror")
    ),
    ROMANCE(
        label = "Romance",
        justWatchCode = "rma",
        matchKeywords = listOf("romance", "romantic", "rma"),
        searchAliases = listOf("romance", "romantic", "love story")
    ),
    FANTASY(
        label = "Fantasy",
        justWatchCode = "fnt",
        matchKeywords = listOf("fantasy", "fnt"),
        searchAliases = listOf("fantasy", "magical", "sword and sorcery")
    ),
    ANIMATION(
        label = "Animation",
        justWatchCode = "ani",
        matchKeywords = listOf("animation", "anime", "animated", "ani"),
        searchAliases = listOf("animation", "animated", "anime", "cartoon", "cartoons")
    ),
    MYSTERY(
        label = "Mystery",
        justWatchCode = "trl",
        matchKeywords = listOf("mystery", "thriller", "crime", "trl"),
        searchAliases = listOf("mystery", "mysteries", "whodunit")
    ),
    HISTORY(
        label = "History & Period",
        justWatchCode = "hst",
        matchKeywords = listOf("history", "historical", "period", "biography", "hst"),
        searchAliases = listOf("history", "historical", "period", "period drama", "period piece", "period pieces", "costume drama", "regency")
    ),
    FAMILY(
        label = "Family",
        justWatchCode = "fml",
        matchKeywords = listOf("family", "kids", "fml"),
        searchAliases = listOf("family", "kids", "kids & family", "children")
    ),
    DOCUMENTARY(
        label = "Documentary",
        justWatchCode = "doc",
        matchKeywords = listOf("documentary", "docuseries", "doc"),
        searchAliases = listOf("documentary", "documentaries", "docuseries", "docu")
    );

    fun matchesGenres(genres: List<String>): Boolean {
        if (this == ALL) return true
        if (genres.isEmpty()) return false
        return genres.any { raw ->
            val lower = raw.lowercase()
            val normalized = normalizeGenreToken(lower)
            matchKeywords.any { kw ->
                lower.contains(kw) || normalized.contains(normalizeGenreToken(kw))
            } || (justWatchCode != null && normalized == justWatchCode)
        }
    }

    companion object {
        private val MEDIA_MOVIE_WORDS = setOf("movie", "movies", "film", "films", "cinema")
        private val MEDIA_SERIES_WORDS = setOf("series", "show", "shows", "tv", "tvshow", "tvshows", "miniseries")
        private val QUALIFIER_WORDS = setOf("best", "top", "good", "popular", "new", "trending", "genre", "tag", "list", "watch")

        private fun normalizeGenreToken(raw: String): String =
            raw.lowercase().replace(Regex("[^a-z0-9]+"), "")

        fun fromNameOrNull(raw: String?): DiscoveryGenre? {
            if (raw.isNullOrBlank()) return null
            val lower = raw.trim().removePrefix("#").lowercase()
            val normalized = normalizeGenreToken(lower)
            return entries.firstOrNull { genre ->
                genre != ALL && (
                    genre.label.equals(lower, ignoreCase = true) ||
                        genre.justWatchCode?.equals(normalized, ignoreCase = true) == true ||
                        genre.matchKeywords.any { kw ->
                            lower.contains(kw) || normalized.contains(normalizeGenreToken(kw))
                        }
                    )
            }
        }

        /**
         * Detects when a user types a genre tag or phrase into the homepage search box
         * (e.g., "Horror", "Sci-Fi movies", "#comedy", "period pieces", "anime series")
         * without hijacking actual movie titles like "American Horror Story".
         */
        fun parseSearchQuery(rawQuery: String?): GenreQueryMatch? {
            if (rawQuery.isNullOrBlank()) return null
            val cleaned = rawQuery
                .trim()
                .removePrefix("#")
                .lowercase()
                .replace(Regex("[/&,+]+"), " ")
                .replace(Regex("\\s+"), " ")
                .trim()
            if (cleaned.isBlank()) return null

            val tokens = cleaned.split(" ").filter { it.isNotBlank() }
            if (tokens.size > 4) return null

            var mediaOverride: MediaFilter? = null
            val remaining = mutableListOf<String>()
            for (token in tokens) {
                when {
                    token in MEDIA_MOVIE_WORDS -> {
                        if (mediaOverride == null) mediaOverride = MediaFilter.MOVIES
                    }
                    token in MEDIA_SERIES_WORDS -> {
                        if (mediaOverride == null) mediaOverride = MediaFilter.SERIES
                    }
                    token in QUALIFIER_WORDS -> Unit
                    else -> remaining.add(token)
                }
            }
            if (remaining.isEmpty()) return null

            val candidatePhrase = remaining.joinToString(" ")
            val candidateCompact = normalizeGenreToken(candidatePhrase)

            val matched = entries.firstOrNull { genre ->
                genre != ALL && (
                    normalizeGenreToken(genre.label) == candidateCompact ||
                        genre.searchAliases.any { alias ->
                            alias == candidatePhrase || normalizeGenreToken(alias) == candidateCompact
                        }
                    )
            } ?: return null

            return GenreQueryMatch(
                genre = matched,
                mediaFilterOverride = mediaOverride
            )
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

enum class AppColorTheme(
    val displayName: String,
    val subtitle: String,
    val isPureBlack: Boolean,
    val canvasPreviewHex: Long,
    val primaryPreviewHex: Long,
    val secondaryPreviewHex: Long,
    val widgetAccentHex: String
) {
    STEALTH_BLACK(
        displayName = "Stealth Black",
        subtitle = "Pure black & platinum",
        isPureBlack = true,
        canvasPreviewHex = 0xFF000000,
        primaryPreviewHex = 0xFFE8EAEF,
        secondaryPreviewHex = 0xFFB4BAC6,
        widgetAccentHex = "#DCE1EB"
    ),
    OBSIDIAN_COBALT(
        displayName = "Midnight Cobalt",
        subtitle = "Pure black & electric blue",
        isPureBlack = true,
        canvasPreviewHex = 0xFF000000,
        primaryPreviewHex = 0xFF3B82F6,
        secondaryPreviewHex = 0xFF38BDF8,
        widgetAccentHex = "#38BDF8"
    ),
    OBSIDIAN_EMERALD(
        displayName = "Emerald Noir",
        subtitle = "Pure black & jade emerald",
        isPureBlack = true,
        canvasPreviewHex = 0xFF000000,
        primaryPreviewHex = 0xFF10B981,
        secondaryPreviewHex = 0xFF6EE7B7,
        widgetAccentHex = "#6EE7B7"
    ),
    OBSIDIAN_AMETHYST(
        displayName = "Ultraviolet Noir",
        subtitle = "Pure black & amethyst",
        isPureBlack = true,
        canvasPreviewHex = 0xFF000000,
        primaryPreviewHex = 0xFFA855F7,
        secondaryPreviewHex = 0xFFC4B5FD,
        widgetAccentHex = "#C4B5FD"
    ),
    OBSIDIAN_GOLD(
        displayName = "Obsidian Gold",
        subtitle = "Pure black & champagne gold",
        isPureBlack = true,
        canvasPreviewHex = 0xFF000000,
        primaryPreviewHex = 0xFFD8B474,
        secondaryPreviewHex = 0xFFF2D7A0,
        widgetAccentHex = "#E6C987"
    ),
    OBSIDIAN_TEAL(
        displayName = "Aurora Teal",
        subtitle = "Pure black & teal-amber",
        isPureBlack = true,
        canvasPreviewHex = 0xFF000000,
        primaryPreviewHex = 0xFF14B8A6,
        secondaryPreviewHex = 0xFFFBBF24,
        widgetAccentHex = "#14B8A6"
    ),
    MIDNIGHT_SLATE(
        displayName = "Midnight Slate",
        subtitle = "Deep navy, indigo & rose",
        isPureBlack = false,
        canvasPreviewHex = 0xFF0B1120,
        primaryPreviewHex = 0xFF6366F1,
        secondaryPreviewHex = 0xFFF472B6,
        widgetAccentHex = "#F472B6"
    ),
    OBSIDIAN_RUBY(
        displayName = "Obsidian Ruby",
        subtitle = "Classic black, ruby & gold",
        isPureBlack = true,
        canvasPreviewHex = 0xFF000000,
        primaryPreviewHex = 0xFFD91E2A,
        secondaryPreviewHex = 0xFFD8B474,
        widgetAccentHex = "#E6C987"
    );

    companion object {
        val DEFAULT: AppColorTheme = STEALTH_BLACK

        fun fromStored(raw: String?): AppColorTheme =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DEFAULT
    }
}

data class AppDisplayPreferences(
    val aiAssistantEnabled: Boolean = true,
    val showDiscoveryFilters: Boolean = true,
    val showWatchlistAutoSort: Boolean = true,
    val showWatchlistRecommendations: Boolean = true,
    val showNextWatchSuggestions: Boolean = true,
    val showSeriesSeasons: Boolean = true,
    val showCriticRatings: Boolean = true,
    val liquidGlassIntensity: Float = DEFAULT_LIQUID_GLASS_INTENSITY,
    val colorTheme: AppColorTheme = AppColorTheme.DEFAULT
) {
    val clampedGlassIntensity: Float
        get() = liquidGlassIntensity.coerceIn(0f, 1f)

    val effectiveWatchlistRecommendations: Boolean
        get() = aiAssistantEnabled && showWatchlistRecommendations

    val effectiveNextWatchSuggestions: Boolean
        get() = aiAssistantEnabled && showNextWatchSuggestions

    val isMinimalMode: Boolean
        get() = !aiAssistantEnabled &&
            !showDiscoveryFilters &&
            !showWatchlistAutoSort &&
            !showWatchlistRecommendations &&
            !showNextWatchSuggestions &&
            !showSeriesSeasons &&
            !showCriticRatings

    val isDetailedMode: Boolean
        get() = aiAssistantEnabled &&
            showDiscoveryFilters &&
            showWatchlistAutoSort &&
            showWatchlistRecommendations &&
            showNextWatchSuggestions &&
            showSeriesSeasons &&
            showCriticRatings

    companion object {
        const val DEFAULT_LIQUID_GLASS_INTENSITY = 0.65f

        val MINIMAL = AppDisplayPreferences(
            aiAssistantEnabled = false,
            showDiscoveryFilters = false,
            showWatchlistAutoSort = false,
            showWatchlistRecommendations = false,
            showNextWatchSuggestions = false,
            showSeriesSeasons = false,
            showCriticRatings = false
        )

        val DETAILED = AppDisplayPreferences(
            aiAssistantEnabled = true,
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
    val episodeCount: Int? = null,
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
    val totalEpisodes: Int?
        get() = seasons.mapNotNull { it.episodeCount?.takeIf { count -> count > 0 } }
            .takeIf { it.isNotEmpty() }
            ?.sum()

    fun compactEpisodeBreakdown(): String = seasons
        .mapNotNull { season ->
            val eps = season.episodeCount?.takeIf { it > 0 } ?: return@mapNotNull null
            val unit = if (eps == 1) "ep" else "eps"
            "S${season.seasonNumber}: $eps $unit"
        }
        .joinToString(" • ")

    val providerSummaries: List<ProviderSeasonSummary>
        get() {
            val seasonsByProvider = linkedMapOf<String, MutableSet<Int>>()
            val episodesBySeason = seasons.associate { it.seasonNumber to it.episodeCount }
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
                    val sortedNums = seasonNums.sorted()
                    val providerEpisodes = sortedNums
                        .mapNotNull { num -> episodesBySeason[num]?.takeIf { it > 0 } }
                        .takeIf { it.isNotEmpty() }
                        ?.sum()
                    ProviderSeasonSummary(
                        providerKey = key,
                        providerName = names[key] ?: key,
                        iconUrl = icons[key],
                        seasonNumbers = sortedNums,
                        episodeCount = providerEpisodes,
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

