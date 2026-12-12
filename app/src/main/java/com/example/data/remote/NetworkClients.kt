package com.example.data.remote

import android.content.Context
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Shared singleton OkHttp clients backed by a single HTTP/2 connection pool and on-disk HTTP cache.
 * Eliminates duplicate thread/socket pools across ViewModels, AI chat hydration, image loading,
 * and background workers for minimal radio wakeups and battery drain on flagship devices.
 */
object NetworkClients {
    private const val HTTP_CACHE_SIZE_BYTES = 25L * 1024L * 1024L // 25 MiB

    @Volatile
    private var appCacheDir: File? = null

    fun init(context: Context) {
        if (appCacheDir == null) {
            appCacheDir = File(context.applicationContext.cacheDir, "watcher_http_cache")
        }
    }

    private val sharedConnectionPool: ConnectionPool by lazy {
        ConnectionPool(
            maxIdleConnections = 8,
            keepAliveDuration = 3,
            timeUnit = TimeUnit.MINUTES
        )
    }

    val baseClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectionPool(sharedConnectionPool)
            .retryOnConnectionFailure(true)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(18, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .apply {
                appCacheDir?.let { dir ->
                    cache(Cache(dir, HTTP_CACHE_SIZE_BYTES))
                }
            }
            .build()
    }

    val justWatchClient: OkHttpClient by lazy {
        baseClient.newBuilder()
            .connectTimeout(14, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(14, TimeUnit.SECONDS)
            .build()
    }

    val rottenTomatoesClient: OkHttpClient by lazy {
        baseClient.newBuilder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    val imageClient: OkHttpClient by lazy {
        baseClient.newBuilder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(14, TimeUnit.SECONDS)
            .build()
    }
}
