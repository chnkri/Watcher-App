package com.example.data.repository

import android.content.Context
import com.example.data.local.LocalWatchlistDao
import com.example.data.local.LocalWatchlistDatabase
import com.example.data.local.LocalWatchlistEntity
import com.example.data.model.StreamingTitle
import com.example.data.model.WatchlistItem
import com.google.firebase.Timestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class WatchlistStorageMode {
    LOCAL_PHONE,
    GOOGLE_CLOUD
}

interface WatchlistDataSource {
    val storageMode: WatchlistStorageMode

    fun observeWatchlist(): Flow<List<WatchlistItem>>

    suspend fun fetchWatchlistOnce(): Result<List<WatchlistItem>>

    suspend fun addToWatchlist(
        title: StreamingTitle,
        initialAvailableCodes: List<String> = emptyList(),
        alertEnabled: Boolean = true,
        watched: Boolean = false,
        hasScanned: Boolean = false
    ): Result<Unit>

    suspend fun removeFromWatchlist(itemId: String): Result<Unit>

    suspend fun setAlertEnabled(itemId: String, enabled: Boolean): Result<Unit>

    suspend fun setWatched(itemId: String, watched: Boolean): Result<Unit>

    suspend fun dismissNewAlert(itemId: String): Result<Unit>

    suspend fun recordAvailabilityCheck(
        itemId: String,
        availableCodes: List<String>,
        newlyAvailableCodes: List<String>
    ): Result<Unit>
}

class LocalWatchlistRepository(
    private val dao: LocalWatchlistDao
) : WatchlistDataSource {

    constructor(context: Context) : this(
        LocalWatchlistDatabase.getInstance(context.applicationContext).localWatchlistDao()
    )

    override val storageMode: WatchlistStorageMode = WatchlistStorageMode.LOCAL_PHONE

    override fun observeWatchlist(): Flow<List<WatchlistItem>> =
        dao.observeAll().map { entities ->
            entities.map { it.toWatchlistItem() }
                .sortedWith(
                    compareByDescending<WatchlistItem> { it.newlyAvailableCountryCodes.isNotEmpty() }
                        .thenBy { it.watched }
                        .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
                )
        }

    override suspend fun fetchWatchlistOnce(): Result<List<WatchlistItem>> = try {
        val items = dao.getAllOnce().map { it.toWatchlistItem() }
        Result.success(items)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun addToWatchlist(
        title: StreamingTitle,
        initialAvailableCodes: List<String>,
        alertEnabled: Boolean,
        watched: Boolean,
        hasScanned: Boolean
    ): Result<Unit> = try {
        val now = System.currentTimeMillis()
        val docId = WatchlistItem.sanitizeDocId(title.id)
        val entity = LocalWatchlistEntity(
            id = docId,
            titleId = title.id.take(128),
            title = title.title.trim().ifBlank { "Untitled" }.take(300),
            mediaType = title.mediaType.name,
            releaseYear = title.releaseYear?.takeIf { it in 1850..2100 }?.toLong(),
            posterUrl = title.posterUrl?.take(600),
            shortDescription = title.shortDescription?.take(2000),
            imdbScore = title.imdbScore?.coerceIn(0.0, 10.0),
            justWatchPath = title.justWatchPath?.take(300),
            alertEnabled = alertEnabled,
            watched = watched,
            availableCountryCodesCsv = LocalWatchlistEntity.encodeCountryCodes(initialAvailableCodes),
            newlyAvailableCountryCodesCsv = "",
            lastCheckedAtMillis = if (hasScanned) now else null,
            createdAtMillis = now,
            updatedAtMillis = now
        )
        dao.upsert(entity)
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun removeFromWatchlist(itemId: String): Result<Unit> = try {
        dao.deleteById(WatchlistItem.sanitizeDocId(itemId))
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun setAlertEnabled(itemId: String, enabled: Boolean): Result<Unit> = try {
        dao.updateAlertEnabled(
            id = WatchlistItem.sanitizeDocId(itemId),
            enabled = enabled,
            updatedAtMillis = System.currentTimeMillis()
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun setWatched(itemId: String, watched: Boolean): Result<Unit> = try {
        dao.updateWatched(
            id = WatchlistItem.sanitizeDocId(itemId),
            watched = watched,
            updatedAtMillis = System.currentTimeMillis()
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun dismissNewAlert(itemId: String): Result<Unit> = try {
        dao.clearNewAlerts(
            id = WatchlistItem.sanitizeDocId(itemId),
            updatedAtMillis = System.currentTimeMillis()
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    override suspend fun recordAvailabilityCheck(
        itemId: String,
        availableCodes: List<String>,
        newlyAvailableCodes: List<String>
    ): Result<Unit> = try {
        val now = System.currentTimeMillis()
        dao.updateAvailability(
            id = WatchlistItem.sanitizeDocId(itemId),
            availableCsv = LocalWatchlistEntity.encodeCountryCodes(availableCodes),
            newCsv = LocalWatchlistEntity.encodeCountryCodes(newlyAvailableCodes),
            checkedAtMillis = now,
            updatedAtMillis = now
        )
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }

    suspend fun clearAllLocalItems(): Result<Unit> = try {
        dao.clearAll()
        Result.success(Unit)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
}

class CloudWatchlistDataSource(
    private val repository: WatchlistRepository,
    private val userId: String
) : WatchlistDataSource {

    override val storageMode: WatchlistStorageMode = WatchlistStorageMode.GOOGLE_CLOUD

    override fun observeWatchlist(): Flow<List<WatchlistItem>> =
        repository.observeWatchlist(userId)

    override suspend fun fetchWatchlistOnce(): Result<List<WatchlistItem>> =
        repository.fetchWatchlistOnce(userId)

    override suspend fun addToWatchlist(
        title: StreamingTitle,
        initialAvailableCodes: List<String>,
        alertEnabled: Boolean,
        watched: Boolean,
        hasScanned: Boolean
    ): Result<Unit> = repository.addToWatchlist(
        userId = userId,
        title = title,
        initialAvailableCodes = initialAvailableCodes,
        alertEnabled = alertEnabled,
        watched = watched,
        hasScanned = hasScanned
    )

    override suspend fun removeFromWatchlist(itemId: String): Result<Unit> =
        repository.removeFromWatchlist(userId, itemId)

    override suspend fun setAlertEnabled(itemId: String, enabled: Boolean): Result<Unit> =
        repository.setAlertEnabled(userId, itemId, enabled)

    override suspend fun setWatched(itemId: String, watched: Boolean): Result<Unit> =
        repository.setWatched(userId, itemId, watched)

    override suspend fun dismissNewAlert(itemId: String): Result<Unit> =
        repository.dismissNewAlert(userId, itemId)

    override suspend fun recordAvailabilityCheck(
        itemId: String,
        availableCodes: List<String>,
        newlyAvailableCodes: List<String>
    ): Result<Unit> = repository.recordAvailabilityCheck(
        userId = userId,
        itemId = itemId,
        availableCodes = availableCodes,
        newlyAvailableCodes = newlyAvailableCodes
    )
}
