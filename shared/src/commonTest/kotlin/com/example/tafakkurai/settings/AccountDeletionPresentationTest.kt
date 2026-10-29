package com.example.tafakkurai.settings

import com.example.tafakkurai.settings.domain.*
import com.example.tafakkurai.ui.components.accountDeletionMessageKey
import com.example.tafakkurai.i18n.Language
import com.example.tafakkurai.i18n.Strings
import kotlin.test.*

class AccountDeletionPresentationTest {
    @Test fun pendingExternalCleanupNeverSelectsCompleteErasureCopyInAnyLanguage() {
        val receipt = AccountDeletionReceipt(AccountDeletionStatus.PENDING_EXTERNAL_CLEANUP, "request", "2026-10-13T07:00:00Z", true)
        val key = accountDeletionMessageKey(AccountDeletionState(pendingRequest = true, receipt = receipt))
        assertEquals("settings.deletion.pending", key)
        Language.entries.forEach { language -> assertNotEquals(key, Strings.of(language)[key]) }
    }
    @Test fun legacyAppleGrantCanRemainUnrevokedAfterPrimaryDeletion() {
        val receipt = AccountDeletionReceipt(AccountDeletionStatus.DELETED, "request", "2026-10-13T07:00:00Z", true)
        assertTrue(receipt.appleRevocationRequired)
        assertEquals("settings.deletion.deleted", accountDeletionMessageKey(AccountDeletionState(pendingRequest = true, receipt = receipt)))
    }
    @Test fun anUnknownServerOutcomeKeepsRecoveryCopyEvenAfterNetworkError() {
        assertEquals("settings.deletion.awaiting", accountDeletionMessageKey(AccountDeletionState(pendingRequest = true, failed = true)))
    }
    @Test fun invalidLegalLinksAreRejectedAndAbsentLinksRenderNoControls() {
        assertFalse(SettingsPublicLinks().available)
        assertTrue(SettingsPublicLinks(privacyPolicyUrl = "https://tafakkur.example/privacy").available)
        assertFailsWith<IllegalArgumentException> { SettingsPublicLinks(supportUrl = "http://example.com") }
        assertFailsWith<IllegalArgumentException> { SettingsPublicLinks(privacyPolicyUrl = "https://") }
    }
}
