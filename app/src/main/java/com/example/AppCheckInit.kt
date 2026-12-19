package com.example

import android.content.Context
import android.util.Log
import com.aistudio.tellme.kqmtxz.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory

private const val TAG = "AppCheckInit"

/**
 * Configures Firebase App Check as optional and non-blocking:
 * - DEBUG builds use DebugAppCheckProviderFactory (debug token logged to Logcat only).
 * - RELEASE builds use PlayIntegrityAppCheckProviderFactory.
 * Failures never block RTDB, Gemini, or chat features and are never shown in UI.
 */
fun configureAppCheck(context: Context) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        val appCheck = FirebaseAppCheck.getInstance()
        if (BuildConfig.DEBUG) {
            appCheck.installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.d(TAG, "DebugAppCheckProviderFactory installed.")
        } else {
            appCheck.installAppCheckProviderFactory(
                PlayIntegrityAppCheckProviderFactory.getInstance()
            )
            Log.d(TAG, "PlayIntegrityAppCheckProviderFactory installed.")
        }

        // Non-blocking token warm-up: failures are only logged to Logcat.
        appCheck.getAppCheckToken(false)
            .addOnSuccessListener { token ->
                Log.d(TAG, "AppCheck token ready (expires=${token.expireTimeMillis}).")
            }
            .addOnFailureListener { err ->
                Log.e(TAG, "AppCheck failed, continue without enforcement", err)
            }
    } catch (e: Throwable) {
        Log.e(TAG, "AppCheck failed, continue without enforcement", e)
    }
}

