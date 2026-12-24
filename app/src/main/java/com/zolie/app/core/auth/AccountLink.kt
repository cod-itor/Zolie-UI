package com.zolie.app.core.auth

import com.zolie.app.core.network.AppError

/** An email that already has a Zolie account, and a Google sign-in waiting to be connected to it after login. */
data class PendingLink(
    val email: String?,
    val methods: Set<SignInMethod> = emptySet(),
    val googleIdToken: String? = null
)

enum class LoginOption { PASSWORD, EMAIL_CODE, GOOGLE }

enum class LinkOutcome { LINKED, FAILED, NOT_NEEDED }

object AccountLinkRules {
    /** Google sign-in hit an email that belongs to another account. */
    fun fromGoogleCollision(error: AppError, googleIdToken: String): PendingLink? {
        val exists = (error as? AppError.Auth)?.cause as? AccountExistsException ?: return null
        return PendingLink(email = exists.email, googleIdToken = googleIdToken)
    }

    /** The server already has a Zolie account for this email (409 on profile sync). */
    fun fromSyncConflict(error: AppError, account: FirebaseAuthAccount, googleIdToken: String?): PendingLink? {
        val api = error as? AppError.Api ?: return null
        if (!api.isEmailAlreadyRegistered) return null
        return PendingLink(
            email = account.email?.takeIf { it.isNotBlank() && !AuthValidator.isInternalEmail(it) },
            methods = methodsOf(api.methods),
            googleIdToken = googleIdToken.takeIf { account.hasGoogleProvider }
        )
    }

    fun methodsOf(raw: List<String>): Set<SignInMethod> = raw.mapNotNull(SignInMethod::fromProviderId).toSet()

    /** A user Firebase just made for this sign-in alone has one provider and nothing else; it can go. */
    fun shouldDeleteStrayUser(account: FirebaseAuthAccount): Boolean = connected(account).size <= 1

    /** What to offer on the "you already have an account" screen. */
    fun options(link: PendingLink): List<LoginOption> = buildList {
        if (link.methods.isEmpty() || SignInMethod.PASSWORD in link.methods) add(LoginOption.PASSWORD)
        if (!link.email.isNullOrBlank()) add(LoginOption.EMAIL_CODE)
        if (SignInMethod.GOOGLE in link.methods && link.googleIdToken == null) add(LoginOption.GOOGLE)
        if (isEmpty()) add(LoginOption.PASSWORD)
    }

    /** After a successful login: connect the waiting Google sign-in, when it belongs to this account. */
    fun shouldLink(link: PendingLink?, account: FirebaseAuthAccount): Boolean {
        val token = link?.googleIdToken ?: return false
        if (token.isBlank() || account.hasGoogleProvider) return false
        return link.email.isNullOrBlank() || account.email.equals(link.email, ignoreCase = true)
    }

    fun connected(account: FirebaseAuthAccount): Set<SignInMethod> = buildSet {
        if (account.hasPasswordProvider) add(SignInMethod.PASSWORD)
        if (account.hasGoogleProvider) add(SignInMethod.GOOGLE)
        if (account.hasPhoneProvider) add(SignInMethod.PHONE)
    }

    /** The last way to sign in can't be removed. */
    fun canDisconnect(account: FirebaseAuthAccount, method: SignInMethod): Boolean {
        val methods = connected(account)
        return method in methods && methods.size > 1
    }
}
