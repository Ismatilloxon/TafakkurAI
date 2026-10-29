package com.example.tafakkurai.onboarding

/**
 * What the native Sign in with Apple sheet hands back.
 *
 * The backend verifies [idToken] and exchanges [authorizationCode] for a revocable provider
 * token. Contact fields are never trusted as proof of identity.
 *
 * [fullName] and [email] are populated by Apple **only on the very first authorization** for a
 * given Apple ID + app pair; every later sign-in returns them as null even though the user is
 * the same. Anything that wants the display name has to persist it on that first pass.
 */
data class AppleCredential(
    val idToken: String,
    val fullName: String? = null,
    val email: String? = null,
    val authorizationCode: String? = null,
)

/** The user dismissed the Apple sheet. Not a failure — the UI should stay put and say nothing. */
class AppleSignInCancelled : Exception("Sign in with Apple was cancelled")

/**
 * Presents the system Sign in with Apple sheet and suspends until the user finishes it.
 *
 * iOS shows the real sheet; every other target throws [ProviderNotConfigured], because Apple
 * only mints identity tokens through its own native framework.
 */
expect suspend fun appleSignIn(): AppleCredential

/** Native Apple authorization is currently available on iOS. */
expect fun appleSignInSupported(): Boolean
