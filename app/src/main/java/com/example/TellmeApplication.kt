package com.example

import android.app.Application
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import com.example.data.db

class TellmeApplication : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        if (TellmeFirebaseBootstrap.ensureInitialized(this)) {
            runCatching {
                db.setPersistenceEnabled(true)
            }
            configureAppCheck(this)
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
            .allowHardware(false)
            .crossfade(false)
            .build()
    }
}
