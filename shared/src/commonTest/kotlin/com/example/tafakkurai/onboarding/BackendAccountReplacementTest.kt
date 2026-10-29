package com.example.tafakkurai.onboarding

import com.example.tafakkurai.onboarding.domain.AccountReplacementRequiresConfirmation
import com.example.tafakkurai.onboarding.domain.AuthenticatedAccountPreparer
import kotlinx.coroutines.test.runTest
import uz.tafakkur.domain.model.AuthProvider as DomainAuthProvider
import uz.tafakkur.domain.model.AuthSession
import uz.tafakkur.domain.model.GoogleLogin
import uz.tafakkur.domain.model.TelegramBot
import uz.tafakkur.domain.model.UserProfile
import uz.tafakkur.domain.repository.AuthRepository
import uz.tafakkur.domain.usecase.GetTelegramBotUseCase
import uz.tafakkur.domain.usecase.PollGoogleLoginUseCase
import uz.tafakkur.domain.usecase.SignInUseCase
import uz.tafakkur.domain.usecase.StartGoogleLoginUseCase
import uz.tafakkur.domain.usecase.StartPhoneOtpUseCase
import uz.tafakkur.domain.usecase.VerifyTelegramCodeUseCase
import uz.tafakkur.network.InMemoryTokenProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BackendAccountReplacementTest {
    @Test
    fun ordinaryPreparedSignInActivatesCredentialsOnlyAfterOwnershipBoundary() = runTest {
        val fixture = Fixture()
        fixture.preparer.requireConfirmation = false
        assertTrue(fixture.auth.verifyTelegramCode("123456"))
        assertEquals(listOf(false), fixture.preparer.attempts)
        assertTrue(fixture.tokens.isLoggedIn())
        assertEquals("new-access", fixture.tokens.accessToken())
        assertFalse(fixture.auth.confirmAccountReplacement())
        fixture.auth.cancelPendingAccountReplacement()
        assertTrue(fixture.tokens.isLoggedIn(), "Leaving the completed login must not clear an active session")
    }

    @Test
    fun pendingSignInRequiresConsentAndConfirmationReusesSessionExactlyOnce() = runTest {
        val fixture = Fixture()
        assertFailsWith<AccountReplacementRequiresConfirmation> { fixture.auth.verifyTelegramCode("123456") }
        assertFalse(fixture.tokens.isLoggedIn())
        assertEquals(listOf(false), fixture.preparer.attempts)
        assertTrue(fixture.auth.confirmAccountReplacement())
        assertTrue(fixture.tokens.isLoggedIn())
        assertEquals(listOf(false, true), fixture.preparer.attempts)
        assertEquals(1, fixture.repository.sessions)
        assertFalse(fixture.auth.confirmAccountReplacement())
        assertEquals(1, fixture.repository.sessions)
        assertEquals(listOf(false, true), fixture.preparer.attempts)
    }

    @Test
    fun cancellingReplacementCannotAuthenticateOrErasePreviousData() = runTest {
        val fixture = Fixture()
        assertFailsWith<AccountReplacementRequiresConfirmation> { fixture.auth.verifyTelegramCode("123456") }
        fixture.auth.cancelPendingAccountReplacement()
        fixture.auth.cancelPendingAccountReplacement()
        assertFalse(fixture.tokens.isLoggedIn())
        assertFalse(fixture.auth.confirmAccountReplacement())
        assertEquals(listOf(false), fixture.preparer.attempts)
        assertEquals(1, fixture.repository.sessions)
    }

    @Test
    fun failedConfirmedPreparationRemainsSignedOutAndCanRetrySamePendingCredentials() = runTest {
        val fixture = Fixture()
        fixture.preparer.confirmationFailures = 1
        assertFailsWith<AccountReplacementRequiresConfirmation> { fixture.auth.verifyTelegramCode("123456") }
        assertFailsWith<IllegalStateException> { fixture.auth.confirmAccountReplacement() }
        assertFalse(fixture.tokens.isLoggedIn())
        assertTrue(fixture.auth.confirmAccountReplacement())
        assertEquals(listOf(false, true, true), fixture.preparer.attempts)
        assertEquals(1, fixture.repository.sessions)
        assertTrue(fixture.tokens.isLoggedIn())
    }

    @Test
    fun phoneOtpPropagatesReplacementRequestInsteadOfMisreportingWrongCode() = runTest {
        val fixture = Fixture()
        fixture.auth.sendOtp("+998901234567")
        assertFailsWith<AccountReplacementRequiresConfirmation> { fixture.auth.verifyOtp("123456") }
        assertFalse(fixture.tokens.isLoggedIn())
        assertTrue(fixture.auth.confirmAccountReplacement())
        assertEquals(1, fixture.repository.sessions)
    }

    private class Fixture {
        val tokens = InMemoryTokenProvider()
        val repository = SessionRepository(tokens)
        val preparer = ConfirmationPreparer(tokens)
        val auth = BackendOnboardingAuth(
            StartPhoneOtpUseCase(repository), SignInUseCase(repository), GetTelegramBotUseCase(repository),
            VerifyTelegramCodeUseCase(repository), StartGoogleLoginUseCase(repository), PollGoogleLoginUseCase(repository),
            preparer, tokens,
        )
    }

    private class ConfirmationPreparer(private val tokens: InMemoryTokenProvider) : AuthenticatedAccountPreparer {
        val attempts = mutableListOf<Boolean>()
        var confirmationFailures = 0
        var requireConfirmation = true
        override suspend fun prepareAuthenticatedAccount(userId: String, displayName: String, replaceLocalData: Boolean) {
            attempts += replaceLocalData
            assertFalse(tokens.isLoggedIn(), "New credentials must stay inactive until account preparation succeeds")
            if (!replaceLocalData && requireConfirmation) throw AccountReplacementRequiresConfirmation()
            if (confirmationFailures > 0) { confirmationFailures--; error("Local preparation failed") }
        }
    }

    private class SessionRepository(private val tokens: InMemoryTokenProvider) : AuthRepository {
        var sessions = 0
        private fun issue(): AuthSession {
            sessions++
            val session = AuthSession("new-access", "new-refresh", UserProfile(
                uid = "new-owner", displayName = "New owner", email = null, phone = null, photoUrl = null,
                provider = "telegram", handle = "", gender = null, birthDate = null, city = null, country = null,
                languageTag = "uz-Latn", madhab = "hanafi", calcMethod = "uzbekistan", interests = emptyList(),
                onboardingComplete = true,
            ), needsOnboarding = false)
            return session
        }
        override suspend fun startPhoneOtp(phone: String) = "verification"
        override suspend fun signIn(provider: DomainAuthProvider) = issue()
        override suspend fun telegramBot() = TelegramBot("test_bot", "https://example.invalid", 6)
        override suspend fun verifyTelegramCode(code: String) = issue()
        override suspend fun startGoogleLogin() = GoogleLogin("state", "https://example.invalid", 500, 60)
        override suspend fun pollGoogleLogin(state: String) = issue()
        override suspend fun logout() = tokens.clear()
        override fun isLoggedIn() = tokens.isLoggedIn()
    }
}
