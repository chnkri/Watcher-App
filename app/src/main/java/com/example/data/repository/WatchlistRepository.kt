package com.example.data.repository

import android.content.Context
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.firebase.resolveFirestoreDatabaseId
import com.example.data.model.CustomWatchlist
import com.example.data.model.StreamingTitle
import com.example.data.model.WatchlistItem
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class WatchlistRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            resolveFirestoreDatabaseId(context.applicationContext)
        )
    )

    private fun requireUserId(expectedUserId: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google to access Watchlist.")
        if (expectedUserId != null && uid != expectedUserId) {
            throw IllegalStateException("Signed-in user changed; refusing cross-user operation.")
        }
        return uid
    }

    private fun watchlistCollection(userId: String) =
        db.collection("users").document(userId).collection("watchlist")

    private fun customListsCollection(userId: String) =
        db.collection("users").document(userId).collection("watchlists")

    fun observeWatchlist(userId: String): Flow<List<WatchlistItem>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank." }
        val path = "users/$userId/watchlist"
        emitAll(
            watchlistCollection(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        WatchlistItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<WatchlistItem> { it.newlyAvailableCountryCodes.isNotEmpty() }
                            .thenBy { it.watched }
                            .thenByDescending { it.createdAt ?: Timestamp(0, 0) }
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun fetchWatchlistOnce(userId: String): Result<List<WatchlistItem>> {
        val path = "users/$userId/watchlist"
        return try {
            requireUserId(userId)
            val snapshot = watchlistCollection(userId).get().await()
            val items = snapshot.toObjects(
                WatchlistItem::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun addToWatchlist(
        userId: String,
        title: StreamingTitle,
        initialAvailableCodes: List<String> = emptyList(),
        alertEnabled: Boolean = true,
        watched: Boolean = false,
        userRating: Double? = null,
        customListIds: List<String> = emptyList(),
        hasScanned: Boolean = false
    ): Result<Unit> {
        val docId = WatchlistItem.sanitizeDocId(title.id)
        val docPath = "users/$userId/watchlist/$docId"
        return try {
            val uid = requireUserId(userId)
            val normalizedCodes = initialAvailableCodes
                .map { it.trim().uppercase() }
                .filter { it.length == 2 }
                .distinct()
                .take(50)
            val normalizedGenres = title.genres
                .map { it.trim().take(64) }
                .filter { it.isNotBlank() }
                .distinct()
                .take(12)
            val normalizedLists = customListIds
                .map { it.trim().take(64) }
                .filter { it.isNotBlank() }
                .distinct()
                .take(30)

            val rawPayload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "titleId" to title.id.ifBlank { docId }.take(128),
                "title" to title.title.trim().ifBlank { "Untitled" }.take(300),
                "mediaType" to title.mediaType.name,
                "releaseYear" to title.releaseYear?.takeIf { it in 1850..2100 }?.toLong(),
                "posterUrl" to title.posterUrl?.take(600),
                "shortDescription" to title.shortDescription?.take(2000),
                "imdbScore" to title.imdbScore?.coerceIn(0.0, 10.0),
                "justWatchPath" to title.justWatchPath?.take(300),
                "genres" to normalizedGenres,
                "userRating" to WatchlistItem.normalizeHalfStarRating(userRating),
                "customListIds" to normalizedLists,
                "alertEnabled" to alertEnabled,
                "watched" to watched,
                "availableCountryCodes" to normalizedCodes,
                "newlyAvailableCountryCodes" to emptyList<String>(),
                "lastCheckedAt" to if (hasScanned) FieldValue.serverTimestamp() else null,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val cleanPayload = rawPayload.filterValues { it != null }
            watchlistCollection(uid).document(docId).set(cleanPayload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeFromWatchlist(userId: String, itemId: String): Result<Unit> {
        val docId = WatchlistItem.sanitizeDocId(itemId)
        val docPath = "users/$userId/watchlist/$docId"
        return try {
            val uid = requireUserId(userId)
            watchlistCollection(uid).document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setAlertEnabled(userId: String, itemId: String, enabled: Boolean): Result<Unit> {
        val docId = WatchlistItem.sanitizeDocId(itemId)
        val docPath = "users/$userId/watchlist/$docId"
        return try {
            val uid = requireUserId(userId)
            watchlistCollection(uid).document(docId).update(
                mapOf(
                    "alertEnabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setWatched(userId: String, itemId: String, watched: Boolean): Result<Unit> {
        val docId = WatchlistItem.sanitizeDocId(itemId)
        val docPath = "users/$userId/watchlist/$docId"
        return try {
            val uid = requireUserId(userId)
            watchlistCollection(uid).document(docId).update(
                mapOf(
                    "watched" to watched,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setUserRating(
        userId: String,
        itemId: String,
        rating: Double?,
        markWatched: Boolean? = null
    ): Result<Unit> {
        val docId = WatchlistItem.sanitizeDocId(itemId)
        val docPath = "users/$userId/watchlist/$docId"
        return try {
            val uid = requireUserId(userId)
            val cleanRating = WatchlistItem.normalizeHalfStarRating(rating)
            val updates = mutableMapOf<String, Any?>(
                "userRating" to cleanRating,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (markWatched != null) {
                updates["watched"] = markWatched
            }
            watchlistCollection(uid).document(docId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun setCustomListIds(
        userId: String,
        itemId: String,
        customListIds: List<String>
    ): Result<Unit> {
        val docId = WatchlistItem.sanitizeDocId(itemId)
        val docPath = "users/$userId/watchlist/$docId"
        return try {
            val uid = requireUserId(userId)
            val cleanIds = customListIds
                .map { it.trim().take(64) }
                .filter { it.isNotBlank() }
                .distinct()
                .take(30)
            watchlistCollection(uid).document(docId).update(
                mapOf(
                    "customListIds" to cleanIds,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun dismissNewAlert(userId: String, itemId: String): Result<Unit> {
        val docId = WatchlistItem.sanitizeDocId(itemId)
        val docPath = "users/$userId/watchlist/$docId"
        return try {
            val uid = requireUserId(userId)
            watchlistCollection(uid).document(docId).update(
                mapOf(
                    "newlyAvailableCountryCodes" to emptyList<String>(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordAvailabilityCheck(
        userId: String,
        itemId: String,
        availableCodes: List<String>,
        newlyAvailableCodes: List<String>
    ): Result<Unit> {
        val docId = WatchlistItem.sanitizeDocId(itemId)
        val docPath = "users/$userId/watchlist/$docId"
        return try {
            val uid = requireUserId(userId)
            val cleanAvailable = availableCodes
                .map { it.trim().uppercase() }
                .filter { it.length == 2 }
                .distinct()
                .take(50)
            val cleanNew = newlyAvailableCodes
                .map { it.trim().uppercase() }
                .filter { it.length == 2 }
                .distinct()
                .take(50)

            watchlistCollection(uid).document(docId).update(
                mapOf(
                    "availableCountryCodes" to cleanAvailable,
                    "newlyAvailableCountryCodes" to cleanNew,
                    "lastCheckedAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    // --- Custom Watchlists Collection (/users/{userId}/watchlists/{listId}) ---

    fun observeCustomWatchlists(userId: String): Flow<List<CustomWatchlist>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank." }
        val path = "users/$userId/watchlists"
        emitAll(
            customListsCollection(userId)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CustomWatchlist::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun fetchCustomWatchlistsOnce(userId: String): Result<List<CustomWatchlist>> {
        val path = "users/$userId/watchlists"
        return try {
            requireUserId(userId)
            val snapshot = customListsCollection(userId).get().await()
            val lists = snapshot.toObjects(
                CustomWatchlist::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(lists)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    suspend fun createCustomWatchlist(userId: String, list: CustomWatchlist): Result<Unit> {
        val docId = WatchlistItem.sanitizeDocId(
            list.id.ifBlank { CustomWatchlist.generateListId(list.name) }
        )
        val docPath = "users/$userId/watchlists/$docId"
        return try {
            val uid = requireUserId(userId)
            val cleanName = list.name.trim().ifBlank { "My List" }.take(80)
            val rawPayload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "name" to cleanName,
                "listKind" to list.resolvedKind().name,
                "mediaScope" to list.resolvedMediaScope().name,
                "genreFilter" to list.genreFilter?.trim()?.takeIf { it.isNotBlank() }?.take(48),
                "minUserRating" to list.minUserRating?.takeIf { it > 0.0 }?.let {
                    WatchlistItem.normalizeHalfStarRating(it)
                },
                "watchedOnly" to list.watchedOnly,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val cleanPayload = rawPayload.filterValues { it != null }
            customListsCollection(uid).document(docId).set(cleanPayload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCustomWatchlist(userId: String, listId: String): Result<Unit> {
        val docId = WatchlistItem.sanitizeDocId(listId)
        val docPath = "users/$userId/watchlists/$docId"
        return try {
            val uid = requireUserId(userId)
            customListsCollection(uid).document(docId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
