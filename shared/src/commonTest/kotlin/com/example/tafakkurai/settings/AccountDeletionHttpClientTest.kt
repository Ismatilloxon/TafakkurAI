package com.example.tafakkurai.settings

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.auth.AuthCircuitBreaker
import io.ktor.client.request.*
import io.ktor.http.*
import kotlinx.coroutines.test.runTest
import uz.tafakkur.data.remote.UserApi
import uz.tafakkur.network.*
import kotlin.test.*

class AccountDeletionHttpClientTest {
    @Test fun pendingDeletionBlocksAllOrdinaryLoginRefreshAndHealthRequestsBeforeTransport() = runTest {
        val store = MemoryStore()
        val tokens = PersistentTokenProvider(store).apply { update("normal", "refresh") }
        store.put(ACCOUNT_DELETION_ATTEMPT_KEY, "saved-deletion")
        var transported = 0
        val client = createHttpClient(MockEngine {
            transported++
            respond("{}", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }, ApiConfig("https://test.invalid/"), tokens)
        try {
            for (path in listOf("v1/me", "v1/sync", "v1/me/photo", "v1/auth/session", "v1/auth/refresh", "healthz")) {
                assertFailsWith<AccountDeletionPendingException> { client.post(path) }
            }
            assertFailsWith<AccountDeletionPendingException> { client.get("v1/me") }
            assertFailsWith<AccountDeletionPendingException> { client.get("v1/me/deletion") }
            // A circuit-breaker marker does not permit any other route or HTTP method.
            assertFailsWith<AccountDeletionPendingException> {
                client.post("v1/auth/refresh") { attributes.put(AuthCircuitBreaker, Unit) }
            }
            assertEquals(0, transported)
        } finally { client.close() }
    }

    @Test fun coldLaunchQuarantineAllowsOnlyExplicitOriginalCredentialDeletionProtocol() = runTest {
        val store = MemoryStore()
        PersistentTokenProvider(store).apply { update("normal", "refresh") }
        store.put(ACCOUNT_DELETION_ATTEMPT_KEY, "saved-deletion")
        val relaunched = PersistentTokenProvider(store)
        var transported = 0
        val client = createHttpClient(MockEngine { request ->
            transported++
            assertEquals("Bearer original", request.headers[HttpHeaders.Authorization])
            assertEquals(KEY, request.headers["Idempotency-Key"])
            respond(RECEIPT, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }, ApiConfig("https://test.invalid/"), relaunched)
        try {
            UserApi(client).deleteAccount("original", KEY)
            UserApi(client).accountDeletionReceipt("original", KEY)
            UserApi(client).cancelAccountDeletion("original", KEY)
            assertEquals(3, transported)
        } finally { client.close() }
    }

    @Test fun unreadableSecureStorageFailsClosedBeforeAnAccountRequest() = runTest {
        val tokens = PersistentTokenProvider(MemoryStore().apply { failReads = true })
        var transported = 0
        val client = createHttpClient(MockEngine {
            transported++
            respond("{}", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
        }, ApiConfig("https://test.invalid/"), tokens)
        try {
            assertFailsWith<AccountDeletionPendingException> { client.get("v1/me") }
            assertEquals(0, transported)
        } finally { client.close() }
    }

    private class MemoryStore : KeyValueStore {
        private val values = mutableMapOf<String, String>()
        var failReads = false
        override fun get(key: String): String? { if (failReads) throw SecureStorageException(); return values[key] }
        override fun put(key: String, value: String?) { if (value == null) values.remove(key) else values[key] = value }
    }
    companion object {
        const val KEY = "6e9d6a5f-2222-4f31-8ad9-22ef03e2c843"
        const val RECEIPT = """{"status":"pending_external_cleanup","request_id":"6e9d6a5f-2222-4f31-8ad9-22ef03e2c843","deleted_at":"2026-10-13T07:00:00Z","apple_revocation_required":false}"""
    }
}
