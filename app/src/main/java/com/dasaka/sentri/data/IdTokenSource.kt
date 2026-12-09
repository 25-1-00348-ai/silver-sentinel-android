package com.dasaka.sentri.data

import android.content.Context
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
        val option = if (silent) {
            GetGoogleIdOption.Builder()
                .setServerClientId(webClientId)
                .setFilterByAuthorizedAccounts(true)
                .setAutoSelectEnabled(true)
                .build()
        } else {
            GetSignInWithGoogleOption.Builder(webClientId).build()
        }
        val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
        return try {
            val credential = manager.getCredential(context, request).credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                IdTokenResult.Token(GoogleIdTokenCredential.createFrom(credential.data).idToken)
            } else {
                IdTokenResult.Failed
            }
        } catch (e: GetCredentialCancellationException) {
            IdTokenResult.Cancelled
        } catch (e: NoCredentialException) {
            IdTokenResult.NoAccount
        } catch (e: GetCredentialException) {
            IdTokenResult.Failed
        } catch (e: GoogleIdTokenParsingException) {
            IdTokenResult.Failed
        }
    }

    override suspend fun clear() {
        try {
            manager.clearCredentialState(ClearCredentialStateRequest())
        } catch (e: Exception) {
            // Signing out must still work if Google's side cannot be reached.
        }
    }
}
