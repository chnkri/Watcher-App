package com.example.alerts

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.repository.CloudWatchlistDataSource
import com.example.data.repository.LocalWatchlistRepository
import com.example.data.repository.StreamingRepository
import com.example.data.repository.WatchlistDataSource
import com.example.data.repository.WatchlistRepository
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.last
import java.util.concurrent.TimeUnit

private const val WORKER_TAG = "WatchlistAlertWorker"
private const val PERIODIC_WORK_NAME = "stream_atlas_watchlist_availability_monitor"

class WatchlistAlertWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val uid = if (FirebaseApp.getApps(applicationContext).isNotEmpty()) {
            Firebase.auth.currentUser?.uid
        } else {
            null
        }

        val dataSource: WatchlistDataSource = if (!uid.isNullOrBlank()) {
            CloudWatchlistDataSource(
                repository = WatchlistRepository(applicationContext),
                userId = uid
            )
        } else {
            LocalWatchlistRepository(applicationContext)
        }

        val streamingRepository = StreamingRepository.shared

        val items = dataSource.fetchWatchlistOnce().getOrElse { error ->
            Log.w(WORKER_TAG, "Failed to load watchlist for background check", error)
            return Result.retry()
        }

        val activeAlertItems = items
            .filter { it.alertEnabled && !it.watched }
            .sortedBy { it.lastCheckedAt?.toDate()?.time ?: 0L }
            .take(MAX_ITEMS_PER_BACKGROUND_RUN)
        if (activeAlertItems.isEmpty()) {
            return Result.success()
        }

        for (item in activeAlertItems) {
            try {
                val report = streamingRepository
                    .scanGlobalNetflixAvailability(item.toStreamingTitle(), forceRefresh = true)
                    .last()

                val latestCodes = report.availableCountries.map { it.country.code }.sorted()
                val previousSet = item.availableCountryCodes.toSet()
                val discoveredNew = if (item.lastCheckedAt != null) {
                    latestCodes.filter { it !in previousSet }
                } else {
                    emptyList()
                }
                val combinedNew = (item.newlyAvailableCountryCodes + discoveredNew)
                    .filter { it in latestCodes }
                    .distinct()

                dataSource.recordAvailabilityCheck(
                    itemId = item.id.ifBlank { item.titleId },
                    availableCodes = latestCodes,
                    newlyAvailableCodes = combinedNew
                )

                if (discoveredNew.isNotEmpty()) {
                    NetflixAlertNotifier.notifyTitleAvailable(
                        context = applicationContext,
                        titleId = item.titleId,
                        titleName = item.title,
                        newCountryCodes = discoveredNew
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(WORKER_TAG, "Background check failed for ${item.title}", e)
            }
        }

        return Result.success()
    }
    companion object {
        private const val MAX_ITEMS_PER_BACKGROUND_RUN = 8
    }
}

object WatchlistAlertScheduler {
    fun schedulePeriodicChecks(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .setRequiresBatteryNotLow(true)
            .build()

        val request = PeriodicWorkRequestBuilder<WatchlistAlertWorker>(
            repeatInterval = 12,
            repeatIntervalTimeUnit = TimeUnit.HOURS,
            flexTimeInterval = 2,
            flexTimeIntervalUnit = TimeUnit.HOURS
        )
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    fun cancelPeriodicChecks(context: Context) {
        WorkManager.getInstance(context.applicationContext)
            .cancelUniqueWork(PERIODIC_WORK_NAME)
    }
}
