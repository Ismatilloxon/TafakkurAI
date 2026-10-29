package com.example.tafakkurai.onboarding

import com.example.tafakkurai.AppPrefs
import com.example.tafakkurai.spiritual.PrefPersistence
import com.example.tafakkurai.onboarding.domain.AuthenticatedAccountPreparer
import com.example.tafakkurai.onboarding.domain.AccountReplacementRequiresConfirmation
import uz.tafakkur.domain.model.AuthSession
import uz.tafakkur.network.TokenProvider
import uz.tafakkur.domain.usecase.SignInUseCase
import uz.tafakkur.domain.usecase.StartPhoneOtpUseCase
import uz.tafakkur.domain.usecase.GetTelegramBotUseCase
import uz.tafakkur.domain.usecase.VerifyTelegramCodeUseCase
import uz.tafakkur.domain.usecase.StartGoogleLoginUseCase
import uz.tafakkur.domain.usecase.PollGoogleLoginUseCase
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import uz.tafakkur.domain.model.AuthProvider as DomainAuthProvider

/**
 * The welcome carousel is a once-in-a-lifetime screen, so its "seen" flag has to outlive the
 * process. Stored through [PrefPersistence] (SQLDelight) rather than the secure store: it is
 * not a secret, and losing it only costs the user one extra swipe.
 */
class PrefOnboardingGate(private val prefs: PrefPersistence) : OnboardingGate {

    override var completed: Boolean
        get() = prefs.get(AppPrefs.ONBOARDING_SEEN) == "1"
        set(value) = prefs.put(AppPrefs.ONBOARDING_SEEN, if (value) "1" else "0")
}

/**
 * Drops a session left behind by a previous install of the app.
 *
 * On iOS the Keychain is not part of the app sandbox: deleting the app leaves its items in
 * place, and a reinstall with the same bundle id reads them straight back. The tokens therefore
 * outlived the uninstall, [uz.tafakkur.network.TokenProvider.isLoggedIn] came up true on a
 * genuinely fresh install, and the login screen never appeared. Android has the opposite
 * behaviour — the Keystore key and its SharedPreferences both go — so there the marker is
 * simply written next to an already-empty store and nothing is cleared.
 *
 * Detected via [PrefPersistence] rather than a platform API because that table lives in the
 * app's own database file, which *is* removed on uninstall on both platforms.
 *
 * Must run before the gate reads [uz.tafakkur.domain.usecase.IsLoggedInUseCase].
 */
fun clearSessionIfReinstalled(prefs: PrefPersistence, tokens: TokenProvider) {
    if (prefs.get(AppPrefs.INSTALL_MARKER) != null) return
    tokens.clear()
    prefs.put(AppPrefs.INSTALL_MARKER, "1")
}

/** Raised when a provider button is tapped that this build has no credentials for. */
class ProviderNotConfigured(val provider: AuthProvider) : Exception("$provider sign-in is not configured")

/**
 * [OnboardingAuth] backed by the real backend. Production never falls back to a local
 * authentication simulator: a successful callback always represents a persisted session.
 *
 * Every provider works end to end: the backend verifies the OTP itself, Apple's identity token
 * is minted by the system sheet ([appleSignIn]) and verified server-side against Apple's JWKS,
 * and Google is a browser round trip the backend drives from both ends — so no Google SDK is
 * linked into either platform and the client secret never reaches the device.
 */
class BackendOnboardingAuth(
    private val startPhoneOtp: StartPhoneOtpUseCase,
    private val signIn: SignInUseCase,
    private val getTelegramBot: GetTelegramBotUseCase,
    private val verifyTelegram: VerifyTelegramCodeUseCase,
    private val startGoogle: StartGoogleLoginUseCase,
    private val pollGoogle: PollGoogleLoginUseCase,
    private val accountPreparer: AuthenticatedAccountPreparer,
    private val tokens: TokenProvider,
) : OnboardingAuth {

    /** Credentials stay only in memory while device-data replacement waits for user consent. */
    private var pendingAccountSession: AuthSession? = null
    private val replacementGate = Mutex()

    /** Handed back by `POST /v1/auth/otp/start` and required to redeem the code. */
    private var verificationId: String? = null

    /** The sign-in the browser is currently working on, kept between start and poll. */
    private var googleState: String? = null
    private var googlePollMs: Long = 2000
    private var googleBudgetMs: Long = 0

    override suspend fun startGoogleLogin(): String {
        cancelPendingAccountReplacement()
        val start = startGoogle()
        googleState = start.state
        // A server that asks for an implausibly fast cadence would turn this loop into a
        // hot poll against its own rate limiter.
        googlePollMs = start.pollIntervalMs.coerceIn(500L, 10_000L)
        googleBudgetMs = start.expiresInSeconds * 1000
        return start.authUrl
    }

    override suspend fun awaitGoogleApproval(): Boolean {
        val state = googleState ?: return false
        // Polled rather than pushed: the device needs no public URL and no custom scheme,
        // and the state dies on its own when the server-side attempt expires.
        var waited = 0L
        while (waited < googleBudgetMs) {
            // A dropped connection mid-wait is not a failed sign-in — the user is in the
            // browser, possibly on a different network. Keep polling until the state
            // expires, then report the timeout once.
            val session = try {
                pollGoogle(state)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                null
            }
            if (session != null) {
                rememberSession(session)
                googleState = null
                return true
            }
            delay(googlePollMs)
            waited += googlePollMs
        }
        googleState = null
        return false
    }

    override suspend fun telegramBot(): TelegramBotInfo {
        val bot = getTelegramBot()
        return TelegramBotInfo(bot.username, bot.deepLink, bot.codeLength)
    }

    override suspend fun verifyTelegramCode(code: String): Boolean = try {
        cancelPendingAccountReplacement()
        // Activate the returned session only after local account ownership is established.
        rememberSession(verifyTelegram(code))
        true
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
    } catch (failure: uz.tafakkur.core.feedback.AppException) {
        if (failure.error.status == 401 || failure.error.status == 410) false else throw failure
    }

    override suspend fun signInWith(provider: AuthProvider) {
        cancelPendingAccountReplacement()
        when (provider) {
            // The sheet suspends here until the user approves or dismisses it; local account
            // preparation must finish before the returned credentials become active.
            AuthProvider.APPLE -> {
                val credential = appleSignIn()
                rememberSession(signIn(DomainAuthProvider.Apple(
                    idToken = credential.idToken,
                    authorizationCode = credential.authorizationCode,
                )))
            }

            else -> throw ProviderNotConfigured(provider)
        }
    }

    override suspend fun signInWithEmail(email: String, password: String, register: Boolean) {
        cancelPendingAccountReplacement()
        rememberSession(signIn(DomainAuthProvider.Email(
            email = email.trim(),
            password = password,
            register = register,
        )))
    }

    override suspend fun sendOtp(phoneE164: String) {
        cancelPendingAccountReplacement()
        verificationId = startPhoneOtp(phoneE164)
    }

    override suspend fun verifyOtp(code: String): Boolean {
        val id = verificationId ?: return false
        return try {
            // A successful preparation makes the session survive the next cold launch.
            rememberSession(signIn(DomainAuthProvider.Phone(verificationId = id, code = code)))
            true
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (confirmation: AccountReplacementRequiresConfirmation) {
            throw confirmation
        } catch (e: Exception) {
            // NetworkExecutor has already mapped, logged and shown the failure; the screen only
            // needs to know to keep the user on the code field.
            false
        }
    }

    /** Establish local ownership before exposing or caching the newly authenticated account. */
    private suspend fun rememberSession(session: AuthSession) {
        pendingAccountSession = null
        try {
            accountPreparer.prepareAuthenticatedAccount(session.user.uid, session.user.displayName)
            tokens.update(session.accessToken, session.refreshToken)
        } catch (confirmation: AccountReplacementRequiresConfirmation) {
            pendingAccountSession = session
            // The preparer already clears these credentials; keep this seam fail-closed even
            // with another implementation of the domain port.
            tokens.clear()
            throw confirmation
        } catch (failure: Throwable) {
            tokens.clear()
            throw failure
        }
    }

    override suspend fun confirmAccountReplacement(): Boolean = replacementGate.withLock {
        val session = pendingAccountSession ?: return@withLock false
        try {
            accountPreparer.prepareAuthenticatedAccount(session.user.uid, session.user.displayName, replaceLocalData = true)
            if (pendingAccountSession !== session) return@withLock false
            tokens.update(session.accessToken, session.refreshToken)
        } catch (failure: Throwable) {
            // Keep the in-memory pending attempt available for retry; the app remains signed out.
            tokens.clear()
            throw failure
        }
        pendingAccountSession = null
        googleState = null
        true
    }

    override fun cancelPendingAccountReplacement() {
        if (pendingAccountSession == null) return
        pendingAccountSession = null
        googleState = null
        tokens.clear()
    }
}
