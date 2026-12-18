package com.example

import android.content.Context
import android.content.Intent
import android.util.Log
import com.aistudio.tellme.kqmtxz.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory
import com.google.firebase.appcheck.recaptcha.RecaptchaAppCheckProviderFactory
import java.util.UUID

private const val TAG = "AppCheckInit"

private const val DEBUG_TOKEN_EXTRA = "FIREBASE_APPCHECK_DEBUG_TOKEN"
private const val DEBUG_STORE_PREFIX = "com.google.firebase.appcheck.debug.store."
private const val DEBUG_SECRET_KEY = "com.google.firebase.appcheck.debug.DEBUG_SECRET"
private const val RECAPTCHA_SITE_KEY_RES = "recaptcha_site_key"

fun configureAppCheck(context: Context, intent: Intent?) {
    try {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }

        if (BuildConfig.DEBUG) {
            val persistenceKey = FirebaseApp.getInstance().persistenceKey
            val prefs = context.getSharedPreferences(
                "$DEBUG_STORE_PREFIX$persistenceKey",
                Context.MODE_PRIVATE
            )
            val intentDebugToken = intent?.getStringExtra(DEBUG_TOKEN_EXTRA)?.trim()
            val storedToken = prefs.getString(DEBUG_SECRET_KEY, null)?.trim()

            val activeDebugToken = when {
                !intentDebugToken.isNullOrEmpty() -> {
                    // Must use synchronous commit() before installing DebugAppCheckProviderFactory.
                    prefs.edit()
                        .putString(DEBUG_SECRET_KEY, intentDebugToken)
                        .commit()
                    Log.w(TAG, "App Check debug secret loaded from Intent extra.")
                    intentDebugToken
                }
                storedToken.isNullOrEmpty() -> {
                    // Generate a stable debug secret on physical devices so the user can whitelist it once.
                    val generated = UUID.randomUUID().toString()
                    prefs.edit()
                        .putString(DEBUG_SECRET_KEY, generated)
                        .commit()
                    Log.w(TAG, "Generated new App Check debug token.")
                    generated
                }
                else -> {
                    Log.d(TAG, "Using existing local App Check debug secret.")
                    storedToken
                }
            }

            // Always log the debug token in DEBUG builds so it can be copied from Logcat
            // into Firebase Console > App Check > Apps > Manage debug tokens.
            Log.w(
                TAG,
                "APP_CHECK_DEBUG_TOKEN (register in Firebase Console > App Check > Debug tokens): $activeDebugToken"
            )
            Log.w(
                "FirebaseAppCheckDebug",
                "Enter this debug secret into the allow list in the Firebase Console for your project: $activeDebugToken"
            )

            val appCheck = FirebaseAppCheck.getInstance()
            appCheck.installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )
            Log.d(TAG, "DebugAppCheckProviderFactory installed (Play Integrity is NOT used).")

            // Log token exchange outcome in Logcat to make debugging immediate.
            appCheck.getAppCheckToken(false)
                .addOnSuccessListener { token ->
                    Log.d(TAG, "App Check debug token exchange succeeded (expires=${token.expireTimeMillis}).")
                }
                .addOnFailureListener { err ->
                    Log.e(
                        TAG,
                        "App Check debug token rejected. Register this token in Firebase Console > App Check > Debug tokens: $activeDebugToken",
                        err
                    )
                }
        } else {
            val resId = context.resources.getIdentifier(
                RECAPTCHA_SITE_KEY_RES,
                "string",
                context.packageName
            )
            if (resId != 0) {
                val siteKey = context.getString(resId)
                if (siteKey.isNotBlank()) {
                    FirebaseAppCheck.getInstance().installAppCheckProviderFactory(
                        RecaptchaAppCheckProviderFactory.getInstance(siteKey)
                    )
                    Log.d(TAG, "RecaptchaAppCheckProviderFactory installed.")
                } else {
                    Log.e(TAG, "recaptcha_site_key resource string is blank.")
                }
            } else {
                Log.e(TAG, "recaptcha_site_key string resource not found in package.")
            }
        }
    } catch (e: Exception) {
        Log.e(TAG, "Failed to initialize Firebase App Check", e)
    }
}

/**
 * Returns the local App Check debug token on debug builds so developers can
 * register it once in Firebase Console -> App Check -> Manage debug tokens.
 */
fun getAppCheckDebugToken(context: Context): String? {
    if (!BuildConfig.DEBUG) return null
    return runCatching {
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        val persistenceKey = FirebaseApp.getInstance().persistenceKey
        val prefs = context.getSharedPreferences(
            "$DEBUG_STORE_PREFIX$persistenceKey",
            Context.MODE_PRIVATE
        )
        prefs.getString(DEBUG_SECRET_KEY, null)?.takeIf { it.isNotBlank() }
    }.getOrNull()
}
