package com.zolie.app.core.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.zolie.app.BuildConfig
import com.zolie.app.R
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import kotlinx.coroutines.CancellationException

class GoogleSignInHelper(
    private val webClientId: String = BuildConfig.GOOGLE_WEB_CLIENT_ID
) {
    suspend fun requestIdToken(activityContext: Context): ApiResult<String> {
        if (webClientId.isBlank()) {
            return ApiResult.Failure(
                AppError.Auth(
                    "Google Sign-In is not configured (missing GOOGLE_WEB_CLIENT_ID in local.properties).",
                    messageResId = R.string.error_google_not_configured
                )
            )
        }

        val googleOption = GetSignInWithGoogleOption.Builder(webClientId)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleOption)
            .build()

        return try {
            val manager = CredentialManager.create(activityContext)
            val result = manager.getCredential(context = activityContext, request = request)
            val credential = result.credential
            if (credential is CustomCredential &&
                credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {
                val googleToken = GoogleIdTokenCredential.createFrom(credential.data)
                ApiResult.Success(googleToken.idToken)
            } else {
                ApiResult.Failure(
                    AppError.Auth("Unexpected Google credential response.", messageResId = R.string.error_google_failed)
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: GetCredentialCancellationException) {
            ApiResult.Failure(
                AppError.Auth("Google sign-in was cancelled.", e, R.string.error_google_cancelled)
            )
        } catch (e: NoCredentialException) {
            ApiResult.Failure(
                AppError.Auth(
                    "No Google account found on this device. Add a Google account in emulator Settings first.",
                    e,
                    R.string.error_google_no_account
                )
            )
        } catch (e: GetCredentialException) {
            ApiResult.Failure(
                AppError.Auth(e.localizedMessage ?: "Google sign-in failed.", e, R.string.error_google_failed)
            )
        } catch (e: Exception) {
            ApiResult.Failure(
                AppError.Auth(e.localizedMessage ?: "Google sign-in failed.", e, R.string.error_google_failed)
            )
        }
    }
}