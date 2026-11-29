package com.example.data.remote

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.MutableContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.Credential
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import com.example.R
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

private const val TAG = "Auth"

fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

object AuthManager {

    private val credentialMutex = Mutex()
    @Volatile
    private var activeAutoSignInJob: Job? = null

    suspend fun attemptAutoSignIn(
        context: Context,
        credentialManager: CredentialManager
    ): Boolean {
        if (Firebase.auth.currentUser != null) {
            return true
        }
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            return false
        }
        if (clientId.isBlank()) {
            return false
        }

        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return credentialMutex.withLock {
            try {
                val activity = context.findActivity() ?: return@withLock false
                val uiContext = MutableContextWrapper(activity)
                val cred = credentialManager.getCredential(uiContext, request).credential
                if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                    val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
                    Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
                    true
                } else {
                    false
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.d(TAG, "Silent auto sign-in skipped: ${e.javaClass.simpleName}: ${e.message}")
                false
            }
        }
    }

    fun onGoogleSignInClicked(
        context: Context,
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        onAuthSuccess: () -> Unit,
        onAuthError: (String) -> Unit,
        onAuthCancelled: (String?) -> Unit = {}
    ) {
        val clientId = try {
            context.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            onAuthError("Google Sign-In configuration missing: default_web_client_id not found")
            return
        }
        if (clientId.isBlank()) {
            onAuthError("Google Sign-In Web Client ID is empty.")
            return
        }

        val activity = context.findActivity()
        if (activity == null) {
            onAuthError("Activity context unavailable for Google Sign-In.")
            return
        }
        val activeCredentialManager = CredentialManager.create(activity)
        val uiContext = MutableContextWrapper(activity)

        val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = clientId).build()
        val request = GetCredentialRequest.Builder()
            .addCredentialOption(signInOption)
            .build()

        scope.launch {
            activeAutoSignInJob?.cancel()
            credentialMutex.withLock {
                try {
                    val cred = activeCredentialManager.getCredential(uiContext, request).credential
                    handleGoogleCredential(cred, onAuthSuccess, onAuthError)
                } catch (e: GetCredentialCancellationException) {
                    Log.w(TAG, "Google Sign-In flow cancelled or dismissed: ${e.message}", e)
                    onAuthCancelled(e.message)
                } catch (e: NoCredentialException) {
                    Log.w(TAG, "GetSignInWithGoogleOption returned NoCredentialException, trying GetGoogleIdOption fallback", e)
                    tryFallbackGoogleIdSignIn(
                        uiContext = uiContext,
                        credentialManager = activeCredentialManager,
                        clientId = clientId,
                        onAuthSuccess = onAuthSuccess,
                        onAuthError = onAuthError,
                        onAuthCancelled = onAuthCancelled
                    )
                } catch (e: GetCredentialUnsupportedException) {
                    Log.w(TAG, "Credential Manager unsupported: ${e.message}", e)
                    onAuthError("Google Play Services Credential Manager is unavailable or outdated on this device.")
                } catch (e: GetCredentialProviderConfigurationException) {
                    Log.e(TAG, "Google Sign-In provider configuration error", e)
                    onAuthError("Google Sign-In configuration error: ${e.localizedMessage ?: e.message ?: "Provider misconfigured"}")
                } catch (e: GetCredentialException) {
                    Log.e(TAG, "Credential Manager exception during Google Sign-In", e)
                    onAuthError(e.localizedMessage ?: e.message ?: "Google Sign-In failed")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e(TAG, "Google Sign-In failed", e)
                    onAuthError(e.localizedMessage ?: "Google Sign-In failed")
                }
            }
        }
    }

    private suspend fun tryFallbackGoogleIdSignIn(
        uiContext: Context,
        credentialManager: CredentialManager,
        clientId: String,
        onAuthSuccess: () -> Unit,
        onAuthError: (String) -> Unit,
        onAuthCancelled: (String?) -> Unit
    ) {
        val fallbackOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(false)
            .build()
        val fallbackRequest = GetCredentialRequest.Builder()
            .addCredentialOption(fallbackOption)
            .build()
        try {
            val cred = credentialManager.getCredential(uiContext, fallbackRequest).credential
            handleGoogleCredential(cred, onAuthSuccess, onAuthError)
        } catch (e: GetCredentialCancellationException) {
            Log.w(TAG, "Google Sign-In fallback cancelled or dismissed: ${e.message}", e)
            onAuthCancelled(e.message)
        } catch (e: NoCredentialException) {
            Log.w(TAG, "No Google account found on device", e)
            onAuthError("No Google account found on this device. Please sign in to a Google account in device Settings first.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Google Sign-In fallback failed", e)
            onAuthError(e.localizedMessage ?: "Google Sign-In failed")
        }
    }

    private suspend fun handleGoogleCredential(
        cred: Credential,
        onAuthSuccess: () -> Unit,
        onAuthError: (String) -> Unit
    ) {
        if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            val token = GoogleIdTokenCredential.createFrom(cred.data).idToken
            Firebase.auth.signInWithCredential(GoogleAuthProvider.getCredential(token, null)).await()
            onAuthSuccess()
        } else {
            onAuthError("Unexpected credential type received.")
        }
    }

    fun signOut(
        credentialManager: CredentialManager,
        scope: CoroutineScope,
        onBeforeSignOut: suspend () -> Unit = {},
        onSignOutComplete: () -> Unit = {}
    ) {
        scope.launch {
            withContext(NonCancellable) {
                try {
                    onBeforeSignOut()
                    credentialManager.clearCredentialState(ClearCredentialStateRequest())
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to clear credential state: ${e.message}")
                } finally {
                    Firebase.auth.signOut()
                    onSignOutComplete()
                }
            }
        }
    }
}
