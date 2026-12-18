package com.example

import android.app.Application
import android.os.Build
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import com.example.data.TellmeRepository
import com.google.firebase.database.FirebaseDatabase

class TellmeApplication : Application(), ImageLoaderFactory {
    override fun onCreate() {
        super.onCreate()
        if (TellmeFirebaseBootstrap.ensureInitialized(this)) {
            runCatching {
                FirebaseDatabase.getInstance(TellmeRepository.BASE_URL).setPersistenceEnabled(true)
            }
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
