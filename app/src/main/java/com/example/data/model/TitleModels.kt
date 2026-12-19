package com.example.data.model

import java.util.Locale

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

enum class ContentSafetyFilter(
    val label: String,
    val shortLabel: String,
    val description: String
) {
    HIDE_18_PLUS(
        label = "Hide 18+",
        shortLabel = "18+ Off",
        description = "Filters out 18+ rated and adult movies & series"
    ),
    ALL(
        label = "All Ratings",
        shortLabel = "All 18+",
        description = "Shows all age certifications including 18+ titles"
    ),
    ONLY_18_PLUS(
        label = "18+ Only",
        shortLabel = "18+ Only",
        description = "Shows only 18+ rated or adult movies & series"
    );

    fun matches(title: StreamingTitle): Boolean = when (this) {
        ALL -> true
        HIDE_18_PLUS -> !TitleMaturityClassifier.is18PlusOrAdult(title)
        ONLY_18_PLUS -> TitleMaturityClassifier.is18PlusOrAdult(title)
    }

    companion object {
        val DEFAULT: ContentSafetyFilter = HIDE_18_PLUS

        fun fromStored(raw: String?): ContentSafetyFilter =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: DEFAULT
    }
}

enum class MaturityTier {
    GENERAL,
    TEEN_MATURE,
    ADULT_18_PLUS
}

object TitleMaturityClassifier {
    private val SAFE_CERTIFICATIONS = setOf(
        "U", "G", "PG", "PG-13", "PG13",
        "TV-Y", "TV-Y7", "TV-Y7-FV", "TV-G", "TV-PG", "TV-14",
        "UA", "U/A", "UA7+", "UA13+", "UA16+",
        "U/A 7+", "U/A 13+", "U/A 16+", "U/A7+", "U/A13+", "U/A16+",
        "12", "12A", "12+", "13", "13+", "14", "14+", "15", "15+", "16", "16+",
        "FSK 0", "FSK 6", "FSK 12", "FSK 16", "AL", "ALL", "APPROVED", "PASSED"
    )

    private val TEEN_MATURE_CERTIFICATIONS = setOf(
        "R", "PG-13", "PG13", "TV-14", "UA", "U/A", "UA13+", "UA16+",
        "U/A 13+", "U/A 16+", "U/A13+", "U/A16+",
        "12", "12A", "12+", "13", "13+", "14", "14+", "15", "15+", "16", "16+",
        "FSK 12", "FSK 16"
    )

    private val ADULT_CERTIFICATIONS = setOf(
        "18", "18+", "18A", "A", "S",
        "X", "XX", "XXX", "NC-17", "NC17",
        "R18", "R18+", "R-18", "R21", "M18", "M/18",
        "VM18", "VM-18", "K-18", "K18", "19", "19+",
        "MA17+", "TV-MA", "ADULT", "AO",
        "FSK 18", "FSK18", "FSK-18", "BBFC 18",
        "E18", "C18", "B18", "N-18", "N18",
        "KT-18", "T-18", "18SG", "18PL", "18SX", "18PA", "P18", "UA18+"
    )

    private val ADULT_GENRE_TOKENS = setOf(
        "erotic", "erotica", "adult", "porn", "porno", "pornography", "xxx", "hentai"
    )

    private val TITLE_ADULT_REGEX = Regex(
        "\\b(sex|sexy|sexual|erotic|erotica|eroticism|kamasutra|kama\\s+sutra|porn|porno|pornographic|pornography|xxx|softcore|hardcore|hentai|nude|nudity|nudist|stripper|striptease|stripclub|brothel|swingers|fetish|bdsm|sadomasochist|prostitute|prostitution|escort|hooker|playboy|voyeur|voyeurism|uncensored|nympho|nymphomaniac|orgy|18\\+)\\b",
        RegexOption.IGNORE_CASE
    )

    private val DESCRIPTION_ADULT_REGEX = Regex(
        "\\b(erotic|erotica|eroticism|kamasutra|kama\\s+sutra|porn|porno|pornographic|pornography|xxx|softcore|hardcore|hentai|brothel|striptease|stripper|nudist(?:s)?|nude\\s+photograph(?:s|y)?|nude\\s+calendar|full[- ]frontal|explicit\\s+sex|sexual\\s+intimacy|sex\\s+and\\s+intimacy|just\\s+sex|advice\\s+on\\s+sex|sex\\s+work(?:er)?|sexual\\s+exploration|sexual\\s+landscape|sexually\\s+experiment|prostitution|prostitute|pimp|hooker|high[- ]?price[d]?\\s+escorts?|adult\\s+film(?:s)?|sadomasochist(?:s)?|bdsm|fetish(?:ism)?|sensual\\s+encounters|nymphomaniac)\\b",
        RegexOption.IGNORE_CASE
    )

    // Stronger synopsis matching when a title has no official rating/certification yet
    private val UNCERTIFIED_ADULT_REGEX = Regex(
        "\\b(sex|sexually|sexual\\s+encounter(?:s)?|sexual\\s+awakening|sexual\\s+desire(?:s)?|extramarital\\s+affair|teenage\\s+boy|womanizer|bikini[- ]clad|voyeur(?:ism|istic)?|orgy|orgies|strip\\s+club|sex\\s+trade|sex\\s+industry|naked\\s+photo(?:s)?|nudity)\\b",
        RegexOption.IGNORE_CASE
    )

    private fun sanitizeCertification(raw: String?): String? =
        raw?.trim()?.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }

    fun is18PlusCertification(certification: String?): Boolean {
        val raw = sanitizeCertification(certification)?.uppercase(Locale.US)
            ?: return false
        if (raw in SAFE_CERTIFICATIONS) return false
        if (raw in ADULT_CERTIFICATIONS) return true
        return raw.contains("NC-17") ||
            raw.contains("NC17") ||
            raw.contains("TV-MA") ||
            raw.contains("XXX") ||
            raw.contains("R18") ||
            raw.contains("R-18") ||
            raw.contains("R21") ||
            raw.contains("VM18") ||
            raw.contains("FSK 18") ||
            raw.contains("FSK18") ||
            raw.matches(Regex("^([A-Z/]{1,4}[- ]?)?18([A-Z+]{0,2})$"))
    }

    fun hasAdultContentSignals(title: StreamingTitle): Boolean {
        if (title.genres.any { genre ->
                val lower = genre.lowercase(Locale.US)
                ADULT_GENRE_TOKENS.any { token -> lower.contains(token) }
            }
        ) {
            return true
        }
        if (TITLE_ADULT_REGEX.containsMatchIn(title.title)) {
            return true
        }
        val desc = title.shortDescription
        if (!desc.isNullOrBlank()) {
            if (DESCRIPTION_ADULT_REGEX.containsMatchIn(desc)) {
                return true
            }
            if (sanitizeCertification(title.ageCertification) == null && UNCERTIFIED_ADULT_REGEX.containsMatchIn(desc)) {
                return true
            }
        }
        return false
    }

    fun is18PlusOrAdult(title: StreamingTitle): Boolean =
        is18PlusCertification(title.ageCertification) || hasAdultContentSignals(title)

    fun maturityTier(certification: String?, is18Plus: Boolean): MaturityTier {
        if (is18Plus || is18PlusCertification(certification)) return MaturityTier.ADULT_18_PLUS
        val normalized = sanitizeCertification(certification)?.uppercase(Locale.US).orEmpty()
        return if (normalized in TEEN_MATURE_CERTIFICATIONS ||
            normalized.contains("16") ||
            normalized.contains("14") ||
            normalized.contains("13")
        ) {
            MaturityTier.TEEN_MATURE
        } else {
            MaturityTier.GENERAL
        }
    }

    fun formatBadgeLabel(
        certification: String?,
        is18Plus: Boolean,
        fallback18PlusLabel: String = "18+"
    ): String? {
        val raw = sanitizeCertification(certification)
        if (!is18Plus) return raw
        if (raw == null) return fallback18PlusLabel
        val upper = raw.uppercase(Locale.US)
        return when {
            upper.contains("18") || upper == "NC-17" || upper == "NC17" || upper == "TV-MA" || upper == "XXX" -> raw
            upper == "A" -> "A • $fallback18PlusLabel"
            else -> "$raw • $fallback18PlusLabel"
        }
    }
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
    val colorTheme: AppColorTheme = AppColorTheme.DEFAULT,
    val contentSafetyFilter: ContentSafetyFilter = ContentSafetyFilter.DEFAULT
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
    val homeStreamingOffers: List<StreamingServiceOffer> = emptyList(),
    val ageCertification: String? = null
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

