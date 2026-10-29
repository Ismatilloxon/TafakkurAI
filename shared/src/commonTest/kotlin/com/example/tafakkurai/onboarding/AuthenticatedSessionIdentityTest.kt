package com.example.tafakkurai.onboarding

import com.example.tafakkurai.onboarding.data.authenticatedSessionOwnerId
import com.example.tafakkurai.onboarding.data.cachedAccountMatchesSession
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalEncodingApi::class)
class AuthenticatedSessionIdentityTest {
    @Test
    fun onlyMatchingCachedOwnerMayResumeOfflineCaptureEvenWhenAccessTokenExpired() {
        val token = token("""{"sub":"$OWNER","typ":"access","exp":1}""")
        assertEquals(OWNER, authenticatedSessionOwnerId(token))
        assertTrue(cachedAccountMatchesSession(OWNER, token))
        assertFalse(cachedAccountMatchesSession(OTHER_OWNER, token))
        assertFalse(cachedAccountMatchesSession(null, token))
    }

    @Test
    fun refreshCredentialsMissingOwnerAndNonStringSubjectsCannotArmCapture() {
        for (payload in listOf(
            """{"sub":"$OWNER","typ":"refresh"}""",
            """{"sub":"$OWNER"}""",
            """{"typ":"access"}""",
            """{"sub":123,"typ":"access"}""",
            """{"sub":"local-profile","typ":"access"}""",
        )) assertNull(authenticatedSessionOwnerId(token(payload)))
    }

    @Test
    fun malformedAndOversizedStoredCredentialsFailClosedWithoutThrowing() {
        for (value in listOf(null, "", "opaque-access", "header.!.signature", "..", "a".repeat(16_385))) {
            assertNull(authenticatedSessionOwnerId(value))
            assertFalse(cachedAccountMatchesSession(OWNER, value))
        }
    }

    private fun token(payload: String) = "header.${Base64.UrlSafe.encode(payload.encodeToByteArray()).trimEnd('=')}.signature"

    private companion object {
        const val OWNER = "23456789-1234-4234-8234-123456789012"
        const val OTHER_OWNER = "23456789-1234-4234-8234-123456789013"
    }
}
