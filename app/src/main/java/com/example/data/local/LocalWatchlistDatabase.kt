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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.CustomWatchlist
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
    val genresCsv: String = "",
    val userRating: Double? = null,
    val customListIdsCsv: String = "",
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
        genres = decodeDelimitedStrings(genresCsv),
        userRating = WatchlistItem.normalizeHalfStarRating(userRating, allowLegacyScale = true),
        customListIds = decodeDelimitedStrings(customListIdsCsv),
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
        private const val STRING_DELIMITER = "\u001F"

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

        fun encodeDelimitedStrings(items: List<String>, maxCount: Int = 30): String =
            items.map { it.trim().replace(STRING_DELIMITER, " ") }
                .filter { it.isNotBlank() }
                .distinct()
                .take(maxCount)
                .joinToString(STRING_DELIMITER)

        fun decodeDelimitedStrings(raw: String): List<String> =
            if (raw.isBlank()) {
                emptyList()
            } else {
                raw.split(STRING_DELIMITER)
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                    .distinct()
            }
    }
}

@Entity(tableName = "custom_watchlists")
data class CustomWatchlistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val listKind: String,
    val mediaScope: String,
    val genreFilter: String? = null,
    val minUserRating: Double? = null,
    val watchedOnly: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    fun toCustomWatchlist(): CustomWatchlist = CustomWatchlist(
        id = id,
        userId = LocalWatchlistEntity.LOCAL_DEVICE_OWNER_ID,
        name = name,
        listKind = listKind,
        mediaScope = mediaScope,
        genreFilter = genreFilter,
        minUserRating = minUserRating?.takeIf { it > 0.0 }?.let {
            WatchlistItem.normalizeHalfStarRating(it, allowLegacyScale = true)
        },
        watchedOnly = watchedOnly,
        createdAt = Timestamp(Date(createdAtMillis)),
        updatedAt = Timestamp(Date(updatedAtMillis))
    )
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

    @Query("UPDATE local_watchlist SET userRating = :rating, updatedAtMillis = :updatedAtMillis WHERE id = :id")
    suspend fun updateUserRating(id: String, rating: Double?, updatedAtMillis: Long)

    @Query("UPDATE local_watchlist SET userRating = :rating, watched = :watched, updatedAtMillis = :updatedAtMillis WHERE id = :id")
    suspend fun updateUserRatingAndWatched(
        id: String,
        rating: Double?,
        watched: Boolean,
        updatedAtMillis: Long
    )

    @Query("UPDATE local_watchlist SET customListIdsCsv = :customListIdsCsv, updatedAtMillis = :updatedAtMillis WHERE id = :id")
    suspend fun updateCustomListIds(id: String, customListIdsCsv: String, updatedAtMillis: Long)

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

@Dao
interface CustomWatchlistDao {
    @Query("SELECT * FROM custom_watchlists ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<CustomWatchlistEntity>>

    @Query("SELECT * FROM custom_watchlists ORDER BY createdAtMillis DESC")
    suspend fun getAllOnce(): List<CustomWatchlistEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(list: CustomWatchlistEntity)

    @Query("DELETE FROM custom_watchlists WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM custom_watchlists")
    suspend fun clearAll()
}

@Database(
    entities = [LocalWatchlistEntity::class, CustomWatchlistEntity::class],
    version = 3,
    exportSchema = false
)
abstract class LocalWatchlistDatabase : RoomDatabase() {
    abstract fun localWatchlistDao(): LocalWatchlistDao
    abstract fun customWatchlistDao(): CustomWatchlistDao

    companion object {
        @Volatile
        private var INSTANCE: LocalWatchlistDatabase? = null

        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE local_watchlist ADD COLUMN genresCsv TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    "ALTER TABLE local_watchlist ADD COLUMN userRating INTEGER DEFAULT NULL"
                )
                db.execSQL(
                    "ALTER TABLE local_watchlist ADD COLUMN customListIdsCsv TEXT NOT NULL DEFAULT ''"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS custom_watchlists (
                        id TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        listKind TEXT NOT NULL,
                        mediaScope TEXT NOT NULL,
                        genreFilter TEXT,
                        minUserRating INTEGER,
                        watchedOnly INTEGER NOT NULL DEFAULT 0,
                        createdAtMillis INTEGER NOT NULL,
                        updatedAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS local_watchlist_new (
                        id TEXT NOT NULL PRIMARY KEY,
                        titleId TEXT NOT NULL,
                        title TEXT NOT NULL,
                        mediaType TEXT NOT NULL,
                        releaseYear INTEGER,
                        posterUrl TEXT,
                        shortDescription TEXT,
                        imdbScore REAL,
                        justWatchPath TEXT,
                        genresCsv TEXT NOT NULL,
                        userRating REAL,
                        customListIdsCsv TEXT NOT NULL,
                        alertEnabled INTEGER NOT NULL,
                        watched INTEGER NOT NULL,
                        availableCountryCodesCsv TEXT NOT NULL,
                        newlyAvailableCountryCodesCsv TEXT NOT NULL,
                        lastCheckedAtMillis INTEGER,
                        createdAtMillis INTEGER NOT NULL,
                        updatedAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO local_watchlist_new (
                        id, titleId, title, mediaType, releaseYear, posterUrl, shortDescription,
                        imdbScore, justWatchPath, genresCsv, userRating, customListIdsCsv,
                        alertEnabled, watched, availableCountryCodesCsv, newlyAvailableCountryCodesCsv,
                        lastCheckedAtMillis, createdAtMillis, updatedAtMillis
                    )
                    SELECT
                        id, titleId, title, mediaType, releaseYear, posterUrl, shortDescription,
                        imdbScore, justWatchPath, genresCsv,
                        CASE
                            WHEN userRating IS NULL THEN NULL
                            WHEN userRating > 5 THEN CAST(userRating AS REAL) / 2.0
                            ELSE CAST(userRating AS REAL)
                        END,
                        customListIdsCsv,
                        alertEnabled, watched, availableCountryCodesCsv, newlyAvailableCountryCodesCsv,
                        lastCheckedAtMillis, createdAtMillis, updatedAtMillis
                    FROM local_watchlist
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE local_watchlist")
                db.execSQL("ALTER TABLE local_watchlist_new RENAME TO local_watchlist")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS custom_watchlists_new (
                        id TEXT NOT NULL PRIMARY KEY,
                        name TEXT NOT NULL,
                        listKind TEXT NOT NULL,
                        mediaScope TEXT NOT NULL,
                        genreFilter TEXT,
                        minUserRating REAL,
                        watchedOnly INTEGER NOT NULL,
                        createdAtMillis INTEGER NOT NULL,
                        updatedAtMillis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    INSERT INTO custom_watchlists_new (
                        id, name, listKind, mediaScope, genreFilter, minUserRating,
                        watchedOnly, createdAtMillis, updatedAtMillis
                    )
                    SELECT
                        id, name, listKind, mediaScope, genreFilter,
                        CASE
                            WHEN minUserRating IS NULL OR minUserRating <= 0 THEN NULL
                            WHEN minUserRating > 5 THEN CAST(minUserRating AS REAL) / 2.0
                            ELSE CAST(minUserRating AS REAL)
                        END,
                        watchedOnly, createdAtMillis, updatedAtMillis
                    FROM custom_watchlists
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE custom_watchlists")
                db.execSQL("ALTER TABLE custom_watchlists_new RENAME TO custom_watchlists")
            }
        }

        fun getInstance(context: Context): LocalWatchlistDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LocalWatchlistDatabase::class.java,
                    "watcher_local_watchlist.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
