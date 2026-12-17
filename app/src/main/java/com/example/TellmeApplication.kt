package com.example

import android.app.Application

class TellmeApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        TellmeFirebaseBootstrap.ensureInitialized(this)
    }
}
