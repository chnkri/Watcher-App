package com.example

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.remote.NetworkClients

/**
 * Initializes shared HTTP/2 connection pooling and a flagship-tuned Coil ImageLoader
 * (GPU hardware bitmaps, 22% RAM cache, 64 MiB disk cache, short crossfade) for
 * smooth 120Hz QHD+ scrolling and low battery drain on Galaxy S26 Ultra and OnePlus 12.
 */
class WatcherApplication : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        NetworkClients.init(this)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient { NetworkClients.imageClient }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.22)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("watcher_image_cache"))
                    .maxSizeBytes(64L * 1024L * 1024L) // 64 MiB poster & icon disk cache
                    .build()
            }
            .allowHardware(true)
            .respectCacheHeaders(false)
            .crossfade(160)
            .build()
    }
}
