package com.example.data.model

import android.net.Uri
import android.util.Base64
import androidx.core.net.toUri
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.Deflater
import java.util.zip.Inflater

data class SharedWatchlistEntry(
    val titleId: String,
    val title: String,
    val mediaType: MediaType,
    val releaseYear: Int? = null,
    val posterUrl: String? = null,
    val imdbScore: Double? = null,
    val genres: List<String> = emptyList(),
    val justWatchPath: String? = null
) {
    fun toStreamingTitle(): StreamingTitle = StreamingTitle(
        id = titleId,
        title = title,
        mediaType = mediaType,
        releaseYear = releaseYear,
        posterUrl = posterUrl,
        shortDescription = null,
        imdbScore = imdbScore,
        runtimeMinutes = null,
        genres = genres,
        justWatchPath = justWatchPath
    )
}

data class SharedWatchlistPayload(
    val listName: String,
    val subtitle: String? = null,
    val mediaScope: WatchlistMediaScope = WatchlistMediaScope.ALL,
    val items: List<SharedWatchlistEntry>
) {
    val movieCount: Int get() = items.count { it.mediaType == MediaType.MOVIE }
    val seriesCount: Int get() = items.count { it.mediaType == MediaType.SERIES }
}

object WatchlistShareLinkCodec {
    const val SHARE_HTTPS_HOST = "watcher.app"
    const val SHARE_PATH = "/share"
    const val SHARE_CUSTOM_SCHEME = "watcher"
    const val SHARE_CUSTOM_HOST = "share"
    private const val QUERY_PARAM_DATA = "d"
    private const val JUSTWATCH_IMAGE_PREFIX = "https://images.justwatch.com"
    private const val MAX_ENCODED_ITEMS = 60
    private const val MAX_DECODED_ITEMS = 100
    private const val MAX_DECOMPRESSED_BYTES = 256 * 1024

    private val SHARE_URL_REGEX = Regex(
        """(?:https?://watcher\.app/share\?[^\s]+|watcher://share\?[^\s]+)""",
        RegexOption.IGNORE_CASE
    )

    fun isShareUri(uri: Uri?): Boolean {
        if (uri == null) return false
        val scheme = uri.scheme?.lowercase() ?: return false
        val host = uri.host?.lowercase() ?: return false
        val hasPayload = !uri.getQueryParameter(QUERY_PARAM_DATA).isNullOrBlank()
        if (!hasPayload) return false
        return when {
            scheme == SHARE_CUSTOM_SCHEME && host == SHARE_CUSTOM_HOST -> true
            (scheme == "https" || scheme == "http") &&
                host == SHARE_HTTPS_HOST &&
                uri.path?.startsWith(SHARE_PATH) == true -> true
            else -> false
        }
    }

    fun extractShareUrl(rawText: String): String? {
        val trimmed = rawText.trim()
        if (trimmed.isBlank()) return null
        val matched = SHARE_URL_REGEX.find(trimmed)?.value
            ?.trimEnd('.', ',', ')', ']', '>', '!', '?')
        return matched ?: trimmed.takeIf {
            val uri = runCatching { it.toUri() }.getOrNull()
            isShareUri(uri)
        }
    }

    fun createShareLink(
        listTitle: String,
        subtitle: String? = null,
        mediaScope: WatchlistMediaScope = WatchlistMediaScope.ALL,
        items: List<WatchlistItem>
    ): String {
        val cleanName = listTitle.trim().ifBlank { "Shared Watchlist" }.take(80)
        val cleanSubtitle = subtitle?.trim()?.takeIf { it.isNotBlank() }?.take(100)
        val scopeCode = when (mediaScope) {
            WatchlistMediaScope.MOVIE -> "M"
            WatchlistMediaScope.SERIES -> "S"
            WatchlistMediaScope.ALL -> "A"
        }

        val itemsArray = JSONArray()
        items.take(MAX_ENCODED_ITEMS).forEach { item ->
            val obj = JSONObject()
            val rawId = item.titleId.ifBlank { item.id }.take(128)
            obj.put("id", rawId)
            obj.put("t", item.title.trim().ifBlank { "Untitled" }.take(160))
            obj.put("k", if (item.resolvedMediaType() == MediaType.SERIES) "S" else "M")
            item.releaseYear?.toInt()?.takeIf { it in 1850..2100 }?.let { obj.put("y", it) }
            item.imdbScore?.takeIf { it in 0.0..10.0 }?.let {
                obj.put("r", (it * 10.0).toInt() / 10.0)
            }
            val cleanGenres = item.genres
                .map { it.trim().take(32) }
                .filter { it.isNotBlank() }
                .distinct()
                .take(4)
            if (cleanGenres.isNotEmpty()) {
                val genresArr = JSONArray()
                cleanGenres.forEach { genresArr.put(it) }
                obj.put("g", genresArr)
            }
            item.posterUrl?.trim()?.takeIf { it.isNotBlank() }?.let { url ->
                val compactPoster = if (url.startsWith(JUSTWATCH_IMAGE_PREFIX)) {
                    url.removePrefix(JUSTWATCH_IMAGE_PREFIX)
                } else {
                    url.take(300)
                }
                obj.put("p", compactPoster)
            }
            item.justWatchPath?.trim()?.takeIf { it.isNotBlank() }?.let { path ->
                obj.put("j", path.take(220))
            }
            itemsArray.put(obj)
        }

        val root = JSONObject().apply {
            put("v", 1)
            put("n", cleanName)
            if (cleanSubtitle != null) put("s", cleanSubtitle)
            put("m", scopeCode)
            put("i", itemsArray)
        }

        val compressed = deflateBytes(root.toString().toByteArray(StandardCharsets.UTF_8))
        val encoded = Base64.encodeToString(
            compressed,
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )

        return Uri.Builder()
            .scheme("https")
            .authority(SHARE_HTTPS_HOST)
            .path(SHARE_PATH)
            .appendQueryParameter(QUERY_PARAM_DATA, encoded)
            .build()
            .toString()
    }

    fun formatLinkShareMessage(
        listTitle: String,
        subtitle: String? = null,
        items: List<WatchlistItem>,
        shareLink: String
    ): String = buildString {
        append("🎬 ").append(listTitle)
        if (!subtitle.isNullOrBlank()) {
            append(" (").append(subtitle).append(")")
        }
        append("\n")
        val countLabel = if (items.size == 1) "1 title" else "${items.size} titles"
        append(countLabel)
        val previewNames = items.take(3).map { it.title }.filter { it.isNotBlank() }
        if (previewNames.isNotEmpty()) {
            append(" including ").append(previewNames.joinToString(", "))
            if (items.size > 3) append(" & more")
        }
        append("\n\nOpen in Watcher to save as your own watchlist:\n")
        append(shareLink)
    }

    fun decodeFromText(rawText: String): Result<SharedWatchlistPayload> {
        val url = extractShareUrl(rawText)
            ?: return Result.failure(
                IllegalArgumentException("No valid Watcher watchlist link found.")
            )
        val uri = runCatching { url.toUri() }.getOrElse {
            return Result.failure(IllegalArgumentException("Invalid watchlist link format."))
        }
        return decodeFromUri(uri)
    }

    fun decodeFromUri(uri: Uri): Result<SharedWatchlistPayload> {
        val dataParam = uri.getQueryParameter(QUERY_PARAM_DATA)?.trim()
        if (dataParam.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("Watchlist link is missing its list data."))
        }

        return try {
            val compressed = Base64.decode(dataParam, Base64.URL_SAFE or Base64.NO_WRAP)
            val jsonBytes = inflateBytes(compressed)
            val json = JSONObject(String(jsonBytes, StandardCharsets.UTF_8))

            val listName = json.optString("n").trim().ifBlank { "Shared Watchlist" }.take(80)
            val subtitle = json.optString("s").trim().takeIf { it.isNotBlank() }?.take(100)
            val mediaScope = when (json.optString("m").uppercase()) {
                "M" -> WatchlistMediaScope.MOVIE
                "S" -> WatchlistMediaScope.SERIES
                else -> WatchlistMediaScope.ALL
            }

            val itemsArray = json.optJSONArray("i")
                ?: return Result.failure(IllegalArgumentException("Watchlist link contains no titles."))

            val entries = mutableListOf<SharedWatchlistEntry>()
            val limit = minOf(itemsArray.length(), MAX_DECODED_ITEMS)
            for (idx in 0 until limit) {
                val obj = itemsArray.optJSONObject(idx) ?: continue
                val title = obj.optString("t").trim().take(300)
                if (title.isBlank()) continue

                val rawId = obj.optString("id").trim().take(128)
                val resolvedId = rawId.ifBlank {
                    WatchlistItem.sanitizeDocId("shared_${title.lowercase()}_${obj.optInt("y", 0)}")
                }
                val mediaType = if (obj.optString("k").equals("S", ignoreCase = true)) {
                    MediaType.SERIES
                } else {
                    MediaType.MOVIE
                }
                val releaseYear = if (obj.has("y") && !obj.isNull("y")) {
                    obj.optInt("y", 0).takeIf { it in 1850..2100 }
                } else {
                    null
                }
                val imdbScore = if (obj.has("r") && !obj.isNull("r")) {
                    obj.optDouble("r", Double.NaN).takeIf { !it.isNaN() && it in 0.0..10.0 }
                } else {
                    null
                }
                val genres = mutableListOf<String>()
                val genresArr = obj.optJSONArray("g")
                if (genresArr != null) {
                    for (gIdx in 0 until minOf(genresArr.length(), 12)) {
                        val g = genresArr.optString(gIdx).trim().take(64)
                        if (g.isNotBlank()) genres.add(g)
                    }
                }
                val posterRaw = obj.optString("p").trim().takeIf { it.isNotBlank() }
                val posterUrl = when {
                    posterRaw == null -> null
                    posterRaw.startsWith("/") -> "$JUSTWATCH_IMAGE_PREFIX$posterRaw".take(600)
                    posterRaw.startsWith("https://") -> posterRaw.take(600)
                    else -> null
                }
                val justWatchPath = obj.optString("j").trim().takeIf { it.isNotBlank() }?.take(300)

                entries.add(
                    SharedWatchlistEntry(
                        titleId = resolvedId,
                        title = title,
                        mediaType = mediaType,
                        releaseYear = releaseYear,
                        posterUrl = posterUrl,
                        imdbScore = imdbScore,
                        genres = genres.distinct(),
                        justWatchPath = justWatchPath
                    )
                )
            }

            if (entries.isEmpty()) {
                return Result.failure(IllegalArgumentException("This shared watchlist link has no valid titles."))
            }

            Result.success(
                SharedWatchlistPayload(
                    listName = listName,
                    subtitle = subtitle,
                    mediaScope = mediaScope,
                    items = entries.distinctBy { WatchlistItem.sanitizeDocId(it.titleId) }
                )
            )
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Could not open this watchlist link. It may be incomplete or corrupted.", e))
        }
    }

    private fun deflateBytes(input: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION, true)
        return try {
            deflater.setInput(input)
            deflater.finish()
            val out = ByteArrayOutputStream(input.size)
            val buffer = ByteArray(2048)
            while (!deflater.finished()) {
                val count = deflater.deflate(buffer)
                if (count <= 0) break
                out.write(buffer, 0, count)
            }
            out.toByteArray()
        } finally {
            deflater.end()
        }
    }

    private fun inflateBytes(input: ByteArray): ByteArray {
        val inflater = Inflater(true)
        return try {
            inflater.setInput(input)
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(2048)
            var totalBytes = 0
            while (!inflater.finished()) {
                val count = inflater.inflate(buffer)
                if (count == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) break
                } else {
                    totalBytes += count
                    if (totalBytes > MAX_DECOMPRESSED_BYTES) {
                        throw IllegalArgumentException("Shared watchlist link payload exceeds safe limit.")
                    }
                    out.write(buffer, 0, count)
                }
            }
            out.toByteArray()
        } finally {
            inflater.end()
        }
    }
}
