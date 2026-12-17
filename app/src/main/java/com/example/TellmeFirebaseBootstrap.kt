package com.example

import android.content.Context
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

object TellmeFirebaseBootstrap {
    private const val TAG = "TellmeFirebase"

    @Volatile
    private var lastErrorMessage: String? = null

    fun getLastError(): String? = lastErrorMessage

    @Synchronized
    fun ensureInitialized(context: Context): Boolean {
        val appContext = context.applicationContext ?: context
        if (runCatching { FirebaseApp.getApps(appContext).isNotEmpty() }.getOrDefault(false)) {
            lastErrorMessage = null
            return true
        }

        val defaultInit = runCatching { FirebaseApp.initializeApp(appContext) }
            .onFailure { err ->
                Log.w(TAG, "Default FirebaseApp.initializeApp threw: ${err.message}", err)
            }
            .getOrNull()
        if (defaultInit != null || runCatching { FirebaseApp.getApps(appContext).isNotEmpty() }.getOrDefault(false)) {
            lastErrorMessage = null
            return true
        }

        val googleAppId = resolveStringResource(appContext, context, "google_app_id")
        val googleApiKey = resolveStringResource(appContext, context, "google_api_key")
        if (googleAppId.isNullOrBlank() || googleApiKey.isNullOrBlank()) {
            lastErrorMessage =
                "Resource Firebase (google_app_id / google_api_key) tidak ditemukan di APK. Pastikan file app/google-services.json sesuai dengan applicationId com.aistudio.tellme.kqmtxz."
            Log.e(TAG, lastErrorMessage!!)
            return false
        }

        val builder = FirebaseOptions.Builder()
            .setApplicationId(googleAppId)
            .setApiKey(googleApiKey)

        resolveStringResource(appContext, context, "firebase_database_url")?.let {
            builder.setDatabaseUrl(it)
        }
        resolveStringResource(appContext, context, "gcm_defaultSenderId")?.let {
            builder.setGcmSenderId(it)
        }
        resolveStringResource(appContext, context, "google_storage_bucket")?.let {
            builder.setStorageBucket(it)
        }
        resolveStringResource(appContext, context, "project_id")?.let {
            builder.setProjectId(it)
        }

        val fallbackInit = runCatching {
            FirebaseApp.initializeApp(appContext, builder.build())
        }.onFailure { err ->
            lastErrorMessage = err.localizedMessage ?: "Gagal menginisialisasi FirebaseApp"
            Log.e(TAG, "Fallback FirebaseApp.initializeApp failed", err)
        }.getOrNull()

        val ready = fallbackInit != null ||
            runCatching { FirebaseApp.getApps(appContext).isNotEmpty() }.getOrDefault(false)
        if (ready) {
            lastErrorMessage = null
        }
        return ready
    }

    fun safeAuth(context: Context): FirebaseAuth? {
        if (!ensureInitialized(context)) return null
        return runCatching { Firebase.auth }.getOrNull()
    }

    @Suppress("DiscouragedApi")
    private fun resolveStringResource(
        appContext: Context,
        context: Context,
        resourceName: String
    ): String? {
        val packages = listOf(
            appContext.packageName,
            context.packageName,
            "com.aistudio.tellme.kqmtxz"
        ).distinct()

        for (pkg in packages) {
            val id = runCatching {
                appContext.resources.getIdentifier(resourceName, "string", pkg)
            }.getOrDefault(0)
            if (id != 0) {
                val value = runCatching { appContext.getString(id) }.getOrNull()
                if (!value.isNullOrBlank()) return value
            }
        }

        // Reflection fallback against compiled R.string if getIdentifier is restricted/mismatched
        val rFieldId = runCatching {
            val rStringClass = Class.forName("com.aistudio.tellme.kqmtxz.R\$string")
            rStringClass.getField(resourceName).getInt(null)
        }.getOrDefault(0)
        if (rFieldId != 0) {
            val value = runCatching { appContext.getString(rFieldId) }.getOrNull()
            if (!value.isNullOrBlank()) return value
        }

        return null
    }
}
