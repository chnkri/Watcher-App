package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.data.model.WatchlistItem
import com.google.firebase.Timestamp
import kotlinx.coroutines.flow.Flow
import java.util.Date

@Entity(tableName = "local_watchlist")
data class LocalWatchlistEntity(
    @PrimaryKey val id: String,
    val titleId: String,
    val title: String,
    val mediaType: String,
    val releaseYear: Long? = null,
    val posterUrl: String? = null,
    val shortDescription: String? = null,
    val imdbScore: Double? = null,
    val justWatchPath: String? = null,
    val alertEnabled: Boolean = true,
    val watched: Boolean = false,
    val availableCountryCodesCsv: String = "",
    val newlyAvailableCountryCodesCsv: String = "",
    val lastCheckedAtMillis: Long? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun toWatchlistItem(): WatchlistItem = WatchlistItem(
        id = id,
        userId = LOCAL_DEVICE_OWNER_ID,
        titleId = titleId,
        title = title,
        mediaType = mediaType,
        releaseYear = releaseYear,
        posterUrl = posterUrl,
        shortDescription = shortDescription,
        imdbScore = imdbScore,
        justWatchPath = justWatchPath,
        alertEnabled = alertEnabled,
        watched = watched,
        availableCountryCodes = decodeCountryCodes(availableCountryCodesCsv),
        newlyAvailableCountryCodes = decodeCountryCodes(newlyAvailableCountryCodesCsv),
        lastCheckedAt = lastCheckedAtMillis?.let { Timestamp(Date(it)) },
        createdAt = Timestamp(Date(createdAtMillis)),
        updatedAt = Timestamp(Date(updatedAtMillis))
    )

    companion object {
        const val LOCAL_DEVICE_OWNER_ID = "local_device"

        fun encodeCountryCodes(codes: List<String>): String =
            codes.map { it.trim().uppercase() }
                .filter { it.length == 2 }
                .distinct()
                .take(50)
                .joinToString(",")

        fun decodeCountryCodes(csv: String): List<String> =
            if (csv.isBlank()) {
                emptyList()
            } else {
                csv.split(",")
                    .map { it.trim().uppercase() }
                    .filter { it.length == 2 }
                    .distinct()
            }
    }
}

@Dao
interface LocalWatchlistDao {
    @Query("SELECT * FROM local_watchlist")
    fun observeAll(): Flow<List<LocalWatchlistEntity>>

    @Query("SELECT * FROM local_watchlist")
    suspend fun getAllOnce(): List<LocalWatchlistEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: LocalWatchlistEntity)

    @Query("DELETE FROM local_watchlist WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE local_watchlist SET alertEnabled = :enabled, updatedAtMillis = :updatedAtMillis WHERE id = :id")
    suspend fun updateAlertEnabled(id: String, enabled: Boolean, updatedAtMillis: Long)

    @Query("UPDATE local_watchlist SET watched = :watched, updatedAtMillis = :updatedAtMillis WHERE id = :id")
    suspend fun updateWatched(id: String, watched: Boolean, updatedAtMillis: Long)

    @Query("UPDATE local_watchlist SET newlyAvailableCountryCodesCsv = '', updatedAtMillis = :updatedAtMillis WHERE id = :id")
    suspend fun clearNewAlerts(id: String, updatedAtMillis: Long)

    @Query(
        "UPDATE local_watchlist SET availableCountryCodesCsv = :availableCsv, " +
            "newlyAvailableCountryCodesCsv = :newCsv, " +
            "lastCheckedAtMillis = :checkedAtMillis, " +
            "updatedAtMillis = :updatedAtMillis " +
            "WHERE id = :id"
    )
    suspend fun updateAvailability(
        id: String,
        availableCsv: String,
        newCsv: String,
        checkedAtMillis: Long,
        updatedAtMillis: Long
    )

    @Query("DELETE FROM local_watchlist")
    suspend fun clearAll()
}

@Database(
    entities = [LocalWatchlistEntity::class],
    version = 1,
    exportSchema = false
)
abstract class LocalWatchlistDatabase : RoomDatabase() {
    abstract fun localWatchlistDao(): LocalWatchlistDao

    companion object {
        @Volatile
        private var INSTANCE: LocalWatchlistDatabase? = null

        fun getInstance(context: Context): LocalWatchlistDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LocalWatchlistDatabase::class.java,
                    "watcher_local_watchlist.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
