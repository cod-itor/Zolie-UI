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
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await

class FirebaseAuthGateway(
    private val firebaseAuth: FirebaseAuth = FirebaseAuth.getInstance()
) : AuthGateway {

    private var lastResendPhone: String? = null
    private var lastResendToken: PhoneAuthProvider.ForceResendingToken? = null

    override fun currentAccount(): FirebaseAuthAccount? = firebaseAuth.currentUser?.toAccount()

    override suspend fun getIdToken(forceRefresh: Boolean): String? {
        val user = firebaseAuth.currentUser ?: return null
        return try {
            user.getIdToken(forceRefresh).await().token
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun reloadCurrentAccount(): ApiResult<FirebaseAuthAccount?> {
        val user = firebaseAuth.currentUser ?: return ApiResult.Success(null)
        return runAuthCall {
            user.reload().await()
            firebaseAuth.currentUser?.toAccount()
        }
    }

    override suspend fun signInWithEmail(
        email: String,
        password: String
    ): ApiResult<FirebaseAuthAccount> = runAuthCall {
        val result = firebaseAuth.signInWithEmailAndPassword(email.trim(), password).await()
        result.user?.toAccount() ?: error("Firebase returned no user after sign-in.")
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
    ): ApiResult<FirebaseAuthAccount> = runAuthCall {
        val credential = GoogleAuthProvider.getCredential(idToken, null)
        val result = firebaseAuth.signInWithCredential(credential).await()
        result.user?.toAccount() ?: error("Firebase returned no user after Google sign-in.")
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

    override suspend fun sendPasswordResetEmail(email: String): ApiResult<Unit> = runAuthCall {
        firebaseAuth.sendPasswordResetEmail(email.trim()).await()
    }

    override suspend fun sendEmailVerification(): ApiResult<Unit> = runAuthCall {
        val user = firebaseAuth.currentUser ?: error("Not signed in.")
        user.sendEmailVerification().await()
    }

    override suspend fun reauthenticateWithPassword(password: String): ApiResult<Unit> = runAuthCall {
        val user = firebaseAuth.currentUser ?: error("Not signed in.")
        val email = user.email?.takeIf { it.isNotBlank() }
            ?: error("This account does not use password sign-in.")
        val credential = EmailAuthProvider.getCredential(email, password)
        user.reauthenticate(credential).await()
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
        is FirebaseAuthInvalidUserException -> AppError.Auth(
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