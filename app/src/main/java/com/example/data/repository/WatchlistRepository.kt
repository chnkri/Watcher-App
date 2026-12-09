package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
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
            context.applicationContext.getString(R.string.firestore_database_id)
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

            val rawPayload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "titleId" to title.id.take(128),
                "title" to title.title.trim().ifBlank { "Untitled" }.take(300),
                "mediaType" to title.mediaType.name,
                "releaseYear" to title.releaseYear?.takeIf { it in 1850..2100 }?.toLong(),
                "posterUrl" to title.posterUrl?.take(600),
                "shortDescription" to title.shortDescription?.take(2000),
                "imdbScore" to title.imdbScore?.coerceIn(0.0, 10.0),
                "justWatchPath" to title.justWatchPath?.take(300),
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
}
