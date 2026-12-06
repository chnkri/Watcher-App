package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class WatchlistItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val titleId: String = "",
    val title: String = "",
    val mediaType: String = "MOVIE",
    val releaseYear: Long? = null,
    val posterUrl: String? = null,
    val shortDescription: String? = null,
    val imdbScore: Double? = null,
    val justWatchPath: String? = null,
    val alertEnabled: Boolean = true,
    val watched: Boolean = false,
    val availableCountryCodes: List<String> = emptyList(),
    val newlyAvailableCountryCodes: List<String> = emptyList(),
    @ServerTimestamp val lastCheckedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolvedMediaType(): MediaType =
        MediaType.entries.firstOrNull { it.name == mediaType } ?: MediaType.MOVIE

    fun toStreamingTitle(): StreamingTitle = StreamingTitle(
        id = titleId.ifBlank { id },
        title = title,
        mediaType = resolvedMediaType(),
        releaseYear = releaseYear?.toInt(),
        posterUrl = posterUrl,
        shortDescription = shortDescription,
        imdbScore = imdbScore,
        runtimeMinutes = null,
        genres = emptyList(),
        justWatchPath = justWatchPath
    )

    companion object {
        private val INVALID_ID_CHARS = Regex("[^a-zA-Z0-9_\\-]")

        fun sanitizeDocId(rawTitleId: String): String {
            val cleaned = rawTitleId.trim().replace(INVALID_ID_CHARS, "_").take(128)
            return cleaned.ifBlank { "title_${rawTitleId.hashCode().toUInt()}" }
        }
    }
}
