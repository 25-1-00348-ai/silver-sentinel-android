package com.dasaka.sentri.data

import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException

sealed interface IdTokenResult {
    data class Token(val value: String) : IdTokenResult

    /** The rider closed the Google sheet. Not an error. */
    data object Cancelled : IdTokenResult

    /** No Google account on the phone, or none that already used this app (silent attempt). */
    data object NoAccount : IdTokenResult
    data object NotConfigured : IdTokenResult
    data object Failed : IdTokenResult

    /** Google Sign-In failed with a diagnostic detail from Credential Manager. */
    data class FailedWithReason(val detail: String) : IdTokenResult
}

/** Where a Google ID token comes from. The real one needs an Activity, so tests fake it. */
interface IdTokenSource {
    /** [silent]: only an account that already signed in here, with no screen. */
    suspend fun get(silent: Boolean): IdTokenResult

    /** Forget the choice, so the next launch does not sign in by itself. */
    suspend fun clear()
}

/** Google Sign-In through Android Credential Manager. */
class GoogleIdTokenSource(
    private val context: Context,
    private val webClientId: String
) : IdTokenSource {
    private val manager = CredentialManager.create(context)

    override suspend fun get(silent: Boolean): IdTokenResult {
        if (webClientId.isBlank()) return IdTokenResult.NotConfigured
        if (silent) {
            val silentOption = GetGoogleIdOption.Builder()
                .setServerClientId(webClientId)
                .setFilterByAuthorizedAccounts(true)
                .setAutoSelectEnabled(true)
                .build()
            return requestToken(GetCredentialRequest.Builder().addCredentialOption(silentOption).build())
        }

        // Interactive sign-in: try the explicit Google Sign-In button flow first, then fall back
        // to the general Google ID option (covers devices where GetSignInWithGoogleOption fails
        // with reauth/Play Services issues after selecting an account).
        val primaryOption = GetSignInWithGoogleOption.Builder(webClientId).build()
        val primary = requestToken(GetCredentialRequest.Builder().addCredentialOption(primaryOption).build())
        if (primary is IdTokenResult.Token || primary is IdTokenResult.Cancelled) {
            return primary
        }

        Log.w(TAG, "Primary Google sign-in returned $primary; trying GetGoogleIdOption fallback")
        val fallbackOption = GetGoogleIdOption.Builder()
            .setServerClientId(webClientId)
            .setFilterByAuthorizedAccounts(false)
            .setAutoSelectEnabled(false)
            .build()
        val fallback = requestToken(GetCredentialRequest.Builder().addCredentialOption(fallbackOption).build())
        return if (fallback is IdTokenResult.Token || fallback is IdTokenResult.Cancelled) {
            fallback
        } else if (primary is IdTokenResult.FailedWithReason) {
            primary
        } else {
            fallback
        }
    }

    private suspend fun requestToken(request: GetCredentialRequest): IdTokenResult = try {
        val credential = manager.getCredential(context, request).credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            IdTokenResult.Token(GoogleIdTokenCredential.createFrom(credential.data).idToken)
        } else {
            Log.w(TAG, "Unexpected credential type: ${credential.type}")
            IdTokenResult.FailedWithReason("Unexpected credential type (${credential.type}).")
        }
    } catch (e: GetCredentialCancellationException) {
        val msg = e.errorMessage?.toString().orEmpty()
        Log.w(TAG, "Google sign-in cancelled: $msg")
        // Some Play Services OAuth/SHA-1 errors surface as cancellation with a reauth/developer code.
        if (msg.contains("reauth", ignoreCase = true) ||
            msg.contains("developer", ignoreCase = true) ||
            msg.contains("16:") ||
            msg.contains("10:")
        ) {
            IdTokenResult.FailedWithReason(msg)
        } else {
            IdTokenResult.Cancelled
        }
    } catch (e: NoCredentialException) {
        Log.w(TAG, "No Google credential available: ${e.errorMessage}")
        IdTokenResult.NoAccount
    } catch (e: GetCredentialException) {
        val detail = e.errorMessage?.toString()?.takeIf { it.isNotBlank() } ?: e.type
        Log.w(TAG, "Google sign-in failed (${e.type}): $detail", e)
        IdTokenResult.FailedWithReason(detail)
    } catch (e: GoogleIdTokenParsingException) {
        Log.w(TAG, "Failed to parse Google ID token", e)
        IdTokenResult.Failed
    }

    override suspend fun clear() {
        try {
            manager.clearCredentialState(ClearCredentialStateRequest())
        } catch (e: Exception) {
            // Signing out must still work if Google's side cannot be reached.
        }
    }

    private companion object {
        const val TAG = "SentriAuth"
    }
}
