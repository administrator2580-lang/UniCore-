package com.example.data.repository

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.unicore.core.CoreRuntimeConfig
import com.example.security.InputValidator
import com.example.security.RateLimiter
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

@SuppressLint("DiscouragedApi")
private fun resolveDefaultWebClientId(context: Context): String? {
    return try {
        val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
        if (resId != 0) context.getString(resId).takeIf { it.isNotBlank() } else null
    } catch (_: Exception) {
        null
    }
}

fun attemptAutoSignIn(
    context: Context,
    credentialManager: CredentialManager?,
    onAuthSuccess: () -> Unit,
    onUnauthenticated: () -> Unit,
    scope: CoroutineScope
) {
    if (runCatching { Firebase.auth.currentUser }.getOrNull() != null) {
        onAuthSuccess()
        return
    }
    if (credentialManager == null) {
        onUnauthenticated()
        return
    }
    val clientId = resolveDefaultWebClientId(context) ?: run {
        onUnauthenticated()
        return
    }
    val googleIdOption = GetGoogleIdOption.Builder()
        .setFilterByAuthorizedAccounts(true)
        .setServerClientId(clientId)
        .setAutoSelectEnabled(true)
        .build()
    val request = GetCredentialRequest.Builder()
        .addCredentialOption(googleIdOption)
        .build()

    scope.launch {
        try {
            val cred = credentialManager.getCredential(context, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                onAuthSuccess()
            } else {
                onUnauthenticated()
            }
        } catch (_: Throwable) {
            onUnauthenticated()
        }
    }
}

fun onGoogleSignInClicked(
    context: Context,
    credentialManager: CredentialManager?,
    rateLimiter: RateLimiter,
    onAuthSuccess: () -> Unit,
    onAuthError: (String) -> Unit,
    scope: CoroutineScope,
    onAuthCancelled: () -> Unit = {}
) {
    scope.launch {
        if (credentialManager == null) {
            onAuthError("Google Credential Manager is unavailable on this device.")
            return@launch
        }
        when (val decision = rateLimiter.checkAndConsume(RateLimiter.Bucket.AUTH)) {
            is RateLimiter.Decision.Blocked -> {
                onAuthError(decision.reason)
                return@launch
            }
            RateLimiter.Decision.Allowed -> Unit
        }

        val clientId = resolveDefaultWebClientId(context) ?: run {
            onAuthError("Google Sign-In configuration missing.")
            return@launch
        }

        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        try {
            val activityContext = context as? Activity
                ?: throw IllegalStateException("Activity context required for Google Sign-In.")
            val cred = credentialManager.getCredential(activityContext, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                rateLimiter.resetBucket(RateLimiter.Bucket.AUTH)
                onAuthSuccess()
            } else {
                onAuthError("Unexpected credential type received.")
            }
        } catch (e: GetCredentialCancellationException) {
            if (CoreRuntimeConfig.isDebugBuild) Log.w("Auth", "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
            onAuthCancelled()
        } catch (e: NoCredentialException) {
            if (CoreRuntimeConfig.isDebugBuild) Log.e("Auth", "NoCredentialException during Google Sign-In", e)
            onAuthError(
                if (CoreRuntimeConfig.isDebugBuild) {
                    "No Google credential available. Check: 1) Google account is signed in on phone, 2) Both SHA-1 & SHA-256 are saved in Firebase Console, 3) Wait ~5 min for sync."
                } else {
                    "No Google account is currently available for sign-in on this device. Add or sign in to a Google account in device settings and try again."
                }
            )
        } catch (e: GetCredentialProviderConfigurationException) {
            if (CoreRuntimeConfig.isDebugBuild) Log.e("Auth", "Provider configuration error", e)
            onAuthError("Google Play Services Credential Provider is unavailable or needs an update on this device.")
        } catch (e: GetCredentialUnsupportedException) {
            if (CoreRuntimeConfig.isDebugBuild) Log.e("Auth", "Credential Manager unsupported", e)
            onAuthError("Google Credential Manager is not supported on this device.")
        } catch (e: GetCredentialException) {
            if (CoreRuntimeConfig.isDebugBuild) Log.e("Auth", "Credential error (${e.type})", e)
            val msg = e.message.orEmpty()
            val friendly = if (CoreRuntimeConfig.isDebugBuild && (msg.contains("28444") || msg.contains("Developer console", ignoreCase = true))) {
                "OAuth config mismatch (28444): verify SHA-1/SHA-256 for com.aistudio.unicore.kxmpzq and enable Google Sign-In in Firebase Auth."
            } else {
                "Google Sign-In could not be completed. Please try again."
            }
            onAuthError(friendly)
        } catch (e: FirebaseAuthException) {
            if (CoreRuntimeConfig.isDebugBuild) Log.e("Auth", "FirebaseAuthException (${e.errorCode})", e)
            val friendly = when (e.errorCode) {
                "ERROR_OPERATION_NOT_ALLOWED" ->
                    if (CoreRuntimeConfig.isDebugBuild) {
                        "Google Sign-In is disabled in Firebase Console -> Authentication -> Sign-in method."
                    } else {
                        "Google Sign-In is temporarily unavailable. Please contact support."
                    }
                "ERROR_USER_DISABLED" ->
                    "This account has been disabled."
                else ->
                    "Sign-in failed. Please try again."
            }
            onAuthError(friendly)
        } catch (e: Exception) {
            if (CoreRuntimeConfig.isDebugBuild) Log.e("Auth", "Google Sign-In failed", e)
            onAuthError(InputValidator.safeUserErrorMessage(e, "Google Sign-In failed. Please try again."))
        }
    }
}

fun signOut(
    credentialManager: CredentialManager?,
    scope: CoroutineScope,
    onSignOutComplete: () -> Unit = {}
) {
    scope.launch {
        withContext(NonCancellable) {
            try {
                credentialManager?.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Throwable) {
                if (CoreRuntimeConfig.isDebugBuild) Log.w("Auth", "Failed to clear credential state: ${e.message}")
            } finally {
                runCatching { Firebase.auth.signOut() }
                onSignOutComplete()
            }
        }
    }
}
