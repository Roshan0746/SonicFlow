package com.minimalpulse.music.core.auth

import android.app.Activity
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.android.libraries.identity.googleid.GoogleIdTokenParsingException
import com.minimalpulse.music.BuildConfig

data class GoogleAuthResult(
    val idToken: String,
    val email: String,
    val displayName: String,
    val photoUrl: String? = null
)

object GoogleSignInHelper {
    suspend fun signIn(activity: Activity): Result<GoogleAuthResult> = runCatching {
        val webClientId = BuildConfig.GOOGLE_WEB_CLIENT_ID
        if (webClientId.isBlank()) {
            throw IllegalStateException("Google Sign-In is not configured.")
        }
        val option = GetGoogleIdOption.Builder()
            .setFilterByAuthorizedAccounts(false)
            .setServerClientId(webClientId)
            .setAutoSelectEnabled(false)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(option)
            .build()

        val credentialManager = CredentialManager.create(activity)
        val response = try {
            credentialManager.getCredential(
                request = request,
                context = activity
            )
        } catch (e: GetCredentialCancellationException) {
            throw IllegalStateException("Sign-in cancelled.")
        } catch (e: GetCredentialException) {
            throw IllegalStateException(e.message ?: "Google Sign-In failed.")
        }

        val credential = response.credential
        if (credential is CustomCredential &&
            credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
        ) {
            val tokenCred = try {
                GoogleIdTokenCredential.createFrom(credential.data)
            } catch (e: GoogleIdTokenParsingException) {
                throw IllegalStateException("Invalid Google sign-in token.")
            }
            val email = tokenCred.id.trim().lowercase()
            if (email.isBlank()) {
                throw IllegalStateException("Could not read Google email.")
            }
            val name = tokenCred.displayName?.takeIf { it.isNotBlank() }
                ?: email.substringBefore("@").replaceFirstChar { it.uppercase() }
            GoogleAuthResult(
                idToken = tokenCred.idToken,
                email = email,
                displayName = name,
                photoUrl = tokenCred.profilePictureUri?.toString()?.takeIf { it.isNotBlank() }
                    ?: extractPictureFromIdToken(tokenCred.idToken)
            )
        } else {
            throw IllegalStateException("Unexpected credential type.")
        }
    }

    private fun extractPictureFromIdToken(idToken: String): String? = runCatching {
        val parts = idToken.split('.')
        if (parts.size < 2) return null
        val payloadBytes = android.util.Base64.decode(
            parts[1],
            android.util.Base64.URL_SAFE or android.util.Base64.NO_WRAP or android.util.Base64.NO_PADDING
        )
        val obj = org.json.JSONObject(String(payloadBytes, Charsets.UTF_8))
        obj.optString("picture").takeIf { it.isNotBlank() }
    }.getOrNull()
}
