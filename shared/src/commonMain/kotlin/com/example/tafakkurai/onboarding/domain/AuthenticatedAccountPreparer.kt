package com.example.tafakkurai.onboarding.domain

/** Establishes the privacy boundary before authenticated identity becomes visible to the app. */
interface AuthenticatedAccountPreparer {
    suspend fun prepareAuthenticatedAccount(userId: String, displayName: String, replaceLocalData: Boolean = false)
}

/** User confirmation is required before another account can replace private device data. */
class AccountReplacementRequiresConfirmation : Exception("Local account replacement requires confirmation")

/** An unknown/local identity is never permission to upload its private data into another account. */
fun canRetainAuthenticatedAccountData(previousUserId: String?, authenticatedUserId: String): Boolean =
    authenticatedUserId.isNotBlank() && previousUserId?.takeIf { it.isNotBlank() } == authenticatedUserId
