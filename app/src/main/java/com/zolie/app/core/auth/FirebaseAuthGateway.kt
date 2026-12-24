package com.zolie.app.core.auth

import android.app.Activity
import com.google.firebase.FirebaseException
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.PhoneAuthCredential
import com.google.firebase.auth.PhoneAuthOptions
import com.google.firebase.auth.PhoneAuthProvider
import com.zolie.app.R
import com.zolie.app.core.network.ApiResult
import com.zolie.app.core.network.AppError
import com.zolie.app.core.network.SessionExpiredException
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

class FirebaseAuthGateway(
    private val firebaseAuth: FirebaseAuth = FirebaseAuth.getInstance()
) : AuthGateway {

    private var lastResendPhone: String? = null
    private var lastResendToken: PhoneAuthProvider.ForceResendingToken? = null
    private var signedOutListener: (() -> Unit)? = null
    private val authStateListener = FirebaseAuth.AuthStateListener { auth ->
        if (auth.currentUser == null) {
            signedOutListener?.invoke()
        }
    }

    override fun currentAccount(): FirebaseAuthAccount? = firebaseAuth.currentUser?.toAccount()

    override fun hasSignedInUser(): Boolean = firebaseAuth.currentUser != null

    override suspend fun getIdToken(forceRefresh: Boolean): String? {
        val user = firebaseAuth.currentUser ?: return null
        return try {
            user.getIdToken(forceRefresh).await().token
                ?: throw IOException("Firebase returned an empty sign-in token.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            throw e
        } catch (e: FirebaseAuthInvalidUserException) {
            throw SessionExpiredException(e)
        } catch (e: Exception) {
            throw IOException("Could not refresh the sign-in token.", e)
        }
    }

    override fun setSignedOutListener(listener: (() -> Unit)?) {
        firebaseAuth.removeAuthStateListener(authStateListener)
        signedOutListener = listener
        if (listener != null) {
            firebaseAuth.addAuthStateListener(authStateListener)
        }
    }

    override suspend fun reloadCurrentAccount(): ApiResult<FirebaseAuthAccount?> {
        val user = firebaseAuth.currentUser ?: return ApiResult.Success(null)
        return runAuthCall {
            user.reload().await()
            firebaseAuth.currentUser?.toAccount()
        }
    }

    override suspend fun signUpWithEmail(
        email: String,
        password: String
    ): ApiResult<FirebaseAuthAccount> = runAuthCall {
        val result = firebaseAuth.createUserWithEmailAndPassword(email.trim(), password).await()
        result.user?.toAccount() ?: error("Firebase returned no user after sign-up.")
    }

    override suspend fun signInWithGoogleIdToken(
        idToken: String
    ): ApiResult<FirebaseAuthAccount> = try {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        val result = firebaseAuth.signInWithCredential(credential).await()
        ApiResult.Success(result.user?.toAccount() ?: error("Firebase returned no user after Google sign-in."))
    } catch (e: CancellationException) {
        throw e
    } catch (e: FirebaseAuthUserCollisionException) {
        ApiResult.Failure(
            AppError.Auth("An account with this email already exists.", AccountExistsException(e.email), R.string.error_auth_email_taken)
        )
    } catch (e: Exception) {
        ApiResult.Failure(mapFirebaseError(e))
    }

    override suspend fun linkGoogle(idToken: String): ApiResult<FirebaseAuthAccount> = runAuthCall {
        val user = firebaseAuth.currentUser ?: error("Not signed in.")
        val result = user.linkWithCredential(GoogleAuthProvider.getCredential(idToken, null)).await()
        (result.user ?: user).toAccount()
    }

    override suspend fun linkPassword(password: String): ApiResult<FirebaseAuthAccount> = runAuthCall {
        val user = firebaseAuth.currentUser ?: error("Not signed in.")
        val email = user.email?.takeIf { it.isNotBlank() } ?: error("This account has no email.")
        val result = user.linkWithCredential(EmailAuthProvider.getCredential(email, password)).await()
        (result.user ?: user).toAccount()
    }

    override suspend fun unlink(method: SignInMethod): ApiResult<FirebaseAuthAccount> = runAuthCall {
        val user = firebaseAuth.currentUser ?: error("Not signed in.")
        val result = user.unlink(method.providerId).await()
        (result.user ?: user).toAccount()
    }

    override suspend fun deleteCurrentUser(): ApiResult<Unit> = runAuthCall {
        val user = firebaseAuth.currentUser ?: error("Not signed in.")
        user.delete().await()
    }

    override suspend fun signInWithCustomToken(
        customToken: String
    ): ApiResult<FirebaseAuthAccount> = runAuthCall {
        val result = firebaseAuth.signInWithCustomToken(customToken).await()
        result.user?.toAccount() ?: error("Firebase returned no user after code sign-in.")
    }

    override fun sendPhoneOtp(
        activity: Activity,
        phoneE164: String,
        forceResend: Boolean,
        onEvent: (PhoneOtpEvent) -> Unit
    ) {
        val callbacks = object : PhoneAuthProvider.OnVerificationStateChangedCallbacks() {
            override fun onVerificationCompleted(credential: PhoneAuthCredential) {
                firebaseAuth.signInWithCredential(credential)
                    .addOnSuccessListener { result ->
                        val account = result.user?.toAccount()
                        if (account != null) {
                            onEvent(PhoneOtpEvent.AutoSignedIn(account))
                        } else {
                            onEvent(
                                PhoneOtpEvent.Failed(
                                    AppError.Auth(
                                        "Phone verification completed without a user.",
                                        messageResId = R.string.error_auth_failed
                                    )
                                )
                            )
                        }
                    }
                    .addOnFailureListener { error ->
                        onEvent(PhoneOtpEvent.Failed(mapFirebaseError(error)))
                    }
            }

            override fun onVerificationFailed(e: FirebaseException) {
                onEvent(PhoneOtpEvent.Failed(mapFirebaseError(e)))
            }

            override fun onCodeSent(
                verificationId: String,
                token: PhoneAuthProvider.ForceResendingToken
            ) {
                lastResendPhone = phoneE164
                lastResendToken = token
                onEvent(PhoneOtpEvent.CodeSent(verificationId, phoneE164))
            }
        }

        val builder = PhoneAuthOptions.newBuilder(firebaseAuth)
            .setPhoneNumber(phoneE164)
            .setTimeout(60L, TimeUnit.SECONDS)
            .setActivity(activity)
            .setCallbacks(callbacks)

        val savedToken = lastResendToken
        if (forceResend && lastResendPhone == phoneE164 && savedToken != null) {
            builder.setForceResendingToken(savedToken)
        }

        PhoneAuthProvider.verifyPhoneNumber(builder.build())
    }

    override suspend fun verifyPhoneOtp(
        verificationId: String,
        code: String
    ): ApiResult<FirebaseAuthAccount> = runAuthCall {
        val credential = PhoneAuthProvider.getCredential(verificationId, code.trim())
        val result = firebaseAuth.signInWithCredential(credential).await()
        result.user?.toAccount() ?: error("Firebase returned no user after phone verification.")
    }

    override suspend fun reauthenticateWithPassword(password: String): ApiResult<Unit> = runAuthCall {
        val user = firebaseAuth.currentUser ?: error("Not signed in.")
        val email = user.email?.takeIf { it.isNotBlank() }
            ?: error("This account does not use password sign-in.")
        val credential = EmailAuthProvider.getCredential(email, password)
        user.reauthenticate(credential).await()
    }

    override suspend fun reauthenticateWithGoogle(idToken: String): ApiResult<Unit> = runAuthCall {
        val user = firebaseAuth.currentUser ?: error("Not signed in.")
        user.reauthenticate(GoogleAuthProvider.getCredential(idToken, null)).await()
    }

    override suspend fun updatePassword(
        currentPassword: String?,
        newPassword: String
    ): ApiResult<Unit> = runAuthCall {
        val user = firebaseAuth.currentUser ?: error("Not signed in.")
        if (!currentPassword.isNullOrEmpty()) {
            val email = user.email?.takeIf { it.isNotBlank() }
                ?: error("This account does not use password sign-in.")
            user.reauthenticate(EmailAuthProvider.getCredential(email, currentPassword)).await()
        }
        user.updatePassword(newPassword).await()
    }

    override fun signOut() {
        lastResendPhone = null
        lastResendToken = null
        firebaseAuth.signOut()
    }

    private suspend fun <T> runAuthCall(block: suspend () -> T): ApiResult<T> {
        return try {
            ApiResult.Success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ApiResult.Failure(mapFirebaseError(e))
        }
    }

    private fun mapFirebaseError(error: Throwable): AppError = when (error) {
        is FirebaseNetworkException -> AppError.Network(error)
        is FirebaseAuthWeakPasswordException -> AppError.Auth(
            "Password is too weak. Use at least 8 characters.",
            error,
            R.string.error_auth_password_weak
        )
        is FirebaseAuthUserCollisionException -> AppError.Auth(
            "An account with this email already exists.",
            error,
            R.string.error_auth_email_taken
        )
        is FirebaseAuthInvalidUserException -> if (error.errorCode == "ERROR_USER_MISMATCH") {
            AppError.Auth(
                "That account doesn't match the one you're signed in with.",
                error,
                R.string.error_auth_user_mismatch
            )
        } else AppError.Auth(
            "No account found with those details.",
            error,
            R.string.error_auth_user_not_found
        )
        is FirebaseAuthInvalidCredentialsException -> {
            when (error.errorCode) {
                "ERROR_INVALID_VERIFICATION_CODE" -> AppError.Auth(
                    "That verification code is incorrect.",
                    error,
                    R.string.error_auth_invalid_otp
                )
                "ERROR_SESSION_EXPIRED" -> AppError.Auth(
                    "Verification code expired. Please request a new one.",
                    error,
                    R.string.error_auth_otp_expired
                )
                "ERROR_INVALID_EMAIL" -> AppError.Auth(
                    "Please enter a valid email address.",
                    error,
                    R.string.error_auth_invalid_email
                )
                "ERROR_USER_MISMATCH" -> AppError.Auth(
                    "That account doesn't match the one you're signed in with.",
                    error,
                    R.string.error_auth_user_mismatch
                )
                "ERROR_INVALID_CUSTOM_TOKEN", "ERROR_CUSTOM_TOKEN_MISMATCH" -> AppError.Auth(
                    "Couldn't finish signing in with this code. Request a new code and try again.",
                    error,
                    R.string.error_auth_custom_token
                )
                else -> AppError.Auth(
                    "Incorrect email or password.",
                    error,
                    R.string.error_auth_invalid_credentials
                )
            }
        }
        is FirebaseAuthRecentLoginRequiredException -> AppError.Auth(
            "Please log in again before making this change.",
            error,
            R.string.error_auth_recent_login
        )
        is FirebaseTooManyRequestsException -> AppError.Auth(
            "Too many attempts. Please wait a bit and try again.",
            error,
            R.string.error_auth_too_many_requests
        )
        is FirebaseAuthException -> AppError.Auth(
            error.localizedMessage ?: "Authentication failed.",
            error,
            R.string.error_auth_failed
        )
        else -> AppError.Auth(
            error.localizedMessage ?: "Authentication failed.",
            error,
            R.string.error_auth_failed
        )
    }

    private fun FirebaseUser.toAccount(): FirebaseAuthAccount {
        val providers = providerData.map { it.providerId }.toSet()
        return FirebaseAuthAccount(
            uid = uid,
            email = email,
            phoneNumber = phoneNumber,
            displayName = displayName,
            isEmailVerified = isEmailVerified,
            hasPasswordProvider = EmailAuthProvider.PROVIDER_ID in providers,
            hasGoogleProvider = GoogleAuthProvider.PROVIDER_ID in providers,
            hasPhoneProvider = PhoneAuthProvider.PROVIDER_ID in providers
        )
    }
}