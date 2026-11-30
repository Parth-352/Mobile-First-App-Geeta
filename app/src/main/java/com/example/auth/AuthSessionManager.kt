package com.example.auth

import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.example.R
import com.example.core.AppAnalytics
import com.example.core.AppErrorTracker
import com.example.data.NetworkMonitor
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential.Companion.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

/**
 * Represents the verified persistent authentication session state across app restarts.
 */
sealed interface AuthSessionState {
    /** Cold-start check: validating persisted Firebase token or silently restoring via Credential Manager. */
    data object Restoring : AuthSessionState

    /** Active, token-validated Firebase user session. */
    data class Authenticated(val user: FirebaseUser) : AuthSessionState

    /** No active session (user has not signed in yet, explicitly signed out, or revoked token requires re-auth). */
    data class Unauthenticated(val noticeMessage: String? = null) : AuthSessionState
}

/**
 * Manages persistent user authentication sessions across app restarts using Firebase Auth
 * and Jetpack Credential Manager:
 *
 * 1. Preserves Firebase Auth's persisted user across cold restarts (including offline starts).
 * 2. Validates / refreshes the Firebase ID token proactively so stale or revoked tokens never
 *    surface invalid-token errors in Firestore or Firebase AI Logic.
 * 3. Transparently recovers expired/invalid sessions via silent Credential Manager re-sign-in
 *    (`GetGoogleIdOption` with `filterByAuthorizedAccounts = true`).
 * 4. Respects explicit user sign-out (`NonCancellable` Credential Manager clear + Firebase signOut)
 *    so signing out does not immediately auto-sign the user back in.
 */
class AuthSessionManager(context: Context) {

    companion object {
        private const val TAG = "AuthSessionManager"
        private const val PREFS_NAME = "gita_bodh_auth_session"
        private const val KEY_EXPLICIT_SIGN_OUT = "explicit_sign_out"
        private const val KEY_HAD_SIGNED_IN = "had_signed_in"
        private const val TOKEN_CHECK_INTERVAL_MS = 20L * 60L * 1000L // 20 minutes
    }

    private val appContext = context.applicationContext
    private val networkMonitor = NetworkMonitor.getInstance(appContext)
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val firebaseAuth: FirebaseAuth? = runCatching { Firebase.auth }.getOrNull()

    private val _sessionState = MutableStateFlow<AuthSessionState>(
        initialState()
    )
    val sessionState: StateFlow<AuthSessionState> = _sessionState.asStateFlow()

    @Volatile
    private var lastTokenValidationMs: Long = 0L

    @Volatile
    private var isRestoringOrRefreshing: Boolean = false

    private val authStateListener = FirebaseAuth.AuthStateListener { auth ->
        val user = auth.currentUser
        if (user != null) {
            markSignedInPersisted()
            _sessionState.value = AuthSessionState.Authenticated(user)
        } else if (!isRestoringOrRefreshing) {
            _sessionState.value = AuthSessionState.Unauthenticated()
        }
    }

    private val idTokenListener = FirebaseAuth.IdTokenListener { auth ->
        val user = auth.currentUser
        if (user != null) {
            lastTokenValidationMs = System.currentTimeMillis()
            if (_sessionState.value !is AuthSessionState.Authenticated) {
                _sessionState.value = AuthSessionState.Authenticated(user)
            }
        }
    }

    init {
        firebaseAuth?.addAuthStateListener(authStateListener)
        firebaseAuth?.addIdTokenListener(idTokenListener)
    }

    private fun initialState(): AuthSessionState {
        val existingUser = firebaseAuth?.currentUser
        if (existingUser != null) {
            return AuthSessionState.Authenticated(existingUser)
        }
        if (!networkMonitor.isCurrentlyOnline()) {
            return AuthSessionState.Unauthenticated()
        }
        val explicitlySignedOut = prefs.getBoolean(KEY_EXPLICIT_SIGN_OUT, false)
        val hadSignedInBefore = prefs.getBoolean(KEY_HAD_SIGNED_IN, false)
        return if (!explicitlySignedOut && hadSignedInBefore) {
            AuthSessionState.Restoring
        } else {
            AuthSessionState.Unauthenticated()
        }
    }

    fun markSignedInPersisted() {
        prefs.edit()
            .putBoolean(KEY_EXPLICIT_SIGN_OUT, false)
            .putBoolean(KEY_HAD_SIGNED_IN, true)
            .commit()
    }

    /**
     * Called on cold start and foreground resume to validate persisted Firebase sessions
     * or silently restore an authorized Google session via Credential Manager.
     */
    suspend fun restoreOrValidateSession(
        activityContext: Context,
        credentialManager: CredentialManager?,
        forceCheck: Boolean = false
    ) {
        val auth = firebaseAuth ?: run {
            _sessionState.value = AuthSessionState.Unauthenticated()
            return
        }

        val now = System.currentTimeMillis()
        val currentUser = auth.currentUser
        val online = networkMonitor.isCurrentlyOnline()

        // Case 1: Firebase already has a persisted user on disk across app restarts (Google or Phone).
        if (currentUser != null) {
            markSignedInPersisted()
            if (!online || (!forceCheck && now - lastTokenValidationMs < TOKEN_CHECK_INTERVAL_MS)) {
                _sessionState.value = AuthSessionState.Authenticated(currentUser)
                return
            }

            // Validate / refresh the ID token cleanly without signing out offline users.
            val tokenValid = validateOrRefreshIdToken(currentUser)
            if (tokenValid) {
                lastTokenValidationMs = System.currentTimeMillis()
                _sessionState.value = AuthSessionState.Authenticated(currentUser)
                return
            }

            // Persisted token was revoked or invalid on the server: attempt silent Credential Manager recovery.
            Log.w(TAG, "Persisted Firebase token invalid/revoked; attempting silent Credential Manager recovery.")
            isRestoringOrRefreshing = true
            try {
                val recoveredUser = trySilentCredentialManagerSignIn(activityContext, credentialManager)
                if (recoveredUser != null) {
                    lastTokenValidationMs = System.currentTimeMillis()
                    markSignedInPersisted()
                    _sessionState.value = AuthSessionState.Authenticated(recoveredUser)
                    return
                }

                // Silent recovery not available — cleanly clear the stale token so the user never sees invalid-token errors.
                clearStaleSession(credentialManager)
                _sessionState.value = AuthSessionState.Unauthenticated(
                    noticeMessage = "तुमच्या खात्याची सत्र मुदत संपली आहे. कृपया पुन्हा साइन इन करा."
                )
            } finally {
                isRestoringOrRefreshing = false
            }
            return
        }

        // Case 2: No persisted FirebaseUser — skip network restore immediately if offline or explicitly signed out.
        val explicitlySignedOut = prefs.getBoolean(KEY_EXPLICIT_SIGN_OUT, false)
        if (!online || explicitlySignedOut || credentialManager == null) {
            _sessionState.value = AuthSessionState.Unauthenticated()
            return
        }

        isRestoringOrRefreshing = true
        try {
            val restoredUser = trySilentCredentialManagerSignIn(activityContext, credentialManager)
            if (restoredUser != null) {
                lastTokenValidationMs = System.currentTimeMillis()
                markSignedInPersisted()
                _sessionState.value = AuthSessionState.Authenticated(restoredUser)
            } else {
                _sessionState.value = AuthSessionState.Unauthenticated()
            }
        } finally {
            isRestoringOrRefreshing = false
        }
    }

    /**
     * Refreshes the user's Firebase ID token. Returns true when valid OR when offline
     * (preserving persistent offline sessions), and false only on explicit invalid/revoked token errors.
     */
    private suspend fun validateOrRefreshIdToken(user: FirebaseUser): Boolean {
        return try {
            // Request a valid token (Firebase SDK auto-refreshes if within 5 minutes of expiry).
            user.getIdToken(false).await()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: FirebaseNetworkException) {
            // Device is offline — keep persisted local session intact.
            Log.i(TAG, "Offline during token check; preserving persisted Firebase session.")
            true
        } catch (e: FirebaseAuthInvalidUserException) {
            Log.w(TAG, "Persisted Firebase user invalid/disabled/deleted: ${e.errorCode}", e)
            false
        } catch (e: FirebaseAuthInvalidCredentialsException) {
            Log.w(TAG, "Persisted Firebase credentials expired/invalid: ${e.errorCode}", e)
            false
        } catch (e: Exception) {
            val msg = e.message.orEmpty()
            val isTokenInvalid = msg.contains("TOKEN_EXPIRED", ignoreCase = true) ||
                msg.contains("INVALID_REFRESH_TOKEN", ignoreCase = true) ||
                msg.contains("USER_TOKEN_EXPIRED", ignoreCase = true) ||
                msg.contains("INVALID_ID_TOKEN", ignoreCase = true)
            if (isTokenInvalid) {
                Log.w(TAG, "Firebase ID token invalid; attempting force refresh before recovery.", e)
                try {
                    user.getIdToken(true).await()
                    true
                } catch (refreshErr: CancellationException) {
                    throw refreshErr
                } catch (refreshErr: Exception) {
                    Log.w(TAG, "Force token refresh failed: ${refreshErr.message}")
                    false
                }
            } else {
                // Transient error (e.g. timeout) — preserve session.
                Log.w(TAG, "Non-fatal token check error (keeping session): ${e.message}")
                true
            }
        }
    }

    /**
     * Silent auto sign-in using a single GetGoogleIdOption per GetCredentialRequest.
     */
    private suspend fun trySilentCredentialManagerSignIn(
        activityContext: Context,
        credentialManager: CredentialManager?
    ): FirebaseUser? {
        val cm = credentialManager ?: return null
        val auth = firebaseAuth ?: return null
        val clientId = try {
            appContext.getString(R.string.default_web_client_id)
        } catch (_: Exception) {
            return null
        }

        val googleIdOption = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(true)
            .setServerClientId(clientId)
            .setAutoSelectEnabled(true)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleIdOption)
            .build()

        return try {
            val resolvedContext = activityContext.findActivityOrSelf()
            val cred = cm.getCredential(resolvedContext, request).credential
            if (cred is CustomCredential && cred.type == TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val idToken = GoogleIdTokenCredential.createFrom(cred.data).idToken
                val authResult = auth.signInWithCredential(
                    GoogleAuthProvider.getCredential(idToken, null)
                ).await()
                authResult.user ?: auth.currentUser
            } else {
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "Silent Credential Manager sign-in unavailable: ${e.message}")
            null
        }
    }

    private suspend fun clearStaleSession(credentialManager: CredentialManager?) {
        withContext(NonCancellable) {
            try {
                credentialManager?.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear stale Credential Manager state: ${e.message}")
            } finally {
                runCatching { firebaseAuth?.signOut() }
            }
        }
    }

    /**
     * Explicitly signs the user out: marks explicit sign-out so silent auto-sign-in does not
     * immediately re-authenticate, clears Credential Manager state inside NonCancellable,
     * and signs out of Firebase Auth.
     */
    suspend fun signOutExplicitly(credentialManager: CredentialManager?) {
        prefs.edit()
            .putBoolean(KEY_EXPLICIT_SIGN_OUT, true)
            .commit()
        withContext(NonCancellable) {
            try {
                credentialManager?.clearCredentialState(ClearCredentialStateRequest())
            } catch (e: Exception) {
                Log.w(TAG, "Failed to clear credential state on sign-out: ${e.message}")
            } finally {
                runCatching { firebaseAuth?.signOut() }
                lastTokenValidationMs = 0L
                _sessionState.value = AuthSessionState.Unauthenticated()
            }
        }
    }

    /**
     * Permanently deletes the signed-in Firebase Auth account after purging cloud & local data.
     * Returns clear, specific error explanations if recent re-authentication is required.
     */
    suspend fun deleteAccountPermanently(
        credentialManager: CredentialManager?,
        deleteCloudDataFirst: suspend () -> Result<Unit>
    ): Result<Unit> {
        val auth = firebaseAuth ?: return Result.failure(IllegalStateException("Firebase Auth उपलब्ध नाही."))
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("खाते हटवण्यासाठी कृपया प्रथम साइन इन करा."))

        return try {
            // Step 1: Purge user's Firestore data while token is still valid
            val cloudResult = deleteCloudDataFirst()
            if (cloudResult.isFailure) {
                val err = cloudResult.exceptionOrNull()
                val explained = AppErrorTracker.explainAndTrack("क्लाउड डेटा हटवणे", err)
                return Result.failure(Exception(explained))
            }

            // Step 2: Delete Firebase Auth user account permanently
            user.delete().await()

            // Step 3: Clear local persisted session and Credential Manager state
            prefs.edit()
                .putBoolean(KEY_EXPLICIT_SIGN_OUT, true)
                .putBoolean(KEY_HAD_SIGNED_IN, false)
                .commit()

            withContext(NonCancellable) {
                runCatching { credentialManager?.clearCredentialState(ClearCredentialStateRequest()) }
                runCatching { auth.signOut() }
                lastTokenValidationMs = 0L
                _sessionState.value = AuthSessionState.Unauthenticated(
                    noticeMessage = "तुमचे खाते आणि सर्व क्लाउड डेटा कायमचा हटवला गेला आहे."
                )
            }
            AppAnalytics.track("account_deleted")
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            val explained = AppErrorTracker.explainAndTrack("खाते हटवणे", e)
            Result.failure(Exception(explained))
        }
    }

    fun onInteractiveSignInSucceeded() {
        markSignedInPersisted()
        lastTokenValidationMs = System.currentTimeMillis()
        firebaseAuth?.currentUser?.let { user ->
            _sessionState.value = AuthSessionState.Authenticated(user)
        }
        AppAnalytics.track("sign_in_success")
    }

    fun release() {
        firebaseAuth?.removeAuthStateListener(authStateListener)
        firebaseAuth?.removeIdTokenListener(idTokenListener)
    }
}
