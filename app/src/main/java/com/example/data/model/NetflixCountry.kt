package com.example.data.model

enum class WorldRegion(val label: String) {
    ALL("All"),
    AMERICAS("Americas"),
    EUROPE("Europe"),
    ASIA_PACIFIC("Asia-Pacific"),
    AFRICA_ME("Africa & ME")
}

data class NetflixCountry(
    val code: String,
    val name: String,
    val flag: String,
    val region: WorldRegion,
    val language: String = "en"
)

object NetflixCountryCatalog {
    val allCountries: List<NetflixCountry> = listOf(
        // Americas
        NetflixCountry("US", "United States", "\uD83C\uDDFA\uD83C\uDDF8", WorldRegion.AMERICAS, "en"),
        NetflixCountry("CA", "Canada", "\uD83C\uDDE8\uD83C\uDDE6", WorldRegion.AMERICAS, "en"),
        NetflixCountry("BR", "Brazil", "\uD83C\uDDE7\uD83C\uDDF7", WorldRegion.AMERICAS, "en"),
        NetflixCountry("MX", "Mexico", "\uD83C\uDDF2\uD83C\uDDFD", WorldRegion.AMERICAS, "en"),
        NetflixCountry("AR", "Argentina", "\uD83C\uDDE6\uD83C\uDDF7", WorldRegion.AMERICAS, "en"),
        NetflixCountry("CO", "Colombia", "\uD83C\uDDE8\uD83C\uDDF4", WorldRegion.AMERICAS, "en"),
        NetflixCountry("CL", "Chile", "\uD83C\uDDE8\uD83C\uDDF1", WorldRegion.AMERICAS, "en"),

        // Europe
        NetflixCountry("GB", "United Kingdom", "\uD83C\uDDEC\uD83C\uDDE7", WorldRegion.EUROPE, "en"),
        NetflixCountry("DE", "Germany", "\uD83C\uDDE9\uD83C\uDDEA", WorldRegion.EUROPE, "en"),
        NetflixCountry("FR", "France", "\uD83C\uDDEB\uD83C\uDDF7", WorldRegion.EUROPE, "en"),
        NetflixCountry("ES", "Spain", "\uD83C\uDDEA\uD83C\uDDF8", WorldRegion.EUROPE, "en"),
        NetflixCountry("IT", "Italy", "\uD83C\uDDEE\uD83C\uDDF9", WorldRegion.EUROPE, "en"),
        NetflixCountry("NL", "Netherlands", "\uD83C\uDDF3\uD83C\uDDF1", WorldRegion.EUROPE, "en"),
        NetflixCountry("SE", "Sweden", "\uD83C\uDDF8\uD83C\uDDEA", WorldRegion.EUROPE, "en"),
        NetflixCountry("NO", "Norway", "\uD83C\uDDF3\uD83C\uDDF4", WorldRegion.EUROPE, "en"),
        NetflixCountry("DK", "Denmark", "\uD83C\uDDE9\uD83C\uDDF0", WorldRegion.EUROPE, "en"),
        NetflixCountry("CH", "Switzerland", "\uD83C\uDDE8\uD83C\uDDED", WorldRegion.EUROPE, "en"),
        NetflixCountry("AT", "Austria", "\uD83C\uDDE6\uD83C\uDDF9", WorldRegion.EUROPE, "en"),
        NetflixCountry("BE", "Belgium", "\uD83C\uDDE7\uD83C\uDDEA", WorldRegion.EUROPE, "en"),
        NetflixCountry("IE", "Ireland", "\uD83C\uDDEE\uD83C\uDDEA", WorldRegion.EUROPE, "en"),
        NetflixCountry("PL", "Poland", "\uD83C\uDDF5\uD83C\uDDF1", WorldRegion.EUROPE, "en"),
        NetflixCountry("PT", "Portugal", "\uD83C\uDDF5\uD83C\uDDF9", WorldRegion.EUROPE, "en"),
        NetflixCountry("CZ", "Czechia", "\uD83C\uDDE8\uD83C\uDDFF", WorldRegion.EUROPE, "en"),
        NetflixCountry("TR", "Turkey", "\uD83C\uDDF9\uD83C\uDDF7", WorldRegion.EUROPE, "en"),

        // Asia-Pacific
        NetflixCountry("JP", "Japan", "\uD83C\uDDEF\uD83C\uDDF5", WorldRegion.ASIA_PACIFIC, "en"),
        NetflixCountry("KR", "South Korea", "\uD83C\uDDF0\uD83C\uDDF7", WorldRegion.ASIA_PACIFIC, "en"),
        NetflixCountry("IN", "India", "\uD83C\uDDEE\uD83C\uDDF3", WorldRegion.ASIA_PACIFIC, "en"),
        NetflixCountry("AU", "Australia", "\uD83C\uDDE6\uD83C\uDDFA", WorldRegion.ASIA_PACIFIC, "en"),
        NetflixCountry("NZ", "New Zealand", "\uD83C\uDDF3\uD83C\uDDFF", WorldRegion.ASIA_PACIFIC, "en"),
        NetflixCountry("SG", "Singapore", "\uD83C\uDDF8\uD83C\uDDEC", WorldRegion.ASIA_PACIFIC, "en"),
        NetflixCountry("HK", "Hong Kong", "\uD83C\uDDED\uD83C\uDDF0", WorldRegion.ASIA_PACIFIC, "en"),
        NetflixCountry("TW", "Taiwan", "\uD83C\uDDF9\uD83C\uDDFC", WorldRegion.ASIA_PACIFIC, "en"),
        NetflixCountry("TH", "Thailand", "\uD83C\uDDF9\uD83C\uDDED", WorldRegion.ASIA_PACIFIC, "en"),
        NetflixCountry("PH", "Philippines", "\uD83C\uDDF5\uD83C\uDDED", WorldRegion.ASIA_PACIFIC, "en"),
        NetflixCountry("ID", "Indonesia", "\uD83C\uDDEE\uD83C\uDDE9", WorldRegion.ASIA_PACIFIC, "en"),

        // Africa & Middle East
        NetflixCountry("ZA", "South Africa", "\uD83C\uDDFF\uD83C\uDDE6", WorldRegion.AFRICA_ME, "en")
    )

    private val byCode = allCountries.associateBy { it.code }

    fun findByCode(code: String): NetflixCountry =
        byCode[code.uppercase()] ?: allCountries.first()
}
