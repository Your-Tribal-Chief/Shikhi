package com.shikhi.education.feature.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.shikhi.education.R
import com.shikhi.education.core.data.AuthError
import com.shikhi.education.core.data.AuthException

/**
 * Requests a Google ID token through Credential Manager. [activityContext] must be an Activity.
 * The web client ID comes from google-services.json (generated `default_web_client_id`).
 */
suspend fun requestGoogleIdToken(activityContext: Context): Result<String> = try {
    val option = GetSignInWithGoogleOption.Builder(
        activityContext.getString(R.string.default_web_client_id),
    ).build()
    val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
    val credential = CredentialManager.create(activityContext).getCredential(activityContext, request).credential
    if (credential is CustomCredential &&
        credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
    ) {
        Result.success(GoogleIdTokenCredential.createFrom(credential.data).idToken)
    } else {
        Result.failure(AuthException(AuthError.UNKNOWN))
    }
} catch (e: GetCredentialCancellationException) {
    Result.failure(AuthException(AuthError.CANCELLED, e))
} catch (e: NoCredentialException) {
    Result.failure(AuthException(AuthError.UNKNOWN, e))
} catch (e: Exception) {
    Result.failure(AuthException(AuthError.UNKNOWN, e))
}
