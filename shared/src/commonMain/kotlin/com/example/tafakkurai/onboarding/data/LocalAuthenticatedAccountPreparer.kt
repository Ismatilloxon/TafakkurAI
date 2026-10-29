package com.example.tafakkurai.onboarding.data

import com.example.tafakkurai.AppPrefs
import com.example.tafakkurai.db.TafakkurDb
import com.example.tafakkurai.onboarding.domain.AuthenticatedAccountPreparer
import com.example.tafakkurai.onboarding.domain.AccountReplacementRequiresConfirmation
import com.example.tafakkurai.onboarding.domain.canRetainAuthenticatedAccountData
import com.example.tafakkurai.sync.SyncEngine
import com.example.tafakkurai.sync.SyncScheduler
import uz.tafakkur.network.TokenProvider

/**
 * A terminal session expiry leaves data quarantined for its recorded owner. Signing back into
 * that exact account preserves offline work and its event IDs. A different/unknown identity
 * requires explicit confirmation before replacing private device data. Legacy local-only
 * content has no cloud migration consent and is never uploaded into an unrelated account.
 *
 * Account rows, queue/cursors and cached identity change in one SQL transaction. A wipe failure
 * rolls all of them back, refuses the new credentials and leaves capture disabled. The
 * authenticated UI must open only after this command and its memory invalidation succeed.
 */
class LocalAuthenticatedAccountPreparer(
    private val db: TafakkurDb,
    private val engine: SyncEngine,
    private val scheduler: SyncScheduler,
    private val tokens: TokenProvider,
    private val onAccountDataCleared: suspend () -> Unit,
) : AuthenticatedAccountPreparer {
    override suspend fun prepareAuthenticatedAccount(userId: String, displayName: String, replaceLocalData: Boolean) {
        try {
            require(userId.isNotBlank())
            scheduler.stop()
            engine.prepareAccountBinding {
                val prefs = db.appPrefQueries
                val previousUser = prefs.selectOne(AppPrefs.USER_ID).executeAsOneOrNull()
                val sameAccount = canRetainAuthenticatedAccountData(previousUser, userId)
                val resetNeeded = !sameAccount ||
                    prefs.selectOne(RESET_PENDING).executeAsOneOrNull() == "1"
                val nonPrivateKeys = DEVICE_PREFERENCE_KEYS.toSet() + setOf(
                    AppPrefs.INSTALL_MARKER, AppPrefs.USER_ID, AppPrefs.DISPLAY_NAME, RESET_PENDING,
                )
                val hasPrivatePreferences = prefs.selectAll { key, _ -> key }.executeAsList().any { it !in nonPrivateKeys }
                if (!sameAccount && !replaceLocalData &&
                    (hasPrivatePreferences || engine.hasLocalAccountRows(excludingTables = setOf("appPref")))) {
                    // Detaching only quarantines the old account. Nothing has been deleted or
                    // reassigned; the caller can resume that account or ask for explicit consent.
                    throw AccountReplacementRequiresConfirmation()
                }
                val devicePreferences = DEVICE_PREFERENCE_KEYS.mapNotNull { key ->
                    prefs.selectOne(key).executeAsOneOrNull()?.let { key to it }
                }
                db.transaction {
                    if (resetNeeded) {
                        engine.wipeLocalData()
                        devicePreferences.forEach { (key, value) -> prefs.put(key, value) }
                        prefs.put(RESET_PENDING, "1")
                    }
                    // Read/write directly: the best-effort preference adapter must not hide a
                    // persistence failure at an account isolation boundary.
                    prefs.put(AppPrefs.INSTALL_MARKER, "1")
                    prefs.put(AppPrefs.USER_ID, userId)
                    prefs.put(AppPrefs.DISPLAY_NAME, displayName)
                }
                if (resetNeeded) {
                    onAccountDataCleared()
                    prefs.remove(RESET_PENDING)
                }
            }
        } catch (failure: Throwable) {
            // Refuse any active session if local ownership could not be established,
            // while retaining rolled-back old data.
            runCatching { tokens.clear() }.exceptionOrNull()?.let { failure.addSuppressed(it) }
            throw failure
        }
    }

    private companion object {
        // Persisted until memory invalidation completes; a failed invalidation must be retried
        // even though the new identity was committed after the old rows were removed.
        const val RESET_PENDING = "auth.accountDataResetPending"
        val DEVICE_PREFERENCE_KEYS = listOf(
            AppPrefs.LANGUAGE,
            AppPrefs.ONBOARDING_SEEN,
            AppPrefs.APPEARANCE_NAV,
            AppPrefs.APPEARANCE_MODE,
            AppPrefs.APPEARANCE_DARK_THEME,
            AppPrefs.APPEARANCE_LIGHT_THEME,
            AppPrefs.APPEARANCE_SERIF,
            AppPrefs.AI_PROACTIVITY,
            AppPrefs.TODAY_DASHBOARD_ORDER,
        )
    }
}
