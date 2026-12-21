package com.example

import android.app.Application
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.example.data.TellmeMediaCacheManager
import com.example.data.db
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class TellmeApplication : Application(), ImageLoaderFactory {
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        if (TellmeFirebaseBootstrap.ensureInitialized(this)) {
            runCatching {
                db.setPersistenceEnabled(true)
                db.setPersistenceCacheSizeBytes(10L * 1024L * 1024L) // Cap RTDB disk cache to 10 MB
            }
        }
        // Automatically trim old cache/temp files to max 20 MB on startup
        appScope.launch {
            TellmeMediaCacheManager.evictToLimit(this@TellmeApplication)
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
            }
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.15)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("image_cache"))
                    .maxSizeBytes(TellmeMediaCacheManager.MAX_MEDIA_CACHE_BYTES) // Strict 20 MB max
                    .build()
            }
            .allowHardware(false)
            .crossfade(false)
            .build()
    }
}
