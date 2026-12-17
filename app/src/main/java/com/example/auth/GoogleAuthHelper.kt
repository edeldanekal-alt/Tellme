package com.example.auth

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.MutableContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.TellmeFirebaseBootstrap
import com.example.data.TellmePreferences
import com.example.data.awaitResult
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val AUTH_TAG = "TellmeAuth"

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Suppress("DEPRECATION")
object GoogleAuthHelper {

    @Suppress("DiscouragedApi")
    private fun resolveWebClientId(context: Context): String? {
        val resId = context.resources.getIdentifier(
            "default_web_client_id",
            "string",
            context.packageName
        )
        if (resId == 0) return null
        return runCatching { context.getString(resId) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
    }

    suspend fun attemptAutoSignIn(context: Context): FirebaseUser? {
        val firebaseAuth = TellmeFirebaseBootstrap.safeAuth(context) ?: return null
        firebaseAuth.currentUser?.let { return it }

        // After manual logout, do NOT silently sign back in so user can choose among Gmail accounts
        if (TellmePreferences(context.applicationContext).isExplicitlySignedOut()) {
            return null
        }

        val activity = context.findActivity() ?: return null
        val clientId = resolveWebClientId(context) ?: return null

        val credentialManager = CredentialManager.create(context)
        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return try {
            val cred = credentialManager.getCredential(MutableContextWrapper(activity), request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val authResult = firebaseAuth
                    .signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                    .awaitResult()
                authResult.user ?: firebaseAuth.currentUser
            } else {
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    fun signInWithGoogle(
        context: Context,
        scope: CoroutineScope,
        onSuccess: (FirebaseUser) -> Unit,
        onCancelled: () -> Unit,
        onNeedsLegacyPicker: (Intent) -> Unit,
        onError: (String) -> Unit
    ) {
        val activity = context.findActivity()
        if (activity == null) {
            onError("Tidak dapat membuka Google Sign-In tanpa Activity")
            return
        }
        val clientId = resolveWebClientId(context)
        if (clientId == null) {
            onError("Konfigurasi Google Sign-In (default_web_client_id) belum tersedia")
            return
        }

        val firebaseAuth = TellmeFirebaseBootstrap.safeAuth(context)
        if (firebaseAuth == null) {
            onError(
                TellmeFirebaseBootstrap.getLastError()
                    ?: "Firebase belum terinisialisasi pada aplikasi ini"
            )
            return
        }

        val prefs = TellmePreferences(context.applicationContext)
        val credentialManager = CredentialManager.create(context)

        scope.launch {
            val wasSignedOut = prefs.isExplicitlySignedOut()
            if (wasSignedOut) {
                // Ensure both Credential Manager & Play Services clear any sticky previous selection
                runCatching {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                }
                runCatching {
                    val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                        .requestIdToken(clientId)
                        .requestEmail()
                        .build()
                    GoogleSignIn.getClient(activity, gso).signOut().awaitResult()
                }
            }

            // Primary: Credential Manager showing ALL Gmail accounts (filterByAuthorizedAccounts = false, autoSelectEnabled = false)
            val allAccountsOption = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(false)
                .setAutoSelectEnabled(false)
                .setServerClientId(clientId)
                .build()
            val primaryRequest = GetCredentialRequest.Builder()
                .addCredentialOption(allAccountsOption)
                .build()

            try {
                val cred = credentialManager.getCredential(
                    MutableContextWrapper(activity),
                    primaryRequest
                ).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    val result = firebaseAuth
                        .signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                        .awaitResult()
                    val user = result.user ?: firebaseAuth.currentUser
                    if (user != null) {
                        prefs.setExplicitSignedOut(false)
                        onSuccess(user)
                    } else {
                        onError("Gagal mengambil data akun Google")
                    }
                    return@launch
                }
            } catch (e: GetCredentialCancellationException) {
                Log.w(AUTH_TAG, "Google account chooser cancelled: ${e.message}", e)
                onCancelled()
                return@launch
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(AUTH_TAG, "GetGoogleIdOption chooser fallback triggered: ${e.message}")
            }

            // Secondary: GetSignInWithGoogleOption dialog
            val buttonOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
            val secondaryRequest = GetCredentialRequest.Builder()
                .addCredentialOption(buttonOption)
                .build()

            try {
                val cred = credentialManager.getCredential(
                    MutableContextWrapper(activity),
                    secondaryRequest
                ).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    val result = firebaseAuth
                        .signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                        .awaitResult()
                    val user = result.user ?: firebaseAuth.currentUser
                    if (user != null) {
                        prefs.setExplicitSignedOut(false)
                        onSuccess(user)
                    } else {
                        onError("Gagal mengambil data akun Google")
                    }
                } else {
                    onError("Kredensial Google tidak valid")
                }
            } catch (e: GetCredentialCancellationException) {
                Log.w(AUTH_TAG, "Google Sign-In flow cancelled: ${e.message}", e)
                onCancelled()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(AUTH_TAG, "CredentialManager unavailable on device, opening Android Gmail account chooser", e)
                val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                    .requestIdToken(clientId)
                    .requestEmail()
                    .build()
                val client = GoogleSignIn.getClient(activity, gso)
                runCatching { client.signOut().awaitResult() }
                onNeedsLegacyPicker(client.signInIntent)
            }
        }
    }

    fun handleLegacySignInResult(
        context: Context,
        data: Intent?,
        scope: CoroutineScope,
        onSuccess: (FirebaseUser) -> Unit,
        onCancelled: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (data == null) {
            onCancelled()
            return
        }
        val firebaseAuth = TellmeFirebaseBootstrap.safeAuth(context)
        if (firebaseAuth == null) {
            onError("Firebase belum terinisialisasi pada aplikasi ini")
            return
        }
        val prefs = TellmePreferences(context.applicationContext)
        scope.launch {
            try {
                val account = GoogleSignIn.getSignedInAccountFromIntent(data).getResult(ApiException::class.java)
                val token = account?.idToken
                if (token.isNullOrBlank()) {
                    onError("Token akun Gmail tidak ditemukan")
                    return@launch
                }
                val result = firebaseAuth
                    .signInWithCredential(GoogleAuthProvider.getCredential(token, null))
                    .awaitResult()
                val user = result.user ?: firebaseAuth.currentUser
                if (user != null) {
                    prefs.setExplicitSignedOut(false)
                    onSuccess(user)
                } else {
                    onError("Gagal masuk dengan akun Gmail tersebut")
                }
            } catch (e: ApiException) {
                if (e.statusCode == 12501 || e.statusCode == 16) {
                    onCancelled()
                } else {
                    onError(e.localizedMessage ?: "Login Gmail gagal (${e.statusCode})")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onError(e.localizedMessage ?: "Login dengan Google gagal")
            }
        }
    }

    fun signOut(
        context: Context,
        scope: CoroutineScope,
        onComplete: () -> Unit
    ) {
        val credentialManager = CredentialManager.create(context)
        val prefs = TellmePreferences(context.applicationContext)
        val clientId = resolveWebClientId(context)
        scope.launch {
            withContext(NonCancellable) {
                runCatching { prefs.setExplicitSignedOut(true) }
                runCatching {
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                }.onFailure { e ->
                    Log.w(AUTH_TAG, "Failed to clear credential state: ${e.message}")
                }
                if (clientId != null) {
                    runCatching {
                        val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                            .requestIdToken(clientId)
                            .requestEmail()
                            .build()
                        GoogleSignIn.getClient(context, gso).signOut().awaitResult()
                    }
                }
                TellmeFirebaseBootstrap.safeAuth(context)?.signOut()
                onComplete()
            }
        }
    }
}
